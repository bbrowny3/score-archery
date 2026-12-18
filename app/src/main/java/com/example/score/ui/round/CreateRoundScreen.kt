package com.example.score.ui.round

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.TargetType
import com.example.score.ui.components.ColorBlack
import com.example.score.ui.components.ColorBlue
import com.example.score.ui.components.ColorGold
import com.example.score.ui.components.ColorRed
import com.example.score.ui.components.ColorWhite
import com.example.score.ui.scoring.ScoringViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRoundScreen(
    viewModel: ScoringViewModel,
    onStartScoring: (sessionId: Long?, title: String, dateMillis: Long, distance: String, targetType: TargetType, arrows: Int, ends: Int, games: Int, bowType: String, roundTitles: List<String>) -> Unit,
    onBackClick: () -> Unit
) {
    val editing = viewModel.editingSession
    val session = editing?.session
    val firstRound = editing?.roundsWithEnds?.firstOrNull()?.round

    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("score_round_prefs", Context.MODE_PRIVATE) }

    var title by remember { mutableStateOf(session?.title ?: prefs.getString("title", "練習記録") ?: "練習記録") }
    var dateMillis by remember { mutableStateOf(session?.dateMillis ?: System.currentTimeMillis()) }

    val initialDist = firstRound?.distance ?: prefs.getString("distanceOption", "70m") ?: "70m"
    val isStandardDist = initialDist in setOf("70m", "60m", "50m", "30m", "25m", "18m", "Field")
    var selectedDistanceOption by remember { mutableStateOf(if (isStandardDist) initialDist else "カスタム") }
    var customDistance by remember { mutableStateOf(if (isStandardDist) "" else initialDist) }

    var selectedTargetType by remember {
        mutableStateOf(firstRound?.targetType ?: TargetType.entries.find { it.name == prefs.getString("targetType", TargetType.WA_10_RING.name) } ?: TargetType.WA_10_RING)
    }
    var selectedBowType by remember { mutableStateOf(firstRound?.bowType ?: prefs.getString("bowType", "RC") ?: "RC") }
    var arrowsPerEnd by remember { mutableIntStateOf(firstRound?.arrowsPerEnd ?: prefs.getInt("arrowsPerEnd", 6)) }
    var endsInput by remember { mutableStateOf((firstRound?.totalEnds ?: prefs.getString("endsInput", "6") ?: "6").toString()) }
    var gamesInput by remember { mutableStateOf((editing?.roundsWithEnds?.size ?: prefs.getString("gamesInput", "1") ?: "1").toString()) }

    val gameCount = gamesInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val roundTitles = remember(gameCount) {
        mutableStateListOf<String>().apply {
            for (i in 1..gameCount) {
                val existingTitle = editing?.roundsWithEnds?.getOrNull(i - 1)?.round?.let { "Round ${it.gameNumber}" }
                add(existingTitle ?: "Round $i")
            }
        }
    }

    val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN)
    val dateString = dateFormat.format(Date(dateMillis))

    val finalDistance = if (selectedDistanceOption == "カスタム") {
        if (customDistance.isNotBlank()) customDistance else "カスタム"
    } else {
        selectedDistanceOption
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (editing != null) "スコアカードの編集" else "新規スコアカードの作成", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Text("←", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp)) {
                    Button(
                        onClick = {
                            val ends = endsInput.toIntOrNull() ?: 6
                            val games = gameCount

                            if (editing == null) {
                                prefs.edit()
                                    .putString("title", title)
                                    .putString("distanceOption", selectedDistanceOption)
                                    .putString("customDistance", customDistance)
                                    .putString("targetType", selectedTargetType.name)
                                    .putInt("arrowsPerEnd", arrowsPerEnd)
                                    .putString("endsInput", endsInput)
                                    .putString("gamesInput", gamesInput)
                                    .putString("bowType", selectedBowType)
                                    .apply()
                            }

                            onStartScoring(
                                session?.id,
                                title,
                                dateMillis,
                                finalDistance,
                                selectedTargetType,
                                arrowsPerEnd,
                                ends,
                                games,
                                selectedBowType,
                                roundTitles.toList()
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (editing != null) "変更を保存して再開" else "スコア記録を開始", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Section 1: Title & Date
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("練習/試合名", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dateString,
                            modifier = Modifier
                                .clickable {
                                    val calendar = Calendar.getInstance().apply { timeInMillis = dateMillis }
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            calendar.set(year, month, dayOfMonth)
                                            dateMillis = calendar.timeInMillis
                                        },
                                        calendar.get(Calendar.YEAR),
                                        calendar.get(Calendar.MONTH),
                                        calendar.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                }
                                .padding(vertical = 4.dp),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            modifier = Modifier.weight(1f),
                            textStyle = TextStyle(fontSize = 14.sp),
                            singleLine = true
                        )
                    }
                }
            }

            // Section 1.5: Bow Type (RC / CP / BB)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("競技種目 (Bow Type)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("RC", "CP", "BB").forEach { bow ->
                            val label = when (bow) {
                                "RC" -> "RC (リカーブ)"
                                "CP" -> "CP (コンパウンド)"
                                "BB" -> "BB (ベアボウ)"
                                else -> bow
                            }
                            FilterChip(
                                selected = (selectedBowType == bow),
                                onClick = { selectedBowType = bow },
                                label = {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }

            // Section 2: Distance (Includes 25m)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("距離", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    listOf("70m", "60m", "50m", "30m", "25m", "18m", "Field", "カスタム")
                        .chunked(4)
                        .forEach { distances ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                distances.forEach { dist ->
                                    FilterChip(
                                        selected = (selectedDistanceOption == dist),
                                        onClick = { selectedDistanceOption = dist },
                                        label = { Text(dist, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                        modifier = Modifier.height(28.dp)
                                    )
                                }
                            }
                        }
                    if (selectedDistanceOption == "カスタム") {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = customDistance,
                            onValueChange = { customDistance = it },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = TextStyle(fontSize = 14.sp),
                            placeholder = { Text("例: 12m", fontSize = 12.sp) },
                            singleLine = true
                        )
                    }
                }
            }

            // Section 3: Target Type with Thumbnail
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("ターゲットの種類", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TargetType.entries.forEach { targetType ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedTargetType = targetType }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TargetThumbnail(targetType = targetType)
                                    Text(
                                        text = targetType.displayName,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (selectedTargetType == targetType) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                                FilterChip(
                                    selected = (selectedTargetType == targetType),
                                    onClick = { selectedTargetType = targetType },
                                    label = { Text(if (selectedTargetType == targetType) "選択" else "選ぶ", fontSize = 10.sp) },
                                    modifier = Modifier
                                        .height(26.dp)
                                        .padding(start = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: Structure (スコアカード構成)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("スコアカード構成", fontWeight = FontWeight.Bold, fontSize = 13.sp)

                    // Arrows per end
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("本数/End", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf(3, 6).forEach { arrows ->
                            FilterChip(
                                selected = (arrowsPerEnd == arrows),
                                onClick = { arrowsPerEnd = arrows },
                                label = { Text("${arrows}本", fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }

                    // Ends & Rounds inputs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = endsInput,
                            onValueChange = { endsInput = it },
                            modifier = Modifier.weight(1f),
                            textStyle = TextStyle(fontSize = 14.sp),
                            label = { Text("End数", fontSize = 10.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = gamesInput,
                            onValueChange = { gamesInput = it },
                            modifier = Modifier.weight(1f),
                            textStyle = TextStyle(fontSize = 14.sp),
                            label = { Text("ラウンド数", fontSize = 10.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }

                    // Dynamic Per-Round Titles Input Textboxes
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("ラウンド毎のタイトル設定", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    for (i in 0 until gameCount) {
                        OutlinedTextField(
                            value = roundTitles.getOrElse(i) { "Round ${i + 1}" },
                            onValueChange = { newVal ->
                                if (i in roundTitles.indices) {
                                    roundTitles[i] = newVal
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = TextStyle(fontSize = 13.sp),
                            label = { Text("ラウンド ${i + 1} タイトル", fontSize = 10.sp) },
                            singleLine = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetThumbnail(targetType: TargetType) {
    Canvas(modifier = Modifier.size(28.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(cx, cy)

        when (targetType) {
            TargetType.WA_10_RING -> {
                drawCircle(color = ColorWhite, radius = r)
                drawCircle(color = ColorBlack, radius = r * 0.8f)
                drawCircle(color = ColorBlue, radius = r * 0.6f)
                drawCircle(color = ColorRed, radius = r * 0.4f)
                drawCircle(color = ColorGold, radius = r * 0.2f)
            }
            TargetType.WA_6_RING -> {
                drawCircle(color = ColorBlue, radius = r)
                drawCircle(color = ColorRed, radius = r * 0.66f)
                drawCircle(color = ColorGold, radius = r * 0.33f)
            }
            TargetType.WA_3_SPOT -> {
                val spotR = r * 0.28f
                val dy = r * 0.62f
                drawCircle(color = ColorBlue, radius = spotR, center = Offset(cx, cy - dy))
                drawCircle(color = ColorRed, radius = spotR * 0.66f, center = Offset(cx, cy - dy))
                drawCircle(color = ColorGold, radius = spotR * 0.33f, center = Offset(cx, cy - dy))

                drawCircle(color = ColorBlue, radius = spotR, center = Offset(cx, cy))
                drawCircle(color = ColorRed, radius = spotR * 0.66f, center = Offset(cx, cy))
                drawCircle(color = ColorGold, radius = spotR * 0.33f, center = Offset(cx, cy))

                drawCircle(color = ColorBlue, radius = spotR, center = Offset(cx, cy + dy))
                drawCircle(color = ColorRed, radius = spotR * 0.66f, center = Offset(cx, cy + dy))
                drawCircle(color = ColorGold, radius = spotR * 0.33f, center = Offset(cx, cy + dy))
            }
            TargetType.WA_FIELD -> {
                drawCircle(color = ColorBlack, radius = r)
                drawCircle(color = ColorBlack, radius = r * 0.6f)
                drawCircle(color = ColorGold, radius = r * 0.2f)
            }
        }
        drawCircle(color = Color.DarkGray, radius = r, style = Stroke(width = 1.dp.toPx()))
    }
}
