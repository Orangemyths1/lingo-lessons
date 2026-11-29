package com.cleanscore.app.ui.tools

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cleanscore.app.audio.Sfx
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.components.ProChip
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.PlayerPalette
import com.cleanscore.app.ui.theme.onColorFor
import com.cleanscore.app.ui.theme.parseHex
import com.cleanscore.app.ui.theme.rememberFeedback
import com.cleanscore.app.ui.theme.scoreStyle
import com.cleanscore.app.ui.theme.tactileClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Per-player chess / turn clock state. Lives at the game-screen level so closing the
 * drawer never stops or resets a running clock (time is derived from elapsedRealtime).
 */
class ChessClockState {
    var minutes by mutableIntStateOf(5)
    val remainingMs = mutableStateMapOf<Long, Long>()
    var activeId by mutableStateOf<Long?>(null)
        private set
    private var activeSince by mutableLongStateOf(0L)

    fun remaining(id: Long, now: Long): Long {
        val base = remainingMs[id] ?: (minutes * 60_000L)
        return if (id == activeId) (base - (now - activeSince)).coerceAtLeast(0) else base
    }

    private fun commit(now: Long) {
        val id = activeId ?: return
        remainingMs[id] = remaining(id, now)
        activeSince = now
    }

    /** Starts the clock or passes it to the next player in seating order. */
    fun pass(players: List<PlayerEntry>) {
        if (players.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        commit(now)
        val idx = players.indexOfFirst { it.id == activeId }
        activeId = players[(idx + 1).mod(players.size)].id
        activeSince = now
    }

    fun select(id: Long) {
        val now = SystemClock.elapsedRealtime()
        commit(now)
        activeId = id
        activeSince = now
    }

    fun pause() {
        commit(SystemClock.elapsedRealtime())
        activeId = null
    }

    fun reset(newMinutes: Int = minutes) {
        activeId = null
        minutes = newMinutes
        remainingMs.clear()
    }
}

private enum class ToolTab(val label: String, val pro: Boolean) {
    COIN("Coin Flip", false),
    CHOOSER("First Player", false),
    DICE("Dice", true),
    CLOCK("Turn Clock", true),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableToolsSheet(players: List<PlayerEntry>, clock: ChessClockState, onDismiss: () -> Unit) {
    val gate = LocalProGate.current
    var tab by rememberSaveable { mutableStateOf(ToolTab.COIN) }
    var showChooser by remember { mutableStateOf(false) }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "Table Tools",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            ScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 12.dp, containerColor = Color.Transparent) {
                ToolTab.entries.forEach { t ->
                    Tab(
                        selected = tab == t,
                        onClick = { if (t.pro) gate.require(ProFeature.PRO_TOOLS) { tab = t } else tab = t },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.label)
                                if (t.pro && !gate.isPro) { Spacer(Modifier.width(6.dp)); ProChip() }
                            }
                        },
                    )
                }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 320.dp).padding(20.dp), contentAlignment = Alignment.Center) {
                when (tab) {
                    ToolTab.COIN -> CoinFlip()
                    ToolTab.CHOOSER -> ChooserIntro(onStart = { showChooser = true })
                    ToolTab.DICE -> if (gate.isPro) DiceRoller() else Unit
                    ToolTab.CLOCK -> if (gate.isPro) ChessClock(players, clock) else Unit
                }
            }
        }
    }

    if (showChooser) FingerChooserDialog(onDismiss = { showChooser = false })
}

// ------------------------------------------------------------------------------------- coin

