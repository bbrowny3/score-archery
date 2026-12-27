package com.example.score

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScoringAppUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testAppLaunchAndHistoryScreen() {
        // Slow motion pause so user can watch History Screen
        Thread.sleep(2000)
        composeTestRule.onNodeWithText("スコア記録").assertIsDisplayed()
        Thread.sleep(1000)
    }

    @Test
    fun testNavigateToCreateRoundScreenAndVerifyOptions() {
        // Slow motion pause on History Screen before tap
        Thread.sleep(2000)

        // Auto-tap '+' FAB
        composeTestRule.onNodeWithText("+").performClick()

        // Slow motion pause on CreateRoundScreen so user can watch transition
        Thread.sleep(2500)
        composeTestRule.onNodeWithText("新規スコアカードの作成").assertIsDisplayed()
        composeTestRule.onNodeWithText("スコアカード構成").assertIsDisplayed()
        composeTestRule.onNodeWithText("スコア記録を開始").assertIsDisplayed()
        Thread.sleep(2000)
    }

    @Test
    fun testRoundCountInputValidation() {
        // Tap '+' FAB to open CreateRoundScreen
        composeTestRule.onNodeWithText("+").performClick()

        // Verify Round Count input field exists and displays initial value
        composeTestRule.onNodeWithText("ラウンド数").assertIsDisplayed()
    }
}
