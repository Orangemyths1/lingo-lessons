package com.cleanscore.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Scoreboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.data.GameMode
import com.cleanscore.app.ui.LocalAppContainer
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.components.HairlineCard
import com.cleanscore.app.ui.components.PlayerAvatar
import com.cleanscore.app.ui.components.SectionLabel
import com.cleanscore.app.ui.setup.NewGameSheet
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.scoreStyle
import com.cleanscore.app.ui.theme.tactileClickable
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenGame: (Long) -> Unit,
    onOpenVictory: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val container = LocalAppContainer.current
    val vm: HomeViewModel = viewModel { HomeViewModel(container.repository) }
    val gate = LocalProGate.current
    val games by vm.games.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showNewGame by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Scoreboard, null, tint = CleanTheme.colors.leader)
                        Spacer(Modifier.width(10.dp))
                        Text("CleanScore", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    if (!gate.isPro) {
                        TextButton(onClick = { gate.showUpgrade(ProFeature.STATS) }) {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp), tint = CleanTheme.colors.leader)
                            Spacer(Modifier.width(4.dp))
                            Text("Pro", color = CleanTheme.colors.leader)
                        }
                    }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (tab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { showNewGame = true },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("New Game") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            TabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Games") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Rivalry & Stats") })
            }
            when (tab) {
                0 -> GamesTab(
                    games = games,
                    onQuickFlipboard = { vm.quickFlipboard(onOpenGame) },
                    onOpen = { row -> if (row.game.isCompleted) onOpenVictory(row.game.id) else onOpenGame(row.game.id) },
                    onRematch = { id -> vm.rematch(id, onOpenGame) },
                    onDelete = { id -> vm.delete(id) },
                )
                else -> StatsTab(vm)
            }
        }
    }

    if (showNewGame) {
        NewGameSheet(
            vm = vm,
            onDismiss = { showNewGame = false },
            onCreate = { config ->
                showNewGame = false
                vm.createGame(config, onOpenGame)
            },
        )
    }
}

@Composable
private fun GamesTab(
    games: List<GameRow>,
    onQuickFlipboard: () -> Unit,
    onOpen: (GameRow) -> Unit,
    onRematch: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val active = games.filter { !it.game.isCompleted }
    val history = games.filter { it.game.isCompleted }
    var pendingDelete by remember { mutableStateOf<GameRow?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "quick") {
            HairlineCard(
                Modifier
                    .fillMaxWidth()
                    .tactileClickable(onClick = onQuickFlipboard),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Bolt, null, tint = MaterialTheme.colorScheme.onPrimary) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Quick 2-Team Flipboard", style = MaterialTheme.typography.titleMedium)
                        Text("One tap. Home vs Away. Go.", style = MaterialTheme.typography.bodySmall, color = CleanTheme.colors.muted)
                    }
                }
            }
        }

        if (games.isEmpty()) {
            item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.TableRows, null, Modifier.size(48.dp), tint = CleanTheme.colors.muted)
                    Spacer(Modifier.height(12.dp))
                    Text("No games yet", style = MaterialTheme.typography.titleMedium)
                    Text("Tap New Game to set the table.", color = CleanTheme.colors.muted)
                }
            }
        }

        if (active.isNotEmpty()) {
            item(key = "activeLabel") { SectionLabel("Active", Modifier.padding(top = 8.dp)) }
            items(active, key = { it.game.id }) { row ->
                SwipeToDeleteRow(onRequestDelete = { pendingDelete = row }, modifier = Modifier.animateItem()) {
                    GameCard(row, onClick = { onOpen(row) }, onRematch = null)
                }
            }
        }
        if (history.isNotEmpty()) {
            item(key = "historyLabel") { SectionLabel("History", Modifier.padding(top = 8.dp)) }
            items(history, key = { it.game.id }) { row ->
                SwipeToDeleteRow(onRequestDelete = { pendingDelete = row }, modifier = Modifier.animateItem()) {
                    GameCard(row, onClick = { onOpen(row) }, onRematch = { onRematch(row.game.id) })
                }
            }
        }
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete “${row.game.title}”?") },
            text = { Text("This removes the game and its scores from this device. Stats will no longer count it.") },
            confirmButton = {
                TextButton(onClick = { onDelete(row.game.id); pendingDelete = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDeleteRow(onRequestDelete: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onRequestDelete()
            false // always snap back; deletion is confirmed in a dialog
        },
    )
    LaunchedEffect(state.currentValue) { if (state.currentValue != SwipeToDismissBoxValue.Settled) state.reset() }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.onError) }
        },
    ) { content() }
}

@Composable
private fun GameCard(row: GameRow, onClick: () -> Unit, onRematch: (() -> Unit)?) {
    val game = row.game
    val leader = row.leader
    HairlineCard(Modifier.fillMaxWidth().tactileClickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (game.mode == GameMode.ROUND_SHEET) Icons.Rounded.TableRows else Icons.Rounded.Scoreboard,
                        null, Modifier.size(16.dp), tint = CleanTheme.colors.muted,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(game.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.players.take(8).forEach { p -> PlayerAvatar(p.displayName, p.colorHex, size = 24.dp) }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(game.updatedAt)) +
                        " · ${row.players.size} players",
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanTheme.colors.muted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (leader != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (game.isCompleted) {
                            Icon(Icons.Rounded.EmojiEvents, null, Modifier.size(16.dp), tint = CleanTheme.colors.leader)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(leader.displayName, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    Text(leader.currentTotal.toString(), style = scoreStyle(22), color = CleanTheme.colors.leader)
                }
                if (onRematch != null) {
                    TextButton(onClick = onRematch, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Replay, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rematch")
                    }
                }
            }
        }
    }
}