@Composable
private fun CoinFlip() {
    val feedback = rememberFeedback()
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    var heads by remember { mutableStateOf(true) }
    var flipping by remember { mutableStateOf(false) }
    val density = LocalDensity.current.density

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        val showingHeads = (((rotation.value + 90f) / 180f).toInt() % 2 == 0)
        Box(
            Modifier
                .size(170.dp)
                .graphicsLayer {
                    rotationY = rotation.value
                    translationY = -lift.value
                    cameraDistance = 16f * density
                }
                .clip(CircleShape)
                .background(if (showingHeads) CleanTheme.colors.leader else MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(4.dp, CleanTheme.colors.leader.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (showingHeads) "HEADS" else "TAILS",
                style = scoreStyle(26, FontWeight.Black),
                color = if (showingHeads) CleanTheme.colors.onLeader else MaterialTheme.colorScheme.onSurface,
                // Counter-rotate the back face so text never reads mirrored.
                modifier = Modifier.graphicsLayer { rotationY = if (showingHeads) 0f else 180f },
            )
        }
        Text(
            if (flipping) "…" else if (heads) "Heads!" else "Tails!",
            style = MaterialTheme.typography.headlineMedium,
        )
        Button(
            onClick = {
                if (flipping) return@Button
                flipping = true
                val result = Random.nextBoolean()
                val halfTurns = 8 + (if (result == ((rotation.value / 180f).toInt() % 2 == 0)) 0 else 1)
                val target = (rotation.value / 180f).toInt() * 180f + halfTurns * 180f
                scope.launch {
                    launch {
                        lift.animateTo(140f, tween(450, easing = FastOutSlowInEasing))
                        lift.animateTo(0f, tween(450, easing = FastOutSlowInEasing))
                    }
                    rotation.animateTo(target, tween(900, easing = FastOutSlowInEasing))
                    heads = result
                    flipping = false
                    feedback.confirm(Sfx.CLACK)
                }
            },
            modifier = Modifier.height(52.dp),
        ) { Text("Flip Coin") }
    }
}

// ----------------------------------------------------------------------------- finger chooser

@Composable
private fun ChooserIntro(onStart: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.TouchApp, null, Modifier.size(56.dp), tint = CleanTheme.colors.leader)
        Text(
            "Everyone places a finger on the screen. After 2 seconds one player is picked to go first.",
            textAlign = TextAlign.Center,
            color = CleanTheme.colors.muted,
        )
        Button(onClick = onStart, modifier = Modifier.height(52.dp)) { Text("Start Chooser") }
    }
}

@Composable
private fun FingerChooserDialog(onDismiss: () -> Unit) {
    val feedback = rememberFeedback()
    val touches = remember { mutableStateMapOf<Long, Offset>() }
    val colorIndex = remember { mutableStateMapOf<Long, Int>() }
    var nextColor by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Long?>(null) }
    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f, targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "pulseScale",
    )

    val fingerSet = touches.keys.toSet()
    LaunchedEffect(fingerSet, chosen) {
        if (chosen == null && fingerSet.size >= 2) {
            delay(2_000)
            chosen = fingerSet.random()
            feedback.buzz()
            feedback.confirm(Sfx.CHIME)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0C0E))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { c ->
                                val id = c.id.value
                                if (c.pressed) {
                                    if (id !in touches) {
                                        // A fresh finger after a result starts a new round.
                                        if (chosen != null && touches.isEmpty()) {
                                            chosen = null
                                            colorIndex.clear()
                                            nextColor = 0
                                        }
                                        if (chosen == null) {
                                            colorIndex[id] = nextColor++
                                        }
                                    }
                                    if (id in colorIndex) touches[id] = c.position
                                } else {
                                    touches.remove(id)
                                    if (chosen == null) colorIndex.remove(id)
                                }
                                c.consume()
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = 46.dp.toPx()
                touches.forEach { (id, pos) ->
                    val swatch = PlayerPalette.forIndex(colorIndex[id] ?: 0).color
                    val isChosen = id == chosen
                    val faded = chosen != null && !isChosen
                    drawCircle(swatch.copy(alpha = if (faded) 0.2f else 1f), radius = if (isChosen) r * pulseScale else r, center = pos)
                    drawCircle(
                        Color.White.copy(alpha = if (faded) 0.1f else 0.8f),
                        radius = (if (isChosen) r * pulseScale else r) + 10.dp.toPx(),
                        center = pos,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            }
            Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    when {
                        chosen != null -> "Goes first! Lift all fingers to try again."
                        touches.size >= 2 -> "Hold still…"
                        else -> "Everyone place a finger"
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
            ) { Icon(Icons.Rounded.Close, "Close chooser", tint = Color.White) }
        }
    }
}

