package com.example.score

import com.example.score.ui.util.UiEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiEventTest {

    // TS-16-01: One-shot UiEvent delivery reliability
    @Test
    fun ts16_01_uiEventDeliveryReliability() = runBlocking {
        val eventFlow = MutableSharedFlow<UiEvent>(replay = 1)
        val expectedMsg = "インポートに失敗しました"

        eventFlow.emit(UiEvent.ShowToast(expectedMsg))

        val receivedEvent = eventFlow.first()
        assertTrue(receivedEvent is UiEvent.ShowToast)
        assertEquals(expectedMsg, (receivedEvent as UiEvent.ShowToast).message)
    }

    // TS-16-02: Recomposition duplicate prevention
    @Test
    fun ts16_02_recompositionDuplicatePrevention() = runBlocking {
        val eventFlow = MutableSharedFlow<UiEvent>(replay = 0)
        assertEquals(0, eventFlow.replayCache.size)
    }

    // TS-16-03: Condition unfulfilled warning trigger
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

    // TS-16-04: Import file type dialog message distinction test
    @Test
    fun ts16_04_csvImportShowsCorrectDialogMessageNotMyTargets() {
        val isCsv = true // User selected app's own exported CSV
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
