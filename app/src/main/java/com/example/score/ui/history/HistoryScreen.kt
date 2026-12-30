package com.example.score.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.score.data.SessionWithRoundsAndEnds
import com.example.score.ui.components.BowTypeBadge
import com.example.score.ui.components.bowTypeMarkColor
import com.example.score.ui.scoring.ScoringViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    viewModel: ScoringViewModel,
    onNewRoundClick: () -> Unit,
    onRoundClick: (Long) -> Unit,
    onSettingsClick: () -> Unit = {}
) {
    val sessionsList by viewModel.sessionsWithRoundsAndEnds.collectAsState()
    val rcMarkColor by viewModel.rcMarkColor.collectAsState()
    val cpMarkColor by viewModel.cpMarkColor.collectAsState()
    val bbMarkColor by viewModel.bbMarkColor.collectAsState()
    val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN)
    val monthFormat = SimpleDateFormat("yyyy年 M月", Locale.JAPAN)

    var sessionForMenu by remember { mutableStateOf<SessionWithRoundsAndEnds?>(null) }
    var sessionToDelete by remember { mutableStateOf<SessionWithRoundsAndEnds?>(null) }

    // Filter States (Always Visible at Top, Search TextField & Target Filter & Title Label Removed)
    var filterBowType by remember { mutableStateOf<String?>(null) }
    var filterDistance by remember { mutableStateOf<String?>(null) }

    val filteredSessions = sessionsList.filter { sessionItem ->
        val rounds = sessionItem.roundsWithEnds
        val firstRound = rounds.firstOrNull()?.round

        val matchBow = filterBowType.isNullOrBlank() || firstRound?.bowType == filterBowType
        val matchDist = filterDistance.isNullOrBlank() || firstRound?.distance == filterDistance

        matchBow && matchDist
    }

    val groupedSessions = filteredSessions.groupBy { sessionItem ->
        monthFormat.format(Date(sessionItem.session.dateMillis))
    }.toSortedMap(compareByDescending { key ->
        val parts = key.replace("年", "").replace("月", "").trim().split(Regex("\\s+"))
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        y * 100 + m
    })

    val allGroupKeys = remember(groupedSessions) { groupedSessions.keys.toList() }
    var collapsedGroups by remember(groupedSessions) {
        mutableStateOf(allGroupKeys.drop(1).toSet())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("スコア記録", fontWeight = FontWeight.Bold) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.editingSession = null
                    onNewRoundClick()
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Text("+", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Filter Panel (Always Visible at Top, Title Label Removed)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    filterBowType = null
                                    filterDistance = null
                                },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(20.dp)
                            ) {
                                Text("リセット", fontSize = 10.sp)
                            }
                        }

                        // Bow Type filter
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("種目:", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 2.dp))
                            listOf(null to "すべて", "RC" to "RC", "CP" to "CP", "BB" to "BB").forEach { (code, label) ->
                                val isSelected = filterBowType == code
                                Surface(
                                    onClick = { filterBowType = code },
                                    shape = CircleShape,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(label, fontSize = 9.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }

                        // Distance filter (Compact Single Row for all 7 options: すべて, 70m, 50m, 30m, 25m, 18m, Field)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("距離:", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 2.dp))
                            listOf(null to "すべて", "70m" to "70m", "50m" to "50m", "30m" to "30m", "25m" to "25m", "18m" to "18m", "Field" to "Field").forEach { (code, label) ->
                                val isSelected = filterDistance == code
                                Surface(
                                    onClick = { filterDistance = code },
                                    shape = CircleShape,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(label, fontSize = 9.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredSessions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("条件に一致するスコアはありません", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("右下の「＋」ボタンから新しいスコアを作成しましょう！", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        groupedSessions.forEach { (yearMonth, sessionsInMonth) ->
                            val isCollapsed = collapsedGroups.contains(yearMonth)

                            item(key = "header_$yearMonth") {
                                Surface(
                                    onClick = {
                                        collapsedGroups = if (isCollapsed) {
                                            collapsedGroups - yearMonth
                                        } else {
                                            collapsedGroups + yearMonth
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$yearMonth (${sessionsInMonth.size}件)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = if (isCollapsed) "▼" else "▲",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            if (!isCollapsed) {
                                items(sessionsInMonth, key = { it.session.id }) { sessionItem ->
                                    val session = sessionItem.session
                                    val rounds = sessionItem.roundsWithEnds
                                    val firstRound = rounds.firstOrNull()?.round
                                    val dateStr = dateFormat.format(Date(session.dateMillis))

                                    val totalScore = rounds.sumOf { r ->
                                        r.endsWithShots.sumOf { e -> e.shots.sumOf { s -> s.getScoreValue(r.round) } }
                                    }

                                    val roundCount = rounds.size
                                    val distance = firstRound?.distance ?: "70m"
                                    val totalArrows = rounds.sumOf { r -> r.round.totalEnds * r.round.arrowsPerEnd }
                                    val endsPerRound = firstRound?.totalEnds ?: 6

                                    val subtitleText = "${totalArrows}射（${roundCount}R×${endsPerRound}E）"

                                    Column(
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .combinedClickable(
                                                    onClick = {
                                                        firstRound?.let { onRoundClick(it.id) }
                                                    },
                                                    onLongClick = {
                                                        sessionForMenu = sessionItem
                                                    }
                                                )
                                                .padding(vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = "$dateStr ${session.title}",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    val bowType = firstRound?.bowType ?: "RC"
                                                    BowTypeBadge(
                                                        bowType = bowType,
                                                        colorArgb = bowTypeMarkColor(
                                                            bowType,
                                                            rcMarkColor,
                                                            cpMarkColor,
                                                            bbMarkColor
                                                        )
                                                    )
                                                    Text(
                                                        text = "$distance   $subtitleText",
                                                        modifier = Modifier.padding(start = 6.dp),
                                                        fontSize = 13.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Score:$totalScore",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(start = 8.dp)
                                            )
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom-Left Gear FAB (z-index 10 to stay on top of list)
            FloatingActionButton(
                onClick = onSettingsClick,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .zIndex(10f)
            ) {
                Text("⚙️", fontSize = 20.sp)
            }

            // Long Click Bottom Sheet / Dialog for Edit & Delete
            if (sessionForMenu != null) {
                AlertDialog(
                    onDismissRequest = { sessionForMenu = null },
                    title = { Text("スコアカードの操作", fontWeight = FontWeight.Bold) },
                    text = { Text("「${sessionForMenu?.session?.title}」の操作を選択してください。") },
                    confirmButton = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val item = sessionForMenu
                                    sessionForMenu = null
                                    if (item != null) {
                                        viewModel.editingSession = item
                                        onNewRoundClick()
                                    }
                                }
                            ) {
                                Text("編集する", fontWeight = FontWeight.Bold)
                            }

                            TextButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val item = sessionForMenu
                                    sessionForMenu = null
                                    sessionToDelete = item
                                }
                            ) {
                                Text("削除する", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                )
            }

            // Delete Confirmation Dialog
            if (sessionToDelete != null) {
                AlertDialog(
                    onDismissRequest = { sessionToDelete = null },
                    title = { Text("スコアカードの削除", fontWeight = FontWeight.Bold) },
                    text = { Text("「${sessionToDelete?.session?.title}」を削除しますか？この操作は取り消せません。") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val item = sessionToDelete
                                sessionToDelete = null
                                if (item != null) {
                                    viewModel.deleteSession(item.session.id)
                                }
                            }
                        ) {
                            Text("削除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { sessionToDelete = null }
                        ) {
                            Text("キャンセル")
                        }
                    }
                )
            }
        }
    }
}
