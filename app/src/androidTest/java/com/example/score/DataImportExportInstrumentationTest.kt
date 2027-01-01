package com.example.score

import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.score.data.AppDatabase
import com.example.score.data.CsvExportImportHelper
import com.example.score.data.End
import com.example.score.data.Round
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.data.TrainingSession
import com.example.score.ui.scoring.ScoringViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class DataImportExportInstrumentationTest {

    @get:Rule
    val composeRule = androidx.compose.ui.test.junit4.createAndroidComposeRule<MainActivity>()

    private val context by lazy { InstrumentationRegistry.getInstrumentation().targetContext }
    private val dao by lazy { AppDatabase.getInstance(context).scoreDao() }
    private val viewModel by lazy {
        ViewModelProvider(composeRule.activity)[ScoringViewModel::class.java]
    }

    @Before
    fun clearDatabase() {
        runBlocking { dao.deleteAllSessions() }
        composeRule.waitForIdle()
    }

    @Test
    fun ts09_exportProducesSpecifiedEighteenColumnBackupWithQuotedTitle() {
        seedShotSession("記録, \"大会\"")
        val output = ByteArrayOutputStream()
        runBlocking { CsvExportImportHelper.exportCsvToStream(output, dao) }

        val csv = output.toString(Charsets.UTF_8.name())
        val header = csv.lineSequence().first().split(',')
        assertEquals("CSV backup header must have the 18 columns specified by TS-09", 18, header.size)
        assertTrue(csv.contains("\"記録, \"\"大会\"\"\""))
    }

    @Test
    fun ts10_01_csvImportRestoresSessionRoundsEndsAndShotValuesOnDevice() {
        seedShotSession("CSV round trip")
        val original = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().single() }
        val output = ByteArrayOutputStream()
        runBlocking { CsvExportImportHelper.exportCsvToStream(output, dao) }

        runBlocking { dao.deleteAllSessions() }
        val file = writeImportFile("round-trip.csv", output.toByteArray())
        openSettings()
        viewModel.importDataFromUri(Uri.fromFile(file), context)

        composeRule.waitUntil(15_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .any { session ->
                        session.session.title == "CSV round trip" &&
                            session.roundsWithEnds.sumOf { round ->
                                round.endsWithShots.sumOf { end -> end.shots.size }
                            } == 3
                    }
            }
        }
        val restored = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().single() }
        assertEquals(original.session.title, restored.session.title)
        assertEquals(1, restored.roundsWithEnds.size)
        assertEquals(2, restored.roundsWithEnds.single().endsWithShots.size)
        assertEquals(
            listOf(0, 1, 2),
            restored.roundsWithEnds.single().endsWithShots
                .sortedBy { it.end.endNumber }
                .flatMap { it.shots.sortedBy(Shot::shotNumber) }
                .map { it.scoringRing }
        )
    }

    @Test
    fun ts10_02_malformedZipFailureLeavesDatabaseUnchangedAndReportsFailure() {
        seedShotSession("Keep existing")
        val file = writeImportFile("broken-backup.zip", "not a zip".toByteArray())
        openSettings()
        viewModel.importDataFromUri(Uri.fromFile(file), context)

        composeRule.waitUntil(10_000) {
            !viewModel.isImporting.value
        }
        assertEquals(1, runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().size })
        assertTrue(viewModel.statusMessage.value.orEmpty().startsWith("インポート失敗:"))
    }

    @Test
    fun ts10_02_validMyTargetsZipWithNestedDatabaseEntryImportsSafely() {
        val databaseFile = createMyTargetsFixture()
        val zipFile = File(context.cacheDir, "mytargets-valid.zip")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("../nested/data.db"))
            FileInputStream(databaseFile).use { it.copyTo(zip) }
            zip.closeEntry()
        }
        openSettings()
        viewModel.importDataFromUri(Uri.fromFile(zipFile), context)

        composeRule.waitUntil(10_000) {
            runBlocking {
                dao.getAllSessionsWithRoundsAndEndsSync()
                    .any { session ->
                        session.session.title == "MyTargets fixture" &&
                            session.roundsWithEnds.sumOf { round ->
                                round.endsWithShots.sumOf { end -> end.shots.size }
                            } == 1
                    }
            }
        }
        composeRule.waitUntil(10_000) { !viewModel.isImporting.value }
        val imported = runBlocking {
            dao.getAllSessionsWithRoundsAndEndsSync().single()
        }
        assertEquals(1, imported.roundsWithEnds.size)
        assertEquals(
            listOf(2),
            imported.roundsWithEnds.single().endsWithShots.flatMap { it.shots }.map { it.scoringRing }
        )
        assertTrue(!viewModel.isImporting.value)
    }

    @Test
    fun ts10_03_importRestoresOddEndNumbersWithoutCreatingDuplicateEnds() {
        val csv = buildString {
            appendLine("session_id,date_millis,date_str,session_title,round_id,game_number,distance,bow_type,target_type,arrows_per_end,total_ends,end_id,end_number,shot_id,shot_number,scoring_ring,x_ratio,y_ratio")
            appendLine("7,1800000000000,2027/01/01,Odd ends,9,1,70m,RC,WA_10_RING,3,3,30,1,101,1,1,0.0,0.0")
            appendLine("7,1800000000000,2027/01/01,Odd ends,9,1,70m,RC,WA_10_RING,3,3,32,3,103,1,3,0.0,0.0")
        }
        val imported = runBlocking {
            CsvExportImportHelper.importCsvWithTransaction(
                ByteArrayInputStream(csv.toByteArray()),
                AppDatabase.getInstance(context),
                dao
            )
        }

        assertEquals(2, imported)
        val session = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().single() }
        assertEquals(listOf(1, 2, 3), session.roundsWithEnds.single().endsWithShots.map { it.end.endNumber })
        assertEquals(listOf(1, 3), session.roundsWithEnds.single().endsWithShots
            .filter { it.shots.isNotEmpty() }
            .map { it.end.endNumber })
    }

    @Test
    fun ts10_04_exportedCsvIsImportedWithoutMyTargetsParserFailure() {
        seedShotSession("CSV route")
        val output = ByteArrayOutputStream()
        runBlocking { CsvExportImportHelper.exportCsvToStream(output, dao) }
        val file = writeImportFile("csv-route.csv", output.toByteArray())
        runBlocking { dao.deleteAllSessions() }
        openSettings()

        viewModel.importDataFromUri(Uri.fromFile(file), context)
        composeRule.waitUntil(10_000) {
            !viewModel.isImporting.value &&
                runBlocking {
                    dao.getAllSessionsWithRoundsAndEndsSync()
                        .any { it.session.title == "CSV route" }
                }
        }

        val imported = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync() }
        assertEquals(1, imported.size)
        assertEquals("CSV route", imported.single().session.title)
        assertEquals(3, imported.single().roundsWithEnds.sumOf { round ->
            round.endsWithShots.sumOf { end -> end.shots.size }
        })
        assertTrue(viewModel.statusMessage.value.orEmpty().startsWith("インポートが完了しました"))
    }

    @Test
    fun ts10_05_bulkCsvImportWritesAllRowsThroughRoomTransaction() {
        val rowCount = 250
        val csv = buildString {
            appendLine("session_id,date_millis,date_str,session_title,round_id,game_number,distance,bow_type,target_type,arrows_per_end,total_ends,end_id,end_number,shot_id,shot_number,scoring_ring,x_ratio,y_ratio")
            repeat(rowCount) { index ->
                appendLine("1,1800000000000,2027/01/01,bulk,1,1,70m,RC,WA_10_RING,$rowCount,1,1,1,${index + 1},${index + 1},5,0.0,0.0")
            }
        }

        val imported = runBlocking {
            CsvExportImportHelper.importCsvWithTransaction(
                ByteArrayInputStream(csv.toByteArray()),
                AppDatabase.getInstance(context),
                dao
            )
        }
        assertEquals(rowCount, imported)
        val saved = runBlocking { dao.getAllSessionsWithRoundsAndEndsSync().single() }
        assertEquals(
            rowCount,
            saved.roundsWithEnds.sumOf { round ->
                round.endsWithShots.sumOf { end -> end.shots.size }
            }
        )
    }

    @Test
    fun ts16_04_csvImportDialogUsesScoreBackupMessage() {
        openSettings()
        val file = writeImportFile("slow-import.csv", bulkCsv(3_000).toByteArray())
        viewModel.importDataFromUri(Uri.fromFile(file), context)

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("データインポート中")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("データインポート中").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Scoreのバックアップデータを解析・インポートしています。\nしばらくお待ちください..."
        ).assertIsDisplayed()
        composeRule.waitUntil(10_000) { !viewModel.isImporting.value }
    }

    private fun openSettings() {
        composeRule.onNodeWithText("⚙️").performClick()
        composeRule.onNodeWithText("設定").assertIsDisplayed()
    }

    private fun waitForImportedShotCount(expected: Int) {
        composeRule.waitUntil(10_000) {
            runBlocking {
                val sessions = dao.getAllSessionsWithRoundsAndEndsSync()
                sessions.sumOf { session ->
                    session.roundsWithEnds.sumOf { round ->
                        round.endsWithShots.sumOf { end -> end.shots.size }
                    }
                } == expected
            }
        }
    }

    private fun seedShotSession(title: String) {
        runBlocking {
            val sessionId = dao.insertSession(
                TrainingSession(title = title, dateMillis = 1_800_000_000_000L)
            )
            val roundId = dao.insertRound(
                Round(
                    sessionId = sessionId,
                    distance = "70m",
                    targetType = TargetType.WA_10_RING,
                    arrowsPerEnd = 3,
                    totalEnds = 2,
                    bowType = "RC"
                )
            )
            val firstEnd = dao.insertEnd(End(roundId = roundId, endNumber = 1))
            val secondEnd = dao.insertEnd(End(roundId = roundId, endNumber = 2))
            listOf(
                Shot(endId = firstEnd, shotNumber = 1, scoringRing = 0, xRatio = 0f, yRatio = 0f),
                Shot(endId = firstEnd, shotNumber = 2, scoringRing = 1, xRatio = 0.1f, yRatio = 0f),
                Shot(endId = secondEnd, shotNumber = 1, scoringRing = 2, xRatio = 0.2f, yRatio = 0f)
            ).forEach { dao.insertShot(it) }
        }
    }

    private fun writeImportFile(name: String, data: ByteArray): File =
        File(context.cacheDir, name).apply { writeBytes(data) }

    private fun createMyTargetsFixture(): File {
        val file = File(context.cacheDir, "mytargets-fixture.db")
        file.delete()
        val database = SQLiteDatabase.openOrCreateDatabase(file, null)
        database.execSQL("CREATE TABLE training_sessions (_id INTEGER PRIMARY KEY, title TEXT, date TEXT)")
        database.execSQL(
            "CREATE TABLE rounds (_id INTEGER PRIMARY KEY, session_id INTEGER, distance TEXT, bow_type TEXT, target_type TEXT, arrows_per_end INTEGER, ends INTEGER)"
        )
        database.execSQL("CREATE TABLE ends (_id INTEGER PRIMARY KEY, round_id INTEGER, end_number INTEGER)")
        database.execSQL(
            "CREATE TABLE shots (_id INTEGER PRIMARY KEY, end_id INTEGER, shot_number INTEGER, scoring_ring INTEGER, x_ratio REAL, y_ratio REAL)"
        )
        database.execSQL("INSERT INTO training_sessions VALUES (1, 'MyTargets fixture', '2026-12-01')")
        database.execSQL("INSERT INTO rounds VALUES (2, 1, '70m', 'RC', 'WA_10_RING', 3, 1)")
        database.execSQL("INSERT INTO ends VALUES (3, 2, 1)")
        database.execSQL("INSERT INTO shots VALUES (4, 3, 1, 2, 0.1, 0.2)")
        database.close()
        return file
    }

    private fun bulkCsv(rowCount: Int): String = buildString {
        appendLine("session_id,date_millis,date_str,session_title,round_id,game_number,distance,bow_type,target_type,total_ends,end_number,shot_number,scoring_ring")
        repeat(rowCount) { index ->
            appendLine("1,1800000000000,2027/01/01,bulk,1,1,70m,RC,WA_10_RING,1,1,${index + 1},5")
        }
    }
}
