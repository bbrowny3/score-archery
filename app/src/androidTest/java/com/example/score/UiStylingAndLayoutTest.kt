package com.example.score

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.score.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertTrue

@RunWith(AndroidJUnit4::class)
class UiStylingAndLayoutTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val dao by lazy {
        AppDatabase.getInstance(
            InstrumentationRegistry.getInstrumentation().targetContext
        ).scoreDao()
    }

    @Before
    fun clearSessions() {
        runBlocking { dao.deleteAllSessions() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun ts15_01_majorHistoryAndCreateControlsAreVisibleAndInteractive() {
        composeTestRule.onNodeWithText("スコア記録").assertIsDisplayed()
        composeTestRule.onNodeWithText("+").assertIsDisplayed().performClick()

        composeTestRule.onNodeWithText("新規スコアカードの作成").assertIsDisplayed()
        composeTestRule.onNodeWithText("RC (リカーブ)").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("70m").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("スコアカード構成").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("3本").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("スコア記録を開始").assertIsDisplayed()
    }

    @Test
    fun ts15_01_createScreenPrimaryControlsFitEmulatorViewportAndStartScoring() {
        composeTestRule.onNodeWithText("+").performClick()
        val root = composeTestRule.onRoot().getBoundsInRoot()
        val startButton = composeTestRule.onNodeWithText("スコア記録を開始").getBoundsInRoot()
        assertTrue(startButton.left >= root.left)
        assertTrue(startButton.top >= root.top)
        assertTrue(startButton.right <= root.right)
        assertTrue(startButton.bottom <= root.bottom)

        composeTestRule.onNodeWithText("スコア記録を開始").performClick()
        composeTestRule.onNodeWithTag("scoring_target_canvas").assertIsDisplayed()
    }
}
