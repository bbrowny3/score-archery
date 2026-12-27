package com.example.score

import com.example.score.data.TargetType
import com.example.score.data.calculateScoreText
import com.example.score.data.calculateScoreValue
import com.example.score.ui.components.calculateScoreAndCoords
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoringPolicyTest {

    @Test
    fun wa3Spot5RingTouchThresholdsMatchVisualRings() {
        val cx = 500f
        val cy = 500f
        val maxRadius = 200f
        val spotRadius = maxRadius * 0.30f // 60f

        val (ring7, _, _) = calculateScoreAndCoords(
            touchX = cx + spotRadius * 0.70f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = maxRadius,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )
        assertEquals(4, ring7)

        val (ring8, _, _) = calculateScoreAndCoords(
            touchX = cx + spotRadius * 0.50f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = maxRadius,
            targetType = TargetType.WA_3_SPOT,
            arrowsPerEnd = 3
        )
        assertEquals(3, ring8)

        val (ring6, _, _) = calculateScoreAndCoords(
            touchX = cx + spotRadius * 0.90f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = maxRadius,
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

        val (ringX, _, _) = calculateScoreAndCoords(
            touchX = cx + radius * 0.03f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = radius,
            targetType = TargetType.WA_10_RING
        )
        assertEquals(0, ringX)

        val (ring10, _, _) = calculateScoreAndCoords(
            touchX = cx + radius * 0.08f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = radius,
            targetType = TargetType.WA_10_RING
        )
        assertEquals(1, ring10)
    }

    @Test
    fun ts06A_RC_70m_10Ring_FullCoverage() {
        // TS-06-A: RC / 70m / WA 10-Ring (X, 10..1, M)
        assertEquals("X", calculateScoreText(0, TargetType.WA_10_RING, "RC", "70m")) // X ring
        assertEquals("10", calculateScoreText(1, TargetType.WA_10_RING, "RC", "70m")) // Outer 10

        // Keypad button "10" on RC 70m passes ringIndex 1 (Outer 10 ring)
        val keypadTenButtonRingIndex = 1
        assertEquals("TS-06-A07: Keypad 10 button on RC 70m must produce '10'", "10", calculateScoreText(keypadTenButtonRingIndex, TargetType.WA_10_RING, "RC", "70m"))
    }

    @Test
    fun ts06B_RCBB_18m_3Spot_FullCoverage() {
        // TS-06-B: RC/BB / 18m / WA 3-Spot (10, 9..6, M, no X)
        // TS-06-B01: Target Canvas Inner 10 (ringIndex 0) on RC 18m must return "10", NOT "X"!
        assertEquals("TS-06-B01: RC 18m 3-Spot Inner 10 must return '10'", "10", calculateScoreText(0, TargetType.WA_3_SPOT, "RC", "18m"))

        // TS-06-B05: Keypad "10" button (ringIndex 0) on RC 18m must return "10", NOT "X"!
        assertEquals("TS-06-B05: RC 18m 3-Spot Keypad 10 must return '10'", "10", calculateScoreText(0, TargetType.WA_3_SPOT, "RC", "18m"))

        assertEquals("10", calculateScoreText(1, TargetType.WA_3_SPOT, "RC", "18m"))
        assertEquals("9", calculateScoreText(2, TargetType.WA_3_SPOT, "RC", "18m"))
        assertEquals("8", calculateScoreText(3, TargetType.WA_3_SPOT, "RC", "18m"))
        assertEquals("7", calculateScoreText(4, TargetType.WA_3_SPOT, "RC", "18m"))
        assertEquals("6", calculateScoreText(5, TargetType.WA_3_SPOT, "RC", "18m"))
        assertEquals("M", calculateScoreText(-1, TargetType.WA_3_SPOT, "RC", "18m"))
    }

    @Test
    fun ts06C_RCBB_18m_10Ring_FullCoverage() {
        // TS-06-C: RC/BB / 18m / WA 10-Ring (10, 9..1, M, no X)
        // TS-06-C01: Target Canvas Inner 10 (ringIndex 0) on BB 18m must return "10", NOT "X"!
        assertEquals("TS-06-C01: BB 18m 10-Ring Inner 10 must return '10'", "10", calculateScoreText(0, TargetType.WA_10_RING, "BB", "18m"))

        // TS-06-C05: Keypad "10" button (ringIndex 0) on BB 18m must return "10", NOT "X"!
        assertEquals("TS-06-C05: BB 18m 10-Ring Keypad 10 must return '10'", "10", calculateScoreText(0, TargetType.WA_10_RING, "BB", "18m"))

        assertEquals("10", calculateScoreText(1, TargetType.WA_10_RING, "BB", "18m"))
        assertEquals("9", calculateScoreText(2, TargetType.WA_10_RING, "BB", "18m"))
        assertEquals("M", calculateScoreText(-1, TargetType.WA_10_RING, "BB", "18m"))
    }

    @Test
    fun ts06D_CP_18m_3Spot_FullCoverage() {
        // TS-06-D: CP / 18m / WA 3-Spot (10, 9..6, M)
        assertEquals("10", calculateScoreText(0, TargetType.WA_3_SPOT, "CP", "18m"))
        assertEquals(10, calculateScoreValue(0, TargetType.WA_3_SPOT, "CP", "18m"))

        assertEquals("9", calculateScoreText(1, TargetType.WA_3_SPOT, "CP", "18m"))
        assertEquals(9, calculateScoreValue(1, TargetType.WA_3_SPOT, "CP", "18m"))

        assertEquals("9", calculateScoreText(2, TargetType.WA_3_SPOT, "CP", "18m"))
        assertEquals("6", calculateScoreText(5, TargetType.WA_3_SPOT, "CP", "18m"))
        assertEquals("M", calculateScoreText(-1, TargetType.WA_3_SPOT, "CP", "18m"))
    }

    @Test
    fun ts06E_CP_50m_6Ring_FullCoverage() {
        // TS-06-E: CP / 50m / WA 6-Ring (X, 10..6, M)
        assertEquals("X", calculateScoreText(0, TargetType.WA_6_RING, "CP", "50m"))
        assertEquals("10", calculateScoreText(1, TargetType.WA_6_RING, "CP", "50m"))
        assertEquals("9", calculateScoreText(2, TargetType.WA_6_RING, "CP", "50m"))
        assertEquals("7", calculateScoreText(4, TargetType.WA_6_RING, "CP", "50m"))
        assertEquals("6", calculateScoreText(5, TargetType.WA_6_RING, "CP", "50m"))
        assertEquals("M", calculateScoreText(-1, TargetType.WA_6_RING, "CP", "50m"))
    }

    @Test
    fun ts06F_BB_50m_10Ring_FullCoverage() {
        // TS-06-F: BB / 50m / WA 10-Ring (X, 10..1, M)
        assertEquals("X", calculateScoreText(0, TargetType.WA_10_RING, "BB", "50m"))
        assertEquals("10", calculateScoreText(1, TargetType.WA_10_RING, "BB", "50m"))
        assertEquals("1", calculateScoreText(10, TargetType.WA_10_RING, "BB", "50m"))
        assertEquals("M", calculateScoreText(-1, TargetType.WA_10_RING, "BB", "50m"))
    }

    @Test
    fun ts06G_BB_18m_10Ring_FullCoverage() {
        // TS-06-G: BB / 18m / WA 10-Ring (10, 9..1, M, no X)
        // TS-06-G01: Target Canvas Inner 10 (ringIndex 0) on BB 18m must return "10", NOT "X"!
        assertEquals("TS-06-G01: BB 18m 10-Ring Inner 10 must return '10'", "10", calculateScoreText(0, TargetType.WA_10_RING, "BB", "18m"))

        // TS-06-G05: Keypad "10" button (ringIndex 0) on BB 18m must return "10", NOT "X"!
        assertEquals("TS-06-G05: BB 18m 10-Ring Keypad 10 must return '10'", "10", calculateScoreText(0, TargetType.WA_10_RING, "BB", "18m"))

        assertEquals("10", calculateScoreText(1, TargetType.WA_10_RING, "BB", "18m"))
        assertEquals("M", calculateScoreText(-1, TargetType.WA_10_RING, "BB", "18m"))
    }

    @Test
    fun ts06H_RC_Field_FullCoverage() {
        // TS-06-H: RC / Field / WA Field (6..1, M)
        assertEquals("6", calculateScoreText(0, TargetType.WA_FIELD, "RC", "Field"))
        assertEquals("5", calculateScoreText(1, TargetType.WA_FIELD, "RC", "Field"))
        assertEquals("1", calculateScoreText(5, TargetType.WA_FIELD, "RC", "Field"))
        assertEquals("M", calculateScoreText(-1, TargetType.WA_FIELD, "RC", "Field"))
    }
}
