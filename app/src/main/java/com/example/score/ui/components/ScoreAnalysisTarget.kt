package com.example.score.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.RoundWithEnds
import com.example.score.data.TargetType
import com.example.score.data.calculateScoreValue
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class AnalysisColorMode(val displayName: String) {
    NONE("無し"),
    SHOT_ORDER("射順"),
    END_ORDER("End順")
}

val shotOrderColors = listOf(
    Color(0xFFE53935), // 1st shot Red
    Color(0xFF1E88E5), // 2nd shot Blue
    Color(0xFF43A047), // 3rd shot Green
    Color(0xFFFFA000), // 4th shot Orange
    Color(0xFF8E24AA), // 5th shot Purple
    Color(0xFF00ACC1)  // 6th shot Teal
)

val endOrderColors = listOf(
    Color(0xFFFFB300), // Amber
    Color(0xFF00BCD4), // Cyan
    Color(0xFFE91E63), // Pink/Magenta
    Color(0xFF7CB342), // Lime
    Color(0xFF3F51B5), // Indigo
    Color(0xFFFF5722), // Deep Orange
    Color(0xFF9C27B0), // Purple
    Color(0xFF009688), // Teal
    Color(0xFFFF9800), // Orange
    Color(0xFF673AB7), // Deep Purple
    Color(0xFF4CAF50), // Green
    Color(0xFF2196F3)  // Blue
)

fun shotOrderColor(shotNumber: Int): Color =
    shotOrderColors[(shotNumber - 1).mod(shotOrderColors.size)]

fun endOrderColor(index: Int): Color =
    endOrderColors[index.mod(endOrderColors.size)]

internal fun aggregateThreeSpotCoordinates(
    xRatio: Float,
    yRatio: Float,
    arrowsPerEnd: Int
): Pair<Float, Float> {
    if (arrowsPerEnd <= 3) {
        val spotRadius = 0.30f
        val dy = 0.64f
        val spots = listOf(
            Offset(0f, -dy),
            Offset(0f, 0f),
            Offset(0f, dy)
        )
        val closest = spots.minByOrNull { spot ->
            val diffX = xRatio - spot.x
            val diffY = yRatio - spot.y
            sqrt(diffX * diffX + diffY * diffY)
        } ?: Offset(0f, 0f)

        val relX = xRatio - closest.x
        val relY = yRatio - closest.y

        val normX = relX / spotRadius
        val normY = relY / spotRadius

        return normX to normY
    } else {
        val spotRadius = 0.26f
        val dx = 0.30f
        val dy = 0.60f
        val spots = listOf(
            Offset(-dx, -dy),
            Offset(-dx, 0f),
            Offset(-dx, dy),
            Offset(dx, -dy),
            Offset(dx, 0f),
            Offset(dx, dy)
        )
        val closest = spots.minByOrNull { spot ->
            val diffX = xRatio - spot.x
            val diffY = yRatio - spot.y
            sqrt(diffX * diffX + diffY * diffY)
        } ?: Offset(0f, 0f)

        val relX = xRatio - closest.x
        val relY = yRatio - closest.y

        val normX = relX / spotRadius
        val normY = relY / spotRadius

        return normX to normY
    }
}

fun generateSyntheticCoordsForRing(scoringRing: Int, shotId: Long, targetType: TargetType): Pair<Float, Float> {
    val rnd = Random(shotId)
    val angle = rnd.nextDouble(0.0, 2.0 * Math.PI)
    val (minR, maxR) = if (targetType == TargetType.WA_FIELD) {
        when (scoringRing) {
            0 -> 0.0f to 0.08f
            1 -> 0.10f to 0.18f
            2 -> 0.20f to 0.38f
            3 -> 0.40f to 0.58f
            4 -> 0.60f to 0.78f
            5 -> 0.80f to 0.98f
            else -> 1.05f to 1.20f
        }
    } else {
        when (scoringRing) {
            0 -> 0.0f to 0.04f
            1 -> 0.05f to 0.09f
            2 -> 0.10f to 0.19f
            3 -> 0.20f to 0.29f
            4 -> 0.30f to 0.39f
            5 -> 0.40f to 0.49f
            6 -> 0.50f to 0.59f
            7 -> 0.60f to 0.69f
            8 -> 0.70f to 0.79f
            9 -> 0.80f to 0.89f
            10 -> 0.90f to 0.99f
            else -> 1.05f to 1.20f
        }
    }
    val r = minR + (maxR - minR) * rnd.nextFloat()
    return (r * cos(angle)).toFloat() to (r * sin(angle)).toFloat()
}

