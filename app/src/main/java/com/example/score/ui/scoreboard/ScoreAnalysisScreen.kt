package com.example.score.ui.scoreboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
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
import com.example.score.ui.components.AnalysisColorMode
import com.example.score.ui.components.ScoreAnalysisTarget
import com.example.score.ui.components.computeVirtualRounds
import com.example.score.ui.components.endOrderColor
import com.example.score.ui.components.getShotBadgeColor
import com.example.score.ui.components.getShotBadgeTextColor
import com.example.score.ui.components.shotOrderColor
import com.example.score.ui.scoring.ScoringViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScoreAnalysisScreen(
    viewModel: ScoringViewModel,
    onBackClick: () -> Unit
) {
    val sessionsList by viewModel.sessionsWithRoundsAndEnds.collectAsState()
    val sessionWithAllRounds by viewModel.sessionWithAllRounds.collectAsState()

    var selectedRoundIndex by remember { mutableStateOf<Int?>(null) } // null = 全ラウンド
    var colorMode by remember { mutableStateOf(AnalysisColorMode.NONE) }
    var isGroupingCorrectionOn by remember { mutableStateOf(false) }

    var selectedHighlightShotNumber by remember { mutableStateOf<Int?>(null) }
    var selectedHighlightEndIndex by remember { mutableStateOf<Int?>(null) }

    // Reset legend highlights when color mode changes
    LaunchedEffect(colorMode) {
        selectedHighlightShotNumber = null
        selectedHighlightEndIndex = null
    }

    val activeRounds = if (sessionWithAllRounds.isNotEmpty()) {
        sessionWithAllRounds
    } else {
        sessionsList.firstOrNull()?.roundsWithEnds ?: emptyList()
    }

    val displayRounds = if (selectedRoundIndex == null) {
        activeRounds
    } else {
        val target = activeRounds.getOrNull(selectedRoundIndex!!)
        if (target != null) listOf(target) else activeRounds
    }

    // Compute virtual rounds and totals (updates both target canvas and scorecards below)
    val (roundsForDisplay, totals) = remember(displayRounds, isGroupingCorrectionOn) {
        computeVirtualRounds(displayRounds, isGroupingCorrectionOn)
    }
    val origTotal = totals.first
    val virtualTotal = totals.second

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("スコア解析", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Text("←", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { paddingValues ->
        if (activeRounds.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text("解析するスコアデータがありません", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Large Centered Analysis Target Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center
                ) {
                    ScoreAnalysisTarget(
                        rounds = roundsForDisplay,
                        colorMode = colorMode,
                        isGroupingCorrectionOn = isGroupingCorrectionOn,
                        selectedHighlightShotNumber = selectedHighlightShotNumber,
                        selectedHighlightEndIndex = selectedHighlightEndIndex
                    )
                }

                // Row 1: Display Target Filter (表示対象: 全ラウンド / Round 1 / Round 2)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "表示対象:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )

                    FilterChip(
                        selected = (selectedRoundIndex == null),
                        onClick = { selectedRoundIndex = null },
                        label = { Text("全ラウンド", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.height(30.dp)
                    )

                    activeRounds.forEachIndexed { idx, roundWithEnds ->
                        FilterChip(
                            selected = (selectedRoundIndex == idx),
                            onClick = { selectedRoundIndex = idx },
                            label = { Text(roundWithEnds.round.roundTitle, fontSize = 11.sp) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }

                // Row 2: Color Mode Selector (Color: 無し / 射順 / End順)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Color:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(end = 12.dp)
                    )

                    AnalysisColorMode.entries.forEach { mode ->
                        FilterChip(
                            selected = (colorMode == mode),
                            onClick = { colorMode = mode },
                            label = { Text(mode.displayName, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }

                // Legend Section (凡例) wrapping into multiple lines (FlowRow) without horizontal scrolling
                if (colorMode == AnalysisColorMode.SHOT_ORDER) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "凡例:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (1..6).forEach { shotNum ->
                                val color = shotOrderColor(shotNum)
                                val isSelected = (selectedHighlightShotNumber == shotNum)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedHighlightShotNumber = if (isSelected) null else shotNum
                                    },
                                    label = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .background(color, CircleShape)
                                            )
                                            Text("${shotNum}射目", fontSize = 10.sp)
                                        }
                                    },
                                    modifier = Modifier.height(28.dp)
                                )
                            }
                        }
                    }
                } else if (colorMode == AnalysisColorMode.END_ORDER) {
                    val roundEndPairs = remember(roundsForDisplay) {
                        roundsForDisplay.flatMap { r ->
                            r.endsWithShots.map { e -> Pair(r.round.gameNumber, e.end.endNumber) }
                        }
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "凡例:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            roundEndPairs.forEachIndexed { idx, pair ->
                                val color = endOrderColor(idx)
                                val isSelected = (selectedHighlightEndIndex == idx)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedHighlightEndIndex = if (isSelected) null else idx
                                    },
                                    label = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .background(color, CircleShape)
                                            )
                                            Text("${pair.first}-${pair.second}", fontSize = 10.sp)
                                        }
                                    },
                                    modifier = Modifier.height(28.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom Card: Grouping Position Correction (グルーピング位置修正)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Title & Switch Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "グルーピング位置修正",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isGroupingCorrectionOn) "ON" else "OFF",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isGroupingCorrectionOn) MaterialTheme.colorScheme.primary else Color.Gray
                                )
                                Switch(
                                    checked = isGroupingCorrectionOn,
                                    onCheckedChange = { isGroupingCorrectionOn = it },
                                    modifier = Modifier.testTag("grouping_correction_switch")
                                )
                            }
                        }

                        // 3-Column Summary: 元のスコア | 修正後仮スコア | 予測変化
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("元のスコア", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$origTotal 点", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("修正後仮スコア", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$virtualTotal 点", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }

                            val diff = virtualTotal - origTotal
                            val diffText = if (diff >= 0) "+$diff" else "$diff"
                            val diffColor = if (diff > 0) Color(0xFF4CAF50) else if (diff < 0) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("予測変化", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$diffText 点", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = diffColor)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Scorecard Tables displaying actual or position-corrected virtual scores
                Text(
                    text = if (isGroupingCorrectionOn) "ラウンド別詳細 (補正後仮スコア)" else "ラウンド別詳細",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    roundsForDisplay.forEachIndexed { gameIndex, gameRoundWithEnds ->
                        AnalysisRoundTable(
                            gameIndex = gameIndex,
                            gameRoundWithEnds = gameRoundWithEnds,
                            isSortedByScore = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisRoundTable(
    gameIndex: Int,
    gameRoundWithEnds: RoundWithEnds,
    isSortedByScore: Boolean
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
                .padding(vertical = 3.dp, horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "Round ${round.gameNumber} (${round.distance}) - 合計: $roundTotal 点",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color.White
            )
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
