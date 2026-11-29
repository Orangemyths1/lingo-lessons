package com.cleanscore.app.ui.game

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cleanscore.app.data.GameMode
import com.cleanscore.app.ui.LocalAppContainer
import com.cleanscore.app.ui.LocalWindowWidth
import com.cleanscore.app.ui.findActivity
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.rememberFeedback
import com.cleanscore.app.ui.theme.rememberPopScale
import com.cleanscore.app.ui.tools.ChessClockState
import com.cleanscore.app.ui.tools.TableToolsSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(gameId: Long, onExit: () -> Unit, onFinished: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: GameViewModel = viewModel(key = "game-$gameId") { GameViewModel(container.repository, gameId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val canRedo by vm.canRedo.collectAsStateWithLifecycle()
    val feedback = rememberFeedback()
    val expanded = LocalWindowWidth.current == WindowWidthSizeClass.Expanded

    var keepScreenOn by rememberSaveable { mutableStateOf(settings.keepScreenOnDefault) }
    var showTools by rememberSaveable { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmEnd by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val chessClock = remember { ChessClockState() }

    // Keep the display awake while the table is in play (FLAG_KEEP_SCREEN_ON).
    val activity = LocalContext.current.findActivity()
    DisposableEffect(keepScreenOn, activity) {
        val window = activity?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    // Persist the flipboard clock whenever the screen leaves composition.
    DisposableEffect(Unit) { onDispose { vm.pauseClock() } }

    val game = state.game
    // Accidental-exit protection while a game is live. The game is autosaved either way.
    BackHandler(enabled = game != null && !game.isCompleted) {
        if (vm.selectedCell.value != null) vm.closeKeypad() else confirmExit = true
    }

    if (!state.loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (game == null) {
        LaunchedEffect(Unit) { onExit() }
        return
    }
    LaunchedEffect(game.isCompleted) {
        // Single source of truth for leaving to the podium: manual End Game, target reached,
        // final round scored, or reopening an already-finished session.
        if (game.isCompleted) {
            feedback.victory()
            onFinished()
        }
    }

    val leaderName = state.players.firstOrNull { it.id == state.leaderId }?.displayName
    val crownScale = rememberPopScale(state.leaderId)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { confirmExit = true }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                title = {
                    Column {
                        Text(game.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (leaderName != null) {
                                Icon(
                                    Icons.Rounded.WorkspacePremium, null,
                                    tint = CleanTheme.colors.leader,
                                    modifier = Modifier.size(14.dp).scale(crownScale),
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                leaderName?.let { "$it leads" } ?: winRuleLabel(game),
                                style = MaterialTheme.typography.labelMedium,
                                color = CleanTheme.colors.muted,
                                maxLines = 1,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = vm::undo, enabled = canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo") }
                    IconButton(onClick = vm::redo, enabled = canRedo) { Icon(Icons.AutoMirrored.Rounded.Redo, "Redo") }
                    IconButton(onClick = { keepScreenOn = !keepScreenOn }) {
                        Icon(
                            if (keepScreenOn) Icons.Rounded.LightMode else Icons.Outlined.LightMode,
                            if (keepScreenOn) "Keep screen on: enabled" else "Keep screen on: disabled",
                            tint = if (keepScreenOn) CleanTheme.colors.leader else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showTools = true }) { Icon(Icons.Rounded.Handyman, "Table tools") }
                    IconButton(onClick = { container.settings.setSound(!settings.soundEnabled) }) {
                        Icon(
                            if (settings.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            if (settings.soundEnabled) "Mute sounds" else "Unmute sounds",
                        )
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("End game") },
                                leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                                onClick = { menuOpen = false; confirmEnd = true },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            HorizontalDivider(color = CleanTheme.colors.border)
            if (expanded) {
                // Foldable / tablet: two-pane master-detail (40% standings, 60% scoring).
                Row(Modifier.fillMaxSize()) {
                    val rivalry by vm.miniRivalry.collectAsStateWithLifecycle()
                    StandingsPane(
                        state = state,
                        rivalry = rivalry,
                        modifier = Modifier.weight(0.4f).fillMaxHeight(),
                    )
                    VerticalDivider(color = CleanTheme.colors.border)
                    Box(Modifier.weight(0.6f).fillMaxHeight()) {
                        GameBody(vm, game.mode, showStandingsBar = false)
                    }
                }
            } else {
                GameBody(vm, game.mode, showStandingsBar = true)
            }
        }
    }

    if (showTools) {
        TableToolsSheet(players = state.players, clock = chessClock, onDismiss = { showTools = false })
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Leave the table?") },
            text = { Text("Your game is saved automatically — you can pick it up from the home screen anytime.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; onExit() }) { Text("Leave") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Keep playing") } },
        )
    }
    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("End game now?") },
            text = { Text("Final standings will be locked in and added to Rivalry & Stats.") },
            confirmButton = { TextButton(onClick = { confirmEnd = false; vm.endGame() }) { Text("End game") } },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GameBody(vm: GameViewModel, mode: GameMode, showStandingsBar: Boolean) {
    when (mode) {
        GameMode.ROUND_SHEET -> RoundSheetScreen(vm, showStandingsBar)
        GameMode.SPORTS_FLIPBOARD -> FlipboardScreen(vm)
    }
}

fun winRuleLabel(game: com.cleanscore.app.data.GameSession): String = when (game.winCondition) {
    com.cleanscore.app.data.WinCondition.HIGHEST_SCORE -> "Highest wins"
    com.cleanscore.app.data.WinCondition.LOWEST_SCORE -> "Lowest wins"
    com.cleanscore.app.data.WinCondition.TARGET_SCORE -> "First to ${game.targetValue}" + if (game.lowerIsBetter) " · lowest wins" else ""
    com.cleanscore.app.data.WinCondition.FIXED_ROUNDS ->
        "${game.targetValue} ${if (game.mode == GameMode.ROUND_SHEET) "rounds" else "periods"}" + if (game.lowerIsBetter) " · lowest wins" else ""
}
