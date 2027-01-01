package com.example.score.ui.round

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.Round
import com.example.score.data.RoundWithEnds
import com.example.score.data.SessionWithRoundsAndEnds
import com.example.score.data.TargetType
import com.example.score.ui.components.ColorBlue
import com.example.score.ui.components.ColorGold
import com.example.score.ui.components.ColorRed
import com.example.score.ui.scoring.ScoringViewModel
import com.example.score.ui.theme.Dimens
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRoundScreen(
    viewModel: ScoringViewModel,
    onStartScoring: (
        sessionId: Long?,
        title: String,
        dateMillis: Long,
        distance: String,
        targetType: TargetType,
        arrowsPerEnd: Int,
        totalEnds: Int,
        gameCount: Int,
        bowType: String,
        roundTitles: List<String>
    ) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("score_prefs", Context.MODE_PRIVATE) }
    val editing = viewModel.editingSession

    // Retrieve previous settings or default values
    val defaultTitle = editing?.session?.title ?: prefs.getString("title", "練習記録") ?: "練習記録"
    val defaultDateMillis = editing?.session?.dateMillis ?: System.currentTimeMillis()

    val firstRound = editing?.roundsWithEnds?.firstOrNull()?.round
    val defaultDistance = firstRound?.distance ?: prefs.getString("distanceOption", "70m") ?: "70m"
    val defaultTargetType = firstRound?.targetType ?: prefs.getString("targetType", TargetType.WA_10_RING.name)?.let {
        try { TargetType.valueOf(it) } catch (_: Exception) { TargetType.WA_10_RING }
    } ?: TargetType.WA_10_RING
    val defaultArrows = firstRound?.arrowsPerEnd ?: prefs.getInt("arrowsPerEnd", 6)
    val defaultEnds = firstRound?.totalEnds ?: prefs.getString("endsInput", "6")?.toIntOrNull() ?: 6
    val defaultGames = editing?.roundsWithEnds?.size ?: prefs.getString("gamesInput", "1")?.toIntOrNull() ?: 1
    val defaultBowType = firstRound?.bowType ?: prefs.getString("bowType", "RC") ?: "RC"

    var title by remember { mutableStateOf(defaultTitle) }
    var dateMillis by remember { mutableStateOf(defaultDateMillis) }
    var selectedBowType by remember { mutableStateOf(defaultBowType) }

    val standardDistances = listOf("70m", "60m", "50m", "30m", "25m", "18m", "Field")
    var selectedDistanceOption by remember {
        mutableStateOf(if (standardDistances.contains(defaultDistance)) defaultDistance else "カスタム")
    }
    var customDistance by remember {
        mutableStateOf(if (standardDistances.contains(defaultDistance)) "50m" else defaultDistance)
    }

    var selectedTargetType by remember { mutableStateOf(defaultTargetType) }
    var arrowsPerEnd by remember { mutableIntStateOf(defaultArrows) }
    var endsInput by remember { mutableStateOf(defaultEnds.toString()) }
    var gamesInput by remember { mutableStateOf(defaultGames.toString()) }
    var gameCount by remember { mutableIntStateOf(defaultGames) }

    val initialRoundTitles = remember(editing) {
        if (editing != null && editing.roundsWithEnds.isNotEmpty()) {
            editing.roundsWithEnds.map { it.round.roundTitle }
        } else {
            List(defaultGames) { i -> "Round ${i + 1}" }
        }
    }
    val roundTitles = remember { mutableStateOf(initialRoundTitles) }

    // Keep round titles size in sync with gameCount
    if (roundTitles.value.size != gameCount) {
        val currentList = roundTitles.value.toMutableList()
        if (gameCount > currentList.size) {
            for (i in currentList.size until gameCount) {
                currentList.add("Round ${i + 1}")
            }
        } else {
            while (currentList.size > gameCount) {
                currentList.removeAt(currentList.size - 1)
            }
        }
        roundTitles.value = currentList
    }

    val finalDistance = if (selectedDistanceOption == "カスタム") customDistance else selectedDistanceOption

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
                Column(modifier = Modifier.padding(start = Dimens.SpacingLarge, end = Dimens.SpacingLarge, top = Dimens.SpacingMedium, bottom = 36.dp)) {
                    Button(
                        onClick = {
                            val ends = endsInput.toIntOrNull() ?: 6
                            val games = gamesInput.toIntOrNull()?.coerceIn(1, 10) ?: 1

                            if (editing == null) {
                                prefs.edit()
                                    .putString("title", title)
                                    .putString("distanceOption", selectedDistanceOption)
                                    .putString("customDistance", customDistance)
                                    .putString("targetType", selectedTargetType.name)
                                    .putInt("arrowsPerEnd", arrowsPerEnd)
                                    .putString("endsInput", endsInput)
                                    .putString("gamesInput", games.toString())
                                    .putString("bowType", selectedBowType)
                                    .apply()
                            }

                            onStartScoring(
                                editing?.session?.id,
                                title,
                                dateMillis,
                                finalDistance,
                                selectedTargetType,
                                arrowsPerEnd,
                                ends,
                                games,
                                selectedBowType,
                                roundTitles.value.toList()
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.ButtonHeightNormal),
                        shape = RoundedCornerShape(Dimens.CornerNormal)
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
                .padding(Dimens.SpacingNormal)
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Section 1: Title & Date
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.CornerNormal),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(Dimens.SpacingNormal)) {
                    Text("練習/試合名", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dateFormatted = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN).format(Date(dateMillis))
                        Surface(
                            onClick = {
                                val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        val newCal = Calendar.getInstance().apply { set(year, month, dayOfMonth) }
                                        dateMillis = newCal.timeInMillis
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            },
                            shape = RoundedCornerShape(Dimens.CornerSmall),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.height(Dimens.ButtonHeightRow)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = Dimens.SpacingNormal), contentAlignment = Alignment.Center) {
                                Text(dateFormatted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("session_title_input"),
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp)
                        )
                    }
                }
            }

            // Section 2: Bow Type
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.CornerNormal),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(Dimens.SpacingNormal)) {
                    Text("競技種目 (Bow Type)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("RC" to "RC (リカーブ)", "CP" to "CP (コンパウンド)", "BB" to "BB (ベアボウ)").forEach { (code, label) ->
                            FilterChip(
                                selected = selectedBowType == code,
                                onClick = { selectedBowType = code },
                                label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Section 3: Distance
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.CornerNormal),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(Dimens.SpacingNormal)) {
                    Text("距離", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    val distOptions = listOf("70m", "60m", "50m", "30m", "25m", "18m", "Field", "カスタム")
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        distOptions.chunked(4).forEach { rowOpts ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                rowOpts.forEach { opt ->
                                    FilterChip(
                                        selected = selectedDistanceOption == opt,
                                        onClick = { selectedDistanceOption = opt },
                                        label = { Text(opt, fontSize = 11.sp, maxLines = 1) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(4 - rowOpts.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (selectedDistanceOption == "カスタム") {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = customDistance,
                            onValueChange = { customDistance = it },
                            label = { Text("カスタム距離名 (例: 15m)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }
            }

            // Section 4: Target Type
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.CornerNormal),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(Dimens.SpacingNormal)) {
                    Text("ターゲットの種類", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    val targets = listOf(
                        TargetType.WA_10_RING to "WA 10-Ring (122cm/80cm/60cm/40cm)",
                        TargetType.WA_6_RING to "WA 6-Ring (80cm/60cm)",
                        TargetType.WA_3_SPOT to "WA 3-Spot Vertical",
                        TargetType.WA_FIELD to "WA Field"
                    )
                    targets.forEach { (tType, label) ->
                        val isSelected = selectedTargetType == tType
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTargetType = tType }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Canvas(modifier = Modifier.size(24.dp)) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val r = minOf(cx, cy)
                                    when (tType) {
                                        TargetType.WA_10_RING -> {
                                            drawCircle(color = Color.White, radius = r)
                                            drawCircle(color = Color.Black, radius = r * 0.8f)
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
                                            val spotR = r * 0.35f
                                            drawCircle(color = ColorBlue, radius = spotR, center = Offset(cx, cy))
                                            drawCircle(color = ColorRed, radius = spotR * 0.66f, center = Offset(cx, cy))
                                            drawCircle(color = ColorGold, radius = spotR * 0.33f, center = Offset(cx, cy))
                                        }
                                        TargetType.WA_FIELD -> {
                                            drawCircle(color = Color.Black, radius = r)
                                            drawCircle(color = Color.Black, radius = r * 0.6f)
                                            drawCircle(color = ColorGold, radius = r * 0.2f)
                                        }
                                    }
                                }
                                Text(label, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedTargetType = tType },
                                label = { Text(if (isSelected) "選択" else "選ぶ", fontSize = 10.sp) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }

            // Section 5: Scorecard Structure
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.CornerNormal),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(Dimens.SpacingNormal)) {
                    Text("スコアカード構成", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("本数/End", fontSize = 12.sp)
                        listOf(3, 6).forEach { count ->
                            FilterChip(
                                selected = arrowsPerEnd == count,
                                onClick = { arrowsPerEnd = count },
                                label = { Text("${count}本", fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = endsInput,
                            onValueChange = { endsInput = it },
                            label = { Text("End数") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = gamesInput,
                            onValueChange = { input ->
                                gamesInput = input
                                val parsed = input.toIntOrNull()
                                if (parsed != null && parsed in 1..10) {
                                    gameCount = parsed
                                }
                            },
                            label = { Text("ラウンド数") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }

                    if (gameCount >= 1) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("ラウンド毎のタイトル設定", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        for (i in 0 until gameCount) {
                            OutlinedTextField(
                                value = roundTitles.value.getOrElse(i) { "Round ${i + 1}" },
                                onValueChange = { newText ->
                                    val list = roundTitles.value.toMutableList()
                                    if (i < list.size) {
                                        list[i] = newText
                                    } else {
                                        list.add(newText)
                                    }
                                    roundTitles.value = list
                                },
                                label = { Text("ラウンド ${i + 1} タイトル") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                singleLine = true
                            )
                        }
                    }
                }
            }
        }
    }
}
