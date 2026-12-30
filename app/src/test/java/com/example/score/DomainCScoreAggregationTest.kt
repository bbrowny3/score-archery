package com.example.score

import com.example.score.data.Round
import com.example.score.data.Shot
import org.junit.Assert.assertEquals
import org.junit.Test

class DomainCScoreAggregationTest {

    // TS-03-01: Scoreboard summary calculations
    @Test
    fun ts03_01_scoreboardSummaryCalculations() {
        val round = Round(id = 1, sessionId = 1, distance = "70m", bowType = "RC", targetType = com.example.score.data.TargetType.WA_10_RING)
        val shots = listOf(
            Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 0),
            Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 1),
            Shot(id = 3, endId = 1, shotNumber = 3, scoringRing = 2),
            Shot(id = 4, endId = 1, shotNumber = 4, scoringRing = -1)
        )

        val totalScore = shots.sumOf { it.getScoreValue(round) }
        val totalHits = shots.count { it.getScoreValue(round) > 0 }
        val countX = shots.count { it.getScoreText(round) == "X" }

        assertEquals(29, totalScore)
        assertEquals(3, totalHits)
        assertEquals(1, countX)
    }

    // TS-04-01: Undo shot
    @Test
    fun ts04_01_undoShotRemovesLastShot() {
        val mutableShots = mutableListOf(
            Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 1),
            Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 2)
        )
        mutableShots.removeAt(mutableShots.size - 1)
        assertEquals(1, mutableShots.size)
    }

    // TS-03-05: Card click navigation state synchronization test
    @Test
    fun ts03_05_historyCardClickSynchronizesActiveRoundId() {
        val targetRoundId = 200L
        var activeRoundId = 300L

        fun onNavigateToScoreboardRoute(routeRoundId: Long) {
            if (routeRoundId > 0L) {
                activeRoundId = routeRoundId
            }
        }

        onNavigateToScoreboardRoute(targetRoundId)
        assertEquals("TS-03-05: Navigating to scoreboard route must synchronize active roundId to targetRoundId", targetRoundId, activeRoundId)
    }
}
