package com.example.score.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.data.calculateScoreText
import kotlin.math.sqrt

// WA Target Colors
val ColorGold = Color(0xFFFFD700)
val ColorRed = Color(0xFFE53935)
val ColorBlue = Color(0xFF0288D1)
val ColorBlack = Color(0xFF212121)
val ColorWhite = Color(0xFFFAFAFA)
val ColorTargetBorder = Color(0xFF757575)

fun getShotBadgeColor(targetType: TargetType, scoreText: String): Color {
    if (targetType == TargetType.WA_FIELD) {
        return when (scoreText) {
            "6", "5" -> ColorGold
            "4", "3", "2", "1" -> ColorBlack
            "M" -> Color(0xFF757575)
            else -> Color.Gray.copy(alpha = 0.3f)
        }
    } else {
        return when (scoreText) {
            "X", "10", "9" -> ColorGold
            "8", "7" -> ColorRed
            "6", "5" -> ColorBlue
            "4", "3" -> ColorBlack
            "2", "1" -> ColorWhite
            "M" -> Color(0xFF757575)
            else -> Color.Gray.copy(alpha = 0.3f)
        }
    }
}

fun getShotBadgeTextColor(targetType: TargetType, scoreText: String): Color {
    if (targetType == TargetType.WA_FIELD) {
        return when (scoreText) {
            "6", "5" -> Color.Black
            "4", "3", "2", "1", "M" -> Color.White
            else -> Color.DarkGray
        }
    } else {
        return when (scoreText) {
            "X", "10", "9", "2", "1" -> Color.Black
            "8", "7", "6", "5", "4", "3", "M" -> Color.White
            else -> Color.DarkGray
        }
    }
}

