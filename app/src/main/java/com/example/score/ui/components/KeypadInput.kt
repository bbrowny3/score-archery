package com.example.score.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.TargetType

@Composable
fun KeypadInput(
    targetType: TargetType = TargetType.WA_10_RING,
    bowType: String = "RC",
    distance: String = "70m",
    onScoreSelected: (scoringRing: Int) -> Unit,
    onDeleteLastShot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIndoor = distance == "18m" || distance == "25m" || distance.contains("18") || distance.contains("25")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (targetType == TargetType.WA_FIELD) {
            // Field keypad: 6, 5, 4, 3, 2, 1, M
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("6", 0, ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(0) }
                ScoreButton("5", 1, ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(1) }
                ScoreButton("4", 2, ColorBlack, Color.White, Modifier.weight(1f)) { onScoreSelected(2) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("3", 3, ColorBlack, Color.White, Modifier.weight(1f)) { onScoreSelected(3) }
                ScoreButton("2", 4, ColorWhite, Color.Black, Modifier.weight(1f), hasBorder = true) { onScoreSelected(4) }
                ScoreButton("1", 5, ColorWhite, Color.Black, Modifier.weight(1f), hasBorder = true) { onScoreSelected(5) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("M", -1, Color(0xFF757575), Color.White, Modifier.weight(1f)) { onScoreSelected(-1) }
            }
        } else {
            // Row 1: X (outdoor only) or 10 (indoor), 10 (or 9 for CP indoor), 9
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isIndoor) {
                    ScoreButton("10", 10, ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(1) }
                    val secondBtnText = if (bowType == "CP") "9" else "10"
                    val ringIdx = if (bowType == "CP") 2 else 1
                    ScoreButton(secondBtnText, if (bowType == "CP") 9 else 10, ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(ringIdx) }
                } else {
                    ScoreButton("X", 10, ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(0) }
                    ScoreButton("10", 10, ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(1) }
                }
                ScoreButton("9", 9, ColorGold, Color.Black, Modifier.weight(1f)) { onScoreSelected(2) }
            }

            // Row 2: 8, 7, 6
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("8", 8, ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(3) }
                ScoreButton("7", 7, ColorRed, Color.White, Modifier.weight(1f)) { onScoreSelected(4) }
                ScoreButton("6", 6, ColorBlue, Color.White, Modifier.weight(1f)) { onScoreSelected(5) }
            }

            // Row 3: 5, 4, 3
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("5", 5, ColorBlue, Color.White, Modifier.weight(1f)) { onScoreSelected(6) }
                ScoreButton("4", 4, ColorBlack, Color.White, Modifier.weight(1f)) { onScoreSelected(7) }
                ScoreButton("3", 3, ColorBlack, Color.White, Modifier.weight(1f)) { onScoreSelected(8) }
            }

            // Row 4: 2, 1, M
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreButton("2", 2, ColorWhite, Color.Black, Modifier.weight(1f), hasBorder = true) { onScoreSelected(9) }
                ScoreButton("1", 1, ColorWhite, Color.Black, Modifier.weight(1f), hasBorder = true) { onScoreSelected(10) }
                ScoreButton("M", 0, Color(0xFF757575), Color.White, Modifier.weight(1f)) { onScoreSelected(-1) }
            }
        }

        // Delete Row
        OutlinedButton(
            onClick = onDeleteLastShot,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(text = "⌫ 1本削除", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ScoreButton(
    text: String,
    value: Int,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    hasBorder: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bgColor,
            contentColor = textColor
        ),
        border = if (hasBorder) androidx.compose.foundation.BorderStroke(1.dp, Color.Gray) else null
    ) {
        Text(text = text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
