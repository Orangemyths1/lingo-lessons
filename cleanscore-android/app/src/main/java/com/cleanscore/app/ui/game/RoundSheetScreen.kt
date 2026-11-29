package com.cleanscore.app.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.data.isScored
import com.cleanscore.app.domain.Standing
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.components.PlayerDot
import com.cleanscore.app.ui.components.ProChip
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.RollingNumber
import com.cleanscore.app.ui.theme.parseHex
import com.cleanscore.app.ui.theme.rememberPopScale
import com.cleanscore.app.ui.theme.rowReorderSpring
import com.cleanscore.app.ui.theme.scoreStyle
import com.cleanscore.app.ui.theme.tactileClickable

private val RoundLabelWidth = 52.dp
private val MinCellWidth = 88.dp
private val CellHeight = 56.dp

@Composable
fun RoundSheetScreen(vm: GameViewModel, showStandingsBar: Boolean) {
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selectedCell.collectAsStateWithLifecycle()
    val tokens by vm.tokens.collectAsStateWithLifecycle()
    val gate = LocalProGate.current
    var showSecretBids by rememberSaveable { mutableStateOf(false) }
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()

    // Keep the newest round in view as rows are added.
    LaunchedEffect(state.roundCount) {
        if (state.roundCount > 0) listState.animateScrollToItem((state.roundCount - 1).coerceAtLeast(0))
    }

    Column(Modifier.fillMaxSize()) {
        if (showStandingsBar) StandingsBar(state.standings, state.leaderId)

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val n = state.players.size.coerceAtLeast(1)
            val fitWidth = (maxWidth - RoundLabelWidth) / n
            val cellWidth: Dp = if (fitWidth > MinCellWidth) fitWidth else MinCellWidth

            Column(Modifier.fillMaxSize()) {
                // Sticky player header with animated rolling totals.
                PlayerHeaderRow(state, cellWidth, hScroll)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items((1..state.roundCount).toList(), key = { it }) { round ->
                        RoundRow(
                            round = round,
                            state = state,
                            selected = selected,
                            cellWidth = cellWidth,
                            hScroll = hScroll,
                            complete = state.players.isNotEmpty() &&
                                state.players.all { p -> state.cells[p.id to round]?.isScored == true },
                            onCellTap = { playerId -> vm.selectCell(playerId, round) },
                        )
                    }
                    item(key = "actions") {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(onClick = vm::addRound, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Add, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Add Round")
                            }
                            OutlinedButton(
                                onClick = { gate.require(ProFeature.SECRET_BIDS) { showSecretBids = true } },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Secret Bid Round", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!gate.isPro) { Spacer(Modifier.width(6.dp)); ProChip() }
                            }
                        }
                    }
                }
            }
        }

        // Docked inline math keypad.
        val cell = selected
        AnimatedVisibility(
            visible = cell != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            if (cell != null) {
                val player = state.players.firstOrNull { it.id == cell.first }
                if (player != null) {
                    ScoreKeypad(
                        player = player,
                        round = cell.second,
                        bid = state.cells[cell]?.bidValue,
                        tokens = tokens,
                        quickButtons = state.quickButtons,
                        isLastPlayer = state.players.lastOrNull()?.id == player.id,
                        onDigit = vm::digit,
                        onOperator = vm::operator,
                        onBackspace = vm::backspace,
                        onClear = vm::clearEntry,
                        onQuick = vm::quick,
                        onDone = { vm.commitEntry(advance = false) },
                        onNext = { vm.commitEntry(advance = true) },
                        onClose = vm::closeKeypad,
                    )
                }
            }
        }
    }

    if (showSecretBids) {
        SecretBidDialog(
            players = state.players,
            round = run {
                val lastUsed = state.events.any { it.roundNumber == state.roundCount }
                if (lastUsed) state.roundCount + 1 else state.roundCount
            },
            onDismiss = { showSecretBids = false },
            onPin = { bids ->
                vm.applyBids(bids)
                showSecretBids = false
            },
        )
    }
}