@Composable
fun TargetCanvas(
    targetType: TargetType,
    arrowsPerEnd: Int = 6,
    bowType: String = "RC",
    distance: String = "70m",
    shots: List<Shot>,
    loupeMagnification: Float = 4.0f,
    onShotAdded: (scoringRing: Int, xRatio: Float, yRatio: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    // Drag-to-Position & Press-and-Hold Loupe State
    var isDragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    var candidateScoreText by remember { mutableStateOf("") }
    var candidateRing by remember { mutableStateOf(-1) }
    var candidateXRatio by remember { mutableFloatStateOf(0f) }
    var candidateYRatio by remember { mutableFloatStateOf(0f) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(16.dp)
            .testTag("scoring_target_canvas")
            .semantics {
                contentDescription = buildString {
                    append("的面キャンバス、拡大率 ${scale}倍")
                    append("、ルーペ設定倍率 ${loupeMagnification}倍")
                    if (isDragging) append("、ルーペ表示中")
                }
            }
            .pointerInput(targetType, arrowsPerEnd, bowType, distance) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (!isDragging) {
                        val newScale = (scale * zoom).coerceIn(1f, 5f)
                        if (newScale == 1f) {
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            offsetX += pan.x
                            offsetY += pan.y
                        }
                        scale = newScale
                    }
                }
            }
            .pointerInput(targetType, arrowsPerEnd, bowType, distance, scale, offsetX, offsetY) {
                detectDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragPos = offset
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxRadius = minOf(cx, cy)
                        val unzoomedX = (offset.x - cx - offsetX) / scale + cx
                        val unzoomedY = (offset.y - cy - offsetY) / scale + cy

                        val (scoringRing, xRatio, yRatio) = calculateScoreAndCoords(
                            unzoomedX, unzoomedY, cx, cy, maxRadius, targetType, arrowsPerEnd, bowType, distance
                        )
                        candidateRing = scoringRing
                        candidateXRatio = xRatio
                        candidateYRatio = yRatio
                        candidateScoreText = calculateScoreText(scoringRing, targetType, bowType, distance)
                    },
                    onDrag = { change, _ ->
                        dragPos = change.position
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxRadius = minOf(cx, cy)
                        val unzoomedX = (change.position.x - cx - offsetX) / scale + cx
                        val unzoomedY = (change.position.y - cy - offsetY) / scale + cy

                        val (scoringRing, xRatio, yRatio) = calculateScoreAndCoords(
                            unzoomedX, unzoomedY, cx, cy, maxRadius, targetType, arrowsPerEnd, bowType, distance
                        )
                        candidateRing = scoringRing
                        candidateXRatio = xRatio
                        candidateYRatio = yRatio
                        candidateScoreText = calculateScoreText(scoringRing, targetType, bowType, distance)
                    },
                    onDragEnd = {
                        if (isDragging && dragPos != null) {
                            onShotAdded(candidateRing, candidateXRatio, candidateYRatio)
                        }
                        isDragging = false
                        dragPos = null
                    },
                    onDragCancel = {
                        isDragging = false
                        dragPos = null
                    }
                )
            }
            .pointerInput(targetType, arrowsPerEnd, bowType, distance, scale, offsetX, offsetY) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    },
                    onTap = { offset ->
                        if (!isDragging) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val maxRadius = minOf(cx, cy)

                            val unzoomedX = (offset.x - cx - offsetX) / scale + cx
                            val unzoomedY = (offset.y - cy - offsetY) / scale + cy

                            val (scoringRing, xRatio, yRatio) = calculateScoreAndCoords(
                                unzoomedX, unzoomedY, cx, cy, maxRadius, targetType, arrowsPerEnd, bowType, distance
                            )
                            onShotAdded(scoringRing, xRatio, yRatio)
                        }
                    }
                )
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxRadius = minOf(cx, cy)

        translate(left = offsetX, top = offsetY) {
            scale(scale = scale, pivot = Offset(cx, cy)) {
                when (targetType) {
                    TargetType.WA_10_RING -> {
                        draw10RingTarget(cx, cy, maxRadius)
                    }
                    TargetType.WA_6_RING -> {
                        draw6RingTarget(cx, cy, maxRadius)
                    }
                    TargetType.WA_3_SPOT -> {
                        if (arrowsPerEnd <= 3) {
                            val spotRadius = maxRadius * 0.30f
                            val dy = maxRadius * 0.64f
                            draw5RingTarget(cx, cy - dy, spotRadius)
                            draw5RingTarget(cx, cy, spotRadius)
                            draw5RingTarget(cx, cy + dy, spotRadius)
                        } else {
                            val spotRadius = maxRadius * 0.26f
                            val dx = maxRadius * 0.30f
                            val dy = maxRadius * 0.60f
                            draw5RingTarget(cx - dx, cy - dy, spotRadius)
                            draw5RingTarget(cx - dx, cy, spotRadius)
                            draw5RingTarget(cx - dx, cy + dy, spotRadius)
                            draw5RingTarget(cx + dx, cy - dy, spotRadius)
                            draw5RingTarget(cx + dx, cy, spotRadius)
                            draw5RingTarget(cx + dx, cy + dy, spotRadius)
                        }
                    }
                    TargetType.WA_FIELD -> {
                        drawFieldTarget(cx, cy, maxRadius)
                    }
                }

                // Draw existing shots on target
                shots.forEach { shot ->
                    if (shot.xRatio != null && shot.yRatio != null) {
                        val px = cx + shot.xRatio * maxRadius
                        val py = cy + shot.yRatio * maxRadius

                        val markerRadius = (10.dp.toPx() / sqrt(scale.toDouble())).toFloat()
                        val textFontSize = ((11 / sqrt(scale.toDouble()))).sp

                        drawCircle(
                            color = Color(0xFFE91E63),
                            radius = markerRadius,
                            center = Offset(px, py)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = markerRadius,
                            center = Offset(px, py),
                            style = Stroke(width = 2.dp.toPx() / sqrt(scale.toDouble()).toFloat())
                        )

                        val textLayoutResult = textMeasurer.measure(
                            text = "${shot.shotNumber}",
                            style = TextStyle(color = Color.White, fontSize = textFontSize)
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
            }
        }

        // Draw Press-and-Hold Zoom Loupe & Candidate Score Tooltip while Dragging
        if (isDragging && dragPos != null) {
            val dPos = dragPos!!

            // 1. Magnifying Glass Loupe Lens (Radius 75dp, Positioned to the LEFT of finger by 110dp)
            val loupeRadius = 75.dp.toPx()
            val loupeCenterX = (dPos.x - 110.dp.toPx()).coerceAtLeast(loupeRadius + 10.dp.toPx())
            val loupeCenterY = dPos.y.coerceIn(loupeRadius + 10.dp.toPx(), size.height - loupeRadius - 10.dp.toPx())
            val loupeCenter = Offset(loupeCenterX, loupeCenterY)

            val clipPath = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(loupeCenter, loupeRadius))
            }

            clipPath(clipPath) {
                // Background fill inside loupe
                drawCircle(color = Color(0xFF1E1E1E), radius = loupeRadius, center = loupeCenter)

                // Magnified target view inside loupe (4.0x zoom for enhanced visibility)
                translate(left = loupeCenter.x - dPos.x, top = loupeCenter.y - dPos.y) {
                    scale(scale = loupeMagnification, pivot = dPos) {
                        translate(left = offsetX, top = offsetY) {
                            scale(scale = scale, pivot = Offset(cx, cy)) {
                                when (targetType) {
                                    TargetType.WA_10_RING -> draw10RingTarget(cx, cy, maxRadius)
                                    TargetType.WA_6_RING -> draw6RingTarget(cx, cy, maxRadius)
                                    TargetType.WA_3_SPOT -> {
                                        if (arrowsPerEnd <= 3) {
                                            val spotRadius = maxRadius * 0.30f
                                            val dy = maxRadius * 0.64f
                                            draw5RingTarget(cx, cy - dy, spotRadius)
                                            draw5RingTarget(cx, cy, spotRadius)
                                            draw5RingTarget(cx, cy + dy, spotRadius)
                                        } else {
                                            val spotRadius = maxRadius * 0.26f
                                            val dx = maxRadius * 0.30f
                                            val dy = maxRadius * 0.60f
                                            draw5RingTarget(cx - dx, cy - dy, spotRadius)
                                            draw5RingTarget(cx - dx, cy, spotRadius)
                                            draw5RingTarget(cx - dx, cy + dy, spotRadius)
                                            draw5RingTarget(cx + dx, cy - dy, spotRadius)
                                            draw5RingTarget(cx + dx, cy, spotRadius)
                                            draw5RingTarget(cx + dx, cy + dy, spotRadius)
                                        }
                                    }
                                    TargetType.WA_FIELD -> drawFieldTarget(cx, cy, maxRadius)
                                }
                            }
                        }
                    }
                }

                // Precision Crosshair inside Loupe
                val crosshairSize = 18.dp.toPx()
                drawLine(Color.White, Offset(loupeCenter.x - crosshairSize - 1, loupeCenter.y), Offset(loupeCenter.x + crosshairSize + 1, loupeCenter.y), strokeWidth = 4.dp.toPx())
                drawLine(Color.White, Offset(loupeCenter.x, loupeCenter.y - crosshairSize - 1), Offset(loupeCenter.x, loupeCenter.y + crosshairSize + 1), strokeWidth = 4.dp.toPx())
                drawLine(Color.Red, Offset(loupeCenter.x - crosshairSize, loupeCenter.y), Offset(loupeCenter.x + crosshairSize, loupeCenter.y), strokeWidth = 2.dp.toPx())
                drawLine(Color.Red, Offset(loupeCenter.x, loupeCenter.y - crosshairSize), Offset(loupeCenter.x, loupeCenter.y + crosshairSize), strokeWidth = 2.dp.toPx())
            }

            // Outer white border and shadow ring for Loupe Lens
            drawCircle(color = Color.White, radius = loupeRadius, center = loupeCenter, style = Stroke(width = 3.dp.toPx()))
            drawCircle(color = Color.Black.copy(alpha = 0.5f), radius = loupeRadius + 1.5.dp.toPx(), center = loupeCenter, style = Stroke(width = 1.dp.toPx()))

            // 2. Candidate Score Floating Tooltip Badge (e.g., "10", "X", "9")
            if (candidateScoreText.isNotEmpty()) {
                val badgeColor = getShotBadgeColor(targetType, candidateScoreText)
                val badgeTextColor = getShotBadgeTextColor(targetType, candidateScoreText)

                val textResult = textMeasurer.measure(
                    text = " $candidateScoreText ",
                    style = TextStyle(color = badgeTextColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                )

                val badgeWidth = textResult.size.width.toFloat() + 20.dp.toPx()
                val badgeHeight = textResult.size.height.toFloat() + 10.dp.toPx()
                val badgeLeft = loupeCenter.x - badgeWidth / 2f
                val badgeTop = loupeCenter.y - loupeRadius - badgeHeight - 6.dp.toPx()

                // Badge background
                drawRoundRect(
                    color = badgeColor,
                    topLeft = Offset(badgeLeft, badgeTop),
                    size = Size(badgeWidth, badgeHeight),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )
                // Badge border
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(badgeLeft, badgeTop),
                    size = Size(badgeWidth, badgeHeight),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )

                // Badge Score Text
                drawText(
                    textLayoutResult = textResult,
                    topLeft = Offset(
                        badgeLeft + (badgeWidth - textResult.size.width) / 2f,
                        badgeTop + (badgeHeight - textResult.size.height) / 2f
                    )
                )
            }
        }
    }
}

