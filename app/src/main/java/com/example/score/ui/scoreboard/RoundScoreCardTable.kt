package com.example.score.ui.scoreboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.RoundWithEnds
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.ui.components.ColorGold
import com.example.score.ui.components.getShotBadgeColor
import com.example.score.ui.components.getShotBadgeTextColor

@Composable
internal fun RoundScoreCardTable(
    gameIndex: Int,
    gameRoundWithEnds: RoundWithEnds,
    isSortedByScore: Boolean,
    onToggleSort: () -> Unit,
    onSelectEndToEdit: (Int) -> Unit
) {
    val round = gameRoundWithEnds.round
    val endsWithShots = gameRoundWithEnds.endsWithShots.sortedBy { it.end.endNumber }
    val arrowsPerEnd = round.arrowsPerEnd

    val roundShots = endsWithShots.flatMap { it.shots }
    val roundTotal = roundShots.sumOf { it.getScoreValue(round) }
    val countX = roundShots.count { it.getScoreText(round) == "X" }
    val count10 = roundShots.count { it.getScoreText(round) == "10" }
    val count9 = roundShots.count { it.getScoreText(round) == "9" }
    val countM = roundShots.count { it.getScoreText(round) == "M" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, Color.Black, RoundedCornerShape(4.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .padding(vertical = 2.dp, horizontal = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Round ${round.gameNumber} (${round.distance})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color.White
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clickable { onToggleSort() }
                        .padding(horizontal = 2.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "射順",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (!isSortedByScore) ColorGold else Color.Gray
                    )
                    Switch(
                        checked = isSortedByScore,
                        onCheckedChange = { onToggleSort() },
                        modifier = Modifier
                            .scale(0.6f)
                            .height(14.dp)
                            .width(28.dp)
                    )
                    Text(
                        text = "スコア順",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSortedByScore) ColorGold else Color.Gray
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF262626)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScorecardTableCell("End", modifier = Modifier.width(32.dp), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            ScorecardTableCell("Arrows", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            ScorecardTableCell("Score", modifier = Modifier.width(42.dp), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            ScorecardTableCell("R.Total", modifier = Modifier.width(48.dp), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
        }
        HorizontalDivider(color = Color(0xFF424242), thickness = 0.5.dp)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F1F1F))
                .padding(vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(32.dp))
            Row(modifier = Modifier.weight(1f)) {
                for (i in 1..arrowsPerEnd) {
                    ScorecardTableCell("$i", modifier = Modifier.weight(1f), isHeader = true, fontSize = 10.sp, color = Color.Gray)
                }
            }
            Spacer(modifier = Modifier.width(90.dp))
        }
        HorizontalDivider(color = Color.Black, thickness = 1.dp)

        var runningTotal = 0
        endsWithShots.forEachIndexed { endIdx, endWithShots ->
            val shotsSorted = if (isSortedByScore) {
                endWithShots.shots.sortedWith(compareByDescending<Shot> { it.getScoreValue(round) }.thenBy { it.shotNumber })
            } else {
                endWithShots.shots.sortedBy { it.shotNumber }
            }

            val endTotal = shotsSorted.sumOf { it.getScoreValue(round) }
            runningTotal += endTotal

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectEndToEdit(endIdx) }
                    .padding(vertical = 1.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScorecardTableCell("${endIdx + 1}", modifier = Modifier.width(32.dp), isBold = true, fontSize = 11.sp)
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (colIdx in 0 until arrowsPerEnd) {
                        val shot = shotsSorted.getOrNull(colIdx)
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (shot != null) {
                                ScorecardMiniBadge(
                                    scoreText = shot.getScoreText(round),
                                    targetType = round.targetType
                                )
                            } else {
                                Text("-", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                }
                ScorecardTableCell("$endTotal", modifier = Modifier.width(42.dp), isBold = true, fontSize = 11.sp)
                ScorecardTableCell(
                    text = "$runningTotal",
                    modifier = Modifier.width(48.dp),
                    isBold = true,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(color = Color.Gray.copy(alpha = 0.4f), thickness = 0.5.dp)
        }

        HorizontalDivider(color = Color.Black, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScorecardTableCell("X: $countX", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            ScorecardTableCell("10: $count10", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            ScorecardTableCell("9: $count9", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            ScorecardTableCell("M: $countM", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            ScorecardTableCell("Total: $roundTotal", modifier = Modifier.weight(1.5f), fontSize = 11.sp, isBold = true, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun ScorecardTableCell(
    text: String,
    modifier: Modifier = Modifier,
    isHeader: Boolean = false,
    isBold: Boolean = false,
    fontSize: TextUnit = 11.sp,
    color: Color = Color.Unspecified
) {
    Box(
        modifier = modifier.padding(vertical = 0.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = if (isHeader || isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (color != Color.Unspecified) color else if (isHeader) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
internal fun ScorecardMiniBadge(scoreText: String, targetType: TargetType) {
    val fontScale = LocalDensity.current.fontScale
    val badgeSize = (20 * fontScale).dp

    val bgColor = getShotBadgeColor(targetType, scoreText)
    val textColor = getShotBadgeTextColor(targetType, scoreText)

    Surface(
        modifier = Modifier.size(badgeSize),
        shape = CircleShape,
        color = bgColor,
        shadowElevation = 0.5.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = scoreText,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}