// ------------------------------------------------------------------------------------- dice

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiceRoller() {
    val feedback = rememberFeedback()
    val scope = rememberCoroutineScope()
    val pool = remember { mutableStateListOf(6, 6) }
    val results = remember { mutableStateListOf<Int>() }
    var rolling by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Tap a die to add it to the pool", color = CleanTheme.colors.muted, style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 6, 8, 10, 12, 20).forEach { sides ->
                AssistChip(onClick = { if (pool.size < 12) { pool += sides; results.clear() } }, label = { Text("d$sides") })
            }
        }
        val summary = pool.groupBy { it }.toSortedMap().entries.joinToString(" + ") { (sides, list) -> "${list.size}d$sides" }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (pool.isEmpty()) "Empty pool" else summary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { pool.clear(); results.clear() }, enabled = pool.isNotEmpty()) { Text("Clear") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            pool.forEachIndexed { i, sides ->
                val value = results.getOrNull(i)
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, CleanTheme.colors.border, RoundedCornerShape(14.dp))
                        .tactileClickable { if (!rolling) { pool.removeAt(i); results.clear() } },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value?.toString() ?: "–", style = scoreStyle(22, FontWeight.Black))
                        Text("d$sides", style = MaterialTheme.typography.labelSmall, color = CleanTheme.colors.muted)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (rolling || pool.isEmpty()) return@Button
                    rolling = true
                    scope.launch {
                        repeat(8) {
                            results.clear(); results.addAll(pool.map { Random.nextInt(1, it + 1) })
                            feedback.tick()
                            delay(55L + it * 12L)
                        }
                        results.clear(); results.addAll(pool.map { Random.nextInt(1, it + 1) })
                        feedback.confirm(Sfx.CLACK)
                        rolling = false
                    }
                },
                enabled = pool.isNotEmpty(),
                modifier = Modifier.height(52.dp),
            ) { Text("Roll") }
            Spacer(Modifier.weight(1f))
            if (results.isNotEmpty()) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("Total", color = CleanTheme.colors.muted, style = MaterialTheme.typography.labelMedium)
                    Text("${results.sum()}", style = scoreStyle(34, FontWeight.Black), color = CleanTheme.colors.leader)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------- chess clock

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChessClock(players: List<PlayerEntry>, clock: ChessClockState) {
    val feedback = rememberFeedback()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(100)
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(1, 3, 5, 10, 15).forEach { m ->
                FilterChip(
                    selected = clock.minutes == m,
                    onClick = { clock.reset(m) },
                    label = { Text("${m}m") },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            players.forEach { p ->
                val active = clock.activeId == p.id
                val remaining = clock.remaining(p.id, now)
                val color = parseHex(p.colorHex)
                Column(
                    Modifier
                        .width(104.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) color else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, if (active) color else CleanTheme.colors.border, RoundedCornerShape(14.dp))
                        .tactileClickable { feedback.tick(); clock.select(p.id) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val fg = if (active) onColorFor(color) else MaterialTheme.colorScheme.onSurface
                    Text(p.displayName, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    val sec = (remaining + 999) / 1000
                    Text(
                        "%d:%02d".format(sec / 60, sec % 60),
                        color = if (remaining == 0L) CleanTheme.colors.negative else fg,
                        style = scoreStyle(22, FontWeight.Black),
                    )
                }
            }
        }
        // Giant pass button: tap to hand the clock to the next player.
        Box(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primary)
                .tactileClickable { feedback.confirm(); clock.pass(players) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (clock.activeId == null) "Start clock" else "Pass to next player",
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { clock.pause() }, enabled = clock.activeId != null) {
                Icon(if (clock.activeId != null) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text("Pause")
            }
            OutlinedButton(onClick = { clock.reset() }) {
                Icon(Icons.Rounded.RestartAlt, null)
                Spacer(Modifier.width(6.dp))
                Text("Reset")
            }
        }
    }
}
