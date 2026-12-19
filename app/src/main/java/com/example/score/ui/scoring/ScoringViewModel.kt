package com.example.score.ui.scoring

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.score.data.AppDatabase
import com.example.score.data.CsvExportImportHelper
import com.example.score.data.End
import com.example.score.data.MyTargetsImporter
import com.example.score.data.Round
import com.example.score.data.RoundWithEnds
import com.example.score.data.RoundWithSessionAndEnds
import com.example.score.data.SessionWithRounds
import com.example.score.data.SessionWithRoundsAndEnds
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.data.TrainingSession
import com.example.score.ui.components.BowTypeMarkPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class InputMode {
    TARGET_CANVAS,
    KEYPAD
}

class ScoringViewModel(application: Application) : AndroidViewModel(application) {

    private val scoreDao = AppDatabase.getInstance(application).scoreDao()
    private val prefs = application.getSharedPreferences("score_app_prefs", Context.MODE_PRIVATE)

    private val _fontScale = MutableStateFlow(prefs.getFloat("font_scale", 1.0f))
    val fontScale: StateFlow<Float> = _fontScale.asStateFlow()

    fun setFontScale(scale: Float) {
        _fontScale.value = scale
        prefs.edit().putFloat("font_scale", scale).apply()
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

    fun debugImportZipOnEmulator(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(context.getExternalFilesDir(null), "MyTargets_backup.zip")
            Log.d("DEBUG_ZIP_IMPORT", "ZIP file: ${file.absolutePath}, exists: ${file.exists()}, size: ${file.length()}")
            if (file.exists()) {
                try {
                    scoreDao.deleteAllSessions()
                    val uri = Uri.fromFile(file)
                    val database = AppDatabase.getInstance(context)
                    val result = database.withTransaction {
                        MyTargetsImporter.importFromUri(context, uri, scoreDao)
                    }
                    Log.d("DEBUG_ZIP_IMPORT", "ZIP IMPORT SUCCESS! Count: ${result.count}")
                } catch (e: Exception) {
                    Log.e("DEBUG_ZIP_IMPORT", "ZIP IMPORT FAILED: ${e.message}", e)
                    e.printStackTrace()
                }
            }
        }
    }

