package com.cleanscore.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.components.HairlineCard
import com.cleanscore.app.ui.components.SectionLabel
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.scoreStyle
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun StatsTab(vm: HomeViewModel) {
    val gate = LocalProGate.current
    if (!gate.isPro) {
        LockedStats(onUnlock = { gate.showUpgrade(ProFeature.STATS) })
        return
    }
    val stats by vm.playerStats.collectAsStateWithLifecycle()
    val h2h by vm.headToHead.collectAsStateWithLifecycle()
    val rivalA by vm.rivalA.collectAsStateWithLifecycle()
    val rivalB by vm.rivalB.collectAsStateWithLifecycle()

    if (stats.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Insights, null, Modifier.size(48.dp), tint = CleanTheme.colors.muted)
            Spacer(Modifier.height(12.dp))
            Text("Finish a game to start the leaderboard", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                "Players are matched by name across every completed game.",
                color = CleanTheme.colors.muted, textAlign = TextAlign.Center,
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { SectionLabel("Head-to-head rivalry") }
        item {
            HairlineCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlayerPicker("Player A", stats, rivalA, Modifier.weight(1f)) { vm.rivalA.value = it }
                        Text("vs", color = CleanTheme.colors.muted)
                        PlayerPicker("Player B", stats, rivalB, Modifier.weight(1f)) { vm.rivalB.value = it }
                    }
                    val data = h2h
                    when {
                        rivalA == null || rivalB == null -> Text(
                            "Pick two players to compare their 1v1 record.", color = CleanTheme.colors.muted,
                        )
                        rivalA == rivalB -> Text("Pick two different players.", color = CleanTheme.colors.muted)
                        data == null || data.games.isEmpty() -> Text(
                            "These two haven't finished a game together yet.", color = CleanTheme.colors.muted,
                        )
                        else -> HeadToHeadSummary(data)
                    }
                }
            }
        }
        item { SectionLabel("All-time leaderboard", Modifier.padding(top = 8.dp)) }
        itemsIndexed(stats, key = { _, s -> s.normalizedName }) { index, s ->
            PlayerStatCard(index + 1, s, Modifier.animateItem())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerPicker(
    label: String,
    stats: List<PlayerStatsUi>,
    selected: String?,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = stats.firstOrNull { it.normalizedName == selected }?.displayName ?: "",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            stats.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.displayName) },
                    onClick = { onSelect(s.normalizedName); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun HeadToHeadSummary(data: HeadToHeadUi) {
    val total = (data.winsA + data.winsB + data.ties).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(data.nameA, style = MaterialTheme.typography.titleMedium)
                Text("${data.winsA}", style = scoreStyle(36, FontWeight.Black), color = CleanTheme.colors.leader)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${data.games.size} games", color = CleanTheme.colors.muted, style = MaterialTheme.typography.labelMedium)
                if (data.ties > 0) Text("${data.ties} tied", color = CleanTheme.colors.muted, style = MaterialTheme.typography.labelSmall)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(data.nameB, style = MaterialTheme.typography.titleMedium)
                Text("${data.winsB}", style = scoreStyle(36, FontWeight.Black), color = MaterialTheme.colorScheme.onSurface)
            }
        }
        // Split bar
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
            if (data.winsA > 0) Box(Modifier.weight(data.winsA.toFloat()).fillMaxHeight().background(CleanTheme.colors.leader))
            if (data.ties > 0) Box(Modifier.weight(data.ties.toFloat()).fillMaxHeight().background(CleanTheme.colors.border))
            if (data.winsB > 0) Box(Modifier.weight(data.winsB.toFloat()).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)))
            if (data.winsA + data.winsB + data.ties == 0) Box(Modifier.weight(1f).fillMaxHeight().background(CleanTheme.colors.border))
        }
        Row(Modifier.fillMaxWidth()) {
            Text("Avg ${"%.1f".format(data.avgScoreA)}", Modifier.weight(1f), color = CleanTheme.colors.muted)
            Text("${(data.winsA * 100f / total).roundToInt()}% – ${(data.winsB * 100f / total).roundToInt()}%", color = CleanTheme.colors.muted)
            Text("Avg ${"%.1f".format(data.avgScoreB)}", Modifier.weight(1f), textAlign = TextAlign.End, color = CleanTheme.colors.muted)
        }
        val fmt = DateFormat.getDateInstance(DateFormat.MEDIUM)
        data.games.take(5).forEach { g ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(g.title, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                Text(fmt.format(Date(g.playedAt)), color = CleanTheme.colors.muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(10.dp))
                Text("${g.scoreA}–${g.scoreB}", style = scoreStyle(14))
            }
        }
    }
}

@Composable
private fun PlayerStatCard(position: Int, s: PlayerStatsUi, modifier: Modifier = Modifier) {
    HairlineCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "#$position", style = scoreStyle(18),
                    color = if (position == 1) CleanTheme.colors.leader else CleanTheme.colors.muted,
                    modifier = Modifier.width(44.dp),
                )
                Text(s.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (s.currentStreak >= 2) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(16.dp), tint = CleanTheme.colors.leader)
                    Text("${s.currentStreak}", color = CleanTheme.colors.leader, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                }
                Text("${(s.winRate * 100).roundToInt()}%", style = scoreStyle(20))
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { s.winRate },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = CleanTheme.colors.leader,
                trackColor = CleanTheme.colors.border,
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatCell("Games", s.gamesPlayed.toString())
                StatCell("Wins", s.wins.toString())
                StatCell("Avg round", s.avgRoundScore?.let { "%.1f".format(it) } ?: "—")
                StatCell("Avg final", "%.0f".format(s.avgFinalScore))
                StatCell("Best streak", s.longestStreak.toString())
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = scoreStyle(16))
        Text(label, style = MaterialTheme.typography.labelSmall, color = CleanTheme.colors.muted)
    }
}

@Composable
private fun LockedStats(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(44.dp), tint = CleanTheme.colors.leader)
        Spacer(Modifier.height(12.dp))
        Text("Rivalry & Stats", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Lifetime win %, average round scores, win streaks and 1v1 head-to-head records across every completed game.",
            textAlign = TextAlign.Center,
            color = CleanTheme.colors.muted,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onUnlock) { Text("See Pro") }
    }
}
