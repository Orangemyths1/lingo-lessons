package com.cleanscore.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class Sfx { KEY_TAP, CLACK, CHIME }

/**
 * Ultra-low-latency UI sounds via [SoundPool].
 *
 * No audio assets ship with the app: on first launch tiny 16-bit PCM mono WAV files are synthesised
 * into `cacheDir/sfx/` (a ~15 ms key-switch click, a woody token clack, and a warm two-note chime)
 * and loaded once. Playback is a no-op while sound effects are disabled.
 */
class SoundManager(private val context: Context, scope: CoroutineScope) {

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val ids = java.util.concurrent.ConcurrentHashMap<Sfx, Int>()
    private val loaded = mutableSetOf<Int>()

    @Volatile var enabled: Boolean = true

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status -> if (status == 0) synchronized(loaded) { loaded += sampleId } }
        scope.launch(Dispatchers.IO) {
            val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
            Sfx.entries.forEach { sfx ->
                val file = File(dir, "${sfx.name.lowercase()}_v1.wav")
                if (!file.exists() || file.length() < 64) writeWav(file, synthesize(sfx))
                ids[sfx] = pool.load(file.absolutePath, 1)
            }
        }
    }

    fun play(sfx: Sfx) {
        if (!enabled) return
        val id = ids[sfx] ?: return
        if (synchronized(loaded) { id !in loaded }) return
        val volume = when (sfx) {
            Sfx.KEY_TAP -> 0.35f
            Sfx.CLACK -> 0.6f
            Sfx.CHIME -> 0.55f
        }
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() = pool.release()

    // ---------------------------------------------------------------- synthesis

    private val sampleRate = 44_100

    private fun synthesize(sfx: Sfx): ShortArray = when (sfx) {
        Sfx.KEY_TAP -> keyClick()
        Sfx.CLACK -> woodClack()
        Sfx.CHIME -> chime()
    }

    /** ~15 ms: a sharp noise transient plus a high resonant ping, fast exponential decay. */
    private fun keyClick(): ShortArray {
        val n = (sampleRate * 0.015).toInt()
        val rnd = Random(7)
        return ShortArray(n) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 420)
            val noise = (rnd.nextDouble() * 2 - 1) * 0.55
            val ping = sin(2 * PI * 3_900 * t) * 0.45
            toPcm((noise + ping) * env * 0.9)
        }
    }

    /** ~70 ms: woody body resonance (two damped partials) under a short noise attack. */
    private fun woodClack(): ShortArray {
        val n = (sampleRate * 0.07).toInt()
        val rnd = Random(11)
        return ShortArray(n) { i ->
            val t = i.toDouble() / sampleRate
            val attack = (rnd.nextDouble() * 2 - 1) * exp(-t * 900) * 0.6
            val body = sin(2 * PI * 520 * t) * exp(-t * 70) * 0.55 +
                sin(2 * PI * 1_180 * t) * exp(-t * 110) * 0.3
            toPcm((attack + body) * 0.95)
        }
    }

    /** ~650 ms: two soft bell notes (E5 → A5) with a touch of the octave partial. */
    private fun chime(): ShortArray {
        val total = (sampleRate * 0.65).toInt()
        val secondStart = (sampleRate * 0.14).toInt()
        fun bell(freq: Double, t: Double): Double {
            if (t < 0) return 0.0
            val attack = (t / 0.006).coerceAtMost(1.0)
            val env = attack * exp(-t * 5.5)
            return (sin(2 * PI * freq * t) * 0.75 + sin(2 * PI * freq * 2 * t) * 0.18 + sin(2 * PI * freq * 3.01 * t) * 0.07) * env
        }
        return ShortArray(total) { i ->
            val t = i.toDouble() / sampleRate
            val t2 = (i - secondStart).toDouble() / sampleRate
            toPcm((bell(659.25, t) * 0.5 + bell(880.0, t2) * 0.55) * 0.8)
        }
    }

    private fun toPcm(v: Double): Short = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

    private fun writeWav(file: File, samples: ShortArray) {
        val dataSize = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16) // PCM chunk size
        buffer.putShort(1) // audio format = PCM
        buffer.putShort(1) // mono
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2) // byte rate
        buffer.putShort(2) // block align
        buffer.putShort(16) // bits per sample
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        samples.forEach { buffer.putShort(it) }
        FileOutputStream(file).use { it.write(buffer.array()) }
    }
}