    fun debugImportCsvOnEmulator(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(context.getExternalFilesDir(null), "MyTargets_converted_for_Score.csv")
            Log.d("DEBUG_CSV_IMPORT", "CSV file: ${file.absolutePath}, exists: ${file.exists()}, size: ${file.length()}")
            if (file.exists()) {
                try {
                    scoreDao.deleteAllSessions()
                    val database = AppDatabase.getInstance(context)
                    val count = database.withTransaction {
                        file.inputStream().use { inputStream ->
                            CsvExportImportHelper.importCsvFromStream(inputStream, scoreDao)
                        }
                    }
                    Log.d("DEBUG_CSV_IMPORT", "CSV IMPORT SUCCESS! Count: $count")
                } catch (e: Exception) {
                    Log.e("DEBUG_CSV_IMPORT", "CSV IMPORT FAILED: ${e.message}", e)
                }
            }
        }
    }

    fun exportDataToUri(uri: Uri, context: Context) {
        viewModelScope.launch {
            try {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    CsvExportImportHelper.exportCsvToStream(outputStream, scoreDao)
                }
                _statusMessage.value = "データをCSVファイルに正常にエクスポート（保存）しました"
            } catch (e: Exception) {
                _statusMessage.value = "エクスポートに失敗しました: ${e.localizedMessage}"
            }
        }
    }

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _pendingExportCsvContent = MutableStateFlow<String?>(null)
    val pendingExportCsvContent: StateFlow<String?> = _pendingExportCsvContent.asStateFlow()

    fun clearPendingExportCsv() {
        _pendingExportCsvContent.value = null
    }

    private fun isCsvUri(context: Context, uri: Uri): Boolean {
        val uriStr = uri.toString().lowercase()
        if (uriStr.endsWith(".zip") || uriStr.endsWith(".db") || uriStr.endsWith(".sqlite")) return false
        if (uriStr.endsWith(".csv")) return true

        try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIdx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        val displayName = it.getString(nameIdx)?.lowercase() ?: ""
                        if (displayName.endsWith(".csv")) return true
                        if (displayName.endsWith(".zip") || displayName.endsWith(".db") || displayName.endsWith(".sqlite")) return false
                    }
                }
            }
        } catch (_: Exception) {}

        val mimeType = try {
            context.contentResolver.getType(uri)?.lowercase()
        } catch (_: Exception) {
            null
        }
        if (mimeType != null) {
            if (mimeType.contains("csv") || mimeType.contains("text/plain")) return true
            if (mimeType.contains("zip") || mimeType.contains("sqlite") || mimeType.contains("octet-stream")) return false
        }

        return false
    }

    fun importDataFromUri(uri: Uri, context: Context) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val isCsv = isCsvUri(context, uri)
                val count = if (isCsv) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val database = AppDatabase.getInstance(context)
                        database.withTransaction {
                            CsvExportImportHelper.importCsvFromStream(stream, scoreDao)
                        }
                    } ?: 0
                } else {
                    val result = MyTargetsImporter.importFromUri(context, uri, scoreDao)
                    if (result.csvContent != null) {
                        _pendingExportCsvContent.value = result.csvContent
                    }
                    result.count
                }
                _statusMessage.value = "${count}件のショットデータを正常にインポート（読み込み）しました"
            } catch (e: Exception) {
                e.printStackTrace()
                val err = e.localizedMessage ?: e.toString()
                _statusMessage.value = "インポートに失敗しました: $err"
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun savePendingCsvToUri(uri: Uri, context: Context) {
        val content = _pendingExportCsvContent.value ?: return
        viewModelScope.launch {
            try {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(content.toByteArray(Charsets.UTF_8))
                }
                _statusMessage.value = "変換後のCSVファイルを指定先に保存しました"
            } catch (e: Exception) {
                _statusMessage.value = "CSV保存に失敗しました: ${e.localizedMessage}"
            } finally {
                _pendingExportCsvContent.value = null
            }
        }
    }

    private val _currentRoundId = MutableStateFlow<Long?>(null)

    private val _roundWithEnds = MutableStateFlow<RoundWithEnds?>(null)
    val roundWithEnds: StateFlow<RoundWithEnds?> = _roundWithEnds.asStateFlow()

    private val _currentSession = MutableStateFlow<TrainingSession?>(null)
    val currentSession: StateFlow<TrainingSession?> = _currentSession.asStateFlow()

    private val _sessionWithAllRounds = MutableStateFlow<List<RoundWithEnds>>(emptyList())
    val sessionWithAllRounds: StateFlow<List<RoundWithEnds>> = _sessionWithAllRounds.asStateFlow()

    private val _currentEndIndex = MutableStateFlow(0)
    val currentEndIndex: StateFlow<Int> = _currentEndIndex.asStateFlow()

    private val _inputMode = MutableStateFlow(InputMode.TARGET_CANVAS)
    val inputMode: StateFlow<InputMode> = _inputMode.asStateFlow()

    private val _editingShotId = MutableStateFlow<Long?>(null)
    val editingShotId: StateFlow<Long?> = _editingShotId.asStateFlow()

    private val _sessionRounds = MutableStateFlow<List<Round>>(emptyList())
    val sessionRounds: StateFlow<List<Round>> = _sessionRounds.asStateFlow()

    private val _currentGameIndex = MutableStateFlow(0)
    val currentGameIndex: StateFlow<Int> = _currentGameIndex.asStateFlow()

    private val _sessionsWithRounds = MutableStateFlow<List<SessionWithRounds>>(emptyList())
    val sessionsWithRounds: StateFlow<List<SessionWithRounds>> = _sessionsWithRounds.asStateFlow()

    private val _sessionsWithRoundsAndEnds = MutableStateFlow<List<SessionWithRoundsAndEnds>>(emptyList())
    val sessionsWithRoundsAndEnds: StateFlow<List<SessionWithRoundsAndEnds>> = _sessionsWithRoundsAndEnds.asStateFlow()

    private val _roundsWithSessionAndEnds = MutableStateFlow<List<RoundWithSessionAndEnds>>(emptyList())
    val roundsWithSessionAndEnds: StateFlow<List<RoundWithSessionAndEnds>> = _roundsWithSessionAndEnds.asStateFlow()

    private var observeRoundJob: Job? = null
    private var observeSessionJob: Job? = null

    init {
        viewModelScope.launch {
            scoreDao.getAllSessionsWithRounds().collect { list ->
                _sessionsWithRounds.value = list
            }
        }
        viewModelScope.launch {
            scoreDao.getAllSessionsWithRoundsAndEnds().collect { list ->
                _sessionsWithRoundsAndEnds.value = list
            }
        }
        viewModelScope.launch {
            scoreDao.getAllRoundsWithSessionAndEnds().collect { list ->
                _roundsWithSessionAndEnds.value = list
            }
        }
    }

    fun selectShotToEdit(shot: Shot) {
        _editingShotId.value = shot.id
    }

    fun cancelEdit() {
        _editingShotId.value = null
    }

    var editingSession: SessionWithRoundsAndEnds? = null

    fun updateTrainingSession(
        sessionId: Long,
        title: String,
        dateMillis: Long,
        distance: String,
        targetType: TargetType,
        arrowsPerEnd: Int,
        totalEnds: Int,
        gameCount: Int,
        bowType: String = "RC",
        roundTitles: List<String> = emptyList(),
        onUpdated: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            scoreDao.updateSessionFields(sessionId, title, dateMillis)

            val existingRounds = scoreDao.getRoundsForSessionSync(sessionId)
            if (existingRounds.isNotEmpty()) {
                for (r in existingRounds) {
                    scoreDao.updateRoundFields(
                        roundId = r.id,
                        distance = distance,
                        bowType = bowType,
                        targetType = targetType,
                        arrowsPerEnd = arrowsPerEnd,
                        totalEnds = totalEnds
                    )
                }
                val firstRoundId = existingRounds.first().id
                observeRound(firstRoundId) {
                    onUpdated(firstRoundId)
                }
            } else {
                createTrainingSession(title, dateMillis, distance, targetType, arrowsPerEnd, totalEnds, gameCount, bowType, roundTitles, onUpdated)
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
        bowType: String = "RC",
        roundTitles: List<String> = emptyList(),
        onCreated: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val sessionId = scoreDao.insertSession(
                TrainingSession(
                    title = title,
                    dateMillis = dateMillis
                )
            )

            for (gameNum in 1..gameCount) {
                val roundId = scoreDao.insertRound(
                    Round(
                        sessionId = sessionId,
                        distance = distance,
                        bowType = bowType,
                        targetType = targetType,
                        arrowsPerEnd = arrowsPerEnd,
                        totalEnds = totalEnds,
                        gameNumber = gameNum
                    )
                )
                for (endNum in 1..totalEnds) {
                    scoreDao.insertEnd(End(roundId = roundId, endNumber = endNum))
                }
            }

            val sessionRoundsList = scoreDao.getRoundsForSessionSync(sessionId)
            _sessionRounds.value = sessionRoundsList
            _currentGameIndex.value = 0

            val firstRoundId = sessionRoundsList.firstOrNull()?.id ?: 0L
            _currentRoundId.value = firstRoundId
            _currentEndIndex.value = 0
            observeRound(firstRoundId) {
                onCreated(firstRoundId)
            }
        }
    }

    fun loadRound(roundId: Long, onLoaded: () -> Unit = {}) {
        _currentRoundId.value = roundId
        viewModelScope.launch {
            val data = scoreDao.getRoundWithEndsSync(roundId)
            if (data != null) {
                val sessionRoundsList = scoreDao.getRoundsForSessionSync(data.round.sessionId)
                _sessionRounds.value = sessionRoundsList
                val idx = sessionRoundsList.indexOfFirst { it.id == roundId }
                _currentGameIndex.value = if (idx >= 0) idx else 0
            }
            observeRound(roundId, onLoaded)
        }
    }

    private fun observeRound(roundId: Long, onFirstLoad: () -> Unit = {}) {
        observeRoundJob?.cancel()
        observeRoundJob = viewModelScope.launch {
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
                }
            }
        }
    }

    private fun observeSession(sessionId: Long) {
        observeSessionJob?.cancel()
        observeSessionJob = viewModelScope.launch {
            scoreDao.getRoundsWithEndsForSession(sessionId).collect { list ->
                _sessionWithAllRounds.value = list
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
        val shots = currentEndWithShots.shots.sortedBy { it.shotNumber }

        if (shots.isNotEmpty()) {
            val lastShot = shots.last()
            viewModelScope.launch {
                scoreDao.deleteShot(lastShot.id)
            }
        }
    }

    fun nextEnd(onFinishSession: () -> Unit = {}) {
        _editingShotId.value = null
        val endsCount = _roundWithEnds.value?.endsWithShots?.size ?: 0
        val currentEnd = _currentEndIndex.value

        if (currentEnd < endsCount - 1) {
            _currentEndIndex.value += 1
        } else {
            // Reached end of current game! Check if there is a next game in this session
            val games = _sessionRounds.value
            val currentGIndex = _currentGameIndex.value
            if (currentGIndex < games.size - 1) {
                val nextGameIndex = currentGIndex + 1
                val nextRoundId = games[nextGameIndex].id
                _currentGameIndex.value = nextGameIndex
                _currentRoundId.value = nextRoundId
                _currentEndIndex.value = 0
                observeRound(nextRoundId)
            } else {
                // Last end of last game!
                onFinishSession()
            }
        }
    }

    fun previousEnd() {
        _editingShotId.value = null
        val currentEnd = _currentEndIndex.value
        if (currentEnd > 0) {
            _currentEndIndex.value -= 1
        } else {
            // Check if there is a previous game in this session
            val games = _sessionRounds.value
            val currentGIndex = _currentGameIndex.value
            if (currentGIndex > 0) {
                val prevGameIndex = currentGIndex - 1
                val prevRoundId = games[prevGameIndex].id
                _currentGameIndex.value = prevGameIndex
                _currentRoundId.value = prevRoundId
                val prevRoundEndsCount = games[prevGameIndex].totalEnds
                _currentEndIndex.value = (prevRoundEndsCount - 1).coerceAtLeast(0)
                observeRound(prevRoundId)
            }
        }
    }

    fun selectEnd(index: Int) {
        _editingShotId.value = null
        val endsCount = _roundWithEnds.value?.endsWithShots?.size ?: 0
        if (index in 0 until endsCount) {
            _currentEndIndex.value = index
        }
    }

    fun selectGameAndEnd(gameIndex: Int, endIndex: Int) {
        editingSession = null
        val games = _sessionRounds.value
        if (gameIndex in games.indices) {
            val targetRoundId = games[gameIndex].id
            _currentGameIndex.value = gameIndex
            _currentRoundId.value = targetRoundId
            _currentEndIndex.value = endIndex
            observeRound(targetRoundId)
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            scoreDao.deleteSession(sessionId)
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            scoreDao.deleteAllSessions()
            _statusMessage.value = "すべてのデータを削除しました"
        }
    }

    fun deleteCurrentSession(onDeleted: () -> Unit) {
        val roundData = _roundWithEnds.value ?: return
        viewModelScope.launch {
            scoreDao.deleteSession(roundData.round.sessionId)
            onDeleted()
        }
    }
}
