package com.cleanscore.app.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.cleanscore.app.data.GameMode
import com.cleanscore.app.data.GameSession
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.data.ScoreEvent
import com.cleanscore.app.data.isScored
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Local-only exports shared through FileProvider. Nothing is uploaded anywhere. */
object Exporter {

    private fun exportDir(context: Context) = File(context.cacheDir, "exports").apply { mkdirs() }

    private fun safeName(title: String) =
        title.replace(Regex("[^A-Za-z0-9-_ ]"), "").trim().replace(' ', '_').ifBlank { "game" }.take(40)

    private fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    suspend fun sharePng(context: Context, bitmap: Bitmap, title: String) {
        val file = withContext(Dispatchers.IO) {
            File(exportDir(context), "${safeName(title)}_podium.png").also { f ->
                FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        share(context, uriFor(context, file), "image/png", "Share podium")
    }

    suspend fun shareCsv(context: Context, game: GameSession, players: List<PlayerEntry>, events: List<ScoreEvent>) {
        val csv = buildCsv(game, players, events)
        val file = withContext(Dispatchers.IO) {
            File(exportDir(context), "${safeName(game.title)}_rounds.csv").also { it.writeText(csv, Charsets.UTF_8) }
        }
        share(context, uriFor(context, file), "text/csv", "Export CSV")
    }

    private fun share(context: Context, uri: Uri, mime: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, title).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(chooser)
    }

    private fun esc(v: String): String =
        if (v.any { it == ',' || it == '"' || it == '\n' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    /** Round-by-round CSV: one row per round/period, a column per player (+ bid columns if used), totals last. */
    fun buildCsv(game: GameSession, players: List<PlayerEntry>, events: List<ScoreEvent>): String {
        val sb = StringBuilder()
        val hasBids = events.any { it.bidValue != null }
        val label = if (game.mode == GameMode.ROUND_SHEET) "Round" else "Period"
        val header = mutableListOf(label)
        players.forEach { p ->
            header += p.displayName
            if (hasBids) header += "${p.displayName} bid"
        }
        sb.appendLine(header.joinToString(",") { esc(it) })

        val lastRound = maxOf(
            if (game.mode == GameMode.ROUND_SHEET) game.roundCount else game.currentPeriod,
            events.maxOfOrNull { it.roundNumber } ?: 1,
        )
        for (round in 1..lastRound) {
            val row = mutableListOf(round.toString())
            players.forEach { p ->
                val inRound = events.filter { it.playerId == p.id && it.roundNumber == round }
                val value = if (game.mode == GameMode.ROUND_SHEET) {
                    inRound.firstOrNull()?.takeIf { it.isScored }?.delta?.toString() ?: ""
                } else {
                    inRound.sumOf { it.delta }.toString()
                }
                row += value
                if (hasBids) row += inRound.firstOrNull { it.bidValue != null }?.bidValue?.toString() ?: ""
            }
            sb.appendLine(row.joinToString(",") { esc(it) })
        }
        val totals = mutableListOf("Total")
        players.forEach { p ->
            totals += events.filter { it.playerId == p.id }.sumOf { it.delta }.toString()
            if (hasBids) totals += ""
        }
        sb.appendLine(totals.joinToString(","))
        return sb.toString()
    }
}
