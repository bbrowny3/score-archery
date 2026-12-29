package com.example.score.ui.scoreboard

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.SessionWithRoundsAndEnds
import com.example.score.ui.components.bowTypeMarkColor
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