internal fun DrawScope.draw10RingTarget(cx: Float, cy: Float, radius: Float) {
    drawTargetRing(cx, cy, radius * 1.00f, ColorWhite, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.90f, ColorWhite, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.80f, ColorBlack, isOutlineDark = false)
    drawTargetRing(cx, cy, radius * 0.70f, ColorBlack, isOutlineDark = false)
    drawTargetRing(cx, cy, radius * 0.60f, ColorBlue, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.50f, ColorBlue, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.40f, ColorRed, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.30f, ColorRed, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.20f, ColorGold, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.10f, ColorGold, isOutlineDark = true)

    drawCircle(
        color = Color.Black.copy(alpha = 0.5f),
        radius = radius * 0.05f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.dp.toPx())
    )

    val crossSize = 5.dp.toPx()
    drawLine(Color.Black, Offset(cx - crossSize, cy), Offset(cx + crossSize, cy), strokeWidth = 1.dp.toPx())
    drawLine(Color.Black, Offset(cx, cy - crossSize), Offset(cx, cy + crossSize), strokeWidth = 1.dp.toPx())
}

internal fun DrawScope.draw5RingTarget(cx: Float, cy: Float, radius: Float) {
    drawTargetRing(cx, cy, radius * 1.000f, ColorBlue, isOutlineDark = true)   // 6 ring (outer edge)
    drawTargetRing(cx, cy, radius * 0.800f, ColorRed, isOutlineDark = true)    // 7 ring
    drawTargetRing(cx, cy, radius * 0.600f, ColorRed, isOutlineDark = true)    // 8 ring
    drawTargetRing(cx, cy, radius * 0.400f, ColorGold, isOutlineDark = true)   // 9 ring
    drawTargetRing(cx, cy, radius * 0.200f, ColorGold, isOutlineDark = true)   // 10 ring

    drawCircle(
        color = Color.Black.copy(alpha = 0.5f),
        radius = radius * 0.100f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.dp.toPx())
    )

    val crossSize = 4.dp.toPx()
    drawLine(Color.Black, Offset(cx - crossSize, cy), Offset(cx + crossSize, cy), strokeWidth = 1.dp.toPx())
    drawLine(Color.Black, Offset(cx, cy - crossSize), Offset(cx, cy + crossSize), strokeWidth = 1.dp.toPx())
}

