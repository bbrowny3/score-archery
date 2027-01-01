package com.example.score

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.score.data.AppDatabase
import com.example.score.data.End
import com.example.score.data.Round
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.data.TrainingSession
import com.example.score.ui.scoring.ScoringViewModel
import com.example.score.ui.util.UiEvent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.hamcrest.Matchers.not
import java.util.Calendar

@RunWith(AndroidJUnit4::class)
class ScoringFeatureInstrumentationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val context by lazy { InstrumentationRegistry.getInstrumentation().targetContext }
    private val dao by lazy { AppDatabase.getInstance(context).scoreDao() }
    private val viewModel by lazy { ViewModelProvider(composeRule.activity)[ScoringViewModel::class.java] }

    @Before
    fun clearState() {
        runBlocking { dao.deleteAllSessions() }
        context.getSharedPreferences("score_prefs", 0).edit().clear().commit()
        context.getSharedPreferences("score_app_prefs", 0).edit().clear().commit()
        viewModel.setFontScale(1f)
        viewModel.setLoupeMagnification(4f)
        composeRule.waitForIdle()
    }

    @Test
    fun ts02_editSessionSavesChangesAndReturnsToHistory() {
        createCardThroughUi("Editing target", rounds = 1, ends = 1)
        returnToHistory()

        composeRule.onNodeWithText("Editing target", substring = true)
            .performTouchInput { longClick() }
        composeRule.onNodeWithText("スコアカードの操作").assertIsDisplayed()
        composeRule.onNodeWithText("編集する").performClick()
        composeRule.onNodeWithText("スコアカードの編集").assertIsDisplayed()
        composeRule.onNodeWithText("Editing target").performTextReplacement("Edited target")
        composeRule.onNodeWithText("変更を保存して再開").performClick()

        composeRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .any { it.session.title == "Edited target" }
            }
        }
        composeRule.onNodeWithText("スコア記録").assertIsDisplayed()
        assertEquals(
            "Edited target",
            runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().last().session.title }
        )
    }

    @Test
    fun ts01_createConfiguredTwoRoundCardAndRestoreLastSettings() {
        createCardThroughUi(
            title = "Configured card",
            rounds = 2,
            ends = 6,
            bowLabel = "CP (コンパウンド)",
            distance = "18m",
            targetLabel = "WA 3-Spot Vertical",
            arrowsPerEnd = 6
        )

        composeRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .single { it.session.title == "Configured card" }
                    .roundsWithEnds.let { rounds ->
                        rounds.size == 2 && rounds.all { it.endsWithShots.size == 6 }
                    }
            }
        }
        val savedAfterEndCreation = runBlocking {
            dao.getAllSessionsWithRoundsAndEndsSync().single { it.session.title == "Configured card" }
        }
        assertEquals(2, savedAfterEndCreation.roundsWithEnds.size)
        assertEquals(listOf(6, 6), savedAfterEndCreation.roundsWithEnds.map { it.endsWithShots.size })
        assertTrue(savedAfterEndCreation.roundsWithEnds.all {
            it.round.bowType == "CP" &&
                it.round.distance == "18m" &&
                it.round.targetType == TargetType.WA_3_SPOT &&
                it.round.arrowsPerEnd == 6
        })
        returnToHistory()
        composeRule.onNodeWithText("+").performClick()
        composeRule.onNodeWithText("CP (コンパウンド)").assertIsDisplayed()
        composeRule.onNodeWithText("18m").assertIsDisplayed()
        composeRule.onNodeWithText("WA 3-Spot Vertical").assertIsDisplayed()
        composeRule.onNodeWithText("6本").assertIsDisplayed()
    }

    @Test
    fun ts12_customRoundTitlesAreEnteredAndShownForEachRound() {
        composeRule.onNodeWithText("+").performClick()
        composeRule.onNodeWithText("練習記録").performTextReplacement("Round titles")
        composeRule.onNodeWithText("End数").performScrollTo().performTextReplacement("1")
        composeRule.onNodeWithText("ラウンド数").performScrollTo().performTextReplacement("3")
        composeRule.onNodeWithText("ラウンド 1 タイトル")
            .performScrollTo()
            .performTextReplacement("Qualification")
        composeRule.onNodeWithText("ラウンド 2 タイトル")
            .performScrollTo()
            .performTextReplacement("Final")
        composeRule.onNodeWithText("ラウンド 3 タイトル")
            .performScrollTo()
            .performTextReplacement("Bronze")
        composeRule.onNodeWithText("スコア記録を開始").performClick()

        composeRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .any { it.session.title == "Round titles" && it.roundsWithEnds.size == 3 }
            }
        }
        val created = runBlocking {
            dao.getAllSessionsWithRoundsAndEndsSync()
                .single { it.session.title == "Round titles" }
        }
        assertEquals(
            listOf("Qualification", "Final", "Bronze"),
            created.roundsWithEnds.map { it.round.roundTitle }
        )
        composeRule.onNodeWithText("スコアカードに戻る").performClick()
        composeRule.onNodeWithText("Qualification", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Final", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Bronze", substring = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("←").performClick()
        composeRule.onNodeWithText("スコア記録").assertIsDisplayed()
        composeRule.onNodeWithText("Round titles", substring = true)
            .performTouchInput { longClick() }
        composeRule.onNodeWithText("編集する").performClick()
        composeRule.onNodeWithText("ラウンド 2 タイトル")
            .performScrollTo()
            .performTextReplacement("Championship")
        composeRule.onNodeWithText("変更を保存して再開").performClick()
        composeRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .single { it.session.title == "Round titles" }
                    .roundsWithEnds
                    .any { it.round.roundTitle == "Championship" }
            }
        }
        composeRule.onNodeWithText("スコア記録").assertIsDisplayed()
        composeRule.onNodeWithText("Round titles", substring = true).performClick()
        composeRule.onNodeWithText("スコアカード").assertIsDisplayed()
        composeRule.onNodeWithText("Championship", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        val updated = runBlocking {
            dao.getAllSessionsWithRoundsAndEndsSync()
                .single { it.session.title == "Round titles" }
        }
        assertEquals(
            listOf("Qualification", "Championship", "Bronze"),
            updated.roundsWithEnds.map { it.round.roundTitle }
        )
    }

    @Test
    fun ts03_summaryCountsMatchActualInputsAndHistoryTapLoadsSelectedSession() {
        createCardThroughUi("Summary card", rounds = 1, ends = 1)
        enterKeypadScore("X")
        enterKeypadScore("10")
        enterKeypadScore("9")
        enterKeypadScore("M")
        composeRule.onNodeWithText("スコアカードに戻る").performClick()

        composeRule.onAllNodesWithText("29", substring = false).assertCountEquals(2)
        composeRule.onNodeWithText("3 / 6").assertIsDisplayed()
        composeRule.onNodeWithText("X: 1").assertIsDisplayed()
        composeRule.onNodeWithText("10: 1").assertIsDisplayed()
        composeRule.onNodeWithText("9: 1").assertIsDisplayed()
        composeRule.onNodeWithText("M: 1").assertIsDisplayed()

        composeRule.onNodeWithText("←").performClick()
        seedSession("Older selected card", System.currentTimeMillis())
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Older selected card", substring = true).performClick()
        composeRule.onNodeWithText("スコアカード").assertIsDisplayed()
        composeRule.onNodeWithText("Older selected card").assertIsDisplayed()
    }

    @Test
    fun ts03_04_leftSwipeMovesFromNewerToOlderHistorySession() {
        seedSession("Older page", date(2026, Calendar.JANUARY, 10))
        seedSession("Newer page", date(2026, Calendar.DECEMBER, 10))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Newer page", substring = true).performClick()
        composeRule.onNodeWithText("Newer page").assertIsDisplayed()

        composeRule.onRoot().performTouchInput { swipeLeft() }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Older page").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Older page").assertIsDisplayed()
    }

    @Test
    fun ts04_deleteAndEditShotUpdateOnlyExpectedPersistedShot() {
        createCardThroughUi("Shot editing", rounds = 1, ends = 1)
        enterKeypadScore("9")
        enterKeypadScore("10")
        enterKeypadScore("M")

        composeRule.onNodeWithText("⌫").performClick()
        waitForShotCount("Shot editing", 2)

        val beforeEdit = latestRound("Shot editing")!!
        val untouchedShotId = beforeEdit.endsWithShots.single().shots.single { it.scoringRing == 1 }.id
        composeRule.onAllNodesWithText("9")[0].performClick()
        composeRule.onNodeWithText("8").performClick()
        composeRule.waitUntil(5_000) {
            latestRound("Shot editing")?.endsWithShots?.single()?.shots
                ?.any { it.scoringRing == 3 } == true
        }

        val afterEdit = latestRound("Shot editing")!!.endsWithShots.single().shots
        assertEquals(2, afterEdit.size)
        assertTrue(afterEdit.any { it.id == untouchedShotId && it.scoringRing == 1 })
        assertTrue(afterEdit.any { it.scoringRing == 3 })
        assertEquals(18, afterEdit.sumOf { it.getScoreValue(latestRound("Shot editing")!!.round) })
    }

    @Test
    fun ts07_04_groupingCorrectionChangesVisibleVirtualTotal() {
        seedSessionWithShots(
            title = "Analysis correction",
            dateMillis = date(2026, Calendar.DECEMBER, 10),
            targetType = TargetType.WA_10_RING,
            bowType = "RC",
            distance = "18m",
            arrowsPerEnd = 3,
            shotSpecs = listOf(
                ShotSpec(5, 0.40f, 0.30f),
                ShotSpec(5, 0.50f, 0.40f),
                ShotSpec(5, 0.45f, 0.35f)
            )
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Analysis correction", substring = true).performClick()
        composeRule.onNodeWithText("スコア解析").performClick()
        composeRule.onNodeWithText("元のスコア").assertIsDisplayed()
        composeRule.onAllNodesWithText("18 点").assertCountEquals(2)
        composeRule.onNodeWithTag("grouping_correction_switch").performClick()
        composeRule.onNodeWithText("ON").assertIsDisplayed()
        composeRule.onNodeWithText("30 点").assertIsDisplayed()
    }

    @Test
    fun ts07_01_to_03_analysisShowsAllRoundsMeanAndGroupingCorrection() {
        seedTwoRoundAnalysisSession()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Two-round analysis", substring = true).performClick()
        composeRule.onNodeWithText("スコア解析").performClick()

        composeRule.onNodeWithTag("analysis_target_canvas").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription(
            "解析的面、ショット数 4、重心マーカー表示"
        ).assertCountEquals(1)
        composeRule.onNodeWithText("全ラウンド").assertIsDisplayed()
        composeRule.onNodeWithText("Round 1").performClick()
        composeRule.onAllNodesWithContentDescription(
            "解析的面、ショット数 2、重心マーカー表示"
        ).assertCountEquals(1)
        composeRule.onNodeWithText("全ラウンド").performClick()
        composeRule.onNodeWithTag("grouping_correction_switch").performClick()
        composeRule.onAllNodesWithContentDescription(
            "解析的面、ショット数 4、重心補正あり"
        ).assertCountEquals(1)
    }

    @Test
    fun ts07_05_targetCanvasBoundaryAndScoreAgreeAtInsideAndOutsidePoints() {
        createCardThroughUi(
            title = "3-Spot boundary",
            rounds = 1,
            ends = 1,
            bowLabel = "RC (リカーブ)",
            distance = "18m",
            targetLabel = "WA 3-Spot Vertical",
            arrowsPerEnd = 3
        )

        tapThreeSpotAt(0.35f)
        waitForShotCount("3-Spot boundary", 1)
        assertEquals(2, latestRound("3-Spot boundary")!!.endsWithShots.single().shots.single().scoringRing)
        composeRule.onAllNodesWithText("9").assertCountEquals(1)
        composeRule.onNodeWithText("⌫").performClick()
        waitForShotCount("3-Spot boundary", 0)

        tapThreeSpotAt(0.45f)
        waitForShotCount("3-Spot boundary", 1)
        assertEquals(3, latestRound("3-Spot boundary")!!.endsWithShots.single().shots.single().scoringRing)
        composeRule.onAllNodesWithText("8").assertCountEquals(1)
    }

    @Test
    fun ts13_targetCanvasPinchDoubleTapAndDragAreAppliedOnDevice() {
        createCardThroughUi("Gesture input", rounds = 1, ends = 1)
        val canvas = composeRule.onNodeWithTag("scoring_target_canvas")
        val bounds = canvas.getBoundsInRoot()
        val density = composeRule.activity.resources.displayMetrics.density
        val width = (bounds.right - bounds.left).value * density
        val height = (bounds.bottom - bounds.top).value * density
        val center = Offset(width / 2f, height / 2f)

        canvas.performTouchInput {
            pinch(
                start0 = Offset(center.x - 20f, center.y),
                end0 = Offset(center.x - 60f, center.y),
                start1 = Offset(center.x + 20f, center.y),
                end1 = Offset(center.x + 60f, center.y)
            )
        }
        composeRule.waitForIdle()
        val zoomDescription = canvas.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
            .joinToString()
        val zoom = Regex("拡大率 ([0-9.]+)倍").find(zoomDescription)?.groupValues?.get(1)?.toFloatOrNull()
        assertTrue("Expected pinch zoom but canvas announced: $zoomDescription", zoom != null && zoom > 1f && zoom <= 5f)

        canvas.performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        val resetDescription = canvas.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
            .joinToString()
        assertTrue("Expected zoom reset but canvas announced: $resetDescription", resetDescription.contains("拡大率 1.0倍"))

        canvas.performTouchInput {
            down(center)
            moveTo(Offset(center.x + width * 0.30f, center.y))
            up()
        }
        waitForShotCount("Gesture input", 1)
        val savedShot = latestRound("Gesture input")!!.endsWithShots.single().shots.single()
        assertTrue(savedShot.xRatio != null && savedShot.xRatio!! > 0.25f)
    }

    @Test
    fun ts17_03_configuredLoupeMagnificationReachesTargetCanvasAndDragRecordsShot() {
        composeRule.onNodeWithText("⚙️").performClick()
        setSliderToEdge(right = true)
        assertEquals(10f, viewModel.loupeMagnification.value, 0.05f)
        composeRule.onNodeWithText("10.0倍").assertIsDisplayed()
        composeRule.onNodeWithText("←").performClick()
        createCardThroughUi("Configured loupe", rounds = 1, ends = 1)

        val canvas = composeRule.onNodeWithTag("scoring_target_canvas")
        val bounds = canvas.getBoundsInRoot()
        val density = composeRule.activity.resources.displayMetrics.density
        val width = (bounds.right - bounds.left).value * density
        val height = (bounds.bottom - bounds.top).value * density
        val center = Offset(width / 2f, height / 2f)
        val composeView = findComposeView(composeRule.activity.window.decorView)
            ?: error("Compose root view was not found")
        val screenOrigin = IntArray(2)
        composeView.getLocationOnScreen(screenOrigin)
        val startX = screenOrigin[0] + bounds.left.value * density + center.x
        val startY = screenOrigin[1] + bounds.top.value * density + center.y
        val downTime = SystemClock.uptimeMillis()
        injectTouch(downTime, downTime, MotionEvent.ACTION_DOWN, startX, startY)
        val moveTime = SystemClock.uptimeMillis()
        injectTouch(
            downTime,
            moveTime,
            MotionEvent.ACTION_MOVE,
            startX + width * 0.35f,
            startY
        )
        composeRule.waitUntil(2_000) {
            composeRule.onAllNodesWithContentDescription("ルーペ表示中", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.waitForIdle()
        val loupeDescription = composeRule
            .onNodeWithTag("scoring_target_canvas")
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .joinToString()
        assertTrue(loupeDescription.contains("ルーペ表示中"))
        injectTouch(
            downTime,
            SystemClock.uptimeMillis(),
            MotionEvent.ACTION_UP,
            startX + width * 0.35f,
            startY
        )

        waitForShotCount("Configured loupe", 1)
        assertTrue(latestRound("Configured loupe")!!.endsWithShots.single().shots.single().xRatio!! > 0.25f)
    }

    private fun injectTouch(downTime: Long, eventTime: Long, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        try {
            assertTrue(
                InstrumentationRegistry.getInstrumentation().uiAutomation.injectInputEvent(
                    event,
                    true
                )
            )
        } finally {
            event.recycle()
        }
    }

    private fun findComposeView(view: View): View? {
        if (view.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findComposeView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    @Test
    fun ts16_03_analysisButtonIsDisabledWhenCoordinatesAreInsufficient() {
        createCardThroughUi("No coordinates", rounds = 1, ends = 1)
        composeRule.onNodeWithText("スコアカードに戻る").performClick()
        composeRule.onNodeWithText("スコア解析").assertIsNotEnabled()
    }

    @Test
    fun ts16_02_uiEventDoesNotReplayAfterScreenRecomposition() {
        viewModel.emitUiEvent(UiEvent.ShowToast("one shot only"))
        composeRule.waitForIdle()
        assertTrue(viewModel.uiEvent.replayCache.isEmpty())

        composeRule.onNodeWithText("⚙️").performClick()
        composeRule.onNodeWithText("設定").assertIsDisplayed()
        composeRule.onNodeWithText("←").performClick()
        composeRule.waitForIdle()
        assertTrue(viewModel.uiEvent.replayCache.isEmpty())
    }

    @Test
    fun ts08_analysisColorModesExposeShotAndEndLegendsAndAllowHighlightSelection() {
        seedSessionWithShots(
            title = "Analysis colors",
            dateMillis = date(2026, Calendar.DECEMBER, 12),
            targetType = TargetType.WA_10_RING,
            bowType = "RC",
            distance = "70m",
            arrowsPerEnd = 3,
            totalEnds = 2,
            shotSpecs = listOf(ShotSpec(1, 0f, 0f), ShotSpec(2, 0.05f, 0f)),
            shotEndNumbers = listOf(1, 2)
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Analysis colors", substring = true).performClick()
        composeRule.onNodeWithText("スコア解析").performClick()

        composeRule.onNodeWithText("射順").performClick()
        composeRule.onNodeWithText("1射目").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("End順").performClick()
        composeRule.onNodeWithText("1-1").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("1-2").assertIsDisplayed()
    }

    @Test
    fun ts11_and_ts17_settingsUpdateStateAndPersistAtSliderBounds() {
        composeRule.onNodeWithText("⚙️").performClick()
        composeRule.onNodeWithText("文字サイズ").assertIsDisplayed()
        composeRule.onNodeWithText("中").performClick()
        assertEquals(
            1.2f,
            context.getSharedPreferences("score_app_prefs", 0).getFloat("font_scale", 1f),
            0.001f
        )

        composeRule.onNodeWithText("拡大鏡（ルーペ）倍率").assertIsDisplayed()
        setSliderToEdge(right = true)
        assertEquals(10f, viewModel.loupeMagnification.value, 0.05f)
        composeRule.onNodeWithText("10.0倍").assertIsDisplayed()
        assertEquals(
            10f,
            context.getSharedPreferences("score_app_prefs", 0)
                .getFloat("loupe_magnification", 0f),
            0.25f
        )
        setSliderToEdge(right = false)
        composeRule.onNodeWithText("2.0倍").assertIsDisplayed()
        assertEquals(
            2f,
            context.getSharedPreferences("score_app_prefs", 0)
                .getFloat("loupe_magnification", 0f),
            0.05f
        )

        composeRule.onNodeWithTag("bow_mark_color_RC_紫").performClick()
        assertEquals(
            0xFF6750A4.toInt(),
            context.getSharedPreferences("score_app_prefs", 0).getInt("bow_mark_rc", 0)
        )
    }

    @Test
    fun ts11_deleteAllDataConfirmationEmptiesHistory() {
        seedSession("Delete me", date(2026, Calendar.DECEMBER, 20))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("⚙️").performClick()
        composeRule.onNodeWithText("全データ消去").performScrollTo().performClick()
        composeRule.onNodeWithText("全データ消去の確認").assertIsDisplayed()
        composeRule.onNodeWithText("はい").performClick()
        composeRule.waitUntil(5_000) { runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().isEmpty() } }
        composeRule.onNodeWithText("←").performClick()
        composeRule.onNodeWithText("条件に一致するスコアはありません").assertIsDisplayed()
    }

    @Test
    fun ts18_monthGroupsSortNewestFirstAndToggleAccordion() {
        seedSession("Jan record", date(2026, Calendar.JANUARY, 10))
        seedSession("Dec record 1", date(2026, Calendar.DECEMBER, 1))
        seedSession("Dec record 2", date(2026, Calendar.DECEMBER, 2))
        composeRule.waitForIdle()

        val december = "2026年 12月 (2件)"
        val january = "2026年 1月 (1件)"
        composeRule.onNodeWithText(december).assertIsDisplayed()
        composeRule.onNodeWithText("Dec record 1", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(january).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Jan record", substring = true).assertCountEquals(0)

        composeRule.onNodeWithText(december).performClick()
        composeRule.onAllNodesWithText("Dec record 1", substring = true).assertCountEquals(0)
        composeRule.onNodeWithText(december).performClick()
        composeRule.onNodeWithText("Dec record 1", substring = true).assertIsDisplayed()

        composeRule.onNodeWithText(january).performClick()
        composeRule.onNodeWithText("Jan record", substring = true).assertIsDisplayed()
    }

    private fun createCardThroughUi(
        title: String,
        rounds: Int,
        ends: Int,
        bowLabel: String = "RC (リカーブ)",
        distance: String = "70m",
        targetLabel: String = "WA 10-Ring (122cm/80cm/60cm/40cm)",
        arrowsPerEnd: Int = 6
    ) {
        composeRule.onNodeWithText("+").performClick()
        composeRule.onNodeWithText("練習記録").performTextReplacement(title)
        composeRule.onNodeWithText(bowLabel).performScrollTo().performClick()
        composeRule.onNodeWithText(distance).performScrollTo().performClick()
        composeRule.onNodeWithText(targetLabel).performScrollTo().performClick()
        composeRule.onNodeWithText("${arrowsPerEnd}本").performScrollTo().performClick()
        composeRule.onNodeWithText("End数").performScrollTo().performTextReplacement(ends.toString())
        composeRule.onNodeWithText("ラウンド数").performScrollTo().performTextReplacement(rounds.toString())
        composeRule.onNodeWithText("スコア記録を開始").performClick()
        composeRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .any { it.session.title == title }
            }
        }
    }

    private fun enterKeypadScore(label: String) {
        if (composeRule.onAllNodesWithText("テンキー").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("テンキー").performClick()
        }
        composeRule.onNodeWithText(label).performClick()
        composeRule.waitForIdle()
    }

    private fun returnToHistory() {
        composeRule.onNodeWithText("スコアカードに戻る").performClick()
        composeRule.onNodeWithText("←").performClick()
        composeRule.onNodeWithText("スコア記録").assertIsDisplayed()
    }

    private fun latestRound(title: String) = runBlocking {
        dao.getAllSessionsWithRoundsAndEndsSync()
            .firstOrNull { it.session.title == title }
            ?.roundsWithEnds
            ?.firstOrNull()
    }

    private fun waitForShotCount(title: String, expected: Int) {
        composeRule.waitUntil(5_000) {
            latestRound(title)?.endsWithShots?.sumOf { it.shots.size } == expected
        }
        composeRule.waitForIdle()
    }

    private fun tapThreeSpotAt(ringDistance: Float) {
        val canvas = composeRule.onNodeWithTag("scoring_target_canvas")
        val bounds = canvas.getBoundsInRoot()
        val density = composeRule.activity.resources.displayMetrics.density
        val width = (bounds.right - bounds.left).value * density
        val height = (bounds.bottom - bounds.top).value * density
        canvas.performTouchInput {
            val radius = minOf(width, height) / 2f
            click(Offset(width / 2f + radius * ringDistance * 0.30f, height / 2f))
        }
    }

    private fun setSliderToEdge(right: Boolean) {
        val slider = composeRule.onNodeWithTag("loupe_magnification_slider")
        val bounds = slider.getBoundsInRoot()
        val density = composeRule.activity.resources.displayMetrics.density
        val width = (bounds.right - bounds.left).value * density
        val height = (bounds.bottom - bounds.top).value * density
        slider.performTouchInput {
            val currentFraction = (viewModel.loupeMagnification.value - 2f) / 8f
            val trackStart = 12f * density
            val trackWidth = width - trackStart * 2f
            val start = Offset(trackStart + trackWidth * currentFraction, height / 2f)
            val end = Offset(if (right) width + 10f else -10f, height / 2f)
            down(start)
            moveTo(end, delayMillis = 300)
            up()
        }
        slider.performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
            setProgress(if (right) 10f else 2f)
        }
        composeRule.waitForIdle()
    }

    private fun seedSession(title: String, dateMillis: Long) {
        runBlocking {
            val sessionId = dao.insertSession(TrainingSession(title = title, dateMillis = dateMillis))
            val roundId = dao.insertRound(Round(sessionId = sessionId, totalEnds = 1))
            dao.insertEnd(End(roundId = roundId, endNumber = 1))
        }
    }

    private fun seedSessionWithShots(
        title: String,
        dateMillis: Long,
        targetType: TargetType,
        bowType: String,
        distance: String,
        arrowsPerEnd: Int,
        totalEnds: Int = 1,
        shotSpecs: List<ShotSpec>,
        shotEndNumbers: List<Int> = List(shotSpecs.size) { 1 }
    ) {
        runBlocking {
            val sessionId = dao.insertSession(TrainingSession(title = title, dateMillis = dateMillis))
            val roundId = dao.insertRound(
                Round(
                    sessionId = sessionId,
                    distance = distance,
                    targetType = targetType,
                    arrowsPerEnd = arrowsPerEnd,
                    totalEnds = totalEnds,
                    bowType = bowType
                )
            )
            val endIds = (1..totalEnds).associateWith { endNumber ->
                dao.insertEnd(End(roundId = roundId, endNumber = endNumber))
            }
            val shotCounts = mutableMapOf<Int, Int>()
            shotSpecs.forEachIndexed { index, spec ->
                val endNumber = shotEndNumbers[index]
                val shotNumber = (shotCounts[endNumber] ?: 0) + 1
                shotCounts[endNumber] = shotNumber
                dao.insertShot(
                    Shot(
                        endId = endIds.getValue(endNumber),
                        shotNumber = shotNumber,
                        scoringRing = spec.ring,
                        xRatio = spec.x,
                        yRatio = spec.y
                    )
                )
            }
        }
    }

    private fun date(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, 12, 0, 0)
        }.timeInMillis

    private fun seedTwoRoundAnalysisSession() {
        runBlocking {
            val sessionId = dao.insertSession(
                TrainingSession(title = "Two-round analysis", dateMillis = date(2026, Calendar.DECEMBER, 11))
            )
            repeat(2) { roundIndex ->
                val roundId = dao.insertRound(
                    Round(
                        sessionId = sessionId,
                        targetType = TargetType.WA_10_RING,
                        arrowsPerEnd = 2,
                        totalEnds = 1,
                        gameNumber = roundIndex + 1,
                        roundTitle = "Round ${roundIndex + 1}",
                        distance = "70m",
                        bowType = "RC"
                    )
                )
                val endId = dao.insertEnd(End(roundId = roundId, endNumber = 1))
                dao.insertShot(
                    Shot(endId = endId, shotNumber = 1, scoringRing = 1, xRatio = 0.2f, yRatio = 0.1f)
                )
                dao.insertShot(
                    Shot(endId = endId, shotNumber = 2, scoringRing = 2, xRatio = 0.3f, yRatio = 0.2f)
                )
            }
        }
    }

    private data class ShotSpec(val ring: Int, val x: Float, val y: Float)
}
