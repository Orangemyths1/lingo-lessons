package com.cleanscore.app.domain

import com.cleanscore.app.data.GameMode
import com.cleanscore.app.data.GamePreset
import com.cleanscore.app.data.GameSession
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.data.ScoreEvent
import com.cleanscore.app.data.WinCondition
import com.cleanscore.app.data.effectiveLowerIsBetter
import com.cleanscore.app.data.isScored
import org.json.JSONArray

data class Standing(
    val player: PlayerEntry,
    val total: Int,
    /** 1-based, ties share a rank (competition ranking: 1, 1, 3). */
    val rank: Int,
    /** Positive = moved up since the previous round / event. */
    val rankDelta: Int,
)

object GameLogic {

    fun rankTotals(totals: Map<Long, Int>, lowerIsBetter: Boolean): Map<Long, Int> {
        val sorted = totals.entries.sortedWith(
            if (lowerIsBetter) compareBy { it.value } else compareByDescending { it.value },
        )
        val ranks = HashMap<Long, Int>()
        sorted.forEachIndexed { index, entry ->
            val prev = sorted.getOrNull(index - 1)
            ranks[entry.key] = if (prev != null && prev.value == entry.value) ranks.getValue(prev.key) else index + 1
        }
        return ranks
    }

    fun standings(game: GameSession, players: List<PlayerEntry>, events: List<ScoreEvent>): List<Standing> {
        if (players.isEmpty()) return emptyList()
        val lower = game.effectiveLowerIsBetter
        val totals = players.associate { p -> p.id to events.filter { it.playerId == p.id }.sumOf { it.delta } }

        // "Previous" snapshot: without the latest scored round (round sheet) or latest event (flipboard).
        val previousEvents = when (game.mode) {
            GameMode.ROUND_SHEET -> {
                val lastRound = events.filter { it.isScored }.maxOfOrNull { it.roundNumber }
                if (lastRound == null) events else events.filter { it.roundNumber < lastRound }
            }
            GameMode.SPORTS_FLIPBOARD -> {
                val last = events.maxByOrNull { it.timestamp }
                if (last == null) events else events.filter { it.id != last.id }
            }
        }
        val prevTotals = players.associate { p -> p.id to previousEvents.filter { it.playerId == p.id }.sumOf { it.delta } }
        val ranks = rankTotals(totals, lower)
        val prevRanks = rankTotals(prevTotals, lower)

        return players
            .map { p ->
                val r = ranks.getValue(p.id)
                Standing(p, totals.getValue(p.id), r, prevRanks.getValue(p.id) - r)
            }
            .sortedWith(compareBy<Standing> { it.rank }.thenBy { it.player.sortOrder })
    }

    /** The single leader, or null when tied for first or nothing scored yet. */
    fun leaderId(standings: List<Standing>, events: List<ScoreEvent>): Long? {
        if (events.none { it.isScored }) return null
        val first = standings.filter { it.rank == 1 }
        return first.singleOrNull()?.player?.id
    }

    /**
     * Whether the win condition has been met. Round sheets only check after a fully scored round,
     * so a hand of Hearts / Skyjo is always finished before the game ends.
     */
    fun isGameOver(game: GameSession, players: List<PlayerEntry>, events: List<ScoreEvent>): Boolean {
        val target = game.targetValue ?: return false
        if (players.isEmpty()) return false
        return when (game.mode) {
            GameMode.ROUND_SHEET -> {
                val scored = events.filter { it.isScored }
                val lastRound = scored.maxOfOrNull { it.roundNumber } ?: return false
                val roundComplete = players.all { p -> scored.any { it.playerId == p.id && it.roundNumber == lastRound } }
                if (!roundComplete) return false
                when (game.winCondition) {
                    WinCondition.TARGET_SCORE -> players.any { p ->
                        scored.filter { it.playerId == p.id }.sumOf { it.delta } >= target
                    }
                    WinCondition.FIXED_ROUNDS -> lastRound >= target &&
                        (1..target).all { r -> players.all { p -> scored.any { it.playerId == p.id && it.roundNumber == r } } }
                    else -> false
                }
            }
            GameMode.SPORTS_FLIPBOARD -> when (game.winCondition) {
                WinCondition.TARGET_SCORE -> players.any { p -> events.filter { it.playerId == p.id }.sumOf { it.delta } >= target }
                WinCondition.FIXED_ROUNDS -> game.currentPeriod > target
                else -> false
            }
        }
    }

