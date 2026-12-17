package com.example.score.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class BowTypeMarkColorOption(val name: String, val argb: Int)

object BowTypeMarkPalette {
    val DEFAULT_RC = 0xFFE53935.toInt()
    val DEFAULT_CP = 0xFF0288D1.toInt()
    val DEFAULT_BB = 0xFF2E7D32.toInt()

    val options = listOf(
        BowTypeMarkColorOption("赤", DEFAULT_RC),
        BowTypeMarkColorOption("青", DEFAULT_CP),
        BowTypeMarkColorOption("緑", DEFAULT_BB),
        BowTypeMarkColorOption("橙", 0xFFFF9800.toInt()),
        BowTypeMarkColorOption("紫", 0xFF6750A4.toInt()),
        BowTypeMarkColorOption("黒", 0xFF212121.toInt())
    )
}

@Composable
fun BowTypeBadge(
    bowType: String,
    colorArgb: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = Color(colorArgb)
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 30.dp)
                .padding(horizontal = 5.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = bowType,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

fun bowTypeMarkColor(bowType: String, rcColor: Int, cpColor: Int, bbColor: Int): Int =
    when (bowType) {
        "RC" -> rcColor
        "CP" -> cpColor
        "BB" -> bbColor
        else -> rcColor
    }
