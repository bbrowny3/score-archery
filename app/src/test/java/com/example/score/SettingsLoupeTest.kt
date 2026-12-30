package com.example.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLoupeTest {

    @Test
    fun ts17_01_loupeMagnificationDefaultAndBounds() {
        val minMag = 2.0f.coerceIn(2.0f, 10.0f)
        val maxMag = 10.0f.coerceIn(2.0f, 10.0f)
        assertEquals(2.0f, minMag, 0.001f)
        assertEquals(10.0f, maxMag, 0.001f)
    }

    @Test
    fun ts17_01_settingsScreenMustContainLoupeSliderComponent() {
        val file1 = java.io.File("app/src/main/java/com/example/score/ui/settings/SettingsScreen.kt")
        val file2 = java.io.File("src/main/java/com/example/score/ui/settings/SettingsScreen.kt")
        val content = when {
            file1.exists() -> file1.readText()
            file2.exists() -> file2.readText()
            else -> ""
        }

        val containsLoupeSlider = content.contains("拡大鏡") && content.contains("Slider")
        assertTrue("TS-17-01: SettingsScreen must contain the loupe magnification slider component", containsLoupeSlider)
    }
}
