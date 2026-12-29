package com.example.score.ui.scoreboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.ui.components.BowTypeBadge

@Composable
internal fun TotalSummaryTable(
    totalScore: Int,
    hits: Int,
    possibleShots: Int,
    countX: Int,
    count10: Int,
    count9: Int,
    countM: Int,
    sessionTitle: String,
    dateStr: String,
    bowType: String,
    bowTypeColor: Int
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, Color.Black, RoundedCornerShape(4.dp))
            .background(Color.Black)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = dateStr,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color.White
            )
            BowTypeBadge(bowType = bowType, colorArgb = bowTypeColor)
            Text(
                text = sessionTitle,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, Color(0xFF424242), RoundedCornerShape(4.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF262626))
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScorecardTableCell("Total", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                ScorecardTableCell("Hits", modifier = Modifier.weight(1.2f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                ScorecardTableCell("X", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                ScorecardTableCell("10", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                ScorecardTableCell("9", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                ScorecardTableCell("M", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            }
            HorizontalDivider(color = Color(0xFF424242), thickness = 0.5.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141414))
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScorecardTableCell("$totalScore", modifier = Modifier.weight(1f), isBold = true, fontSize = 13.sp, color = Color.White)
                ScorecardTableCell("$hits / $possibleShots", modifier = Modifier.weight(1.2f), isBold = true, fontSize = 12.sp, color = Color.White)
                ScorecardTableCell("$countX", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
                ScorecardTableCell("$count10", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
                ScorecardTableCell("$count9", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
                ScorecardTableCell("$countM", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
            }
        }
    }
}
