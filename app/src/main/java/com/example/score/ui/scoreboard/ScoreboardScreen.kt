package com.example.score.ui.scoreboard

import android.widget.Toast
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.RoundWithEnds
import com.example.score.data.SessionWithRoundsAndEnds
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

    val context = LocalContext.current
    var isSortedByScore by remember { mutableStateOf(true) }

    val currentSession = viewModel.currentSession.collectAsState().value
        ?: sessionsList.find { s -> s.session.id == roundWithEndsSingle?.round?.sessionId }?.session

    // Sort sessions in history order (newest first)
    val sortedSessions = remember(sessionsList) {
        sessionsList.sortedByDescending { it.session.dateMillis }
    }
    val currentSessionId = currentSession?.id ?: 0L
    val targetPageIndex = remember(sortedSessions, currentSessionId) {
        val idx = sortedSessions.indexOfFirst { it.session.id == currentSessionId }
        if (idx >= 0) idx else 0
    }

    val pagerState = rememberPagerState(
        initialPage = targetPageIndex,
        pageCount = { sortedSessions.size.coerceAtLeast(1) }
    )

    // Synchronize Pager page when the tapped session changes from History list
    LaunchedEffect(targetPageIndex) {
        if (targetPageIndex in sortedSessions.indices && pagerState.currentPage != targetPageIndex) {
            pagerState.scrollToPage(targetPageIndex)
        }
    }

    // Sync Active Round in ViewModel when user manually swipes page in Pager
    LaunchedEffect(pagerState.currentPage, sortedSessions) {
        if (pagerState.currentPage in sortedSessions.indices) {
            val targetSession: SessionWithRoundsAndEnds = sortedSessions[pagerState.currentPage]
            if (targetSession.session.id != currentSessionId) {
                val firstRoundId = targetSession.roundsWithEnds.firstOrNull()?.round?.id
                if (firstRoundId != null && firstRoundId != roundWithEndsSingle?.round?.id) {
                    viewModel.loadRound(firstRoundId)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("スコアカード", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackToHistory) {
                        Text("←", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (sortedSessions.isEmpty() && sessionWithAllRounds.isEmpty() && roundWithEndsSingle == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("スコアデータがありません", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pageSession = sortedSessions.getOrNull(page)
                    val activeRounds = pageSession?.roundsWithEnds ?: if (sessionWithAllRounds.isNotEmpty()) {
                        sessionWithAllRounds
                    } else if (roundWithEndsSingle != null) {
                        listOf(roundWithEndsSingle!!)
                    } else {
                        emptyList()
                    }

                    val pSession = pageSession?.session ?: currentSession
                    val sessionTitle = pSession?.title ?: "練習記録"
                    val dateStr = pSession?.let { SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN).format(Date(it.dateMillis)) } ?: ""

                    val allShotsInSession = activeRounds.flatMap { r -> r.endsWithShots.flatMap { e -> e.shots } }
                    val totalShotsCount = allShotsInSession.size
                    val shotsWithCoordsCount = allShotsInSession.count { it.xRatio != null && it.yRatio != null }
                    val coordRatio = if (totalShotsCount > 0) shotsWithCoordsCount.toFloat() / totalShotsCount.toFloat() else 0f
                    val canOpenAnalysis = totalShotsCount > 0 && coordRatio >= 0.50f

                    val totalScore = activeRounds.sumOf { r ->
                        r.endsWithShots.sumOf { e -> e.shots.sumOf { s -> s.getScoreValue(r.round) } }
                    }
                    val totalHits = allShotsInSession.count { r ->
                        val round = activeRounds.find { it.round.id == r.endId }?.round ?: activeRounds.firstOrNull()?.round
                        if (round != null) r.getScoreValue(round) > 0 else r.scoringRing != -1
                    }
                    val possibleShots = activeRounds.sumOf { r -> r.round.totalEnds * r.round.arrowsPerEnd }

                    val countX = allShotsInSession.count { s ->
                        val round = activeRounds.firstOrNull()?.round
                        round != null && s.getScoreText(round) == "X"
                    }
                    val count10 = allShotsInSession.count { s ->
                        val round = activeRounds.firstOrNull()?.round
                        round != null && s.getScoreText(round) == "10"
                    }
                    val count9 = allShotsInSession.count { s ->
                        val round = activeRounds.firstOrNull()?.round
                        round != null && s.getScoreText(round) == "9"
                    }
                    val countM = allShotsInSession.count { s ->
                        val round = activeRounds.firstOrNull()?.round
                        round != null && s.getScoreText(round) == "M"
                    }

                    val firstRound = activeRounds.firstOrNull()?.round
                    val bowType = firstRound?.bowType ?: "RC"
                    val bowTypeColor = bowTypeMarkColor(bowType, rcMarkColor, cpMarkColor, bbMarkColor)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TotalSummaryTable(
                            totalScore = totalScore,
                            hits = totalHits,
                            possibleShots = possibleShots,
                            countX = countX,
                            count10 = count10,
                            count9 = count9,
                            countM = countM,
                            sessionTitle = sessionTitle,
                            dateStr = dateStr,
                            bowType = bowType,
                            bowTypeColor = bowTypeColor
                        )

                        activeRounds.forEachIndexed { gameIndex, gameRoundWithEnds ->
                            RoundScoreCardTable(
                                gameIndex = gameIndex,
                                gameRoundWithEnds = gameRoundWithEnds,
                                isSortedByScore = isSortedByScore,
                                onToggleSort = { isSortedByScore = !isSortedByScore },
                                onSelectEndToEdit = { endIdx ->
                                    viewModel.selectGameAndEnd(gameIndex, endIdx)
                                    onEditEnd(endIdx)
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                if (canOpenAnalysis) {
                                    onOpenAnalysis()
                                } else {
                                    val percent = (coordRatio * 100).toInt()
                                    Toast.makeText(
                                        context,
                                        "座標データが5割以上登録されている場合のみ解析できます（現在: ${percent}%）",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(8.dp),
                            enabled = canOpenAnalysis
                        ) {
                            Text("スコア解析", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, Color.Black, RoundedCornerShape(4.dp))
            .background(Color.Black)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Top Row: 2026/12/17 [CP] 練習記録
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

        // 6-Column Table: Total | Hits | X | 10 | 9 | M
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, Color(0xFF424242), RoundedCornerShape(4.dp))
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF262626))
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableCell("Total", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                TableCell("Hits", modifier = Modifier.weight(1.2f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                TableCell("X", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                TableCell("10", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                TableCell("9", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
                TableCell("M", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            }
            HorizontalDivider(color = Color(0xFF424242), thickness = 0.5.dp)

            // Values Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141414))
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableCell("$totalScore", modifier = Modifier.weight(1f), isBold = true, fontSize = 13.sp, color = Color.White)
                TableCell("$hits / $possibleShots", modifier = Modifier.weight(1.2f), isBold = true, fontSize = 12.sp, color = Color.White)
                TableCell("$countX", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
                TableCell("$count10", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
                TableCell("$count9", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
                TableCell("$countM", modifier = Modifier.weight(1f), isBold = true, fontSize = 12.sp, color = Color.White)
            }
        }
    }
}

@Composable
private fun RoundScoreCardTable(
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
                .padding(vertical = 3.dp, horizontal = 6.dp)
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

                // Mini toggle switch: 射順 [Mini Switch] スコア順
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clickable { onToggleSort() }
                        .padding(horizontal = 2.dp, vertical = 2.dp)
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
                            .scale(0.65f)
                            .height(16.dp)
                            .width(30.dp)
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

        // Table Header Row 1: End | Arrows | Score | R.Total
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF262626)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TableCell("End", modifier = Modifier.width(32.dp), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            TableCell("Arrows", modifier = Modifier.weight(1f), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            TableCell("Score", modifier = Modifier.width(42.dp), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
            TableCell("R.Total", modifier = Modifier.width(48.dp), isHeader = true, fontSize = 11.sp, color = Color.LightGray)
        }
        HorizontalDivider(color = Color(0xFF424242), thickness = 0.5.dp)

        // Table Header Row 2: Numbers 1 2 3 4 5 6 above arrow columns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F1F1F))
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(32.dp))
            Row(modifier = Modifier.weight(1f)) {
                for (i in 1..arrowsPerEnd) {
                    TableCell("$i", modifier = Modifier.weight(1f), isHeader = true, fontSize = 10.sp, color = Color.Gray)
                }
            }
            Spacer(modifier = Modifier.width(90.dp))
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
                    .clickable { onSelectEndToEdit(endIdx) }
                    .padding(vertical = 2.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableCell("${endIdx + 1}", modifier = Modifier.width(32.dp), isBold = true, fontSize = 11.sp)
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
                                MiniShotBadge(
                                    scoreText = shot.getScoreText(round),
                                    targetType = round.targetType
                                )
                            } else {
                                Text("-", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                }
                TableCell("$endTotal", modifier = Modifier.width(42.dp), isBold = true, fontSize = 11.sp)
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

        // Footer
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
