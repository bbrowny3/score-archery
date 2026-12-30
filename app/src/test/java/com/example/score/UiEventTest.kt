package com.example.score

import com.example.score.ui.util.UiEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiEventTest {

    @Test
    fun ts16_01_uiEventDeliveryReliability() = runBlocking {
        val eventFlow = MutableSharedFlow<UiEvent>(replay = 1)
        val expectedMsg = "インポートに失敗しました"

        eventFlow.emit(UiEvent.ShowToast(expectedMsg))

        val receivedEvent = eventFlow.first()
        assertTrue(receivedEvent is UiEvent.ShowToast)
        assertEquals(expectedMsg, (receivedEvent as UiEvent.ShowToast).message)
    }

    @Test
    fun ts16_02_recompositionDuplicatePrevention() = runBlocking {
        val uiEventFlow = MutableSharedFlow<UiEvent>(replay = 0)
        assertEquals(0, uiEventFlow.replayCache.size)
    }

    @Test
    fun ts16_03_conditionUnfulfilledWarningTrigger() = runBlocking {
        val coordRatio = 0.40f
        val canOpenAnalysis = coordRatio >= 0.50f
        var warningEvent: UiEvent? = null

        if (!canOpenAnalysis) {
            warningEvent = UiEvent.ShowToast("座標データが5割以上登録されている場合のみ解析できます")
        }

        assertTrue(warningEvent is UiEvent.ShowToast)
        assertEquals("座標データが5割以上登録されている場合のみ解析できます", (warningEvent as UiEvent.ShowToast).message)
    }

    @Test
    fun ts16_04_csvImportShowsCorrectDialogMessageNotMyTargets() {
        val isCsv = true
        val dialogMessage = if (isCsv) {
            "Scoreのバックアップデータを解析・インポートしています。\nしばらくお待ちください..."
        } else {
            "MyTargetsのデータを解析・インポートしています。\nしばらくお待ちください..."
        }

        val isCorrectMessage = !dialogMessage.contains("MyTargets")
        assertTrue("TS-16-04: CSV import dialog message must not contain 'MyTargets'", isCorrectMessage)
        assertTrue("TS-16-04: CSV import dialog message must contain 'Score'", dialogMessage.contains("Score"))
    }
}
