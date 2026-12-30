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
import androidx.compose.material3.Surface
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
                title = { Text("設定", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Text("←", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 0: App Theme Setting
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "テーマ（背景色）",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(text = label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(text = desc, fontSize = 10.sp)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            )
                        }
                    }
                }
            }

            // Section 1: Font Size
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "文字サイズ",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sizes = listOf(
                            Triple("小", 1.0f, "標準サイズ"),
                            Triple("中", 1.2f, "やや大きめ"),
                            Triple("大", 1.4f, "大きめ")
                        )

                        sizes.forEach { (label, scale, desc) ->
                            val isSelected = fontScale == scale
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.setFontScale(scale) },
                                label = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(text = label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(text = desc, fontSize = 10.sp)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            )
                        }
                    }
                }
            }

            // Section 1.5: Loupe Magnification Slider
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "拡大鏡（ルーペ）倍率",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = String.format(Locale.JAPAN, "%.1f倍", loupeMagnification),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Slider(
                        value = loupeMagnification,
                        onValueChange = { viewModel.setLoupeMagnification(it) },
                        valueRange = 2.0f..10.0f
                    )
                }
            }

            // Section 2: Bow Type Mark Colors
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "種別マークの色",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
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

            // Section 3: Data Backup & Restore (Export & Import CSV & Delete All)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "データ管理・バックアップ",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.JAPAN).format(Date())
                                exportLauncher.launch("archery_score_export_$timeStamp.csv")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("データエクスポート", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("データインポート", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedButton(
                        onClick = { showDeleteAllDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("全データ消去", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("全データ消去の確認", fontWeight = FontWeight.Bold) },
            text = { Text("全てのデータを削除しますか？この操作は取り消せません。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAllData()
                        showDeleteAllDialog = false
                    }
                ) {
                    Text("はい", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("キャンセル")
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
            title = { Text("変換CSVの保存", fontWeight = FontWeight.Bold) },
            text = { Text("MyTargetsからデータを正常にインポートしました。変換されたCSVファイルを Google Drive や端末に保存しますか？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSaveCsvDialog = false
                        saveCsvLauncher.launch("MyTargets_converted_for_Score.csv")
                    }
                ) {
                    Text("Google Drive/端末に保存", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveCsvDialog = false
                        viewModel.clearPendingExportCsv()
                    }
                ) {
                    Text("あとで")
                }
            }
        )
    }

    if (isImporting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("データインポート中", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("MyTargetsのデータを解析・インポートしています。\nしばらくお待ちください...")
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
            Text(text = "種別 $bowType", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(colorArgb))
                    .border(1.dp, Color.Gray, CircleShape)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BowTypeMarkPalette.options.forEach { option ->
                val isSelected = (option.argb == colorArgb)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(option.argb))
                        .clickable { onColorSelected(option.argb) }
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                            shape = CircleShape
                        )
                )
            }
        }
    }
}
