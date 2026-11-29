package com.cleanscore.app.ui.victory

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.data.GameMode
import com.cleanscore.app.data.GameSession
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.data.Repository
import com.cleanscore.app.data.ScoreEvent
import com.cleanscore.app.data.isScored
import com.cleanscore.app.domain.GameLogic
import com.cleanscore.app.domain.Standing
import com.cleanscore.app.export.Exporter
import com.cleanscore.app.ui.LocalAppContainer
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.LocalSnackbar
import com.cleanscore.app.ui.components.HairlineCard
import com.cleanscore.app.ui.components.PlayerAvatar
import com.cleanscore.app.ui.components.ProChip
import com.cleanscore.app.ui.components.SectionLabel
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.onColorFor
import com.cleanscore.app.ui.theme.parseHex
import com.cleanscore.app.ui.theme.scoreStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

data class VictoryState(
    val loaded: Boolean = false,
    val game: GameSession? = null,
    val players: List<PlayerEntry> = emptyList(),
    val events: List<ScoreEvent> = emptyList(),
    val standings: List<Standing> = emptyList(),
    val swing: GameLogic.Swing? = null,
)

class VictoryViewModel(private val repo: Repository, private val gameId: Long) : ViewModel() {
    val state: StateFlow<VictoryState> = combine(
        repo.observeGame(gameId), repo.observePlayers(gameId), repo.observeEvents(gameId),
    ) { game, players, events ->
        if (game == null) {
            VictoryState(loaded = true)
        } else {
            VictoryState(
                loaded = true,
                game = game,
                players = players,
                events = events,
                standings = GameLogic.standings(game, players, events),
                swing = GameLogic.biggestSwing(players, events, game.mode),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, VictoryState())

    fun rematch(onCreated: (Long) -> Unit) {
        viewModelScope.launch { repo.rematch(gameId)?.let(onCreated) }
    }

    fun resume(onResumed: () -> Unit) {
        viewModelScope.launch {
            repo.reopenGame(gameId)
            onResumed()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VictorySummaryScreen(gameId: Long, onHome: () -> Unit, onOpenGame: (Long) -> Unit) {
    val container = LocalAppContainer.current
    val vm: VictoryViewModel = viewModel(key = "victory-$gameId") { VictoryViewModel(container.repository, gameId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val gate = LocalProGate.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val cardLayer = rememberGraphicsLayer()
    var groupTitle by rememberSaveable { mutableStateOf("") }

    val game = state.game
    if (state.loaded && game == null) {
        LaunchedEffect(Unit) { onHome() }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onHome) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Home") } },
                title = { Text("Final Standings") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (game == null) return@Scaffold
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Shareable podium card (recorded into a GraphicsLayer for PNG export).
            Box(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .drawWithContent {
                        cardLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(cardLayer)
                    },
            ) {
                PodiumCard(
                    game = game,
                    standings = state.standings,
                    customTitle = groupTitle.takeIf { gate.isPro && it.isNotBlank() },
                    watermark = !gate.isPro,
                )
            }

            if (gate.isPro) {
                OutlinedTextField(
                    value = groupTitle,
                    onValueChange = { groupTitle = it.take(40) },
                    label = { Text("Custom group title (optional)") },
                    singleLine = true,
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                )
            }

            Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            runCatching {
                                val bitmap = cardLayer.toImageBitmap().asAndroidBitmap()
                                Exporter.sharePng(context, bitmap, game.title)
                            }.onFailure { snackbar.showSnackbar("Couldn't create the image: ${it.message}") }
                        }
                    },
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(Icons.Rounded.Share, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Share Podium")
                }
                OutlinedButton(
                    onClick = {
                        gate.require(ProFeature.CLEAN_EXPORTS) {
                            scope.launch {
                                runCatching { Exporter.shareCsv(context, game, state.players, state.events) }
                                    .onFailure { snackbar.showSnackbar("Couldn't export CSV: ${it.message}") }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(Icons.Rounded.TableChart, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Export CSV")
                    if (!gate.isPro) { Spacer(Modifier.width(6.dp)); ProChip() }
                }
            }
            if (!gate.isPro) {
                TextButton(onClick = { gate.showUpgrade(ProFeature.CLEAN_EXPORTS) }) {
                    Text("Remove the “Tracked with CleanScore” footer with Pro", style = MaterialTheme.typography.bodySmall)
                }
            }

            state.swing?.let { swing ->
                HairlineCard(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bolt, null, tint = CleanTheme.colors.leader)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            SectionLabel("Biggest single-${if (game.mode == GameMode.ROUND_SHEET) "round" else "period"} swing")
                            Text(
                                "${swing.player.displayName} · ${if (game.mode == GameMode.ROUND_SHEET) "Round" else "Period"} ${swing.round}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            if (swing.delta > 0) "+${swing.delta}" else "${swing.delta}",
                            style = scoreStyle(26, FontWeight.Black),
                            color = if (swing.delta >= 0) CleanTheme.colors.positive else CleanTheme.colors.negative,
                        )
                    }
                }
            }

            RoundBreakdown(game, state.players, state.events, Modifier.widthIn(max = 720.dp).fillMaxWidth())

            Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = { vm.rematch(onOpenGame) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Replay, null); Spacer(Modifier.width(6.dp)); Text("Rematch")
                }
                OutlinedButton(onClick = onHome, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Home, null); Spacer(Modifier.width(6.dp)); Text("Home")
                }
            }
            TextButton(onClick = { vm.resume { onOpenGame(game.id) } }) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ended by mistake? Resume game")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PodiumCard(game: GameSession, standings: List<Standing>, customTitle: String?, watermark: Boolean) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, CleanTheme.colors.border, shape)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.EmojiEvents, null, tint = CleanTheme.colors.leader, modifier = Modifier.size(36.dp))
        Text(
            customTitle ?: game.title,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            DateFormat.getDateInstance(DateFormat.LONG).format(Date(game.updatedAt)) +
                if (customTitle != null) " · ${game.title}" else "",
            style = MaterialTheme.typography.bodySmall,
            color = CleanTheme.colors.muted,
        )
        Spacer(Modifier.height(18.dp))

        // 2nd · 1st · 3rd
        val first = standings.getOrNull(0)
        val second = standings.getOrNull(1)
        val third = standings.getOrNull(2)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PodiumStep(second, 92.dp, "2", Modifier.weight(1f))
            PodiumStep(first, 132.dp, "1", Modifier.weight(1f), highlight = true)
            PodiumStep(third, 68.dp, "3", Modifier.weight(1f))
        }

        if (standings.size > 3) {
            Spacer(Modifier.height(14.dp))
            standings.drop(3).forEach { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${s.rank}", style = scoreStyle(14), color = CleanTheme.colors.muted, modifier = Modifier.width(28.dp))
                    PlayerAvatar(s.player.displayName, s.player.colorHex, size = 22.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(s.player.displayName, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("${s.total}", style = scoreStyle(16))
                }
            }
        }

        if (watermark) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Tracked with CleanScore",
                style = MaterialTheme.typography.labelSmall,
                color = CleanTheme.colors.muted.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun PodiumStep(standing: Standing?, height: Dp, place: String, modifier: Modifier, highlight: Boolean = false) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(standing?.player?.id) {
        grow.animateTo(1f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow))
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (standing != null) {
            PlayerAvatar(standing.player.displayName, standing.player.colorHex, size = if (highlight) 48.dp else 38.dp)
            Spacer(Modifier.height(4.dp))
            Text(standing.player.displayName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${standing.total}", style = scoreStyle(if (highlight) 24 else 18, FontWeight.Black))
            Spacer(Modifier.height(6.dp))
        }
        val color = if (highlight) CleanTheme.colors.leader else standing?.let { parseHex(it.player.colorHex) } ?: CleanTheme.colors.border
        Box(
            Modifier
                .fillMaxWidth()
                .height(height * grow.value)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(if (standing == null) CleanTheme.colors.border.copy(alpha = 0.4f) else color),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text(
                place,
                style = scoreStyle(22, FontWeight.Black),
                color = if (standing == null) Color.Transparent else onColorFor(color),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun RoundBreakdown(game: GameSession, players: List<PlayerEntry>, events: List<ScoreEvent>, modifier: Modifier) {
    val isSheet = game.mode == GameMode.ROUND_SHEET
    val lastRound = maxOf(if (isSheet) game.roundCount else game.currentPeriod, events.maxOfOrNull { it.roundNumber } ?: 1)
    val rounds = (1..lastRound).filter { r -> !isSheet || events.any { it.roundNumber == r } }
    if (rounds.isEmpty() || players.isEmpty()) return
    HairlineCard(modifier) {
        Column(Modifier.padding(14.dp)) {
            SectionLabel(if (isSheet) "Round by round" else "Period by period")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    BreakdownCell(if (isSheet) "R" else "P", header = true)
                    rounds.forEach { BreakdownCell("$it", header = true) }
                    BreakdownCell("Σ", header = true)
                }
                players.forEach { p ->
                    Column {
                        BreakdownCell(p.displayName, header = true, color = parseHex(p.colorHex))
                        rounds.forEach { r ->
                            val inRound = events.filter { it.playerId == p.id && it.roundNumber == r }
                            val text = if (isSheet) {
                                val e = inRound.firstOrNull()
                                val score = e?.takeIf { it.isScored }?.delta?.toString() ?: "–"
                                if (e?.bidValue != null) "$score (${e.bidValue})" else score
                            } else {
                                inRound.sumOf { it.delta }.toString()
                            }
                            BreakdownCell(text)
                        }
                        BreakdownCell(events.filter { it.playerId == p.id }.sumOf { it.delta }.toString(), header = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownCell(text: String, header: Boolean = false, color: Color? = null) {
    Box(Modifier.width(76.dp).height(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = if (header) MaterialTheme.typography.labelLarge else scoreStyle(14, FontWeight.Medium),
            color = color ?: if (header) MaterialTheme.colorScheme.onSurface else CleanTheme.colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
