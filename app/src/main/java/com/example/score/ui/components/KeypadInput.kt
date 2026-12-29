package com.example.score.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.TargetType

@Composable
fun KeypadInput(
    targetType: TargetType,
    bowType: String = "RC",
    distance: String = "70m",
    onScoreSelected: (Int) -> Unit,
    onDeleteLastShot: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isIndoor = distance == "18m" || distance == "25m" || distance.contains("18") || distance.contains("25")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (targetType == TargetType.WA_FIELD) {
            // Field target keypad: 6, 5, 4, 3, 2, 1, M
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("6", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(0) }
                ScoreButton("5", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(1) }
                ScoreButton("4", Color.Black, Color.White, Modifier.weight(1f)) { onScoreSelected(2) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("3", Color.Black, Color.White, Modifier.weight(1f)) { onScoreSelected(3) }
                ScoreButton("2", Color.Black, Color.White, Modifier.weight(1f)) { onScoreSelected(4) }
                ScoreButton("1", Color.Black, Color.White, Modifier.weight(1f)) { onScoreSelected(5) }
                ScoreButton("M", Color(0xFF757575), Color.White, Modifier.weight(1f)) { onScoreSelected(-1) }
            }
        } else if (targetType == TargetType.WA_6_RING) {
            // 6-Ring keypad: 10, 9, 8, 7, 6, 5 (for outdoor), M
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isIndoor) {
                    ScoreButton("10", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(0) }
                    ScoreButton("9", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(2) }
                } else {
                    ScoreButton("X", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(0) }
                    ScoreButton("10", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(1) }
                    ScoreButton("9", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(2) }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isIndoor) {
                    ScoreButton("8", ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(3) }
                    ScoreButton("7", ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(4) }
                    ScoreButton("6", ColorBlue, Color.White, Modifier.weight(1f)) { onScoreSelected(5) }
                    ScoreButton("M", Color(0xFF757575), Color.White, Modifier.weight(1f)) { onScoreSelected(-1) }
                } else {
                    ScoreButton("8", ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(3) }
                    ScoreButton("7", ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(4) }
                    ScoreButton("6", ColorBlue, Color.White, Modifier.weight(1f)) { onScoreSelected(5) }
                }
            }
            if (!isIndoor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScoreButton("5", ColorBlue, Color.White, Modifier.weight(1f)) { onScoreSelected(6) }
                    ScoreButton("M", Color(0xFF757575), Color.White, Modifier.weight(1f)) { onScoreSelected(-1) }
                }
            }
        } else {
            // 10-Ring / 3-Spot keypad
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isIndoor) {
                    ScoreButton("10", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(0) }
                    ScoreButton("9", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(2) }
                } else {
                    ScoreButton("X", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(0) }
                    ScoreButton("10", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(1) }
                    ScoreButton("9", ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(2) }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("8", ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(3) }
                ScoreButton("7", ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(4) }
                ScoreButton("6", ColorBlue, Color.White, Modifier.weight(1f)) { onScoreSelected(5) }
                if (isIndoor && targetType == TargetType.WA_3_SPOT) {
                    ScoreButton("M", Color(0xFF757575), Color.White, Modifier.weight(1f)) { onScoreSelected(-1) }
                }
            }
            if (targetType != TargetType.WA_3_SPOT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScoreButton("5", ColorBlue, Color.White, Modifier.weight(1f)) { onScoreSelected(6) }
                    ScoreButton("4", Color.Black, Color.White, Modifier.weight(1f)) { onScoreSelected(7) }
                    ScoreButton("3", Color.Black, Color.White, Modifier.weight(1f)) { onScoreSelected(8) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScoreButton("2", Color.White, Color.Black, Modifier.weight(1f)) { onScoreSelected(9) }
                    ScoreButton("1", Color.White, Color.Black, Modifier.weight(1f)) { onScoreSelected(10) }
                    ScoreButton("M", Color(0xFF757575), Color.White, Modifier.weight(1f)) { onScoreSelected(-1) }
                }
            }
        }
    }
}

@Composable
private fun ScoreButton(
    text: String,
    backgroundColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}
