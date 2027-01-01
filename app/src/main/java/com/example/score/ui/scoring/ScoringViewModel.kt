package com.example.score.ui.scoring

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.score.data.AppDatabase
import com.example.score.data.CsvExportImportHelper
import com.example.score.data.End
import com.example.score.data.MyTargetsImporter
import com.example.score.data.Round
import com.example.score.data.RoundWithEnds
import com.example.score.data.SessionWithRoundsAndEnds
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.data.TrainingSession
import com.example.score.ui.components.BowTypeMarkPalette
import com.example.score.ui.theme.ThemeMode
import com.example.score.ui.util.UiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class InputMode {
    TARGET_CANVAS,
    KEYPAD
}

class ScoringViewModel(application: Application) : AndroidViewModel(application) {

    private val scoreDao = AppDatabase.getInstance(application).scoreDao()
    private val prefs = application.getSharedPreferences("score_app_prefs", Context.MODE_PRIVATE)

    private val _uiEvent = MutableSharedFlow<UiEvent>()
    val uiEvent: SharedFlow<UiEvent> = _uiEvent.asSharedFlow()

    fun emitUiEvent(event: UiEvent) {
        viewModelScope.launch {
            _uiEvent.emit(event)
        }
    }

    private val _themeMode = MutableStateFlow(
        try {
            ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    private val _fontScale = MutableStateFlow(prefs.getFloat("font_scale", 1.0f))
    val fontScale: StateFlow<Float> = _fontScale.asStateFlow()

    fun setFontScale(scale: Float) {
        _fontScale.value = scale
        prefs.edit().putFloat("font_scale", scale).apply()
    }

    private val _loupeMagnification = MutableStateFlow(prefs.getFloat("loupe_magnification", 4.0f))
    val loupeMagnification: StateFlow<Float> = _loupeMagnification.asStateFlow()

    fun setLoupeMagnification(magnification: Float) {
        _loupeMagnification.value = magnification
        prefs.edit().putFloat("loupe_magnification", magnification).apply()
    }

    private val _rcMarkColor = MutableStateFlow(
        prefs.getInt("bow_mark_rc", BowTypeMarkPalette.DEFAULT_RC)
    )
    val rcMarkColor: StateFlow<Int> = _rcMarkColor.asStateFlow()

    private val _cpMarkColor = MutableStateFlow(
        prefs.getInt("bow_mark_cp", BowTypeMarkPalette.DEFAULT_CP)
    )
    val cpMarkColor: StateFlow<Int> = _cpMarkColor.asStateFlow()

    private val _bbMarkColor = MutableStateFlow(
        prefs.getInt("bow_mark_bb", BowTypeMarkPalette.DEFAULT_BB)
    )
    val bbMarkColor: StateFlow<Int> = _bbMarkColor.asStateFlow()

    fun setBowTypeMarkColor(bowType: String, colorArgb: Int) {
        val state = when (bowType) {
            "RC" -> _rcMarkColor
            "CP" -> _cpMarkColor
            "BB" -> _bbMarkColor
            else -> return
        }
        state.value = colorArgb
        prefs.edit().putInt("bow_mark_${bowType.lowercase()}", colorArgb).apply()
    }

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _importingMessage = MutableStateFlow("データを解析・インポートしています。\nしばらくお待ちください...")
    val importingMessage: StateFlow<String> = _importingMessage.asStateFlow()

    private val _pendingExportCsvContent = MutableStateFlow<String?>(null)
    val pendingExportCsvContent: StateFlow<String?> = _pendingExportCsvContent.asStateFlow()

    fun clearPendingExportCsv() {
        _pendingExportCsvContent.value = null
    }

    var editingSession: SessionWithRoundsAndEnds? = null

    private val _sessionsWithRoundsAndEnds = MutableStateFlow<List<SessionWithRoundsAndEnds>>(emptyList())
    val sessionsWithRoundsAndEnds: StateFlow<List<SessionWithRoundsAndEnds>> = _sessionsWithRoundsAndEnds.asStateFlow()

    private val _roundWithEnds = MutableStateFlow<RoundWithEnds?>(null)
    val roundWithEnds: StateFlow<RoundWithEnds?> = _roundWithEnds.asStateFlow()

    private val _sessionWithAllRounds = MutableStateFlow<List<RoundWithEnds>>(emptyList())
    val sessionWithAllRounds: StateFlow<List<RoundWithEnds>> = _sessionWithAllRounds.asStateFlow()

    private val _sessionRounds = MutableStateFlow<List<Round>>(emptyList())
    val sessionRounds: StateFlow<List<Round>> = _sessionRounds.asStateFlow()

    private val _currentGameIndex = MutableStateFlow(0)
    val currentGameIndex: StateFlow<Int> = _currentGameIndex.asStateFlow()

    private val _currentSession = MutableStateFlow<TrainingSession?>(null)
    val currentSession: StateFlow<TrainingSession?> = _currentSession.asStateFlow()

    private val _currentEndIndex = MutableStateFlow(0)
    val currentEndIndex: StateFlow<Int> = _currentEndIndex.asStateFlow()

    private val _inputMode = MutableStateFlow(InputMode.TARGET_CANVAS)
    val inputMode: StateFlow<InputMode> = _inputMode.asStateFlow()

    private val _editingShotId = MutableStateFlow<Long?>(null)
    val editingShotId: StateFlow<Long?> = _editingShotId.asStateFlow()

    private var loadRoundJob: Job? = null
    private var observeSessionJob: Job? = null

    init {
        viewModelScope.launch {
            scoreDao.getAllSessionsWithRoundsAndEnds().collect { list ->
                _sessionsWithRoundsAndEnds.value = list
            }
        }
    }

    fun debugImportZipOnEmulator(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(context.getExternalFilesDir(null), "MyTargets_backup.zip")
            if (file.exists()) {
                val result = MyTargetsImporter.importFromUri(context, Uri.fromFile(file), scoreDao)
                _statusMessage.value = "デバッグインポート完了: ${result.count}件のショット"
                emitUiEvent(UiEvent.ShowToast("デバッグインポート完了: ${result.count}件のショット"))
            } else {
                _statusMessage.value = "ファイルなし: ${file.absolutePath}"
                emitUiEvent(UiEvent.ShowToast("ファイルなし: ${file.absolutePath}"))
            }
        }
    }

    fun createTrainingSession(
        title: String,
        dateMillis: Long,
        distance: String,
        targetType: TargetType,
        arrowsPerEnd: Int,
        totalEnds: Int,
        gameCount: Int,
        bowType: String,
        roundTitles: List<String> = emptyList(),
        onCreated: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val session = TrainingSession(
                title = title.ifBlank { "練習記録" },
                dateMillis = dateMillis
            )
            val sessionId = scoreDao.insertSession(session)
            var firstRoundId: Long? = null

            for (i in 1..gameCount) {
                val round = Round(
                    sessionId = sessionId,
                    targetType = targetType,
                    arrowsPerEnd = arrowsPerEnd,
                    totalEnds = totalEnds,
                    gameNumber = i,
                    roundTitle = roundTitles.getOrNull(i - 1)?.ifBlank { "Round $i" } ?: "Round $i",
                    distance = distance,
                    bowType = bowType
                )
                val roundId = scoreDao.insertRound(round)
                if (i == 1) firstRoundId = roundId

                for (e in 1..totalEnds) {
                    scoreDao.insertEnd(End(roundId = roundId, endNumber = e))
                }
            }

            if (firstRoundId != null) {
                onCreated(firstRoundId)
            }
        }
    }

