package com.example.score

import androidx.compose.ui.unit.dp
import com.example.score.ui.theme.Dimens
import org.junit.Assert.assertTrue
import org.junit.Test

class AdditionalCategoriesTest {

    @Test
    fun ts15_01_uiComponentDimensionsValidation() {
        assertTrue(Dimens.SpacingSmall > 0.dp)
        assertTrue(Dimens.SpacingNormal > 0.dp)
        assertTrue(Dimens.SpacingMedium > 0.dp)
        assertTrue(Dimens.SpacingLarge > 0.dp)
        assertTrue(Dimens.CornerSmall > 0.dp)
        assertTrue(Dimens.CornerNormal > 0.dp)
        assertTrue(Dimens.ButtonHeightNormal > 0.dp)
    }
}
