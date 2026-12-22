package com.example.score

import com.example.score.data.TargetType
import com.example.score.ui.components.calculateScoreAndCoords
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoringPolicyTest {

    @Test
    fun wa3Spot5RingTouchThresholdsMatchVisualRings() {
        // WA_3_SPOT 5-Ring thresholds (relative to spotRadius):
        // rRatio <= 0.10 -> X (scoringRing 0)
        // rRatio <= 0.20 -> 10 (scoringRing 1)
        // rRatio <= 0.40 -> 9 (scoringRing 2)
        // rRatio <= 0.60 -> 8 (scoringRing 3)
        // rRatio <= 0.80 -> 7 (scoringRing 4)
        // rRatio <= 1.00 -> 6 (scoringRing 5)

        val cx = 500f
        val cy = 500f
        val maxRadius = 200f
        val spotRadius = maxRadius * 0.30f // 60f

        // Touch at rRatio = 0.70 on the middle spot (center + 42px), visually inside 7-ring (0.60..0.80)
        val (ring7, _, _) = calculateScoreAndCoords(
            touchX = cx + spotRadius * 0.70f,
            touchY = cy,
            cx = cx,
            cy = cy,
            maxRadius = maxRadius,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )
        // Must return scoringRing = 4 (7 points)!
        assertEquals(4, ring7)

        // Touch at rRatio = 0.50 on middle spot (center + 30px), visually inside 8-ring
        val (ring8, _, _) = calculateScoreAndCoords(
            touchX = cx + spotRadius * 0.50f,
            touchY = cy,
            cx = cx,
            cy = cy,
            maxRadius = maxRadius,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )
        assertEquals(3, ring8)

        // Touch at rRatio = 0.90 on middle spot (center + 54px), visually inside 6-ring
        val (ring6, _, _) = calculateScoreAndCoords(
            touchX = cx + spotRadius * 0.90f,
            touchY = cy,
            cx = cx,
            cy = cy,
            maxRadius = maxRadius,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )
        assertEquals(5, ring6)
    }

    @Test
    fun wa10RingThresholdsMatchOfficialRules() {
        val cx = 500f
        val cy = 500f
        val radius = 200f

        // X ring (<= 0.05)
        val (ringX, _, _) = calculateScoreAndCoords(
            touchX = cx + radius * 0.03f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = radius,
            targetType = TargetType.WA_10_RING
        )
        assertEquals(0, ringX)

        // 10 ring (<= 0.10)
        val (ring10, _, _) = calculateScoreAndCoords(
            touchX = cx + radius * 0.08f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = radius,
            targetType = TargetType.WA_10_RING
        )
        assertEquals(1, ring10)
    }
}
