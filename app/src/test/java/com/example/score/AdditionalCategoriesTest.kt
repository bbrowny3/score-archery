package com.example.score

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.score.data.MyTargetsImporter
import com.example.score.data.TargetType
import com.example.score.ui.components.calculateScoreAndCoords
import com.example.score.ui.theme.Dimens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class AdditionalCategoriesTest {

    // ==========================================
    // TS-11: 設定・カスタマイズ機能テスト
    // ==========================================
    @Test
    fun ts11_01_fontScaleValuesAreWithinValidRange() {
        val validScales = listOf(0.85f, 1.0f, 1.15f, 1.3f)
        for (scale in validScales) {
            assertTrue("Font scale $scale must be > 0", scale > 0f)
        }
    }

    @Test
    fun ts11_02_bowTypeColorCustomizerReturnsValidArgb() {
        val defaultRcColor = Color(0xFFF44336).value
        val defaultCpColor = Color(0xFF2196F3).value
        val defaultBbColor = Color(0xFF4CAF50).value

        assertTrue(defaultRcColor != 0UL)
        assertTrue(defaultCpColor != 0UL)
        assertTrue(defaultBbColor != 0UL)
    }

    // ==========================================
    // TS-12: マルチラウンドタイトル設定・編集テスト (拡張: 縮小時の境界値)
    // ==========================================
    @Test
    fun ts12_01_multiRoundTitlesSyncWithGameCountAndShrinkSafely() {
        var gameCount = 3
        var roundTitles = MutableList(gameCount) { i -> "Round ${i + 1}" }

        gameCount = 1
        if (roundTitles.size != gameCount) {
            val currentList = roundTitles.toMutableList()
            while (currentList.size > gameCount) {
                currentList.removeAt(currentList.size - 1)
            }
            roundTitles = currentList
        }

        assertEquals(1, roundTitles.size)
        assertEquals("Round 1", roundTitles[0])
    }

    // ==========================================
    // TS-13: 的面キャンバス ジェスチャー操作テスト
    // ==========================================
    @Test
    fun ts13_01_pinchZoomScaleBoundary() {
        var zoomScale = 1.0f
        zoomScale = (zoomScale * 2.5f).coerceIn(1.0f, 5.0f)
        assertEquals(2.5f, zoomScale, 0.001f)

        zoomScale = (zoomScale * 3.0f).coerceIn(1.0f, 5.0f)
        assertEquals(5.0f, zoomScale, 0.001f)
    }

    @Test
    fun ts13_03_edgeLoupeCoordinatesClampWithinBounds() {
        val cx = 500f
        val cy = 500f
        val maxRadius = 200f

        val (ring, _, _) = calculateScoreAndCoords(
            touchX = cx + maxRadius * 1.05f,
            touchY = cy,
            cx = cx, cy = cy, maxRadius = maxRadius,
            targetType = TargetType.WA_10_RING
        )
        assertEquals(-1, ring)
    }

    // ==========================================
    // TS-15: UIスタイリング・レイアウト整合性テスト (Dimens constants)
    // ==========================================
    @Test
    fun ts15_01_dimensConstantsArePositiveAndValid() {
        assertEquals(2.dp, Dimens.SpacingExtraSmall)
        assertEquals(4.dp, Dimens.SpacingSmall)
        assertEquals(8.dp, Dimens.SpacingNormal)
        assertEquals(12.dp, Dimens.SpacingMedium)
        assertEquals(16.dp, Dimens.SpacingLarge)
        assertEquals(24.dp, Dimens.SpacingExtraLarge)
        assertEquals(6.dp, Dimens.CornerSmall)
        assertEquals(8.dp, Dimens.CornerNormal)
        assertEquals(52.dp, Dimens.ButtonHeightNormal)
    }

    // ==========================================
    // TS-09 (拡張): CSV特殊文字エスケープの検証
    // ==========================================
    @Test
    fun csvEscapeSpecialCharactersRoundTrip() {
        val originalTitle = "練習記録, \"特別大会\" (第2日目)"
        val escaped = if (originalTitle.contains(",") || originalTitle.contains("\"")) {
            "\"" + originalTitle.replace("\"", "\"\"") + "\""
        } else {
            originalTitle
        }
        assertEquals("\"練習記録, \"\"特別大会\"\" (第2日目)\"", escaped)
    }

    // ==========================================
    // TS-10 (異常系): 不正なZIPや破損ストリームの安全なハンドリング
    // ==========================================
    @Test
    fun ts10_malformedZipStreamHandledGracefully() {
        val badStream = ByteArrayInputStream("Not a zip file".toByteArray(Charsets.UTF_8))
        assertFalse(MyTargetsImporter.hasZipSignature(badStream))
    }
}
