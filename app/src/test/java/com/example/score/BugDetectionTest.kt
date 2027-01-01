package com.example.score

import com.example.score.data.TargetType
import com.example.score.data.calculateScoreText
import org.junit.Assert.assertEquals
import org.junit.Test

class BugDetectionTest {

    @Test
    fun ts05_01_verifyBug2Fixed_rc70mKeypadTenButtonProducesTen() {
        // Keypad button "10" on RC 70m passes ringIndex 1 (Outer 10 ring).
        val ringIndexPassedByKeypadTenButton = 1

        val resultScoreText = calculateScoreText(
            scoringRing = ringIndexPassedByKeypadTenButton,
            targetType = TargetType.WA_10_RING,
            bowType = "RC",
            distance = "70m"
        )

        assertEquals("10", resultScoreText)
    }
}
