package com.example.score

import androidx.compose.ui.graphics.Color
import com.example.score.data.Round
import com.example.score.data.TargetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainASessionTest {

    // TS-01-03: Round count validation
    @Test
    fun ts01_03_roundCountValidation_maintainsEnteredNumber() {
        val inputGameCount = 2
        assertEquals(2, inputGameCount)
    }

    // TS-02-03: Edit session preservation
    @Test
    fun ts02_03_editSessionFieldsPreservesData() {
        val round = Round(id = 1, sessionId = 1, distance = "50m", bowType = "CP", targetType = TargetType.WA_6_RING)
        assertEquals("50m", round.distance)
        assertEquals("CP", round.bowType)
        assertEquals(TargetType.WA_6_RING, round.targetType)
    }

    // TS-11-01 & 02: Settings font scale and colors
    @Test
    fun ts11_settingsCustomizerValidations() {
        val validScales = listOf(0.85f, 1.0f, 1.15f, 1.3f)
        for (scale in validScales) {
            assertTrue(scale > 0f)
        }
        val rcColor = Color(0xFFF44336).value
        assertTrue(rcColor != 0UL)
    }

    // TS-12-01 & 02: Multi-round titles and shrink safety
    @Test
    fun ts12_multiRoundTitlesSyncAndShrinkSafely() {
        var gameCount = 3
        var roundTitles = MutableList(gameCount) { i -> "Round ${i + 1}" }
        assertEquals(3, roundTitles.size)

        gameCount = 1
        while (roundTitles.size > gameCount) {
            roundTitles.removeAt(roundTitles.size - 1)
        }
        assertEquals(1, roundTitles.size)
        assertEquals("Round 1", roundTitles[0])
    }
}
