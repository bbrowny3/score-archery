package com.example.score.ui.components

import com.example.score.data.End
import com.example.score.data.Round
import com.example.score.data.RoundWithEnds
import com.example.score.data.Shot
import com.example.score.data.TargetType
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreAnalysisTargetTest {

    @Test
    fun aggregateThreeSpotCoordinatesNormalizesSingleSpotDistances() {
        val (x3, y3) = aggregateThreeSpotCoordinates(0f, 0f, 3)
        assertEquals(0f, x3, 0.001f)
        assertEquals(0f, y3, 0.001f)

        val (x6, y6) = aggregateThreeSpotCoordinates(0.30f, 0.60f, 6)
        assertEquals(0f, x6, 0.001f)
        assertEquals(0f, y6, 0.001f)
    }

    @Test
    fun syntheticCoordsAreInsideRingBoundaries() {
        val (x10, y10) = generateSyntheticCoordsForRing(
            scoringRing = 1,
            shotId = 42L,
            targetType = TargetType.WA_10_RING
        )

        val dist10 = Math.hypot(x10.toDouble(), y10.toDouble()).toFloat()
        assert(dist10 in 0.05f..0.10f)

        val (xField, yField) = generateSyntheticCoordsForRing(
            scoringRing = 0,
            shotId = 99L,
            targetType = TargetType.WA_FIELD
        )
        val distField = Math.hypot(xField.toDouble(), yField.toDouble()).toFloat()
        assert(distField in 0.0f..0.08f)
    }

    @Test
    fun computeVirtualRoundsMaintainsUnchangedScoreWhenGroupingIsCentered() {
        val round = roundWithShots(
            targetType = TargetType.WA_10_RING,
            arrowsPerEnd = 3,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 1, xRatio = -0.07f, yRatio = 0f),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 1, xRatio = 0.07f, yRatio = 0f)
            )
        )

        val (updatedRounds, totals) = computeVirtualRounds(
            rounds = listOf(round),
            isGroupingCorrectionOn = true
        )

        assertEquals(20, totals.first)
        assertEquals(20, totals.second)
        assertEquals(1, updatedRounds.size)
    }

    @Test
    fun computeVirtualRoundsReturnsOriginalTotalsWhenGroupingCorrectionDisabled() {
        val round = roundWithShots(
            targetType = TargetType.WA_10_RING,
            arrowsPerEnd = 3,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 10, xRatio = 0.95f, yRatio = 0f)
            )
        )

        val (_, totals) = computeVirtualRounds(
            rounds = listOf(round),
            isGroupingCorrectionOn = false
        )

        assertEquals(1, totals.first)
        assertEquals(1, totals.second)
    }

    @Test
    fun threeSpotOuterScoringRingRemainsScoredAfterCorrection() {
        val round = roundWithShots(
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 5, xRatio = -0.27f, yRatio = 0f),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 5, xRatio = 0.27f, yRatio = 0f)
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals(12, totals.first)
        assertEquals(12, totals.second)
    }

    @Test
    fun sixRingOuterScoringRingRemainsScoredAfterCorrection() {
        val round = roundWithShots(
            targetType = TargetType.WA_6_RING,
            arrowsPerEnd = 6,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 5, xRatio = -0.7f, yRatio = 0f),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 5, xRatio = 0.7f, yRatio = 0f)
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals(12, totals.first)
        assertEquals(12, totals.second)
    }

    @Test
    fun groupingCorrectionComputesCorrectOffsetAndVirtualScore() {
        // Asymmetric cluster of 3 shots away from center (at mean center x=0.45, y=0.35)
        val round = roundWithShots(
            targetType = TargetType.WA_10_RING,
            arrowsPerEnd = 3,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 5, xRatio = 0.40f, yRatio = 0.30f),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 5, xRatio = 0.50f, yRatio = 0.40f),
                Shot(id = 3, endId = 1, shotNumber = 3, scoringRing = 5, xRatio = 0.45f, yRatio = 0.35f)
            )
        )

        // Original score = 6 + 6 + 6 = 18 pts
        // When shifted by mean (-0.45, -0.35), shots land near center (10 pts each) -> 30 pts
        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals("Original total must be 18", 18, totals.first)
        assertEquals("Virtual total after centering must be 30", 30, totals.second)
    }

    private fun roundWithShots(
        targetType: TargetType,
        arrowsPerEnd: Int,
        shots: List<Shot>
    ): RoundWithEnds {
        val end = End(id = 1, roundId = 1, endNumber = 1)
        return RoundWithEnds(
            round = Round(
                id = 1,
                sessionId = 1,
                targetType = targetType,
                arrowsPerEnd = arrowsPerEnd,
                totalEnds = 1,
                gameNumber = 1,
                distance = "18m",
                bowType = "RC"
            ),
            endsWithShots = listOf(
                com.example.score.data.EndWithShots(end = end, shots = shots)
            )
        )
    }
}
