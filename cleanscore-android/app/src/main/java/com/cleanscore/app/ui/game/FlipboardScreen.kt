package com.cleanscore.app.ui.game

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.data.WinCondition
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.RollingNumber
import com.cleanscore.app.ui.theme.onColorFor
import com.cleanscore.app.ui.theme.parseHex
import com.cleanscore.app.ui.theme.rememberFeedback
import com.cleanscore.app.ui.theme.rememberPopScale
import com.cleanscore.app.ui.theme.scoreStyle
import com.cleanscore.app.ui.theme.tactilePress
import kotlinx.coroutines.launch

/**
 * Full-screen, high-contrast team panels: tap anywhere to +1, swipe down to −1,
 * quick-increment pills, a period pill and an optional start/pause game clock.
 */
@Composable
fun FlipboardScreen(vm: GameViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val clockMs by vm.clockMs.collectAsStateWithLifecycle()
    val running by vm.clockRunning.collectAsStateWithLifecycle()
    val feedback = rememberFeedback()
    val game = state.game ?: return
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(Modifier.fillMaxSize()) {
        // Control strip: period pill + clock
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeriodPill(
                period = game.currentPeriod,
                maxPeriods = game.targetValue.takeIf { game.winCondition == WinCondition.FIXED_ROUNDS },
                onPrev = { feedback.tick(); vm.setPeriod(game.currentPeriod - 1) },
                onNext = { feedback.confirm(); vm.setPeriod(game.currentPeriod + 1) },
            )
            Spacer(Modifier.weight(1f))
            if (game.winCondition == WinCondition.TARGET_SCORE) {
                Text(
                    "to ${game.targetValue}",
                    style = MaterialTheme.typography.labelLarge,
                    color = CleanTheme.colors.muted,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }
            ClockPill(
                ms = clockMs,
                running = running,
                onToggle = { feedback.confirm(); vm.toggleClock() },
                onReset = { feedback.tick(); vm.resetClock() },
            )
        }

        val teams = state.players
        val panelModifier = Modifier.fillMaxSize()
        val content: @Composable (PlayerEntry, Modifier) -> Unit = { p, m ->
            TeamPanel(
                player = p,
                total = state.totals[p.id] ?: 0,
                isLeader = p.id == state.leaderId,
                quickButtons = state.quickButtons,
                onDelta = { d ->
                    if (d > 0) feedback.confirm() else feedback.tick()
                    vm.flipPoint(p.id, d)
                },
                modifier = m,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp).navigationBarsPadding()) {
            when {
                teams.size <= 2 && landscape -> Row(panelModifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    teams.forEach { content(it, Modifier.weight(1f).fillMaxSize()) }
                }
                teams.size <= 2 -> Column(panelModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    teams.forEach { content(it, Modifier.weight(1f).fillMaxSize()) }
                }
                else -> {
                    val perRow = if (landscape) 3 else 2
                    Column(panelModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        teams.chunked(perRow).forEach { rowTeams ->
                            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowTeams.forEach { content(it, Modifier.weight(1f).fillMaxSize()) }
                                repeat(perRow - rowTeams.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamPanel(
    player: PlayerEntry,
    total: Int,
    isLeader: Boolean,
    quickButtons: List<Int>,
    onDelta: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = parseHex(player.colorHex)
    val onColor = onColorFor(color)
    val source = remember { MutableInteractionSource() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 56.dp.toPx() }
    val crownScale = rememberPopScale(isLeader)
    val latestOnDelta by rememberUpdatedState(onDelta)

    BoxWithConstraints(
        modifier
            .tactilePress(source, pressedScale = 0.97f)
            .clip(RoundedCornerShape(24.dp))
            .background(color)
            .border(if (isLeader) 3.dp else 0.dp, if (isLeader) CleanTheme.colors.leader else Color.Transparent, RoundedCornerShape(24.dp))
            // Tap anywhere → +1 (with tactile press feedback through the shared interaction source).
            .pointerInput(player.id) {
                detectTapGestures(
                    onPress = { offset: Offset ->
                        val press = PressInteraction.Press(offset)
                        scope.launch { source.emit(press) }
                        val released = tryAwaitRelease()
                        scope.launch {
                            source.emit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                        }
                    },
                    onTap = { latestOnDelta(1) },
                )
            }
            // Swipe down → −1
            .pointerInput(player.id) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged > swipeThresholdPx) latestOnDelta(-1) },
                    onDragCancel = { dragged = 0f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        dragged += amount
                    },
                )
            },
    ) {
        val numberSize = (min(maxWidth, maxHeight).value * 0.42f).coerceIn(48f, 220f).toInt()
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isLeader) {
                    Icon(
                        Icons.Rounded.WorkspacePremium, "Leading",
                        tint = onColor,
                        modifier = Modifier.size(22.dp).scale(crownScale),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    player.displayName.uppercase(),
                    color = onColor,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                RollingNumber(value = total, style = scoreStyle(numberSize, FontWeight.Black), color = onColor)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Explicit −1 for accessibility (swipe also works).
                QuickPill(icon = true, label = "−1", onColor = onColor) { onDelta(-1) }
                quickButtons.filter { it != 0 }.take(4).forEach { q ->
                    QuickPill(icon = false, label = if (q > 0) "+$q" else "$q", onColor = onColor) { onDelta(q) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Icon(Icons.Rounded.SwipeDown, null, tint = onColor.copy(alpha = 0.55f), modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text("tap +1 · swipe down −1", color = onColor.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun QuickPill(icon: Boolean, label: String, onColor: Color, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val latestOnClick by rememberUpdatedState(onClick)
    Box(
        Modifier
            .tactilePress(source)
            .clip(RoundedCornerShape(50))
            .background(onColor.copy(alpha = 0.16f))
            .border(1.dp, onColor.copy(alpha = 0.35f), RoundedCornerShape(50))
            // Consume taps so the panel's +1 doesn't also fire.
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        val press = PressInteraction.Press(it)
                        source.tryEmit(press)
                        val released = tryAwaitRelease()
                        source.tryEmit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                    },
                    onTap = { latestOnClick() },
                )
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon) Icon(Icons.Rounded.Remove, label, tint = onColor, modifier = Modifier.size(18.dp))
        else Text(label, color = onColor, style = scoreStyle(16, FontWeight.Bold))
    }
}

@Composable
private fun PeriodPill(period: Int, maxPeriods: Int?, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, CleanTheme.colors.border, RoundedCornerShape(50)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrev, enabled = period > 1, modifier = Modifier.size(36.dp)) {
            Text("‹", style = scoreStyle(20))
        }
        Text(
            if (maxPeriods != null) "P$period / $maxPeriods" else "Period $period",
            style = MaterialTheme.typography.labelLarge,
        )
        IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
            Text("›", style = scoreStyle(20))
        }
    }
}

@Composable
private fun ClockPill(ms: Long, running: Boolean, onToggle: () -> Unit, onReset: () -> Unit) {
    val totalSec = ms / 1000
    val text = "%d:%02d".format(totalSec / 60, totalSec % 60)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (running) CleanTheme.colors.leader.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, if (running) CleanTheme.colors.leader else CleanTheme.colors.border, RoundedCornerShape(50))
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = scoreStyle(16), color = if (running) CleanTheme.colors.leader else MaterialTheme.colorScheme.onSurface)
        IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
            Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (running) "Pause clock" else "Start clock")
        }
        if (!running && ms > 0) {
            IconButton(onClick = onReset, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.RestartAlt, "Reset clock") }
        }
    }
}