data class AnalysisShot(
    val id: Long,
    val roundNumber: Int,
    val endNumber: Int,
    val shotNumber: Int,
    val origXRatio: Float,
    val origYRatio: Float,
    val displayXRatio: Float,
    val displayYRatio: Float,
    val origValue: Int,
    val targetType: TargetType,
    val arrowsPerEnd: Int,
    val bowType: String,
    val distance: String,
    val hasRealCoords: Boolean
)

internal fun evalShiftedScoringRing(dist: Float, targetType: TargetType): Int {
    return when (targetType) {
        TargetType.WA_FIELD -> {
            when {
                dist <= 0.10f -> 0
                dist <= 0.20f -> 1
                dist <= 0.40f -> 2
                dist <= 0.60f -> 3
                dist <= 0.80f -> 4
                dist <= 1.00f -> 5
                else -> -1
            }
        }
        TargetType.WA_3_SPOT -> {
            when {
                dist <= 0.1000f -> 0 // X
                dist <= 0.2000f -> 1 // 10
                dist <= 0.4000f -> 2 // 9
                dist <= 0.6000f -> 3 // 8
                dist <= 0.8000f -> 4 // 7
                dist <= 1.0000f -> 5 // 6
                else -> -1
            }
        }
        TargetType.WA_6_RING -> {
            when {
                dist <= 0.0833f -> 0 // X
                dist <= 0.1667f -> 1 // 10
                dist <= 0.3333f -> 2 // 9
                dist <= 0.5000f -> 3 // 8
                dist <= 0.6667f -> 4 // 7
                dist <= 0.8333f -> 5 // 6
                dist <= 1.0000f -> 6 // 5
                else -> -1
            }
        }
        TargetType.WA_10_RING -> {
            when {
                dist <= 0.05f -> 0
                dist <= 0.10f -> 1
                dist <= 0.20f -> 2
                dist <= 0.30f -> 3
                dist <= 0.40f -> 4
                dist <= 0.50f -> 5
                dist <= 0.60f -> 6
                dist <= 0.70f -> 7
                dist <= 0.80f -> 8
                dist <= 0.90f -> 9
                dist <= 1.00f -> 10
                else -> -1
            }
        }
    }
}

fun computeVirtualRounds(
    rounds: List<RoundWithEnds>,
    isGroupingCorrectionOn: Boolean
): Pair<List<RoundWithEnds>, Pair<Int, Int>> {
    val origTotal = rounds.flatMap { r -> r.endsWithShots.flatMap { e -> e.shots.map { s -> s.getScoreValue(r.round) } } }.sum()

    if (!isGroupingCorrectionOn) {
        return rounds to Pair(origTotal, origTotal)
    }

    val allPosShots = rounds.flatMap { r ->
        r.endsWithShots.flatMap { e ->
            e.shots.mapNotNull { s ->
                if (s.scoringRing == -1) return@mapNotNull null
                val x = s.xRatio ?: return@mapNotNull null
                val y = s.yRatio ?: return@mapNotNull null
                val (dispX, dispY) = if (r.round.targetType == TargetType.WA_3_SPOT) {
                    aggregateThreeSpotCoordinates(x, y, r.round.arrowsPerEnd)
                } else {
                    x to y
                }
                if (sqrt(dispX * dispX + dispY * dispY) > 1.00f) return@mapNotNull null
                Triple(dispX, dispY, s)
            }
        }
    }

    val meanX = if (allPosShots.isNotEmpty()) allPosShots.map { it.first }.average().toFloat() else 0f
    val meanY = if (allPosShots.isNotEmpty()) allPosShots.map { it.second }.average().toFloat() else 0f

    var virtTotalSum = 0

    val updatedRounds = rounds.map { roundWithEnds ->
        val round = roundWithEnds.round

        val updatedEnds = roundWithEnds.endsWithShots.map { endWithShots ->
            val updatedShots = endWithShots.shots.map { shot ->
                val hasReal = shot.xRatio != null && shot.yRatio != null
                val (x, y) = if (hasReal) {
                    shot.xRatio!! to shot.yRatio!!
                } else {
                    generateSyntheticCoordsForRing(scoringRing = shot.scoringRing, shotId = shot.id, targetType = round.targetType)
                }

                val (dispX, dispY) = if (round.targetType == TargetType.WA_3_SPOT) {
                    aggregateThreeSpotCoordinates(x, y, round.arrowsPerEnd)
                } else {
                    x to y
                }

                val shiftedX = dispX - meanX
                val shiftedY = dispY - meanY
                val dist = sqrt(shiftedX * shiftedX + shiftedY * shiftedY)

                val virtualRing = evalShiftedScoringRing(dist, round.targetType)
                val vValue = calculateScoreValue(virtualRing, round.targetType, round.bowType, round.distance)
                virtTotalSum += vValue

                shot.copy(scoringRing = virtualRing)
            }
            endWithShots.copy(shots = updatedShots)
        }
        roundWithEnds.copy(endsWithShots = updatedEnds)
    }

    return updatedRounds to Pair(origTotal, virtTotalSum)
}

