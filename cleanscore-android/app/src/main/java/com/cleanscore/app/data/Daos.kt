package com.cleanscore.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Insert
    suspend fun insertGame(game: GameSession): Long

    @Update
    suspend fun updateGame(game: GameSession)

    @Query("DELETE FROM game_sessions WHERE id = :id")
    suspend fun deleteGame(id: Long)

    @Query("SELECT * FROM game_sessions WHERE id = :id")
    fun observeGame(id: Long): Flow<GameSession?>

    @Query("SELECT * FROM game_sessions WHERE id = :id")
    suspend fun getGame(id: Long): GameSession?

    @Query("SELECT * FROM game_sessions ORDER BY isCompleted ASC, updatedAt DESC")
    fun observeAllGames(): Flow<List<GameSession>>

    @Query("UPDATE game_sessions SET updatedAt = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long = System.currentTimeMillis())

    // ---- Players ----

    @Insert
    suspend fun insertPlayers(players: List<PlayerEntry>): List<Long>

    @Update
    suspend fun updatePlayers(players: List<PlayerEntry>)

    @Query("SELECT * FROM player_entries WHERE gameId = :gameId ORDER BY sortOrder")
    fun observePlayers(gameId: Long): Flow<List<PlayerEntry>>

    @Query("SELECT * FROM player_entries WHERE gameId = :gameId ORDER BY sortOrder")
    suspend fun getPlayers(gameId: Long): List<PlayerEntry>

    @Query("SELECT * FROM player_entries ORDER BY gameId, sortOrder")
    fun observeAllPlayers(): Flow<List<PlayerEntry>>

    @Query(
        """
        UPDATE player_entries SET currentTotal =
            (SELECT COALESCE(SUM(delta), 0) FROM score_events WHERE playerId = player_entries.id)
        WHERE gameId = :gameId
        """,
    )
    suspend fun recomputeTotals(gameId: Long)

    /** Distinct past player names, most recently used first, for roster autocomplete. */
    @Query(
        """
        SELECT displayName FROM player_entries
        GROUP BY normalizedName ORDER BY MAX(id) DESC LIMIT 60
        """,
    )
    fun observeKnownPlayerNames(): Flow<List<String>>

    // ---- Score events ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvent(event: ScoreEvent): Long

    @Query("DELETE FROM score_events WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("SELECT * FROM score_events WHERE gameId = :gameId ORDER BY roundNumber, timestamp")
    fun observeEvents(gameId: Long): Flow<List<ScoreEvent>>

    @Query("SELECT * FROM score_events WHERE gameId = :gameId ORDER BY roundNumber, timestamp")
    suspend fun getEvents(gameId: Long): List<ScoreEvent>

    @Query("SELECT * FROM score_events WHERE gameId = :gameId AND playerId = :playerId AND roundNumber = :round LIMIT 1")
    suspend fun getCell(gameId: Long, playerId: Long, round: Int): ScoreEvent?

    @Query("DELETE FROM score_events WHERE gameId = :gameId AND playerId = :playerId AND roundNumber = :round")
    suspend fun deleteCell(gameId: Long, playerId: Long, round: Int)
}

@Dao
interface StatsDao {
    /**
     * Lifetime per-person aggregates across completed games, matched on normalizedName.
     * Average round score only counts scored round-sheet cells.
     */
    @Query(
        """
        SELECT p.normalizedName AS normalizedName,
               (SELECT p2.displayName FROM player_entries p2
                 WHERE p2.normalizedName = p.normalizedName ORDER BY p2.id DESC LIMIT 1) AS displayName,
               COUNT(*) AS gamesPlayed,
               SUM(CASE WHEN p.finalRank = 1 THEN 1 ELSE 0 END) AS wins,
               AVG(p.currentTotal) AS avgFinalScore,
               SUM(p.currentTotal) AS totalPoints,
               (SELECT AVG(e.delta) FROM score_events e
                  JOIN player_entries pe ON pe.id = e.playerId
                  JOIN game_sessions ge ON ge.id = e.gameId
                 WHERE pe.normalizedName = p.normalizedName
                   AND ge.isCompleted = 1
                   AND ge.mode = 'ROUND_SHEET'
                   AND e.expression IS NOT NULL) AS avgRoundScore
        FROM player_entries p
        JOIN game_sessions g ON g.id = p.gameId
        WHERE g.isCompleted = 1
        GROUP BY p.normalizedName
        ORDER BY wins DESC, gamesPlayed DESC, displayName COLLATE NOCASE ASC
        """,
    )
    fun observePlayerStats(): Flow<List<PlayerStatRow>>

    /** Chronological results per person, used to compute win streaks. */
    @Query(
        """
        SELECT p.normalizedName AS normalizedName, g.id AS gameId,
               g.updatedAt AS finishedAt, p.finalRank AS finalRank
        FROM player_entries p
        JOIN game_sessions g ON g.id = p.gameId
        WHERE g.isCompleted = 1
        ORDER BY g.updatedAt ASC, g.id ASC
        """,
    )
    fun observeResultsTimeline(): Flow<List<PlayerResultRow>>

    /** Every completed game where both people sat at the table. */
    @Query(
        """
        SELECT g.id AS gameId, g.title AS title, g.updatedAt AS playedAt,
               a.finalRank AS rankA, b.finalRank AS rankB,
               a.currentTotal AS scoreA, b.currentTotal AS scoreB
        FROM game_sessions g
        JOIN player_entries a ON a.gameId = g.id AND a.normalizedName = :nameA
        JOIN player_entries b ON b.gameId = g.id AND b.normalizedName = :nameB
        WHERE g.isCompleted = 1 AND a.id != b.id
        ORDER BY g.updatedAt DESC
        """,
    )
    fun observeHeadToHead(nameA: String, nameB: String): Flow<List<HeadToHeadRow>>
}

@Dao
interface RosterDao {
    @Query("SELECT * FROM saved_rosters ORDER BY rosterName COLLATE NOCASE")
    fun observeRosters(): Flow<List<SavedRoster>>

    @Insert
    suspend fun insertRoster(roster: SavedRoster): Long

    @Delete
    suspend fun deleteRoster(roster: SavedRoster)

    @Query("SELECT * FROM game_presets ORDER BY isBuiltIn DESC, presetName COLLATE NOCASE")
    fun observePresets(): Flow<List<GamePreset>>

    @Query("SELECT COUNT(*) FROM game_presets")
    suspend fun presetCount(): Int

    @Insert
    suspend fun insertPresets(presets: List<GamePreset>)

    @Delete
    suspend fun deletePreset(preset: GamePreset)
}
