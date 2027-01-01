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
    fun ts06_aggregateThreeSpotCoordinatesNormalizesSingleSpotDistances() {
        val (x3, y3) = aggregateThreeSpotCoordinates(0f, 0f, 3)
        assertEquals(0f, x3, 0.001f)
        assertEquals(0f, y3, 0.001f)

        val (x6, y6) = aggregateThreeSpotCoordinates(0.30f, 0.60f, 6)
        assertEquals(0f, x6, 0.001f)
        assertEquals(0f, y6, 0.001f)
    }

    @Test
    fun ts06_syntheticCoordsAreInsideRingBoundaries() {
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
    fun ts07_03_computeVirtualRoundsMaintainsUnchangedScoreWhenGroupingIsCentered() {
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
    fun ts07_03_computeVirtualRoundsReturnsOriginalTotalsWhenGroupingCorrectionDisabled() {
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
    fun ts07_04_threeSpotOuterScoringRingRemainsScoredAfterCorrection() {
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
    fun ts07_04_sixRingOuterScoringRingRemainsScoredAfterCorrection() {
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
    fun ts07_04_groupingCorrectionComputesCorrectOffsetAndVirtualScore() {
        val round = roundWithShots(
            targetType = TargetType.WA_10_RING,
            arrowsPerEnd = 3,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 5, xRatio = 0.40f, yRatio = 0.30f),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 5, xRatio = 0.50f, yRatio = 0.40f),
                Shot(id = 3, endId = 1, shotNumber = 3, scoringRing = 5, xRatio = 0.45f, yRatio = 0.35f)
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals("Original total must be 18", 18, totals.first)
        assertEquals("Virtual total after centering must be 30", 30, totals.second)
    }

    // TS-07-05: Target drawing ring boundary vs scoring evaluation threshold consistency test
    @Test
    fun ts07_05_visualRingBoundaryVsEvaluationThresholdConsistencyTest() {
        val testDist = 0.35f // Inside visual yellow ring (<= 0.400f)
        val scoringRing = evalShiftedScoringRing(testDist, TargetType.WA_3_SPOT)

        assertEquals("TS-07-05: Shot at dist=$testDist must be evaluated as scoringRing <= 2 (9 points or higher)", true, scoringRing <= 2)
    }

    private fun roundWithShots(
        targetType: TargetType,
        arrowsPerEnd: Int,
        shots: List<Shot>,
        distance: String = "18m",
        bowType: String = "RC"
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
                distance = distance,
                bowType = bowType
            ),
            endsWithShots = listOf(
                com.example.score.data.EndWithShots(end = end, shots = shots)
            )
        )
    }
}