@Composable
fun ScoreAnalysisTarget(
    rounds: List<RoundWithEnds>,
    colorMode: AnalysisColorMode = AnalysisColorMode.NONE,
    isGroupingCorrectionOn: Boolean = false,
    selectedHighlightShotNumber: Int? = null,
    selectedHighlightEndIndex: Int? = null,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val targetType = rounds.firstOrNull()?.round?.targetType ?: TargetType.WA_10_RING

    // Build Round-End unique pairs list for End Order color mapping
    val roundEndPairs = remember(rounds) {
        rounds.flatMap { r ->
            r.endsWithShots.map { e -> Pair(r.round.gameNumber, e.end.endNumber) }
        }
    }

    val shotsToDraw = remember(rounds) {
        rounds.flatMap { roundWithEnds ->
            roundWithEnds.endsWithShots.flatMap { endWithShots ->
                endWithShots.shots.map { shot ->
                    val hasReal = shot.xRatio != null && shot.yRatio != null
                    val (x, y) = if (hasReal) {
                        shot.xRatio!! to shot.yRatio!!
                    } else {
                        generateSyntheticCoordsForRing(scoringRing = shot.scoringRing, shotId = shot.id, targetType = roundWithEnds.round.targetType)
                    }

                    val (dispX, dispY) = if (roundWithEnds.round.targetType == TargetType.WA_3_SPOT) {
                        aggregateThreeSpotCoordinates(x, y, roundWithEnds.round.arrowsPerEnd)
                    } else {
                        x to y
                    }

                    AnalysisShot(
                        id = shot.id,
                        roundNumber = roundWithEnds.round.gameNumber,
                        endNumber = endWithShots.end.endNumber,
                        shotNumber = shot.shotNumber,
                        origXRatio = x,
                        origYRatio = y,
                        displayXRatio = dispX,
                        displayYRatio = dispY,
                        origValue = shot.getScoreValue(roundWithEnds.round),
                        targetType = roundWithEnds.round.targetType,
                        arrowsPerEnd = roundWithEnds.round.arrowsPerEnd,
                        bowType = roundWithEnds.round.bowType,
                        distance = roundWithEnds.round.distance,
                        hasRealCoords = hasReal
                    )
                }
            }
        }
    }

    val realScoredShots = shotsToDraw.filter { it.hasRealCoords && it.origValue > 0 && sqrt(it.displayXRatio * it.displayXRatio + it.displayYRatio * it.displayYRatio) <= 1.00f }
    val meanX = if (realScoredShots.isNotEmpty()) realScoredShots.map { it.displayXRatio }.average().toFloat() else 0f
    val meanY = if (realScoredShots.isNotEmpty()) realScoredShots.map { it.displayYRatio }.average().toFloat() else 0f
    val hasRealCoords = realScoredShots.isNotEmpty()

    val renderShots = remember(shotsToDraw, isGroupingCorrectionOn, meanX, meanY, hasRealCoords) {
        shotsToDraw.map { shot ->
            if (isGroupingCorrectionOn && shot.hasRealCoords && hasRealCoords) {
                shot.copy(
                    displayXRatio = shot.displayXRatio - meanX,
                    displayYRatio = shot.displayYRatio - meanY
                )
            } else {
                shot
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(16.dp)
            .testTag("analysis_target_canvas")
            .semantics {
                contentDescription = buildString {
                    append("解析的面、ショット数 ${renderShots.size}")
                    if (hasRealCoords) {
                        append(if (isGroupingCorrectionOn) "、重心補正あり" else "、重心マーカー表示")
                    }
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxRadius = min(cx, cy)

        // Draw correct single target face for analysis:
        when (targetType) {
            TargetType.WA_10_RING -> {
                draw10RingTarget(cx, cy, maxRadius)
            }
            TargetType.WA_6_RING -> {
                draw6RingTarget(cx, cy, maxRadius)
            }
            TargetType.WA_3_SPOT -> {
                draw5RingTarget(cx, cy, maxRadius)
            }
            TargetType.WA_FIELD -> {
                drawFieldTarget(cx, cy, maxRadius)
            }
        }

        // Draw all analyzed shots
        renderShots.forEach { shot ->
            val pair = Pair(shot.roundNumber, shot.endNumber)
            val endIdx = roundEndPairs.indexOf(pair)

            val isHighlighted = when (colorMode) {
                AnalysisColorMode.SHOT_ORDER -> selectedHighlightShotNumber == null || selectedHighlightShotNumber == shot.shotNumber
                AnalysisColorMode.END_ORDER -> selectedHighlightEndIndex == null || selectedHighlightEndIndex == endIdx
                AnalysisColorMode.NONE -> true
            }

            val alpha = if (isHighlighted) 0.9f else 0.18f
            val radiusPx = if (isHighlighted) 8.dp.toPx() else 5.dp.toPx()

            val px = cx + shot.displayXRatio * maxRadius
            val py = cy + shot.displayYRatio * maxRadius

            val markerColor = when (colorMode) {
                AnalysisColorMode.NONE -> Color(0xFFE91E63)
                AnalysisColorMode.SHOT_ORDER -> shotOrderColor(shot.shotNumber)
                AnalysisColorMode.END_ORDER -> endOrderColor(if (endIdx >= 0) endIdx else 0)
            }

            drawCircle(
                color = markerColor.copy(alpha = alpha),
                radius = radiusPx,
                center = Offset(px, py)
            )
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = radiusPx,
                center = Offset(px, py),
                style = Stroke(width = if (isHighlighted) 2.dp.toPx() else 1.dp.toPx())
            )

            if (isHighlighted) {
                val textLayoutResult = textMeasurer.measure(
                    text = "${shot.shotNumber}",
                    style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
                drawText(
                    textLayoutResult = textLayoutResult,
                    topLeft = Offset(
                        px - textLayoutResult.size.width / 2f,
                        py - textLayoutResult.size.height / 2f
                    )
                )
            }
        }

        // Draw Red "+" Plus Symbol for Grouping Mean Center ON TOP OF ALL SHOTS
        if (!isGroupingCorrectionOn && hasRealCoords) {
            val meanPx = cx + meanX * maxRadius
            val meanPy = cy + meanY * maxRadius
            val crossSize = 16.dp.toPx()

            // Outer white outline for high contrast
            drawLine(
                color = Color.White,
                start = Offset(meanPx - crossSize - 1, meanPy),
                end = Offset(meanPx + crossSize + 1, meanPy),
                strokeWidth = 5.dp.toPx()
            )
            drawLine(
                color = Color.White,
                start = Offset(meanPx, meanPy - crossSize - 1),
                end = Offset(meanPx, meanPy + crossSize + 1),
                strokeWidth = 5.dp.toPx()
            )

            // Inner bold Red "+" crosshair
            drawLine(
                color = Color.Red,
                start = Offset(meanPx - crossSize, meanPy),
                end = Offset(meanPx + crossSize, meanPy),
                strokeWidth = 3.dp.toPx()
            )
            drawLine(
                color = Color.Red,
                start = Offset(meanPx, meanPy - crossSize),
                end = Offset(meanPx, meanPy + crossSize),
                strokeWidth = 3.dp.toPx()
            )
            drawCircle(
                color = Color.White,
                radius = 5.5.dp.toPx(),
                center = Offset(meanPx, meanPy)
            )
            drawCircle(
                color = Color.Red,
                radius = 4.dp.toPx(),
                center = Offset(meanPx, meanPy)
            )
        }
    }
}
