package com.example.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryGroupingTest {

    @Test
    fun ts18_03_yearMonthGroupingSortsInDescendingOrder() {
        val dates = listOf(
            SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN).parse("2026/01/10")!!.time,
            SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN).parse("2026/12/01")!!.time
        )

        val monthFormat = SimpleDateFormat("yyyy年 M月", Locale.JAPAN)
        val groupedKeys = dates.groupBy { monthFormat.format(Date(it)) }.toSortedMap(compareByDescending { key ->
            val parts = key.replace("年", "").replace("月", "").trim().split(Regex("\\s+"))
            val y = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
            y * 100 + m
        }).keys.toList()

        assertEquals("2026年 12月", groupedKeys[0])
        assertEquals("2026年 1月", groupedKeys[1])
    }

    @Test
    fun ts18_02_defaultCollapseStateExpandsOnlyLatestMonth() {
        val groupedKeys = listOf("2026年 12月", "2026年 11月", "2025年 5月")
        val collapsedGroups = groupedKeys.drop(1).toSet()

        assertTrue("Latest month must not be collapsed", !collapsedGroups.contains("2026年 12月"))
        assertTrue("Older month must be collapsed", collapsedGroups.contains("2026年 11月"))
        assertTrue("Older month must be collapsed", collapsedGroups.contains("2025年 5月"))
    }
}
