package com.cleanscore.app.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanscore.app.data.WinCondition
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.components.HairlineCard
import com.cleanscore.app.ui.components.PlayerAvatar
import com.cleanscore.app.ui.components.SectionLabel
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.RollingNumber
import com.cleanscore.app.ui.theme.parseHex
import com.cleanscore.app.ui.theme.rememberPopScale
import com.cleanscore.app.ui.theme.rowReorderSpring
import com.cleanscore.app.ui.theme.scoreStyle
import kotlin.math.abs

/** Left pane of the foldable / tablet layout: live podium with animated reordering. */
@Composable
fun StandingsPane(state: GameUiState, rivalry: MiniRivalry?, modifier: Modifier = Modifier) {
    val game = state.game ?: return
    val target = game.targetValue.takeIf { game.winCondition == WinCondition.TARGET_SCORE }
    val crownScale = rememberPopScale(state.leaderId)
    val leaderTotal = state.standings.firstOrNull()?.total ?: 0
    val gate = LocalProGate.current

    LazyColumn(
        modifier.background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "label") { SectionLabel("Live standings") }
        items(state.standings, key = { it.player.id }) { s ->
            val isLeader = s.player.id == state.leaderId
            HairlineCard(
                Modifier.fillMaxWidth().animateItem(placementSpec = rowReorderSpring()),
                borderColor = if (isLeader) CleanTheme.colors.leader else CleanTheme.colors.border,
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${s.rank}", style = scoreStyle(20, FontWeight.Black), color = CleanTheme.colors.muted, modifier = Modifier.width(28.dp))
                        PlayerAvatar(s.player.displayName, s.player.colorHex, size = 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(s.player.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (isLeader) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Rounded.WorkspacePremium, "Leader", tint = CleanTheme.colors.leader, modifier = Modifier.size(16.dp).scale(crownScale))
                                }
                            }
                            val gap = abs(leaderTotal - s.total)
                            Text(
                                if (s.rank == 1) "Leading" else "$gap behind",
                                style = MaterialTheme.typography.labelSmall,
                                color = CleanTheme.colors.muted,
                            )
                        }
                        if (s.rankDelta != 0) {
                            Icon(
                                if (s.rankDelta > 0) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
                                null,
                                tint = if (s.rankDelta > 0) CleanTheme.colors.positive else CleanTheme.colors.negative,
                            )
                            Text(
                                "${abs(s.rankDelta)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (s.rankDelta > 0) CleanTheme.colors.positive else CleanTheme.colors.negative,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        RollingNumber(
                            s.total, scoreStyle(26, FontWeight.Black),
                            color = if (isLeader) CleanTheme.colors.leader else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (target != null && target > 0) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (s.total.toFloat() / target).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            color = parseHex(s.player.colorHex),
                            trackColor = CleanTheme.colors.border,
                            drawStopIndicator = {},
                        )
                    }
                }
            }
        }
        if (state.standings.size >= 2) {
            item(key = "h2h") {
                val a = state.standings[0]
                val b = state.standings[1]
                HairlineCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionLabel("Head to head")
                        Text(
                            "${a.player.displayName} vs ${b.player.displayName}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "Tonight: ${if (a.total == b.total) "dead even" else "${abs(a.total - b.total)}-point gap"}",
                            color = CleanTheme.colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        when {
                            !gate.isPro -> Text("All-time record: Pro", color = CleanTheme.colors.muted, style = MaterialTheme.typography.bodySmall)
                            rivalry != null -> Text(
                                "All-time: ${rivalry.leaderName} ${rivalry.leaderWins} – ${rivalry.runnerUpWins} ${rivalry.runnerUpName}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}