internal fun DrawScope.draw6RingTarget(cx: Float, cy: Float, radius: Float) {
    drawTargetRing(cx, cy, radius * 1.00f, ColorBlue, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.833f, ColorBlue, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.666f, ColorRed, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.500f, ColorRed, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.333f, ColorGold, isOutlineDark = true)
    drawTargetRing(cx, cy, radius * 0.166f, ColorGold, isOutlineDark = true)

    drawCircle(
        color = Color.Black.copy(alpha = 0.5f),
        radius = radius * 0.083f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.dp.toPx())
    )

    val crossSize = 4.dp.toPx()
    drawLine(Color.Black, Offset(cx - crossSize, cy), Offset(cx + crossSize, cy), strokeWidth = 1.dp.toPx())
    drawLine(Color.Black, Offset(cx, cy - crossSize), Offset(cx, cy + crossSize), strokeWidth = 1.dp.toPx())
}

internal fun DrawScope.drawFieldTarget(cx: Float, cy: Float, radius: Float) {
    drawTargetRing(cx, cy, radius * 1.00f, ColorBlack, isOutlineDark = false)
    drawTargetRing(cx, cy, radius * 0.80f, ColorBlack, isOutlineDark = false)
    drawTargetRing(cx, cy, radius * 0.60f, ColorBlack, isOutlineDark = false)
    drawTargetRing(cx, cy, radius * 0.40f, ColorBlack, isOutlineDark = false)
    drawTargetRing(cx, cy, radius * 0.20f, ColorGold, isOutlineDark = true)
    drawCircle(
        color = ColorGold,
        radius = radius * 0.10f,
        center = Offset(cx, cy)
    )
    drawCircle(
        color = Color.Black.copy(alpha = 0.6f),
        radius = radius * 0.10f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.dp.toPx())
    )

    val crossSize = 4.dp.toPx()
    drawLine(Color.Black, Offset(cx - crossSize, cy), Offset(cx + crossSize, cy), strokeWidth = 1.5.dp.toPx())
    drawLine(Color.Black, Offset(cx, cy - crossSize), Offset(cx, cy + crossSize), strokeWidth = 1.5.dp.toPx())
}

