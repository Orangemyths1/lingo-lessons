package com.cleanscore.app.domain

import com.cleanscore.app.data.GameMode
import com.cleanscore.app.data.GameSession
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.data.ScoreEvent
import com.cleanscore.app.data.WinCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameLogicTest {
    private val players = listOf(
        PlayerEntry(id = 1, gameId = 1, normalizedName = "ana", displayName = "Ana", colorHex = "#FF5A5F", sortOrder = 0),
        PlayerEntry(id = 2, gameId = 1, normalizedName = "ben", displayName = "Ben", colorHex = "#3B82F6", sortOrder = 1),
        PlayerEntry(id = 3, gameId = 1, normalizedName = "cy", displayName = "Cy", colorHex = "#10B981", sortOrder = 2),
    )

    private fun game(win: WinCondition, target: Int? = null, lower: Boolean = false, mode: GameMode = GameMode.ROUND_SHEET, period: Int = 1) =
        GameSession(id = 1, title = "T", mode = mode, winCondition = win, targetValue = target, lowerIsBetter = lower, currentPeriod = period)

    private var nextId = 1L
    private fun ev(player: Long, round: Int, delta: Int, ts: Long = nextId) =
        ScoreEvent(id = nextId++, gameId = 1, playerId = player, roundNumber = round, delta = delta, expression = "$delta", timestamp = ts)

    @Test fun competitionRankingSharesTies() {
        val ranks = GameLogic.rankTotals(mapOf(1L to 10, 2L to 10, 3L to 4), lowerIsBetter = false)
        assertEquals(mapOf(1L to 1, 2L to 1, 3L to 3), ranks)
    }

    @Test fun lowestWinsRanking() {
        val ranks = GameLogic.rankTotals(mapOf(1L to 30, 2L to 12, 3L to 50), lowerIsBetter = true)
        assertEquals(1, ranks[2L]); assertEquals(3, ranks[3L])
    }

    @Test fun standingsAndRankDelta() {
        val events = listOf(ev(1, 1, 10), ev(2, 1, 5), ev(3, 1, 1), ev(1, 2, 0), ev(2, 2, 20), ev(3, 2, 0))
        val s = GameLogic.standings(game(WinCondition.HIGHEST_SCORE), players, events)
        assertEquals(listOf(2L, 1L, 3L), s.map { it.player.id })
        assertEquals(1, s.first { it.player.id == 2L }.rankDelta)  // moved 2nd -> 1st
        assertEquals(-1, s.first { it.player.id == 1L }.rankDelta)
        assertEquals(2L, GameLogic.leaderId(s, events))
    }

    @Test fun tiedLeadersHaveNoCrown() {
        val events = listOf(ev(1, 1, 5), ev(2, 1, 5), ev(3, 1, 1))
        val s = GameLogic.standings(game(WinCondition.HIGHEST_SCORE), players, events)
        assertNull(GameLogic.leaderId(s, events))
    }

    @Test fun targetOnlyEndsAfterFullRound() {
        val g = game(WinCondition.TARGET_SCORE, target = 100, lower = true)
        val partial = listOf(ev(1, 1, 101))
        assertFalse(GameLogic.isGameOver(g, players, partial))
        val full = partial + ev(2, 1, 3) + ev(3, 1, 7)
        assertTrue(GameLogic.isGameOver(g, players, full))
    }

    @Test fun fixedRoundsEndsWhenLastRoundScored() {
        val g = game(WinCondition.FIXED_ROUNDS, target = 2)
        val r1 = listOf(ev(1, 1, 1), ev(2, 1, 1), ev(3, 1, 1))
        assertFalse(GameLogic.isGameOver(g, players, r1))
        assertTrue(GameLogic.isGameOver(g, players, r1 + ev(1, 2, 1) + ev(2, 2, 1) + ev(3, 2, 1)))
    }

    @Test fun flipboardTargetEndsImmediately() {
        val g = game(WinCondition.TARGET_SCORE, target = 21, mode = GameMode.SPORTS_FLIPBOARD)
        assertTrue(GameLogic.isGameOver(g, players.take(2), listOf(ev(1, 1, 18), ev(1, 1, 3))))
        assertFalse(GameLogic.isGameOver(g, players.take(2), listOf(ev(1, 1, 20))))
    }

    @Test fun flipboardFixedPeriods() {
        assertFalse(GameLogic.isGameOver(game(WinCondition.FIXED_ROUNDS, 4, mode = GameMode.SPORTS_FLIPBOARD, period = 4), players, emptyList()))
        assertTrue(GameLogic.isGameOver(game(WinCondition.FIXED_ROUNDS, 4, mode = GameMode.SPORTS_FLIPBOARD, period = 5), players, emptyList()))
    }

    @Test fun biggestSwingByAbsoluteValue() {
        val events = listOf(ev(1, 1, 10), ev(2, 1, -25), ev(3, 2, 18))
        val swing = GameLogic.biggestSwing(players, events, GameMode.ROUND_SHEET)!!
        assertEquals(2L, swing.player.id); assertEquals(-25, swing.delta); assertEquals(1, swing.round)
    }

    @Test fun winStreaks() {
        assertEquals(3, GameLogic.longestWinStreak(listOf(1, 1, 2, 1, 1, 1, null, 1)))
        assertEquals(0, GameLogic.longestWinStreak(listOf(2, 3)))
    }
}
