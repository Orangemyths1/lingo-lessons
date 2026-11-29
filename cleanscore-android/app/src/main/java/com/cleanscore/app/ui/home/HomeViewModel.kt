package com.cleanscore.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cleanscore.app.data.GameMode
import com.cleanscore.app.data.GamePreset
import com.cleanscore.app.data.GameSession
import com.cleanscore.app.data.HeadToHeadRow
import com.cleanscore.app.data.NewGameConfig
import com.cleanscore.app.data.NewPlayer
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.data.Repository
import com.cleanscore.app.data.SavedRoster
import com.cleanscore.app.data.WinCondition
import com.cleanscore.app.domain.GameLogic
import com.cleanscore.app.ui.theme.PlayerPalette
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GameRow(val game: GameSession, val players: List<PlayerEntry>) {
    val leader: PlayerEntry?
        get() {
            if (players.isEmpty()) return null
            val lower = when (game.winCondition) {
                WinCondition.LOWEST_SCORE -> true
                WinCondition.HIGHEST_SCORE -> false
                else -> game.lowerIsBetter
            }
            return if (game.isCompleted) players.firstOrNull { it.finalRank == 1 }
            else if (lower) players.minByOrNull { it.currentTotal } else players.maxByOrNull { it.currentTotal }
        }
}

data class PlayerStatsUi(
    val normalizedName: String,
    val displayName: String,
    val gamesPlayed: Int,
    val wins: Int,
    val winRate: Float,
    val avgFinalScore: Double,
    val avgRoundScore: Double?,
    val longestStreak: Int,
    val currentStreak: Int,
)

data class HeadToHeadUi(
    val nameA: String,
    val nameB: String,
    val winsA: Int,
    val winsB: Int,
    val ties: Int,
    val avgScoreA: Double,
    val avgScoreB: Double,
    val games: List<HeadToHeadRow>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val repo: Repository) : ViewModel() {

    val games: StateFlow<List<GameRow>> = combine(repo.observeGames(), repo.observeAllPlayers()) { games, players ->
        val byGame = players.groupBy { it.gameId }
        games.map { GameRow(it, byGame[it.id].orEmpty()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val knownNames = repo.observeKnownNames().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val rosters: StateFlow<List<SavedRoster>> =
        repo.observeRosters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val presets: StateFlow<List<GamePreset>> =
        repo.observePresets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playerStats: StateFlow<List<PlayerStatsUi>> =
        combine(repo.observePlayerStats(), repo.observeResultsTimeline()) { rows, timeline ->
            val byName = timeline.groupBy { it.normalizedName }
            rows.map { r ->
                val results = byName[r.normalizedName].orEmpty().map { it.finalRank }
                val current = results.reversed().takeWhile { it == 1 }.size
                PlayerStatsUi(
                    normalizedName = r.normalizedName,
                    displayName = r.displayName,
                    gamesPlayed = r.gamesPlayed,
                    wins = r.wins,
                    winRate = if (r.gamesPlayed == 0) 0f else r.wins.toFloat() / r.gamesPlayed,
                    avgFinalScore = r.avgFinalScore,
                    avgRoundScore = r.avgRoundScore,
                    longestStreak = GameLogic.longestWinStreak(results),
                    currentStreak = current,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rivalA = MutableStateFlow<String?>(null)
    val rivalB = MutableStateFlow<String?>(null)

    val headToHead: StateFlow<HeadToHeadUi?> = combine(rivalA, rivalB) { a, b -> a to b }
        .flatMapLatest { (a, b) ->
            if (a == null || b == null || a == b) {
                flowOf(null)
            } else {
                combine(repo.observeHeadToHead(a, b), playerStats) { rows, stats ->
                    val nameA = stats.firstOrNull { it.normalizedName == a }?.displayName ?: a
                    val nameB = stats.firstOrNull { it.normalizedName == b }?.displayName ?: b
                    HeadToHeadUi(
                        nameA = nameA,
                        nameB = nameB,
                        winsA = rows.count { (it.rankA ?: 99) < (it.rankB ?: 99) },
                        winsB = rows.count { (it.rankB ?: 99) < (it.rankA ?: 99) },
                        ties = rows.count { it.rankA == it.rankB },
                        avgScoreA = rows.map { it.scoreA }.average().takeIf { !it.isNaN() } ?: 0.0,
                        avgScoreB = rows.map { it.scoreB }.average().takeIf { !it.isNaN() } ?: 0.0,
                        games = rows,
                    )
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun createGame(config: NewGameConfig, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repo.createGame(config)) }
    }

    fun quickFlipboard(onCreated: (Long) -> Unit) = createGame(
        NewGameConfig(
            title = "Quick Match",
            mode = GameMode.SPORTS_FLIPBOARD,
            winCondition = WinCondition.HIGHEST_SCORE,
            targetValue = null,
            lowerIsBetter = false,
            players = listOf(
                NewPlayer("Home", PlayerPalette.swatches[1].hex),
                NewPlayer("Away", PlayerPalette.swatches[0].hex),
            ),
            quickButtons = listOf(1, 2, 3),
        ),
        onCreated,
    )

    fun rematch(gameId: Long, onCreated: (Long) -> Unit) {
        viewModelScope.launch { repo.rematch(gameId)?.let(onCreated) }
    }

    fun delete(gameId: Long) {
        viewModelScope.launch { repo.deleteGame(gameId) }
    }

    fun saveRoster(name: String, players: List<NewPlayer>) {
        viewModelScope.launch { repo.saveRoster(name, players) }
    }

    fun deleteRoster(roster: SavedRoster) {
        viewModelScope.launch { repo.deleteRoster(roster) }
    }

    fun savePreset(preset: GamePreset) {
        viewModelScope.launch { repo.savePreset(preset) }
    }
}