private fun DrawScope.drawTargetRing(
    cx: Float,
    cy: Float,
    radius: Float,
    fillColor: Color,
    isOutlineDark: Boolean
) {
    drawCircle(
        color = fillColor,
        radius = radius,
        center = Offset(cx, cy)
    )
    drawCircle(
        color = if (isOutlineDark) Color.Black.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.4f),
        radius = radius,
        center = Offset(cx, cy),
        style = Stroke(width = 1.dp.toPx())
    )
}

internal fun calculateScoreAndCoords(
    touchX: Float,
    touchY: Float,
    cx: Float,
    cy: Float,
    maxRadius: Float,
    targetType: TargetType,
    arrowsPerEnd: Int = 6,
    bowType: String = "RC",
    distance: String = "70m"
): Triple<Int, Float, Float> {
    var targetCx = cx
    var targetCy = cy
    var targetRadius = maxRadius

    if (targetType == TargetType.WA_3_SPOT) {
        if (arrowsPerEnd <= 3) {
            val spotRadius = maxRadius * 0.30f
            val dy = maxRadius * 0.64f
            val spots = listOf(
                Offset(cx, cy - dy),
                Offset(cx, cy),
                Offset(cx, cy + dy)
            )
            val closest = spots.minByOrNull { spot ->
                val dx = touchX - spot.x
                val dy = touchY - spot.y
                sqrt(dx * dx + dy * dy)
            } ?: Offset(cx, cy)

            targetCx = closest.x
            targetCy = closest.y
            targetRadius = spotRadius
        } else {
            val spotRadius = maxRadius * 0.26f
            val dx = maxRadius * 0.30f
            val dy = maxRadius * 0.60f
            val spots = listOf(
                Offset(cx - dx, cy - dy),
                Offset(cx - dx, cy),
                Offset(cx - dx, cy + dy),
                Offset(cx + dx, cy - dy),
                Offset(cx + dx, cy),
                Offset(cx + dx, cy + dy)
            )
            val closest = spots.minByOrNull { spot ->
                val diffX = touchX - spot.x
                val diffY = touchY - spot.y
                sqrt(diffX * diffX + diffY * diffY)
            } ?: Offset(cx, cy)

            targetCx = closest.x
            targetCy = closest.y
            targetRadius = spotRadius
        }
    }

    val dx = touchX - targetCx
    val dy = touchY - targetCy
    val euclideanDist = sqrt(dx * dx + dy * dy)
    val rRatio = euclideanDist / targetRadius

    val xRatio = (touchX - cx) / maxRadius
    val yRatio = (touchY - cy) / maxRadius

    val scoringRing = when (targetType) {
        TargetType.WA_10_RING -> {
            when {
                rRatio <= 0.05f -> 0
                rRatio <= 0.10f -> 1
                rRatio <= 0.20f -> 2
                rRatio <= 0.30f -> 3
                rRatio <= 0.40f -> 4
                rRatio <= 0.50f -> 5
                rRatio <= 0.60f -> 6
                rRatio <= 0.70f -> 7
                rRatio <= 0.80f -> 8
                rRatio <= 0.90f -> 9
                rRatio <= 1.00f -> 10
                else -> -1
            }
        }
        TargetType.WA_3_SPOT -> {
            // 5-Ring Target thresholds (20% per scoring ring):
            // 0: X (<=0.10), 1: 10 (<=0.20), 2: 9 (<=0.40), 3: 8 (<=0.60), 4: 7 (<=0.80), 5: 6 (<=1.00)
            when {
                rRatio <= 0.10f -> 0
                rRatio <= 0.20f -> 1
                rRatio <= 0.40f -> 2
                rRatio <= 0.60f -> 3
                rRatio <= 0.80f -> 4
                rRatio <= 1.00f -> 5
                else -> -1
            }
        }
        TargetType.WA_6_RING -> {
            // 6-Ring Target thresholds (16.6% per scoring ring):
            // 0: X (<=0.083), 1: 10 (<=0.166), 2: 9 (<=0.333), 3: 8 (<=0.500), 4: 7 (<=0.666), 5: 6 (<=0.833), 6: 5 (<=1.000)
            when {
                rRatio <= 0.083f -> 0
                rRatio <= 0.166f -> 1
                rRatio <= 0.333f -> 2
                rRatio <= 0.500f -> 3
                rRatio <= 0.666f -> 4
                rRatio <= 0.833f -> 5
                rRatio <= 1.000f -> 6
                else -> -1
            }
        }
        TargetType.WA_FIELD -> {
            when {
                rRatio <= 0.10f -> 0
                rRatio <= 0.20f -> 1
                rRatio <= 0.40f -> 2
                rRatio <= 0.60f -> 3
                rRatio <= 0.80f -> 4
                rRatio <= 1.00f -> 5
                else -> -1
            }
        }
    }

    return Triple(scoringRing, xRatio, yRatio)
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun TargetCanvasPreview() {
    val sampleShots = listOf(
        Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 0, xRatio = 0.02f, yRatio = -0.01f)
    )
    TargetCanvas(
        targetType = TargetType.WA_10_RING,
        arrowsPerEnd = 6,
        bowType = "RC",
        distance = "70m",
        shots = sampleShots,
        onShotAdded = { _, _, _ -> }
    )
}
