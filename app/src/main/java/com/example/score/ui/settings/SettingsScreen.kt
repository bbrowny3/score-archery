package com.example.score.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.ui.components.BowTypeMarkPalette
import com.example.score.ui.scoring.ScoringViewModel
import com.example.score.ui.theme.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ScoringViewModel,
    onBackClick: () -> Unit
) {
    val fontScale by viewModel.fontScale.collectAsState()
    val loupeMagnification by viewModel.loupeMagnification.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val rcMarkColor by viewModel.rcMarkColor.collectAsState()
    val cpMarkColor by viewModel.cpMarkColor.collectAsState()
    val bbMarkColor by viewModel.bbMarkColor.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val isImporting by viewModel.isImporting.collectAsState()
    val pendingCsvContent by viewModel.pendingExportCsvContent.collectAsState()
    val importingMessage by viewModel.importingMessage.collectAsState()
    val context = LocalContext.current

    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showSaveCsvDialog by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(pendingCsvContent) {
        if (pendingCsvContent != null) {
            showSaveCsvDialog = true
        }
    }

    // SAF Document Launchers for CSV Export and Import
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportDataToUri(uri, context)
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.savePendingCsvToUri(uri, context)
        } else {
            viewModel.clearPendingExportCsv()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importDataFromUri(uri, context)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("設定", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(5.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Group 1: Visual / Display Settings
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "表示設定",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )

                    // Theme Sub-Setting
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("テーマ（背景色）", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val themeOptions = listOf(
                                Triple("システム", ThemeMode.SYSTEM, "自動"),
                                Triple("ライト", ThemeMode.LIGHT, "明るい"),
                                Triple("ダーク", ThemeMode.DARK, "暗い")
                            )

                            themeOptions.forEach { (label, mode, desc) ->
                                val isSelected = themeMode == mode
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(0.dp)
                                        ) {
                                            Text(text = label, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 12.sp)
                                            Text(text = desc, fontSize = 10.sp, lineHeight = 10.sp)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                )
                            }
                        }
                    }

                    // Font Size Sub-Setting
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("文字サイズ", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val sizes = listOf(
                                Triple("小", 1.0f, "標準"),
                                Triple("中", 1.2f, "やや大きめ"),
                                Triple("大", 1.4f, "大きめ")
                            )

                            sizes.forEach { (label, scale, desc) ->
                                val isSelected = fontScale == scale
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setFontScale(scale) },
                                    label = {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(0.dp)
                                        ) {
                                            Text(text = label, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 12.sp)
                                            Text(text = desc, fontSize = 10.sp, lineHeight = 10.sp)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                )
                            }
                        }
                    }

                    // Loupe Magnification Sub-Setting
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("拡大鏡（ルーペ）倍率", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = String.format(Locale.JAPAN, "%.1f倍", loupeMagnification),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = loupeMagnification,
                            onValueChange = { viewModel.setLoupeMagnification(it) },
                            valueRange = 2.0f..10.0f,
                            modifier = Modifier.testTag("loupe_magnification_slider")
                        )
                    }
                }
            }

            // Group 2: Input / Badge Settings
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "種別マークの色",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    MarkColorSetting(
                        bowType = "RC",
                        colorArgb = rcMarkColor,
                        onColorSelected = { viewModel.setBowTypeMarkColor("RC", it) }
                    )
                    MarkColorSetting(
                        bowType = "CP",
                        colorArgb = cpMarkColor,
                        onColorSelected = { viewModel.setBowTypeMarkColor("CP", it) }
                    )
                    MarkColorSetting(
                        bowType = "BB",
                        colorArgb = bbMarkColor,
                        onColorSelected = { viewModel.setBowTypeMarkColor("BB", it) }
                    )
                }
            }

            // Group 3: Data & System Management
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "データ管理・バックアップ",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.JAPAN).format(Date())
                                exportLauncher.launch("archery_score_export_$timeStamp.csv")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("データエクスポート", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("データインポート", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = { showDeleteAllDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp),
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("全データ消去", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("全データ消去の確認", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = { Text("全てのデータを削除しますか？この操作は取り消せません。", fontSize = 13.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAllData()
                        showDeleteAllDialog = false
                    }
                ) {
                    Text("はい", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("キャンセル", fontSize = 13.sp)
                }
            }
        )
    }

    if (showSaveCsvDialog) {
        AlertDialog(
            onDismissRequest = {
                showSaveCsvDialog = false
                viewModel.clearPendingExportCsv()
            },
            title = { Text("変換CSVの保存", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = { Text("MyTargetsからデータを正常にインポートしました。変換されたCSVファイルを Google Drive や端末に保存しますか？", fontSize = 13.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSaveCsvDialog = false
                        saveCsvLauncher.launch("MyTargets_converted_for_Score.csv")
                    }
                ) {
                    Text("Google Drive/端末に保存", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveCsvDialog = false
                        viewModel.clearPendingExportCsv()
                    }
                ) {
                    Text("あとで", fontSize = 13.sp)
                }
            }
        )
    }

    if (isImporting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("データインポート中", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(importingMessage, fontSize = 13.sp)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun MarkColorSetting(
    bowType: String,
    colorArgb: Int,
    onColorSelected: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "種別 $bowType", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(colorArgb))
                    .border(1.dp, Color.Gray, CircleShape)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BowTypeMarkPalette.options.forEach { option ->
                val isSelected = (option.argb == colorArgb)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(option.argb))
                        .clickable { onColorSelected(option.argb) }
                        .testTag("bow_mark_color_${bowType}_${option.name}")
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                            shape = CircleShape
                        )
                )
            }
        }
    }
}