    fun updateTrainingSession(
        sessionId: Long,
        title: String,
        dateMillis: Long,
        distance: String,
        targetType: TargetType,
        arrowsPerEnd: Int,
        totalEnds: Int,
        gameCount: Int,
        bowType: String,
        roundTitles: List<String> = emptyList(),
        onUpdated: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            scoreDao.updateSessionFields(sessionId, title, dateMillis)
            val existingRounds = scoreDao.getRoundsForSessionSync(sessionId).sortedBy { it.gameNumber }
            val currentRoundCount = existingRounds.size

            for (i in 1..gameCount) {
                if (i <= currentRoundCount) {
                    val existingRound = existingRounds[i - 1]
                    scoreDao.updateRoundFields(
                        existingRound.id,
                        distance,
                        bowType,
                        targetType,
                        arrowsPerEnd,
                        totalEnds,
                        roundTitles.getOrNull(i - 1)?.ifBlank { "Round $i" } ?: "Round $i"
                    )
                } else {
                    val newRound = Round(
                        sessionId = sessionId,
                        targetType = targetType,
                        arrowsPerEnd = arrowsPerEnd,
                        totalEnds = totalEnds,
                        gameNumber = i,
                        roundTitle = roundTitles.getOrNull(i - 1)?.ifBlank { "Round $i" } ?: "Round $i",
                        distance = distance,
                        bowType = bowType
                    )
                    val newRoundId = scoreDao.insertRound(newRound)
                    for (e in 1..totalEnds) {
                        scoreDao.insertEnd(End(roundId = newRoundId, endNumber = e))
                    }
                }
            }

            _currentSession.value = scoreDao.getSessionById(sessionId)
            val updatedRounds = scoreDao.getRoundsForSessionSync(sessionId)
            val firstRoundId = updatedRounds.firstOrNull()?.id
            if (firstRoundId != null) {
                onUpdated(firstRoundId)
            }
        }
    }

    fun loadRound(roundId: Long, onLoaded: () -> Unit = {}) {
        loadRoundJob?.cancel()
        _editingShotId.value = null
        _currentEndIndex.value = 0

        loadRoundJob = viewModelScope.launch {
            var isFirst = true
            scoreDao.getRoundWithEnds(roundId).collect { data ->
                _roundWithEnds.value = data
                if (data != null) {
                    _currentSession.value = scoreDao.getSessionById(data.round.sessionId)
                    observeSession(data.round.sessionId)
                }
                if (isFirst && data != null) {
                    isFirst = false
                    onFirstLoad()
                    onLoaded()
                }
            }
        }
    }

    private fun observeSession(sessionId: Long) {
        observeSessionJob?.cancel()
        observeSessionJob = viewModelScope.launch {
            scoreDao.getRoundsWithEndsForSession(sessionId).collect { list ->
                _sessionWithAllRounds.value = list
                val roundsList = list.map { it.round }.sortedBy { it.gameNumber }
                _sessionRounds.value = roundsList
                val currentRoundId = _roundWithEnds.value?.round?.id
                if (currentRoundId != null) {
                    val idx = roundsList.indexOfFirst { it.id == currentRoundId }
                    if (idx >= 0) _currentGameIndex.value = idx
                }
            }
        }
    }

    fun toggleInputMode() {
        _inputMode.value = if (_inputMode.value == InputMode.TARGET_CANVAS) {
            InputMode.KEYPAD
        } else {
            InputMode.TARGET_CANVAS
        }
    }

    fun selectShotToEdit(shotId: Long?) {
        _editingShotId.value = shotId
    }

    fun selectEnd(endIndex: Int) {
        _currentEndIndex.value = endIndex
        _editingShotId.value = null
    }

    fun addShot(scoringRing: Int, xRatio: Float? = null, yRatio: Float? = null) {
        val currentRoundData = _roundWithEnds.value ?: return
        val ends = currentRoundData.endsWithShots.sortedBy { it.end.endNumber }
        val currentIndex = _currentEndIndex.value

        if (currentIndex < 0 || currentIndex >= ends.size) return
        val currentEndWithShots = ends[currentIndex]

        val maxShots = currentRoundData.round.arrowsPerEnd
        val editingId = _editingShotId.value

        viewModelScope.launch {
            if (editingId != null) {
                val existing = currentEndWithShots.shots.find { it.id == editingId }
                if (existing != null) {
                    scoreDao.insertShot(
                        existing.copy(
                            scoringRing = scoringRing,
                            xRatio = xRatio,
                            yRatio = yRatio
                        )
                    )
                }
                _editingShotId.value = null
            } else {
                if (currentEndWithShots.shots.size >= maxShots) return@launch

                val nextShotNumber = currentEndWithShots.shots.size + 1
                scoreDao.insertShot(
                    Shot(
                        endId = currentEndWithShots.end.id,
                        shotNumber = nextShotNumber,
                        scoringRing = scoringRing,
                        xRatio = xRatio,
                        yRatio = yRatio
                    )
                )
            }
        }
    }

    fun deleteLastShot() {
        val currentRoundData = _roundWithEnds.value ?: return
        val ends = currentRoundData.endsWithShots.sortedBy { it.end.endNumber }
        val currentIndex = _currentEndIndex.value

        if (currentIndex < 0 || currentIndex >= ends.size) return
        val currentEndWithShots = ends[currentIndex]

        if (currentEndWithShots.shots.isEmpty()) return

        val lastShot = currentEndWithShots.shots.maxByOrNull { it.shotNumber } ?: return

        viewModelScope.launch {
            scoreDao.deleteShot(lastShot.id)
            _editingShotId.value = null
        }
    }

    fun nextEnd() {
        val currentRoundData = _roundWithEnds.value ?: return
        val totalEnds = currentRoundData.endsWithShots.size
        if (_currentEndIndex.value < totalEnds - 1) {
            _currentEndIndex.value += 1
            _editingShotId.value = null
        }
    }

    fun previousEnd() {
        if (_currentEndIndex.value > 0) {
            _currentEndIndex.value -= 1
            _editingShotId.value = null
        }
    }

    fun nextGame() {
        val currentRoundData = _roundWithEnds.value ?: return
        val currentSessionId = currentRoundData.round.sessionId
        val currentRoundGameNumber = currentRoundData.round.gameNumber

        viewModelScope.launch {
            val roundsInSession = scoreDao.getRoundsForSessionSync(currentSessionId).sortedBy { it.gameNumber }
            val nextRound = roundsInSession.find { it.gameNumber == currentRoundGameNumber + 1 }
            if (nextRound != null) {
                loadRound(nextRound.id)
            }
        }
    }

    fun previousGame() {
        val currentRoundData = _roundWithEnds.value ?: return
        val currentSessionId = currentRoundData.round.sessionId
        val currentRoundGameNumber = currentRoundData.round.gameNumber

        if (currentRoundGameNumber <= 1) return

        viewModelScope.launch {
            val roundsInSession = scoreDao.getRoundsForSessionSync(currentSessionId).sortedBy { it.gameNumber }
            val prevRound = roundsInSession.find { it.gameNumber == currentRoundGameNumber - 1 }
            if (prevRound != null) {
                loadRound(prevRound.id)
            }
        }
    }

    fun selectGameAndEnd(gameIndex: Int, endIdx: Int) {
        val currentRoundData = _roundWithEnds.value ?: return
        val currentSessionId = currentRoundData.round.sessionId

        viewModelScope.launch {
            val roundsInSession = scoreDao.getRoundsForSessionSync(currentSessionId).sortedBy { it.gameNumber }
            val targetRound = roundsInSession.getOrNull(gameIndex) ?: return@launch

            loadRoundJob?.cancel()
            _editingShotId.value = null
            _currentEndIndex.value = endIdx

            var isFirst = true
            loadRoundJob = viewModelScope.launch {
                scoreDao.getRoundWithEnds(targetRound.id).collect { data ->
                    _roundWithEnds.value = data
                    if (data != null) {
                        _currentSession.value = scoreDao.getSessionById(data.round.sessionId)
                        observeSession(data.round.sessionId)
                    }
                    if (isFirst && data != null) {
                        isFirst = false
                    }
                }
            }
        }
    }

    private fun onFirstLoad() {
        val currentRoundData = _roundWithEnds.value ?: return
        val ends = currentRoundData.endsWithShots.sortedBy { it.end.endNumber }

        for ((index, endWithShots) in ends.withIndex()) {
            if (endWithShots.shots.size < currentRoundData.round.arrowsPerEnd) {
                _currentEndIndex.value = index
                return
            }
        }
        _currentEndIndex.value = (ends.size - 1).coerceAtLeast(0)
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            scoreDao.deleteSession(sessionId)
            _statusMessage.value = "セッションを削除しました"
            emitUiEvent(UiEvent.ShowToast("セッションを削除しました"))
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            scoreDao.deleteAllSessions()
            _sessionsWithRoundsAndEnds.value = emptyList()
            _roundWithEnds.value = null
            _sessionWithAllRounds.value = emptyList()
            _currentSession.value = null
            _statusMessage.value = "すべてのデータを削除しました"
            emitUiEvent(UiEvent.ShowToast("すべてのデータを削除しました"))
        }
    }

    fun exportDataToUri(uri: Uri, context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    CsvExportImportHelper.exportCsvToStream(outputStream, scoreDao)
                }
                _statusMessage.value = "CSVエクスポートが完了しました"
                emitUiEvent(UiEvent.ShowToast("CSVエクスポートが完了しました"))
            } catch (e: Exception) {
                Log.e("ScoringViewModel", "CSV Export Error", e)
                _statusMessage.value = "エクスポート失敗: ${e.localizedMessage}"
                emitUiEvent(UiEvent.ShowToast("エクスポート失敗: ${e.localizedMessage}"))
            }
        }
    }

    fun savePendingCsvToUri(uri: Uri, context: Context) {
        val content = _pendingExportCsvContent.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(content.toByteArray(Charsets.UTF_8))
                }
                _pendingExportCsvContent.value = null
                _statusMessage.value = "CSV保存が完了しました"
                emitUiEvent(UiEvent.ShowToast("CSV保存が完了しました"))
            } catch (e: Exception) {
                Log.e("ScoringViewModel", "Save Pending CSV Error", e)
                _statusMessage.value = "CSV保存失敗: ${e.localizedMessage}"
                emitUiEvent(UiEvent.ShowToast("CSV保存失敗: ${e.localizedMessage}"))
            }
        }
    }

    fun importDataFromUri(uri: Uri, context: Context) {
        _isImporting.value = true
        val isCsv = context.contentResolver.openInputStream(uri)?.use { MyTargetsImporter.isCsvHeader(it) } ?: false
        _importingMessage.value = if (isCsv) {
            "Scoreのバックアップデータを解析・インポートしています。\nしばらくお待ちください..."
        } else {
            "MyTargetsのデータを解析・インポートしています。\nしばらくお待ちください..."
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = MyTargetsImporter.importFromUri(context, uri, scoreDao)
                val successMsg = if (isCsv) "インポートが完了しました（${result.count}件のショット）" else "MyTargetsインポートが完了しました（${result.count}件のショット）"
                _statusMessage.value = successMsg
                if (result.csvContent != null) {
                    _pendingExportCsvContent.value = result.csvContent
                }
                emitUiEvent(UiEvent.ShowToast(successMsg))
            } catch (e: Exception) {
                Log.e("ScoringViewModel", "Import Error", e)
                _statusMessage.value = "インポート失敗: ${e.localizedMessage}"
                emitUiEvent(UiEvent.ShowToast("インポート失敗: ${e.localizedMessage}"))
            } finally {
                _isImporting.value = false
            }
        }
    }
}
