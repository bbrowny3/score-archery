package com.example.score.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.example.score.data.TargetType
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
    onSettingsClick: () -> Unit
) {
    val sessionsList by viewModel.sessionsWithRoundsAndEnds.collectAsState()
    val rcMarkColor by viewModel.rcMarkColor.collectAsState()
    val cpMarkColor by viewModel.cpMarkColor.collectAsState()
    val bbMarkColor by viewModel.bbMarkColor.collectAsState()
    val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN)

    var sessionForMenu by remember { mutableStateOf<SessionWithRoundsAndEnds?>(null) }
    var sessionToDelete by remember { mutableStateOf<SessionWithRoundsAndEnds?>(null) }

    // Filter States
    var showFilterPanel by remember { mutableStateOf(false) }
    var filterBowType by remember { mutableStateOf<String?>(null) }
    var filterDistance by remember { mutableStateOf<String?>(null) }
    var filterTargetType by remember { mutableStateOf<TargetType?>(null) }

    val filteredSessions = sessionsList.filter { sessionItem ->
        val rounds = sessionItem.roundsWithEnds
        val firstRound = rounds.firstOrNull()?.round

        val matchBow = filterBowType.isNullOrBlank() || firstRound?.bowType == filterBowType
        val matchDist = filterDistance.isNullOrBlank() || firstRound?.distance == filterDistance
        val matchTarget = filterTargetType == null || firstRound?.targetType == filterTargetType

        matchBow && matchDist && matchTarget
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("スコア記録", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showFilterPanel = !showFilterPanel }) {
                        Text("🔍", fontSize = 20.sp)
                    }
                }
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
                // Filter Panel
                if (showFilterPanel) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("絞り込みフィルター", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                TextButton(onClick = {
                                    filterBowType = null
                                    filterDistance = null
                                    filterTargetType = null
                                }) {
                                    Text("リセット", fontSize = 11.sp)
                                }
                            }

                            // Bow Type filter
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("種目:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                listOf(null to "すべて", "RC" to "RC", "CP" to "CP", "BB" to "BB").forEach { (code, label) ->
                                    FilterChip(
                                        selected = filterBowType == code,
                                        onClick = { filterBowType = code },
                                        label = { Text(label, fontSize = 10.sp) },
                                        modifier = Modifier.height(24.dp)
                                    )
                                }
                            }

                            // Distance filter
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("距離:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                listOf(null to "すべて", "70m" to "70m", "50m" to "50m", "18m" to "18m", "Field" to "Field").forEach { (code, label) ->
                                    FilterChip(
                                        selected = filterDistance == code,
                                        onClick = { filterDistance = code },
                                        label = { Text(label, fontSize = 10.sp) },
                                        modifier = Modifier.height(24.dp)
                                    )
                                }
                            }

                            // Target Type filter
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("的:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                listOf(null to "すべて", TargetType.WA_10_RING to "10-Ring", TargetType.WA_3_SPOT to "3-Spot", TargetType.WA_FIELD to "Field").forEach { (code, label) ->
                                    FilterChip(
                                        selected = filterTargetType == code,
                                        onClick = { filterTargetType = code },
                                        label = { Text(label, fontSize = 10.sp) },
                                        modifier = Modifier.height(24.dp)
                                    )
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
                        items(filteredSessions) { sessionItem ->
                            val session = sessionItem.session
                            val rounds = sessionItem.roundsWithEnds
                            val firstRound = rounds.firstOrNull()?.round
                            val dateStr = dateFormat.format(Date(session.dateMillis))

                            // Sum of all shots across ALL rounds in this session using getScoreValue
                            val totalScore = rounds.sumOf { r ->
                                r.endsWithShots.sumOf { e -> e.shots.sumOf { s -> s.getScoreValue(r.round) } }
                            }

                            val roundCount = rounds.size
                            val distance = firstRound?.distance ?: "70m"
                            val totalArrows = rounds.sumOf { r -> r.round.totalEnds * r.round.arrowsPerEnd }
                            val endsPerRound = firstRound?.totalEnds ?: 6

                            // Subtitle formatted as: 72射（2R×6E）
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
                                    // Left: Date Title, BowBadge + Distance + Subtitle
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
                                    // Right: Combined Score formatted as Score:〇 (Strictly 1 line)
                                    Text(
                                        text = "Score:$totalScore",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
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
        }

        // Long-Press Action Menu (Edit vs Delete)
        if (sessionForMenu != null) {
            AlertDialog(
                onDismissRequest = { sessionForMenu = null },
                title = { Text("スコアカードの操作", fontWeight = FontWeight.Bold) },
                text = { Text("このスコアカードに対して行いたい操作を選択してください。") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val target = sessionForMenu
                            sessionForMenu = null
                            if (target != null) {
                                viewModel.editingSession = target
                                onNewRoundClick()
                            }
                        }
                    ) {
                        Text("編集する", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                val target = sessionForMenu
                                sessionForMenu = null
                                if (target != null) {
                                    sessionToDelete = target
                                }
                            }
                        ) {
                            Text("削除する", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { sessionForMenu = null }) {
                            Text("キャンセル")
                        }
                    }
                }
            )
        }

        // Long-Press Session Deletion Dialog
        if (sessionToDelete != null) {
            AlertDialog(
                onDismissRequest = { sessionToDelete = null },
                title = { Text("削除の確認", fontWeight = FontWeight.Bold) },
                text = { Text("このスコアカードを削除しますか？") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val targetSessionId = sessionToDelete?.session?.id
                            if (targetSessionId != null) {
                                viewModel.deleteSession(targetSessionId)
                            }
                            sessionToDelete = null
                        }
                    ) {
                        Text("はい", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { sessionToDelete = null }) {
                        Text("いいえ")
                    }
                }
            )
        }
    }
}
