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
class UiStylingAndLayoutTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun ts15_01_coreComponentsRenderCorrectlyWithDimens() {
        // 1. Verify HistoryScreen core components are displayed correctly
        composeTestRule.onNodeWithText("スコア記録").assertIsDisplayed()

        // 2. Navigate to CreateRoundScreen
        composeTestRule.onNodeWithText("+").performClick()

        // 3. Verify CreateRoundScreen styled components (cards, filter chips, start scoring button) are displayed correctly
        composeTestRule.onNodeWithText("新規スコアカードの作成").assertIsDisplayed()
        composeTestRule.onNodeWithText("スコアカード構成").assertIsDisplayed()
        composeTestRule.onNodeWithText("スコア記録を開始").assertIsDisplayed()
    }
}