@Composable
private fun PlayerHeaderRow(state: GameUiState, cellWidth: Dp, hScroll: ScrollState) {
    val crownScale = rememberPopScale(state.leaderId)
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(Modifier.width(RoundLabelWidth).height(72.dp), contentAlignment = Alignment.Center) {
            Text("RND", style = MaterialTheme.typography.labelSmall, color = CleanTheme.colors.muted)
        }
        Row(Modifier.horizontalScroll(hScroll)) {
            state.players.forEach { p ->
                val isLeader = p.id == state.leaderId
                Column(
                    Modifier
                        .width(cellWidth)
                        .height(72.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isLeader) {
                            Icon(
                                Icons.Rounded.WorkspacePremium, "Leader",
                                tint = CleanTheme.colors.leader,
                                modifier = Modifier.size(14.dp).scale(crownScale),
                            )
                            Spacer(Modifier.width(2.dp))
                        } else {
                            PlayerDot(p.colorHex, size = 8.dp)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            p.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    RollingNumber(
                        value = state.totals[p.id] ?: 0,
                        style = scoreStyle(24, FontWeight.Black),
                        color = if (isLeader) CleanTheme.colors.leader else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(CleanTheme.colors.border))
}

@Composable
private fun RoundRow(
    round: Int,
    state: GameUiState,
    selected: Pair<Long, Int>?,
    cellWidth: Dp,
    hScroll: ScrollState,
    complete: Boolean,
    onCellTap: (Long) -> Unit,
) {
    val target = state.game?.targetValue
    val isFixed = state.game?.winCondition == com.cleanscore.app.data.WinCondition.FIXED_ROUNDS
    Row(Modifier.fillMaxWidth().height(CellHeight)) {
        Box(Modifier.width(RoundLabelWidth).fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$round",
                    style = scoreStyle(16, FontWeight.SemiBold),
                    color = if (complete) MaterialTheme.colorScheme.onSurface else CleanTheme.colors.muted,
                )
                if (complete) {
                    Icon(Icons.Rounded.CheckCircle, "Round complete", tint = CleanTheme.colors.positive, modifier = Modifier.size(10.dp))
                } else if (isFixed && target != null && round == target) {
                    Text("FINAL", fontSize = 8.sp, color = CleanTheme.colors.leader, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.horizontalScroll(hScroll)) {
            state.players.forEach { p ->
                val cell = state.cells[p.id to round]
                val isSelected = selected == (p.id to round)
                ScoreCell(
                    width = cellWidth,
                    value = cell?.takeIf { it.isScored }?.delta,
                    expression = cell?.expression,
                    bid = cell?.bidValue,
                    accent = parseHex(p.colorHex),
                    selected = isSelected,
                    onClick = { onCellTap(p.id) },
                )
            }
        }
    }
}

@Composable
private fun ScoreCell(
    width: Dp,
    value: Int?,
    expression: String?,
    bid: Int?,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val border = if (selected) accent else CleanTheme.colors.border
    val bg by animateFloatAsState(if (selected) 0.16f else 0f, label = "cellBg")
    Box(
        Modifier
            .width(width)
            .fillMaxSize()
            .padding(3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = bg))
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(10.dp))
            .tactileClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (value != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    value.toString(),
                    style = scoreStyle(20),
                    color = if (value < 0) CleanTheme.colors.negative else MaterialTheme.colorScheme.onSurface,
                )
                if (expression != null && expression.contains(' ')) {
                    Text(
                        expression, fontSize = 9.sp, color = CleanTheme.colors.muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        } else {
            Text("·", color = CleanTheme.colors.muted, fontSize = 20.sp)
        }
        if (bid != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(CleanTheme.colors.leader)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text("BID $bid", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = CleanTheme.colors.onLeader)
            }
        }
    }
}

/** Compact live standings strip used on phones (the tablet layout uses [StandingsPane]). */
@Composable
fun StandingsBar(standings: List<Standing>, leaderId: Long?) {
    LazyRow(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(standings, key = { it.player.id }) { s ->
            val isLeader = s.player.id == leaderId
            Row(
                Modifier
                    .animateItem(placementSpec = rowReorderSpring())
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isLeader) CleanTheme.colors.leader.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                    )
                    .border(1.dp, if (isLeader) CleanTheme.colors.leader else CleanTheme.colors.border, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${s.rank}", style = scoreStyle(12), color = CleanTheme.colors.muted)
                Spacer(Modifier.width(6.dp))
                PlayerDot(s.player.colorHex, size = 8.dp)
                Spacer(Modifier.width(5.dp))
                Text(s.player.displayName, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                RollingNumber(s.total, scoreStyle(14), color = if (isLeader) CleanTheme.colors.leader else Color.Unspecified)
            }
        }
    }
}
