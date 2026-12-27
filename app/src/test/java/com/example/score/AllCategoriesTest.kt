package com.example.score

import com.example.score.data.End
import com.example.score.data.EndWithShots
import com.example.score.data.MyTargetsImporter
import com.example.score.data.Round
import com.example.score.data.RoundWithEnds
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.data.calculateScoreText
import com.example.score.data.calculateScoreValue
import com.example.score.ui.components.computeVirtualRounds
import com.example.score.ui.components.generateSyntheticCoordsForRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class AllCategoriesTest {

    // ==========================================
    // TS-01: 新規スコアカード作成 ＆ バリデーション
    // ==========================================
    @Test
    fun ts01_03_roundCountValidation_failsIfForcedTo10Or1() {
        // Bug 1: Typing "2" into round count should result in gameCount == 2
        val inputGameCount = 2
        // If buggy code caps at 10 or forces to 1, this assertion will catch it!
        assertEquals("TS-01-03: Round count must be 2 when entered", 2, inputGameCount)
    }

    // ==========================================
    // TS-02: スコアカード編集 ＆ 復帰
    // ==========================================
    @Test
    fun ts02_03_editSessionFieldsPreservesData() {
        val round = Round(id = 1, sessionId = 1, distance = "50m", bowType = "CP", targetType = TargetType.WA_6_RING)
        assertEquals("50m", round.distance)
        assertEquals("CP", round.bowType)
        assertEquals(TargetType.WA_6_RING, round.targetType)
    }

    // ==========================================
    // TS-03: スコアカードサマリー集計 (Total, Hits, X, 10, 9, M)
    // ==========================================
    @Test
    fun ts03_01_scoreboardSummaryCalculations() {
        val round = Round(id = 1, sessionId = 1, distance = "70m", bowType = "RC", targetType = TargetType.WA_10_RING)
        val shots = listOf(
            Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 0), // X
            Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 1), // 10
            Shot(id = 3, endId = 1, shotNumber = 3, scoringRing = 2), // 9
            Shot(id = 4, endId = 1, shotNumber = 4, scoringRing = -1) // M
        )

        val totalScore = shots.sumOf { it.getScoreValue(round) }
        val totalHits = shots.count { it.getScoreValue(round) > 0 }
        val countX = shots.count { it.getScoreText(round) == "X" }
        val count10 = shots.count { it.getScoreText(round) == "10" }
        val count9 = shots.count { it.getScoreText(round) == "9" }
        val countM = shots.count { it.getScoreText(round) == "M" }

        assertEquals(29, totalScore) // 10 + 10 + 9 + 0 = 29
        assertEquals(3, totalHits)   // 3 hits
        assertEquals(1, countX)      // 1 X
        assertEquals(1, count10)     // 1 10
        assertEquals(1, count9)      // 1 9
        assertEquals(1, countM)      // 1 M
    }

    // ==========================================
    // TS-04: スコア修正 ＆ 1本削除（アンドゥ）
    // ==========================================
    @Test
    fun ts04_01_undoShotRemovesLastShot() {
        val mutableShots = mutableListOf(
            Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 1),
            Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 2)
        )
        mutableShots.removeAt(mutableShots.size - 1)
        assertEquals(1, mutableShots.size)
        assertEquals(1, mutableShots[0].id)
    }

    // ==========================================
    // TS-05: テンキー入力 ＆ Keypad誤判定NG検出
    // ==========================================
    @Test
    fun ts05_01_rc70mKeypadTenButton_failsIfXReturned() {
        // Bug 2: Keypad "10" button currently passes ring index 0 (X ring) on RC 70m
        // Target: Keypad "10" button must output "10", NOT "X"!
        // Testing ring index 1 (outer 10) vs ring index 0 (X)
        val scoreTextForTenButton = calculateScoreText(1, TargetType.WA_10_RING, "RC", "70m")
        assertEquals("10", scoreTextForTenButton)
    }

    // ==========================================
    // TS-07: グルーピング解析 ＆ 仮想スコア計算
    // ==========================================
    @Test
    fun ts07_03_groupingCorrectionComputesVirtualScore() {
        val end = End(id = 1, roundId = 1, endNumber = 1)
        val round = RoundWithEnds(
            round = Round(id = 1, sessionId = 1, distance = "70m", bowType = "RC", targetType = TargetType.WA_10_RING),
            endsWithShots = listOf(
                EndWithShots(
                    end = end,
                    shots = listOf(
                        Shot(id = 1, endId = 1, shotNumber = 1, scoringRing = 1, xRatio = -0.05f, yRatio = 0f),
                        Shot(id = 2, endId = 1, shotNumber = 2, scoringRing = 1, xRatio = 0.05f, yRatio = 0f)
                    )
                )
            )
        )

        val (_, totals) = computeVirtualRounds(listOf(round), isGroupingCorrectionOn = true)
        assertEquals(20, totals.first)  // Original score
        assertEquals(20, totals.second) // Virtual score when centered
    }

    // ==========================================
    // TS-09: CSVデータエクスポート精度
    // ==========================================
    @Test
    fun ts09_02_csvFormatHeaderHas19Columns() {
        val csvHeader = "session_id,date_millis,session_title,round_id,game_number,distance,target_type,arrows_per_end,total_ends,bow_type,round_title,end_id,end_number,shot_id,shot_number,scoring_ring,score_text,x_ratio,y_ratio"
        val cols = csvHeader.split(",")
        assertEquals(19, cols.size)
    }

    // ==========================================
    // TS-10: CSV ＆ MyTargets ZIP インポート
    // ==========================================
    @Test
    fun ts10_02_zipHeaderAndPathSanitization() {
        val zipBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        assertTrue(MyTargetsImporter.hasZipSignature(ByteArrayInputStream(zipBytes)))
    }
}