    data class Swing(val player: PlayerEntry, val round: Int, val delta: Int)

    fun biggestSwing(players: List<PlayerEntry>, events: List<ScoreEvent>, mode: GameMode): Swing? {
        val byId = players.associateBy { it.id }
        return if (mode == GameMode.ROUND_SHEET) {
            events.filter { it.isScored }.maxByOrNull { kotlin.math.abs(it.delta) }
                ?.let { e -> byId[e.playerId]?.let { Swing(it, e.roundNumber, e.delta) } }
        } else {
            // For flipboards a "round" is a period: biggest period haul.
            events.groupBy { it.playerId to it.roundNumber }
                .maxByOrNull { (_, list) -> kotlin.math.abs(list.sumOf { it.delta }) }
                ?.let { (key, list) -> byId[key.first]?.let { Swing(it, key.second, list.sumOf { e -> e.delta }) } }
        }
    }

    fun longestWinStreak(results: List<Int?>): Int {
        var best = 0
        var cur = 0
        results.forEach { rank ->
            if (rank == 1) { cur++; best = maxOf(best, cur) } else cur = 0
        }
        return best
    }
}

object Json {
    fun intList(json: String?): List<Int> = runCatching {
        val arr = JSONArray(json ?: "[]")
        List(arr.length()) { arr.getInt(it) }
    }.getOrDefault(emptyList())

    fun stringList(json: String?): List<String> = runCatching {
        val arr = JSONArray(json ?: "[]")
        List(arr.length()) { arr.getString(it) }
    }.getOrDefault(emptyList())

    fun fromInts(values: List<Int>): String = JSONArray(values).toString()
    fun fromStrings(values: List<String>): String = JSONArray(values).toString()
}

object DefaultPresets {
    val all: List<GamePreset> = listOf(
        GamePreset(presetName = "Skyjo", mode = GameMode.ROUND_SHEET, winCondition = WinCondition.TARGET_SCORE,
            targetValue = 100, lowerIsBetter = true, quickButtonsJson = "[-2,5,10]", isBuiltIn = true),
        GamePreset(presetName = "Skull King", mode = GameMode.ROUND_SHEET, winCondition = WinCondition.FIXED_ROUNDS,
            targetValue = 10, quickButtonsJson = "[20,10,-10,30]", isBuiltIn = true),
        GamePreset(presetName = "Wizard", mode = GameMode.ROUND_SHEET, winCondition = WinCondition.FIXED_ROUNDS,
            targetValue = 15, quickButtonsJson = "[20,10,-10]", isBuiltIn = true),
        GamePreset(presetName = "Hearts", mode = GameMode.ROUND_SHEET, winCondition = WinCondition.TARGET_SCORE,
            targetValue = 100, lowerIsBetter = true, quickButtonsJson = "[1,13,26]", isBuiltIn = true),
        GamePreset(presetName = "Golf (9 holes)", mode = GameMode.ROUND_SHEET, winCondition = WinCondition.FIXED_ROUNDS,
            targetValue = 9, lowerIsBetter = true, quickButtonsJson = "[-2,0,5,10]", isBuiltIn = true),
        GamePreset(presetName = "Cornhole", mode = GameMode.SPORTS_FLIPBOARD, winCondition = WinCondition.TARGET_SCORE,
            targetValue = 21, quickButtonsJson = "[1,3]", isBuiltIn = true),
        GamePreset(presetName = "Basketball", mode = GameMode.SPORTS_FLIPBOARD, winCondition = WinCondition.HIGHEST_SCORE,
            quickButtonsJson = "[1,2,3]", isBuiltIn = true),
    )
}
