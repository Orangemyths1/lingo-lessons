package com.cleanscore.app.data

import androidx.room.withTransaction
import com.cleanscore.app.domain.DefaultPresets
import com.cleanscore.app.domain.GameLogic
import com.cleanscore.app.domain.Json
import kotlinx.coroutines.flow.Flow

data class NewPlayer(val name: String, val colorHex: String)

data class NewGameConfig(
    val title: String,
    val mode: GameMode,
    val winCondition: WinCondition,
    val targetValue: Int?,
    val lowerIsBetter: Boolean,
    val players: List<NewPlayer>,
    val quickButtons: List<Int>,
)

/** A single grid cell's contents, used by undo/redo. Null means "empty cell". */
data class CellState(val delta: Int, val expression: String?, val bid: Int?)

class Repository(private val db: AppDatabase) {
    private val games = db.gameDao()
    private val stats = db.statsDao()
    private val rosters = db.rosterDao()

    // ---- Games ----

    fun observeGames(): Flow<List<GameSession>> = games.observeAllGames()
    fun observeAllPlayers(): Flow<List<PlayerEntry>> = games.observeAllPlayers()
    fun observeGame(id: Long) = games.observeGame(id)
    fun observePlayers(gameId: Long) = games.observePlayers(gameId)
    fun observeEvents(gameId: Long) = games.observeEvents(gameId)
    fun observeKnownNames() = games.observeKnownPlayerNames()

    suspend fun getGame(id: Long) = games.getGame(id)
    suspend fun getPlayers(gameId: Long) = games.getPlayers(gameId)
    suspend fun getEvents(gameId: Long) = games.getEvents(gameId)

    suspend fun createGame(config: NewGameConfig): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val id = games.insertGame(
            GameSession(
                title = config.title.ifBlank { "Game" },
                mode = config.mode,
                winCondition = config.winCondition,
                targetValue = config.targetValue,
                lowerIsBetter = config.lowerIsBetter,
                // Fixed-round card games get every row up front (capped so a typo can't create 9,999 rows).
                roundCount = if (config.mode == GameMode.ROUND_SHEET && config.winCondition == WinCondition.FIXED_ROUNDS) {
                    (config.targetValue ?: 1).coerceIn(1, 60)
                } else {
                    1
                },
                quickButtonsJson = Json.fromInts(config.quickButtons.ifEmpty { listOf(1, 2, 3) }),
                createdAt = now,
                updatedAt = now,
            ),
        )
        games.insertPlayers(
            config.players.mapIndexed { index, p ->
                val name = p.name.trim().ifBlank { "Player ${index + 1}" }
                PlayerEntry(
                    gameId = id,
                    normalizedName = PlayerEntry.normalize(name),
                    displayName = name,
                    colorHex = p.colorHex,
                    sortOrder = index,
                )
            },
        )
        id
    }

    suspend fun rematch(gameId: Long): Long? {
        val game = games.getGame(gameId) ?: return null
        val players = games.getPlayers(gameId)
        return createGame(
            NewGameConfig(
                title = game.title,
                mode = game.mode,
                winCondition = game.winCondition,
                targetValue = game.targetValue,
                lowerIsBetter = game.lowerIsBetter,
                players = players.map { NewPlayer(it.displayName, it.colorHex) },
                quickButtons = Json.intList(game.quickButtonsJson),
            ),
        )
    }

    suspend fun deleteGame(id: Long) = games.deleteGame(id)

    suspend fun updateGame(game: GameSession) = games.updateGame(game.copy(updatedAt = System.currentTimeMillis()))

    suspend fun addRound(gameId: Long): Int = db.withTransaction {
        val game = games.getGame(gameId) ?: return@withTransaction 0
        val next = game.roundCount + 1
        games.updateGame(game.copy(roundCount = next, updatedAt = System.currentTimeMillis()))
        next
    }

    // ---- Round sheet cells ----

    suspend fun getCell(gameId: Long, playerId: Long, round: Int): CellState? =
        games.getCell(gameId, playerId, round)?.let { CellState(it.delta, it.expression, it.bidValue) }

    /** Writes (or clears) one grid cell and keeps cached totals consistent. */
    suspend fun setCell(gameId: Long, playerId: Long, round: Int, state: CellState?) = db.withTransaction {
        val existing = games.getCell(gameId, playerId, round)
        if (state == null || (state.expression == null && state.bid == null)) {
            games.deleteCell(gameId, playerId, round)
        } else {
            games.upsertEvent(
                ScoreEvent(
                    id = existing?.id ?: 0,
                    gameId = gameId,
                    playerId = playerId,
                    roundNumber = round,
                    delta = if (state.expression == null) 0 else state.delta,
                    bidValue = state.bid,
                    expression = state.expression,
                    timestamp = System.currentTimeMillis(),
                ),
            )
        }
        val game = games.getGame(gameId)
        if (game != null && round > game.roundCount) {
            games.updateGame(game.copy(roundCount = round))
        }
        games.recomputeTotals(gameId)
        games.touch(gameId)
    }

    // ---- Flipboard events ----

    suspend fun insertEvent(event: ScoreEvent): Long = db.withTransaction {
        val id = games.upsertEvent(event)
        games.recomputeTotals(event.gameId)
        games.touch(event.gameId)
        id
    }

    suspend fun deleteEvent(gameId: Long, eventId: Long) = db.withTransaction {
        games.deleteEvent(eventId)
        games.recomputeTotals(gameId)
        games.touch(gameId)
    }

    // ---- Completion ----

    /** Freezes final ranks and marks the session complete (feeds Rivalry & Stats). */
    suspend fun completeGame(gameId: Long) = db.withTransaction {
        val game = games.getGame(gameId) ?: return@withTransaction
        games.recomputeTotals(gameId)
        val players = games.getPlayers(gameId)
        val ranks = GameLogic.rankTotals(players.associate { it.id to it.currentTotal }, game.effectiveLowerIsBetter)
        games.updatePlayers(players.map { it.copy(finalRank = ranks[it.id]) })
        games.updateGame(game.copy(isCompleted = true, updatedAt = System.currentTimeMillis()))
    }

    suspend fun reopenGame(gameId: Long) = db.withTransaction {
        val game = games.getGame(gameId) ?: return@withTransaction
        games.updatePlayers(games.getPlayers(gameId).map { it.copy(finalRank = null) })
        games.updateGame(game.copy(isCompleted = false, updatedAt = System.currentTimeMillis()))
    }

    // ---- Stats ----

    fun observePlayerStats() = stats.observePlayerStats()
    fun observeResultsTimeline() = stats.observeResultsTimeline()
    fun observeHeadToHead(a: String, b: String) = stats.observeHeadToHead(a, b)

    // ---- Rosters & presets (Pro) ----

    fun observeRosters() = rosters.observeRosters()
    fun observePresets() = rosters.observePresets()

    suspend fun saveRoster(name: String, players: List<NewPlayer>) = rosters.insertRoster(
        SavedRoster(
            rosterName = name.ifBlank { "Roster" },
            playerNamesJson = Json.fromStrings(players.map { it.name.trim() }),
            playerColorsJson = Json.fromStrings(players.map { it.colorHex }),
        ),
    )

    suspend fun deleteRoster(roster: SavedRoster) = rosters.deleteRoster(roster)

    suspend fun savePreset(preset: GamePreset) = rosters.insertPresets(listOf(preset))
    suspend fun deletePreset(preset: GamePreset) = rosters.deletePreset(preset)

    suspend fun seedPresetsIfEmpty() {
        if (rosters.presetCount() == 0) rosters.insertPresets(DefaultPresets.all)
    }
}
