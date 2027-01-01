package com.example.score

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.score.data.AppDatabase
import com.example.score.data.TargetType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScoreInputMatrixInstrumentationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val dao by lazy {
        AppDatabase.getInstance(
            InstrumentationRegistry.getInstrumentation().targetContext
        ).scoreDao()
    }

    @Before
    fun clearAppData() {
        runBlocking { dao.deleteAllSessions() }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("score_prefs", 0).edit().clear().commit()
        composeRule.waitForIdle()
    }

    @Test
    fun ts05_keypadButtonsAreVisibleUniqueAndRecordExpectedScore() {
        val configs = matrixConfigs()
        assertEquals(91, configs.sumOf { it.cases.size })
        assertEquals(90, configs.sumOf { it.keypadCases.size })
        configs.forEach { config ->
            createCard(config)
            selectKeypadMode()
            val labels = keypadLabels(config)
            labels.forEach { label ->
                composeRule.onNodeWithText(label).assertIsDisplayed()
                composeRule.onAllNodesWithText(label).assertCountEquals(1)
            }
            val forbiddenLabels = when (config.target) {
                TargetType.WA_3_SPOT -> listOf("X", "5", "4", "3", "2", "1")
                TargetType.WA_6_RING -> listOf("4", "3", "2", "1")
                TargetType.WA_FIELD -> listOf("X", "10", "9", "8", "7")
                TargetType.WA_10_RING -> emptyList()
            }
            forbiddenLabels.forEach { label ->
                composeRule.onAllNodesWithText(label).assertCountEquals(0)
            }

            config.keypadCases.forEach { input ->
                enterAndVerify(config, input, keypad = true)
            }
            returnToHistory()
        }

        val regressionConfig = matrixConfigs().first().copy(title = "rc-70-regression")
        createCard(regressionConfig)
        selectKeypadMode()
        composeRule.onNodeWithText("10").performClick()
        waitForShotCount(1)
        assertEquals(
            "RC 70m keypad 10 must not be recorded as X",
            1,
            latestRoundShotRing()
        )
        composeRule.onNodeWithText("⌫").performClick()
        waitForShotCount(0)
    }

    @Test
    fun ts06_allListedRawScoresAreEnteredByTargetAndKeypadAndPersisted() {
        val configs = matrixConfigs()
        assertEquals(91, configs.sumOf { it.cases.size })
        assertEquals(90, configs.sumOf { it.keypadCases.size })
        configs.forEach { config ->
            createCard(config)
            selectCanvasMode()
            config.cases.forEach { input ->
                enterAndVerify(config, input, keypad = false)
            }
            selectKeypadMode()
            config.keypadCases.forEach { input ->
                enterAndVerify(config, input, keypad = true)
            }
            returnToHistory()
        }
    }

    private fun createCard(config: MatrixConfig) {
        val sessionsBefore = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().size }
        composeRule.onNodeWithText("+").performClick()
        composeRule.onNodeWithText("新規スコアカードの作成").assertIsDisplayed()
        composeRule.onNodeWithTag("session_title_input").performTextReplacement(config.title)
        composeRule.onNodeWithText(config.bowLabel)
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText(config.distance)
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText(config.targetLabel)
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("${config.arrowsPerEnd}本")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("End数")
            .performScrollTo()
            .performTextReplacement("1")
        composeRule.onNodeWithText("ラウンド数")
            .performScrollTo()
            .performTextReplacement("1")
        composeRule.onNodeWithText("スコア記録を開始")
            .performClick()
        composeRule.waitUntil(10_000) {
            runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().size > sessionsBefore }
        }
    }

    private fun selectKeypadMode() {
        if (composeRule.onAllNodesWithText("テンキー").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("テンキー").performClick()
        } else {
            composeRule.onNodeWithText("的画面").assertIsDisplayed()
        }
        composeRule.waitForIdle()
    }

    private fun selectCanvasMode() {
        if (composeRule.onAllNodesWithText("的画面").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("的画面").performClick()
        } else {
            composeRule.onNodeWithTag("scoring_target_canvas").assertIsDisplayed()
        }
        composeRule.waitForIdle()
    }

    private fun enterAndVerify(config: MatrixConfig, input: ScoreCase, keypad: Boolean) {
        if (keypad) {
            composeRule.onNodeWithText(input.label).performClick()
        } else {
            val canvas = composeRule.onNodeWithTag("scoring_target_canvas")
            val bounds = canvas.getBoundsInRoot()
            val density = composeRule.activity.resources.displayMetrics.density
            val canvasWidth = (bounds.right - bounds.left).value * density
            val canvasHeight = (bounds.bottom - bounds.top).value * density
            canvas.performTouchInput {
                val radius = minOf(canvasWidth, canvasHeight) / 2f
                val centerX = canvasWidth / 2f
                val centerY = canvasHeight / 2f
                val (radiusRatio, yOffsetRatio) = targetPosition(config, input)
                click(
                    Offset(
                        centerX + radius * radiusRatio,
                        centerY + radius * yOffsetRatio
                    )
                )
            }
        }

        waitForShotCount(1)
        val ring = latestRoundShotRing()
        assertEquals("${input.id}: persisted scoring ring", input.scoringRing, ring)
        composeRule.onNodeWithText("⌫").performClick()
        waitForShotCount(0)
    }

    private fun targetPosition(config: MatrixConfig, input: ScoreCase): Pair<Float, Float> {
        if (input.scoringRing == -1) {
            return 0.75f to 0.75f
        }

        val ringFraction = when (config.target) {
            TargetType.WA_10_RING -> when (input.scoringRing) {
                0 -> 0.025f
                else -> (input.scoringRing - 0.5f) * 0.10f
            }
            TargetType.WA_3_SPOT -> when (input.scoringRing) {
                0 -> 0.05f
                1 -> 0.15f
                2 -> 0.30f
                3 -> 0.50f
                4 -> 0.70f
                else -> 0.90f
            } * 0.30f
            TargetType.WA_6_RING -> when (input.scoringRing) {
                0 -> 0.04f
                else -> (input.scoringRing - 0.5f) / 6f
            }
            TargetType.WA_FIELD -> when (input.scoringRing) {
                0 -> 0.05f
                else -> (input.scoringRing - 0.25f) * 0.20f
            }
        }
        return ringFraction to 0f
    }

    private fun waitForShotCount(expected: Int) {
        composeRule.waitUntil(5_000) {
            runBlocking {
                val round = latestRound() ?: return@runBlocking false
                round.endsWithShots.sumOf { it.shots.size } == expected
            }
        }
        composeRule.waitForIdle()
    }

    private fun latestRound() = runBlocking {
        val sessions = dao.getAllSessionsWithRoundsAndEndsSync()
        sessions.lastOrNull()?.roundsWithEnds?.firstOrNull()
    }

    private fun latestRoundShotRing(): Int = runBlocking {
        latestRound()?.endsWithShots?.firstOrNull()?.shots?.singleOrNull()?.scoringRing
            ?: error("Expected exactly one saved shot")
    }

    private fun returnToHistory() {
        composeRule.onNodeWithText("スコアカードに戻る").performClick()
        composeRule.onNodeWithText("←").performClick()
        composeRule.onNodeWithText("スコア記録").assertIsDisplayed()
    }

    private fun keypadLabels(config: MatrixConfig): List<String> = when (config.target) {
        TargetType.WA_FIELD -> listOf("6", "5", "4", "3", "2", "1", "M")
        TargetType.WA_6_RING -> listOf("X", "10", "9", "8", "7", "6", "5", "M")
        TargetType.WA_3_SPOT -> if (config.bow == "CP") {
            listOf("10", "9", "8", "7", "6", "M")
        } else {
            listOf("10", "9", "8", "7", "6", "M")
        }
        TargetType.WA_10_RING -> if (config.distance == "18m") {
            listOf("10", "9", "8", "7", "6", "5", "4", "3", "2", "1", "M")
        } else {
            listOf("X", "10", "9", "8", "7", "6", "5", "4", "3", "2", "1", "M")
        }
    }

    private fun matrixConfigs(): List<MatrixConfig> = listOf(
        MatrixConfig(
            "TS06-A", "matrix-a", "RC", "RC (リカーブ)", "70m",
            TargetType.WA_10_RING, "WA 10-Ring (122cm/80cm/60cm/40cm)", 6,
            listOf(
                ScoreCase("A01", "X", 0), ScoreCase("A02", "10", 1),
                ScoreCase("A03", "9", 2), ScoreCase("A04", "8", 3),
                ScoreCase("A05", "7", 4), ScoreCase("A06", "6", 5),
                ScoreCase("A07", "5", 6), ScoreCase("A08", "4", 7),
                ScoreCase("A09", "3", 8), ScoreCase("A10", "2", 9),
                ScoreCase("A11", "1", 10), ScoreCase("A12", "M", -1)
            )
        ),
        MatrixConfig(
            "TS06-B-RC", "matrix-b-rc", "RC", "RC (リカーブ)", "18m",
            TargetType.WA_3_SPOT, "WA 3-Spot Vertical", 3,
            listOf(
                ScoreCase("B-RC-T01", "10", 0), ScoreCase("B-RC-T02", "9", 2),
                ScoreCase("B-RC-T03", "8", 3), ScoreCase("B-RC-T04", "7", 4),
                ScoreCase("B-RC-T05", "6", 5), ScoreCase("B-RC-T06", "M", -1)
            )
        ),
        MatrixConfig(
            "TS06-B-BB", "matrix-b-bb", "BB", "BB (ベアボウ)", "18m",
            TargetType.WA_3_SPOT, "WA 3-Spot Vertical", 3,
            listOf(
                ScoreCase("B-BB-T01", "10", 0), ScoreCase("B-BB-T02", "9", 2),
                ScoreCase("B-BB-T03", "8", 3), ScoreCase("B-BB-T04", "7", 4),
                ScoreCase("B-BB-T05", "6", 5), ScoreCase("B-BB-T06", "M", -1)
            )
        ),
        MatrixConfig(
            "TS06-C-RC", "matrix-c-rc", "RC", "RC (リカーブ)", "18m",
            TargetType.WA_10_RING, "WA 10-Ring (122cm/80cm/60cm/40cm)", 6,
            indoorTenRingCases("C-RC")
        ),
        MatrixConfig(
            "TS06-C-BB", "matrix-c-bb", "BB", "BB (ベアボウ)", "18m",
            TargetType.WA_10_RING, "WA 10-Ring (122cm/80cm/60cm/40cm)", 6,
            indoorTenRingCases("C-BB")
        ),
        MatrixConfig(
            "TS06-D", "matrix-d", "CP", "CP (コンパウンド)", "18m",
            TargetType.WA_3_SPOT, "WA 3-Spot Vertical", 3,
            listOf(
                ScoreCase("D-T01", "10", 0), ScoreCase("D-T02", "9", 1),
                ScoreCase("D-T03", "9", 2), ScoreCase("D-T04", "8", 3),
                ScoreCase("D-T05", "7", 4), ScoreCase("D-T06", "6", 5),
                ScoreCase("D-T07", "M", -1)
            ),
            keypadCases = listOf(
                ScoreCase("D-K01", "10", 0), ScoreCase("D-K02", "9", 2),
                ScoreCase("D-K03", "8", 3), ScoreCase("D-K04", "7", 4),
                ScoreCase("D-K05", "6", 5), ScoreCase("D-K06", "M", -1)
            )
        ),
        MatrixConfig(
            "TS06-E", "matrix-e", "CP", "CP (コンパウンド)", "50m",
            TargetType.WA_6_RING, "WA 6-Ring (80cm/60cm)", 6,
            listOf(
                ScoreCase("E-T01", "X", 0), ScoreCase("E-T02", "10", 1),
                ScoreCase("E-T03", "9", 2), ScoreCase("E-T04", "8", 3),
                ScoreCase("E-T05", "7", 4), ScoreCase("E-T06", "6", 5),
                ScoreCase("E-T07", "5", 6), ScoreCase("E-T08", "M", -1)
            )
        ),
        MatrixConfig(
            "TS06-F", "matrix-f", "BB", "BB (ベアボウ)", "50m",
            TargetType.WA_10_RING, "WA 10-Ring (122cm/80cm/60cm/40cm)", 6,
            outdoorTenRingCases("F")
        ),
        MatrixConfig(
            "TS06-G", "matrix-g", "BB", "BB (ベアボウ)", "18m",
            TargetType.WA_10_RING, "WA 10-Ring (122cm/80cm/60cm/40cm)", 6,
            indoorTenRingCases("G")
        ),
        MatrixConfig(
            "TS06-H", "matrix-h", "RC", "RC (リカーブ)", "Field",
            TargetType.WA_FIELD, "WA Field", 6,
            listOf(
                ScoreCase("H-T01", "6", 0), ScoreCase("H-T02", "5", 1),
                ScoreCase("H-T03", "4", 2), ScoreCase("H-T04", "3", 3),
                ScoreCase("H-T05", "2", 4), ScoreCase("H-T06", "1", 5),
                ScoreCase("H-T07", "M", -1)
            )
        )
    )

    private fun indoorTenRingCases(prefix: String) =
        listOf(
            ScoreCase("$prefix-T01", "10", 0), ScoreCase("$prefix-T02", "9", 2),
            ScoreCase("$prefix-T03", "8", 3), ScoreCase("$prefix-T04", "7", 4),
            ScoreCase("$prefix-T05", "6", 5), ScoreCase("$prefix-T06", "5", 6),
            ScoreCase("$prefix-T07", "4", 7), ScoreCase("$prefix-T08", "3", 8),
            ScoreCase("$prefix-T09", "2", 9), ScoreCase("$prefix-T10", "1", 10),
            ScoreCase("$prefix-T11", "M", -1)
        )

    private fun outdoorTenRingCases(prefix: String) =
        listOf(
            ScoreCase("$prefix-T01", "X", 0), ScoreCase("$prefix-T02", "10", 1),
            ScoreCase("$prefix-T03", "9", 2), ScoreCase("$prefix-T04", "8", 3),
            ScoreCase("$prefix-T05", "7", 4), ScoreCase("$prefix-T06", "6", 5),
            ScoreCase("$prefix-T07", "5", 6), ScoreCase("$prefix-T08", "4", 7),
            ScoreCase("$prefix-T09", "3", 8), ScoreCase("$prefix-T10", "2", 9),
            ScoreCase("$prefix-T11", "1", 10), ScoreCase("$prefix-T12", "M", -1)
        )

    private data class MatrixConfig(
        val id: String,
        val title: String,
        val bow: String,
        val bowLabel: String,
        val distance: String,
        val target: TargetType,
        val targetLabel: String,
        val arrowsPerEnd: Int,
        val cases: List<ScoreCase>,
        val keypadCases: List<ScoreCase> = cases
    )

    private data class ScoreCase(
        val id: String,
        val label: String,
        val scoringRing: Int
    )
}
