package com.example.score

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.score.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScoringAppUiTest {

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
    fun ts01_01_appLaunchShowsEmptyHistoryAndCreateRoundOptions() {
        composeTestRule.onNodeWithText("スコア記録").assertIsDisplayed()
        composeTestRule.onNodeWithText("条件に一致するスコアはありません").assertIsDisplayed()
        composeTestRule.onNodeWithText("+").performClick()
        composeTestRule.onNodeWithText("新規スコアカードの作成").assertIsDisplayed()
        composeTestRule.onNodeWithText("スコアカード構成").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("スコア記録を開始").assertIsDisplayed()
    }

    @Test
    fun ts01_03_roundCountInputCreatesExactlyTwoRoundsAndConfiguredEnds() {
        composeTestRule.onNodeWithText("+").performClick()
        composeTestRule.onNodeWithText("End数").performScrollTo().performTextReplacement("2")
        composeTestRule.onNodeWithText("ラウンド数").performScrollTo().performTextReplacement("2")
        composeTestRule.onNodeWithText("ラウンド 2 タイトル").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("スコア記録を開始").performClick()

        composeTestRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .any { item ->
                        item.roundsWithEnds.size == 2 &&
                            item.roundsWithEnds.all { it.endsWithShots.size == 2 }
                    }
            }
        }
        val saved = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().last() }
        assertEquals(2, saved.roundsWithEnds.size)
        assertEquals(listOf(2, 2), saved.roundsWithEnds.map { it.endsWithShots.size })
    }
}
