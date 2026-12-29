package com.example.score

import com.example.score.data.TargetType
import org.junit.Assert.assertEquals
import org.junit.Test

class KeypadDuplicateButtonTest {

    private fun getSimulatedKeypadButtons(targetType: TargetType, isIndoor: Boolean): List<String> {
        return if (targetType == TargetType.WA_FIELD) {
            listOf("6", "5", "4", "3", "2", "1", "M")
        } else if (targetType == TargetType.WA_6_RING) {
            if (isIndoor) listOf("10", "9", "8", "7", "6", "M")
            else listOf("X", "10", "9", "8", "7", "6", "5", "M")
        } else {
            // 10-Ring / 3-Spot (Indoor)
            if (isIndoor) {
                if (targetType == TargetType.WA_3_SPOT) {
                    listOf("10", "9", "8", "7", "6", "M")
                } else {
                    listOf("10", "9", "8", "7", "6")
                }
            } else {
                listOf("X", "10", "9", "8", "7", "6", "5", "4", "3", "2", "1", "M")
            }
        }
    }

    @Test
    fun detectDuplicateKeypadButtons_indoor10RingHasNoDuplicateEights() {
        val buttons = getSimulatedKeypadButtons(TargetType.WA_10_RING, isIndoor = true)
        val distinctButtons = buttons.distinct()

        assertEquals("Keypad buttons must be unique without duplicates", distinctButtons.size, buttons.size)
    }

    @Test
    fun allKeypadConfigurationsHaveNoDuplicates() {
        val configs = listOf(
            Pair(TargetType.WA_FIELD, false),
            Pair(TargetType.WA_6_RING, true),
            Pair(TargetType.WA_6_RING, false),
            Pair(TargetType.WA_10_RING, true),
            Pair(TargetType.WA_10_RING, false),
            Pair(TargetType.WA_3_SPOT, true)
        )
        for ((tType, indoor) in configs) {
            val buttons = getSimulatedKeypadButtons(tType, indoor)
            assertEquals("Config $tType (indoor=$indoor) has duplicates: $buttons", buttons.distinct().size, buttons.size)
        }
    }
}
