package com.example.score.ui.scoreboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.score.ui.components.BowTypeBadge
import com.example.score.ui.components.ColorGold
import com.example.score.ui.components.bowTypeMarkColor
import com.example.score.ui.components.getShotBadgeColor
import com.example.score.ui.components.getShotBadgeTextColor
import com.example.score.ui.scoring.ScoringViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreboardScreen(
    viewModel: ScoringViewModel,
    onOpenAnalysis: () -> Unit,
    onBackToHistory: () -> Unit,
    onEditEnd: (Int) -> Unit
) {
    val roundWithEndsSingle by viewModel.roundWithEnds.collectAsState()
    val sessionWithAllRounds by viewModel.sessionWithAllRounds.collectAsState()
    val sessionsList by viewModel.sessionsWithRoundsAndEnds.collectAsState()

    val rcMarkColor by viewModel.rcMarkColor.collectAsState()
    val cpMarkColor by viewModel.cpMarkColor.collectAsState()
    val bbMarkColor by viewModel.bbMarkColor.collectAsState()

    var isSortedByScore by remember { mutableStateOf(true) }

    val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN)

    val gamesList = if (sessionWithAllRounds.isNotEmpty()) {
        sessionWithAllRounds
    } else if (roundWithEndsSingle != null) {
        listOf(roundWithEndsSingle!!)
    } else {
        emptyList()
    }

    // Find current session index in history list
    val currentSessionId = gamesList.firstOrNull()?.round?.sessionId
    val currentSessionIdx = sessionsList.indexOfFirst { it.session.id == currentSessionId }.coerceAtLeast(0)

    val pagerState = rememberPagerState(initialPage = currentSessionIdx) {
        sessionsList.size.coerceAtLeast(1)
    }

    // 1. Scroll pager to currentSessionIdx whenever loaded round/session changes from ViewModel
    LaunchedEffect(currentSessionIdx) {
        if (currentSessionIdx in 0 until pagerState.pageCount && pagerState.currentPage != currentSessionIdx) {
            pagerState.scrollToPage(currentSessionIdx)
        }
    }

    // 2. Sync viewModel loaded round when user swipes pager to a new page
    LaunchedEffect(pagerState.currentPage) {
        if (sessionsList.isNotEmpty() && pagerState.currentPage in sessionsList.indices) {
            val targetSession = sessionsList[pagerState.currentPage]
            val targetRoundId = targetSession.roundsWithEnds.firstOrNull()?.round?.id
            if (targetRoundId != null && targetSession.session.id != currentSessionId) {
                viewModel.loadRound(targetRoundId)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("スコアカード", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                navigationIcon = {
                    IconButton(onClick = onBackToHistory) {
                        Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { paddingValues ->
        if (sessionsList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text("スコアカードがありません", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) { pageIndex ->
                val sessionItem = sessionsList.getOrNull(pageIndex)
                val pageGamesList = sessionItem?.roundsWithEnds ?: emptyList()
                val pageSession = sessionItem?.session
                val pageDateStr = pageSession?.dateMillis?.let { dateFormat.format(Date(it)) } ?: ""
                val pageSessionTitle = pageSession?.title ?: "練習記録"

                val pageBowType = pageGamesList.firstOrNull()?.round?.bowType ?: "RC"
                val pageBowTypeColor = bowTypeMarkColor(pageBowType, rcMarkColor, cpMarkColor, bbMarkColor)

                // Calculations for this page's session
                val pageTotalScore = pageGamesList.sumOf { g -> g.endsWithShots.sumOf { e -> e.shots.sumOf { s -> s.getScoreValue(g.round) } } }
                val pageCountX = pageGamesList.sumOf { g -> g.endsWithShots.sumOf { e -> e.shots.count { s -> s.getScoreText(g.round) == "X" } } }
                val pageCount10 = pageGamesList.sumOf { g -> g.endsWithShots.sumOf { e -> e.shots.count { s -> s.getScoreText(g.round) == "10" } } }
                val pageCount9 = pageGamesList.sumOf { g -> g.endsWithShots.sumOf { e -> e.shots.count { s -> s.getScoreText(g.round) == "9" } } }
                val pageCountM = pageGamesList.sumOf { g -> g.endsWithShots.sumOf { e -> e.shots.count { s -> s.getScoreText(g.round) == "M" } } }
                val pageTotalHits = pageGamesList.sumOf { g -> g.endsWithShots.sumOf { e -> e.shots.count { s -> s.getScoreValue(g.round) > 0 } } }
                val pageTotalPossibleShots = pageGamesList.sumOf { g -> g.round.totalEnds * g.round.arrowsPerEnd }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    // Total Summary Grid Table
                    TotalSummaryTable(
                        totalScore = pageTotalScore,
                        hits = pageTotalHits,
                        possibleShots = pageTotalPossibleShots,
                        countX = pageCountX,
                        count10 = pageCount10,
                        count9 = pageCount9,
                        countM = pageCountM,
                        sessionTitle = pageSessionTitle,
                        dateStr = pageDateStr,
                        bowType = pageBowType,
                        bowTypeColor = pageBowTypeColor
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Round Tables List
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(pageGamesList) { gameIndex, gameRoundWithEnds ->
                            RoundScoreCardTable(
                                gameIndex = gameIndex,
                                gameRoundWithEnds = gameRoundWithEnds,
                                isSortedByScore = isSortedByScore,
                                onToggleSort = { isSortedByScore = it },
                                onEditEndInGame = { endIdx ->
                                    viewModel.selectGameAndEnd(gameIndex, endIdx)
                                    onEditEnd(endIdx)
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Action Button (Score Analysis)
                    OutlinedButton(
                        onClick = onOpenAnalysis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("スコア解析", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalSummaryTable(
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
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, Color.Black, RoundedCornerShape(4.dp)),
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            // Header Row: Date & Title (Left)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = dateStr,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    BowTypeBadge(bowType = bowType, colorArgb = bowTypeColor)
                    Text(
                        text = sessionTitle,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            HorizontalDivider(color = Color.Black, thickness = 1.dp)

            // Headers: Total | Hits | X | 10 | 9 | M
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableCell("Total", modifier = Modifier.weight(1.2f), isHeader = true, fontSize = 11.sp)
                TableCell("Hits", modifier = Modifier.weight(1.2f), isHeader = true, fontSize = 11.sp)
                TableCell("X", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp)
                TableCell("10", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp)
                TableCell("9", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp)
                TableCell("M", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp)
            }
            HorizontalDivider(color = Color.Black, thickness = 1.dp)

            // Values
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableCell("$totalScore", modifier = Modifier.weight(1.2f), isBold = true, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                TableCell("$hits / $possibleShots", modifier = Modifier.weight(1.2f), fontSize = 11.sp)
                TableCell("$countX", modifier = Modifier.weight(1f), fontSize = 11.sp)
                TableCell("$count10", modifier = Modifier.weight(1f), fontSize = 11.sp)
                TableCell("$count9", modifier = Modifier.weight(1f), fontSize = 11.sp)
                TableCell("$countM", modifier = Modifier.weight(1f), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun RoundScoreCardTable(
    gameIndex: Int,
    gameRoundWithEnds: RoundWithEnds,
    isSortedByScore: Boolean,
    onToggleSort: (Boolean) -> Unit,
    onEditEndInGame: (Int) -> Unit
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
        // Round Title Header (e.g. Round 1) with Sort Toggle on far right edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .padding(vertical = 3.dp, horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Round ${round.gameNumber} (${round.distance})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color.White
                )

                // Sort Toggle Switch: 射順 vs スコア順
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "射順",
                        color = if (!isSortedByScore) ColorGold else Color.LightGray,
                        fontSize = 10.sp,
                        fontWeight = if (!isSortedByScore) FontWeight.Bold else FontWeight.Normal
                    )

                    Switch(
                        checked = isSortedByScore,
                        onCheckedChange = onToggleSort,
                        modifier = Modifier.scale(0.55f)
                    )

                    Text(
                        text = "スコア順",
                        color = if (isSortedByScore) ColorGold else Color.LightGray,
                        fontSize = 10.sp,
                        fontWeight = if (isSortedByScore) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // Table Header Row 1: End | Arrows | Score | R.Total
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TableCell("End", modifier = Modifier.width(32.dp), isHeader = true, fontSize = 11.sp)
            TableCell("Arrows", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp)
            TableCell("Score", modifier = Modifier.width(42.dp), isHeader = true, fontSize = 11.sp)
            TableCell("R.Total", modifier = Modifier.width(48.dp), isHeader = true, fontSize = 11.sp)
        }
        HorizontalDivider(color = Color.Black, thickness = 1.dp)

        // Table Header Row 2: 1 | 2 | 3 | 4 | 5 | 6
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(32.dp))
            Row(modifier = Modifier.weight(1f)) {
                for (colIdx in 0 until arrowsPerEnd) {
                    TableCell("${colIdx + 1}", modifier = Modifier.weight(1f), isHeader = true, fontSize = 10.sp)
                }
            }
            Box(modifier = Modifier.width(42.dp))
            Box(modifier = Modifier.width(48.dp))
        }
        HorizontalDivider(color = Color.Black, thickness = 1.dp)

        // End Rows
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
                    .clickable { onEditEndInGame(endIdx) }
                    .padding(vertical = 2.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // End Number (1, 2, 3...)
                TableCell("${endIdx + 1}", modifier = Modifier.width(32.dp), isBold = true, fontSize = 11.sp)

                // 6 Fixed Sub-columns for Arrows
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
                                MiniShotBadge(scoreText = shot.getScoreText(round), targetType = round.targetType)
                            } else {
                                Text("-", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                }

                // End Score
                TableCell("$endTotal", modifier = Modifier.width(42.dp), isBold = true, fontSize = 11.sp)

                // Running Total
                TableCell(
                    text = "$runningTotal",
                    modifier = Modifier.width(48.dp),
                    isBold = true,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(color = Color.Gray.copy(alpha = 0.4f), thickness = 0.5.dp)
        }

        // Round Stats Footer (X, 10, 9, M, Total)
        HorizontalDivider(color = Color.Black, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TableCell("X: $countX", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            TableCell("10: $count10", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            TableCell("9: $count9", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            TableCell("M: $countM", modifier = Modifier.weight(1f), fontSize = 10.sp, isBold = true)
            TableCell("Total: $roundTotal", modifier = Modifier.weight(1.5f), fontSize = 11.sp, isBold = true, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    modifier: Modifier = Modifier,
    isHeader: Boolean = false,
    isBold: Boolean = false,
    fontSize: TextUnit = 11.sp,
    color: Color = Color.Unspecified
) {
    Box(
        modifier = modifier.padding(vertical = 1.dp),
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
private fun MiniShotBadge(scoreText: String, targetType: TargetType) {
    val fontScale = LocalDensity.current.fontScale
    val badgeSize = (22 * fontScale).dp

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
