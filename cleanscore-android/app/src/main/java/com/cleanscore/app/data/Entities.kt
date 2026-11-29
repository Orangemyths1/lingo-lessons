package com.cleanscore.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class GameMode { ROUND_SHEET, SPORTS_FLIPBOARD }

enum class WinCondition { HIGHEST_SCORE, LOWEST_SCORE, TARGET_SCORE, FIXED_ROUNDS }

@Entity(tableName = "game_sessions")
data class GameSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val mode: GameMode,
    val winCondition: WinCondition,
    /** Target score (TARGET_SCORE) or number of rounds / periods (FIXED_ROUNDS). */
    val targetValue: Int? = null,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Direction for TARGET_SCORE / FIXED_ROUNDS (e.g. Hearts, Skyjo, Golf: lowest wins). */
    @ColumnInfo(defaultValue = "0") val lowerIsBetter: Boolean = false,
    /** Number of visible rows in a round sheet (rows can exist before any score is entered). */
    @ColumnInfo(defaultValue = "1") val roundCount: Int = 1,
    /** Quick increment pills / keypad chips, e.g. "[1,2,3]". */
    @ColumnInfo(defaultValue = "'[1,2,3]'") val quickButtonsJson: String = "[1,2,3]",
    /** Flipboard period / quarter. */
    @ColumnInfo(defaultValue = "1") val currentPeriod: Int = 1,
    /** Flipboard game clock, persisted when paused so an app kill never loses it. */
    @ColumnInfo(defaultValue = "0") val clockElapsedMs: Long = 0,
)

val GameSession.effectiveLowerIsBetter: Boolean
    get() = when (winCondition) {
        WinCondition.LOWEST_SCORE -> true
        WinCondition.HIGHEST_SCORE -> false
        else -> lowerIsBetter
    }

@Entity(
    tableName = "player_entries",
    foreignKeys = [
        ForeignKey(
            entity = GameSession::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("gameId"), Index("normalizedName")],
)
data class PlayerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    /** Trimmed + lowercase, for cross-game rivalry / stats matching. */
    val normalizedName: String,
    val displayName: String,
    val colorHex: String,
    val sortOrder: Int,
    val currentTotal: Int = 0,
    /** 1-based final placing (ties share a rank). Set when the game completes. */
    val finalRank: Int? = null,
) {
    companion object {
        fun normalize(name: String) = name.trim().lowercase()
    }
}

@Entity(
    tableName = "score_events",
    foreignKeys = [
        ForeignKey(
            entity = GameSession::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PlayerEntry::class,
            parentColumns = ["id"],
            childColumns = ["playerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("gameId"), Index("playerId"), Index(value = ["gameId", "roundNumber"])],
)
data class ScoreEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val playerId: Long,
    /** Round number (round sheet) or period (flipboard). */
    val roundNumber: Int,
    val delta: Int,
    /** Secret / blind bid pinned to this round cell. */
    val bidValue: Int? = null,
    /** Keypad expression, e.g. "15 + 20 - 5". Null for a bid-only cell that has not been scored yet. */
    val expression: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

val ScoreEvent.isScored: Boolean get() = expression != null

@Entity(tableName = "saved_rosters")
data class SavedRoster(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rosterName: String,
    val playerNamesJson: String,
    val playerColorsJson: String,
)

@Entity(tableName = "game_presets")
data class GamePreset(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val presetName: String,
    val mode: GameMode,
    val winCondition: WinCondition,
    val targetValue: Int? = null,
    val quickButtonsJson: String = "[1,2,3]",
    @ColumnInfo(defaultValue = "0") val lowerIsBetter: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isBuiltIn: Boolean = false,
)

// ---- Query projections ----

data class PlayerStatRow(
    val normalizedName: String,
    val displayName: String,
    val gamesPlayed: Int,
    val wins: Int,
    val avgFinalScore: Double,
    val avgRoundScore: Double?,
    val totalPoints: Long,
)

data class PlayerResultRow(
    val normalizedName: String,
    val gameId: Long,
    val finishedAt: Long,
    val finalRank: Int?,
)

data class HeadToHeadRow(
    val gameId: Long,
    val title: String,
    val playedAt: Long,
    val rankA: Int?,
    val rankB: Int?,
    val scoreA: Int,
    val scoreB: Int,
)

data class GameWithPlayers(
    val game: GameSession,
    val players: List<PlayerEntry>,
)
