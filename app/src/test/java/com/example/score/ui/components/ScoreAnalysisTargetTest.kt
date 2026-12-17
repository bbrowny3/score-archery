package com.example.score.ui.components

import com.example.score.data.End
import com.example.score.data.EndWithShots
import com.example.score.data.MyTargetsImporter
import com.example.score.data.Round
import com.example.score.data.RoundWithEnds
import com.example.score.data.Shot
import com.example.score.data.TargetType
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreAnalysisTargetTest {
    @Test
    fun sixSpotCentersAggregateToOneTargetCenter() {
        val spotCenters = listOf(
            -0.30f to -0.60f,
            -0.30f to 0f,
            -0.30f to 0.60f,
            0.30f to -0.60f,
            0.30f to 0f,
            0.30f to 0.60f
        )

        spotCenters.forEach { (x, y) ->
            val aggregated = aggregateThreeSpotCoordinates(x, y, arrowsPerEnd = 6)
            assertEquals(0f, aggregated.first, 0.0001f)
            assertEquals(0f, aggregated.second, 0.0001f)
        }
    }

    @Test
    fun threeSpotCentersAggregateToOneTargetCenter() {
        listOf(-0.64f, 0f, 0.64f).forEach { y ->
            val aggregated = aggregateThreeSpotCoordinates(0f, y, arrowsPerEnd = 3)
            assertEquals(0f, aggregated.first, 0.0001f)
            assertEquals(0f, aggregated.second, 0.0001f)
        }
    }

    @Test
    fun threeSpotScoreRadiusIsNormalizedToImportedCoordinateScale() {
        val (xRatio, yRatio) = MyTargetsImporter.convertMyTargetsXyToAppCanvas(
            xSpot = 0.5f,
            ySpot = 0f,
            shotIndex = 0,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )

        val aggregated = aggregateThreeSpotCoordinates(xRatio!!, yRatio!!, arrowsPerEnd = 3)

        assertEquals(0.4f, aggregated.first, 0.0001f)
        assertEquals(0f, aggregated.second, 0.0001f)
    }

    @Test
    fun importedThreeSpotScoresArePreservedWithoutGroupOffset() {
        val (leftX, leftY) = MyTargetsImporter.convertMyTargetsXyToAppCanvas(
            xSpot = -0.625f,
            ySpot = 0f,
            shotIndex = 0,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )
        val (rightX, rightY) = MyTargetsImporter.convertMyTargetsXyToAppCanvas(
            xSpot = 0.625f,
            ySpot = 0f,
            shotIndex = 3,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )
        val round = roundWithShots(
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 3, xRatio = leftX, yRatio = leftY),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 3, xRatio = rightX, yRatio = rightY)
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals(16, totals.first)
        assertEquals(16, totals.second)
    }

    @Test
    fun spotEdgeRemainsAtTheSingleTargetEdge() {
        val aggregated = aggregateThreeSpotCoordinates(
            xRatio = 0.30f + 0.26f,
            yRatio = 0.60f,
            arrowsPerEnd = 6
        )

        assertEquals(1f, aggregated.first, 0.0001f)
        assertEquals(0f, aggregated.second, 0.0001f)
    }

    @Test
    fun threeSpotOuterScoringRingRemainsScoredAfterCorrection() {
        val round = roundWithShots(
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 6, xRatio = -0.27f, yRatio = 0f),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 6, xRatio = 0.27f, yRatio = 0f)
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals(10, totals.first)
        assertEquals(10, totals.second)
    }

    @Test
    fun sixRingOuterScoringRingRemainsScoredAfterCorrection() {
        val round = roundWithShots(
            targetType = TargetType.WA_6_RING,
            arrowsPerEnd = 6,
            shots = listOf(
                Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 6, xRatio = -0.9f, yRatio = 0f),
                Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 6, xRatio = 0.9f, yRatio = 0f)
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)

        assertEquals(10, totals.first)
        assertEquals(10, totals.second)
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
                distance = "18m"
            ),
            endsWithShots = listOf(EndWithShots(end = end, shots = shots))
        )
    }
}
