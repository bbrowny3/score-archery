package com.example.score

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
class Bug1DetectionUiTest {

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
    fun roundCountInputIsUsedToCreateTwoPersistedRounds() {
        composeTestRule.onNodeWithText("+").performClick()
        composeTestRule.onNodeWithText("End数").performScrollTo().performTextReplacement("1")
        composeTestRule.onNodeWithText("ラウンド数").performScrollTo().performTextReplacement("2")
        composeTestRule.onNodeWithText("ラウンド 2 タイトル").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("スコア記録を開始").performClick()

        composeTestRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .any { it.roundsWithEnds.size == 2 }
            }
        }
        val savedSession = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().last() }
        assertEquals(2, savedSession.roundsWithEnds.size)
        assertEquals(1, savedSession.roundsWithEnds.first().endsWithShots.size)
        composeTestRule.onNodeWithTag("scoring_target_canvas").assertIsDisplayed()
    }
}
