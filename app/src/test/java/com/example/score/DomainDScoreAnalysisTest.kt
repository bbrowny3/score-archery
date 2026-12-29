package com.example.score

import com.example.score.data.End
import com.example.score.data.Round
import com.example.score.data.RoundWithEnds
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.ui.components.computeVirtualRounds
import org.junit.Assert.assertEquals
import org.junit.Test

class DomainDScoreAnalysisTest {

    // TS-07-04: Grouping correction offset & virtual score calculation
    @Test
    fun ts07_04_groupingCorrectionComputesCorrectOffsetAndVirtualScore() {
        val end = End(id = 1, roundId = 1, endNumber = 1)
        val round = RoundWithEnds(
            round = Round(
                id = 1,
                sessionId = 1,
                targetType = TargetType.WA_10_RING,
                arrowsPerEnd = 3,
                totalEnds = 1,
                gameNumber = 1,
                distance = "18m",
                bowType = "RC"
            ),
            endsWithShots = listOf(
                com.example.score.data.EndWithShots(
                    end = end,
                    shots = listOf(
                        Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 5, xRatio = 0.40f, yRatio = 0.30f),
                        Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 5, xRatio = 0.50f, yRatio = 0.40f),
                        Shot(id = 3, endId = 1, shotNumber = 3, scoringRing = 5, xRatio = 0.45f, yRatio = 0.35f)
                    )
                )
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals("Original total must be 18", 18, totals.first)
        assertEquals("Virtual total after centering must be 30", 30, totals.second)
    }
}
