package com.example.score

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Bug1DetectionUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun verifyBug1Fixed_roundCountInputMaintainsEnteredNumber() {
        // 1. Open CreateRoundScreen
        composeTestRule.onNodeWithText("+").performClick()

        // 2. Replace Round Count text with "2"
        composeTestRule.onNodeWithText("ラウンド数").performTextReplacement("2")

        // 3. Assert that Round 2 title field appears (gameCount == 2)
        composeTestRule.onNodeWithText("ラウンド 2 タイトル").assertIsDisplayed()
    }
}
