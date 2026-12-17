package com.example.score.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FileWriter
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

data class ImportResult(
    val count: Int,
    val csvContent: String?
)

object MyTargetsImporter {

    private const val TAG = "MyTargetsImporter"

    suspend fun importFromUri(context: Context, uri: Uri, scoreDao: ScoreDao): ImportResult = withContext(Dispatchers.IO) {
        val database = AppDatabase.getInstance(context)
        val isZip = isZipStream(context, uri)

        Log.d(TAG, "importFromUri: isZip=$isZip, uri=$uri")

        if (isZip) {
            try {
                return@withContext importFromZipUri(context, uri, scoreDao, database)
            } catch (e: Exception) {
                Log.e(TAG, "Zip import failed, trying CSV fallback", e)
                val count = database.withTransaction {
                    context.contentResolver.openInputStream(uri)?.use { inputStream ->
                        CsvExportImportHelper.importCsvFromStream(inputStream, scoreDao)
                    } ?: throw e
                }
                return@withContext ImportResult(count, null)
            }
        } else {
            try {
                val count = database.withTransaction {
                    context.contentResolver.openInputStream(uri)?.use { inputStream ->
                        CsvExportImportHelper.importCsvFromStream(inputStream, scoreDao)
                    } ?: 0
                }
                return@withContext ImportResult(count, null)
            } catch (e: Exception) {
                Log.e(TAG, "CSV import failed, trying Zip fallback", e)
                return@withContext importFromZipUri(context, uri, scoreDao, database)
            }
        }
    }

    private fun isZipStream(context: Context, uri: Uri): Boolean {
        try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val header = ByteArray(4)
                val read = inputStream.read(header)
                if (read >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
                    return true
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking magic bytes for zip", e)
        }
        val fileName = getFileName(context, uri).lowercase()
        return fileName.endsWith(".zip") || fileName.endsWith(".db") || fileName.endsWith(".sqlite")
    }

    private suspend fun importFromZipUri(context: Context, uri: Uri, scoreDao: ScoreDao, database: AppDatabase): ImportResult {
        val cacheDbFile = File(context.cacheDir, "temp_mytargets_${System.currentTimeMillis()}.db")
        try {
            var extracted = false
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val fileName = getFileName(context, uri).lowercase()
                if (fileName.endsWith(".db") || fileName.endsWith(".sqlite")) {
                    FileOutputStream(cacheDbFile).use { fos ->
                        inputStream.copyTo(fos)
                    }
                    extracted = true
                } else {
                    extracted = extractDataDbFromZipStream(inputStream, cacheDbFile)
                }
            }

            if (!extracted || !cacheDbFile.exists() || cacheDbFile.length() == 0L) {
                throw IllegalArgumentException("ZIPファイル内に 'data.db' が見つからないか、解凍に失敗しました。")
            }

            Log.d(TAG, "Successfully extracted data.db, size: ${cacheDbFile.length()} bytes")

            return database.withTransaction {
                importFromSqliteDb(cacheDbFile, scoreDao, context)
            }
        } finally {
            if (cacheDbFile.exists()) {
                cacheDbFile.delete()
            }
        }
    }

    private fun extractDataDbFromZipStream(inputStream: InputStream, outputFile: File): Boolean {
        val data = inputStream.readBytes()
        var i = 0
        while (i <= data.size - 30) {
            if (data[i] == 0x50.toByte() && data[i + 1] == 0x4B.toByte() &&
                data[i + 2] == 0x03.toByte() && data[i + 3] == 0x04.toByte()) {

                val compMethod = (data[i + 8].toInt() and 0xFF) or ((data[i + 9].toInt() and 0xFF) shl 8)
                val nameLen = (data[i + 26].toInt() and 0xFF) or ((data[i + 27].toInt() and 0xFF) shl 8)
                val extraLen = (data[i + 28].toInt() and 0xFF) or ((data[i + 29].toInt() and 0xFF) shl 8)

                val nameStart = i + 30
                if (nameStart + nameLen <= data.size) {
                    val nameBytes = data.copyOfRange(nameStart, nameStart + nameLen)
                    val name = String(nameBytes, Charsets.UTF_8).lowercase()

                    if (name.endsWith("data.db") || name.contains("data.db")) {
                        val dataStart = nameStart + nameLen + extraLen
                        if (compMethod == 8) { // DEFLATED
                            val bis = ByteArrayInputStream(data, dataStart, data.size - dataStart)
                            val iis = InflaterInputStream(bis, Inflater(true))
                            FileOutputStream(outputFile).use { fos ->
                                iis.copyTo(fos)
                            }
                            return true
                        } else if (compMethod == 0) { // STORED
                            val compSize = (data[i + 18].toInt() and 0xFF) or
                                    ((data[i + 19].toInt() and 0xFF) shl 8) or
                                    ((data[i + 20].toInt() and 0xFF) shl 16) or
                                    ((data[i + 21].toInt() and 0xFF) shl 24)
                            FileOutputStream(outputFile).use { fos ->
                                fos.write(data, dataStart, compSize)
                            }
                            return true
                        }
                    }
                }
            }
            i++
        }
        return false
    }

    private suspend fun importFromSqliteDb(dbFile: File, scoreDao: ScoreDao, context: Context): ImportResult {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            // 1. Read Bow types
            val bowTypes = mutableMapOf<Long, String>()
            val bowCursor = db.rawQuery("SELECT id, name, type FROM Bow", null)
            bowCursor.use {
                while (it.moveToNext()) {
                    val id = it.getLong(0)
                    val name = it.getString(1) ?: ""
                    val bType = it.getInt(2)
                    val upperName = name.uppercase()
                    val bow = if (bType == 1 || upperName.contains("CP") || upperName.contains("COMPOUND") || upperName.contains("DOMINATOR")) {
                        "CP"
                    } else if (bType == 2 || upperName.contains("BB") || upperName.contains("BAREBOW")) {
                        "BB"
                    } else {
                        "RC"
                    }
                    bowTypes[id] = bow
                }
            }

            // 2. Query all shots joined with end, round, training + actual end count
            val query = """
                SELECT 
                    t.id AS session_id,
                    t.title AS session_title,
                    t.date AS date_str_raw,
                    t.bowId AS bow_id,
                    r.id AS round_id,
                    r.[index] AS round_index,
                    r.distance AS distance_raw,
                    r.shotsPerEnd AS arrows_per_end,
                    r.maxEndCount AS total_ends,
                    (SELECT COUNT(*) FROM [End] e2 WHERE e2.roundId = r.id) AS actual_end_count,
                    r.targetId AS target_id,
                    e.id AS end_id,
                    e.[index] AS end_index,
                    s.id AS shot_id,
                    s.[index] AS shot_index,
                    s.scoringRing AS scoring_ring,
                    s.x AS x_val,
                    s.y AS y_val
                FROM Shot s
                JOIN [End] e ON s.endId = e.id
                JOIN [Round] r ON e.roundId = r.id
                JOIN [Training] t ON r.trainingId = t.id
                ORDER BY t.date ASC, t.id ASC, r.[index] ASC, e.id ASC, s.[index] ASC
            """.trimIndent()

            val cursor = db.rawQuery(query, null)
            val rows = mutableListOf<Map<String, Any?>>()
            cursor.use {
                while (it.moveToNext()) {
                    rows.add(
                        mapOf(
                            "session_id" to it.getLong(0),
                            "session_title" to it.getString(1),
                            "date_str_raw" to it.getString(2),
                            "bow_id" to it.getLong(3),
                            "round_id" to it.getLong(4),
                            "round_index" to it.getInt(5),
                            "distance_raw" to it.getString(6),
                            "arrows_per_end" to it.getInt(7),
                            "total_ends" to it.getInt(8),
                            "actual_end_count" to it.getInt(9),
                            "target_id" to it.getInt(10),
                            "end_id" to it.getLong(11),
                            "end_index" to it.getInt(12),
                            "shot_id" to it.getLong(13),
                            "shot_index" to it.getInt(14),
                            "scoring_ring" to it.getInt(15),
                            "x_val" to it.getFloat(16),
                            "y_val" to it.getFloat(17)
                        )
                    )
                }
            }

            Log.d(TAG, "Fetched ${rows.size} rows from MyTargets sqlite db")

            val sessionMap = mutableMapOf<Long, Long>()
            val roundMap = mutableMapOf<String, Long>()
            val endMap = mutableMapOf<String, Long>()
            val roundEndCounters = mutableMapOf<Long, MutableMap<Long, Int>>()
            val roundShotCounters = mutableMapOf<Long, Int>()

            var importedCount = 0
            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.JAPAN)

            val csvOutputLines = mutableListOf<String>()
            csvOutputLines.add(
                listOf(
                    "session_id", "date_millis", "date_str", "session_title", "round_id", "game_number",
                    "distance", "bow_type", "target_type", "arrows_per_end", "total_ends", "end_id",
                    "end_number", "shot_id", "shot_number", "scoring_ring", "x_ratio", "y_ratio"
                ).joinToString(",")
            )

            for (row in rows) {
                val rawSessionId = row["session_id"] as Long
                val rawTitle = (row["session_title"] as? String)?.trim().let { if (it.isNullOrBlank()) "練習記録" else it }
                val dateRaw = (row["date_str_raw"] as? String)?.trim() ?: "2026-09-05"
                val dateMillis = try {
                    dateFormat.parse(dateRaw)?.time ?: 1788566400000L
                } catch (e: Exception) {
                    1788566400000L
                }
                val dateStrFormatted = SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.JAPAN).format(Date(dateMillis))

                val sessionId = sessionMap.getOrPut(rawSessionId) {
                    scoreDao.insertSession(
                        TrainingSession(
                            title = rawTitle,
                            dateMillis = dateMillis
                        )
                    )
                }

                val rawRoundId = row["round_id"] as Long
                val roundIndex = row["round_index"] as Int
                val gameNumber = roundIndex + 1
                val roundKey = "${sessionId}_$rawRoundId"

                val roundId = roundMap.getOrPut(roundKey) {
                    val distanceRaw = row["distance_raw"] as? String ?: "70m"
                    val distance = cleanDistance(distanceRaw)
                    val bowId = row["bow_id"] as Long
                    val bowType = bowTypes[bowId] ?: "CP"
                    val targetId = row["target_id"] as Int
                    val targetType = when (targetId) {
                        1 -> TargetType.WA_10_RING
                        5 -> TargetType.WA_3_SPOT
                        6 -> TargetType.WA_6_RING
                        13 -> TargetType.WA_FIELD
                        else -> TargetType.WA_10_RING
                    }

                    val rawTotalEnds = (row["total_ends"] as? Int) ?: 0
                    val actualEndCount = (row["actual_end_count"] as? Int) ?: 0
                    val totalEnds = if (rawTotalEnds > 0) rawTotalEnds else if (actualEndCount > 0) actualEndCount else 6

                    val rawShotsPerEnd = (row["arrows_per_end"] as? Int) ?: 6
                    val arrowsPerEnd = if (rawShotsPerEnd > 0) rawShotsPerEnd else 6

                    scoreDao.insertRound(
                        Round(
                            sessionId = sessionId,
                            gameNumber = gameNumber,
                            distance = distance,
                            bowType = bowType,
                            targetType = targetType,
                            arrowsPerEnd = arrowsPerEnd,
                            totalEnds = totalEnds
                        )
                    )
                }

                val rawEndId = row["end_id"] as Long
                val endMapForRound = roundEndCounters.getOrPut(roundId) { mutableMapOf() }
                val endNumber = endMapForRound.getOrPut(rawEndId) { endMapForRound.size + 1 }
                val endKey = "${roundId}_$endNumber"

                val endId = endMap.getOrPut(endKey) {
                    scoreDao.insertEnd(
                        End(
                            roundId = roundId,
                            endNumber = endNumber
                        )
                    )
                }

                val shotCountForEnd = roundShotCounters.getOrPut(endId) { 0 } + 1
                roundShotCounters[endId] = shotCountForEnd
                val shotNumber = shotCountForEnd

                val scoringRing = row["scoring_ring"] as Int
                val targetId = row["target_id"] as Int
                val targetTypeEnum = when (targetId) {
                    1 -> TargetType.WA_10_RING
                    5 -> TargetType.WA_3_SPOT
                    6 -> TargetType.WA_6_RING
                    13 -> TargetType.WA_FIELD
                    else -> TargetType.WA_10_RING
                }
                val targetTypeStr = targetTypeEnum.name

                val rawTotalEnds = (row["total_ends"] as? Int) ?: 0
                val actualEndCount = (row["actual_end_count"] as? Int) ?: 0
                val totalEnds = if (rawTotalEnds > 0) rawTotalEnds else if (actualEndCount > 0) actualEndCount else 6

                val rawShotsPerEnd = (row["arrows_per_end"] as? Int) ?: 6
                val arrowsPerEnd = if (rawShotsPerEnd > 0) rawShotsPerEnd else 6

                val xVal = row["x_val"] as Float
                val yVal = row["y_val"] as Float

                val (xRatio, yRatio) = convertMyTargetsXyToAppCanvas(
                    xSpot = xVal,
                    ySpot = yVal,
                    shotIndex = shotNumber - 1,
                    targetType = targetTypeEnum,
                    arrowsPerEnd = arrowsPerEnd
                )

                scoreDao.insertShot(
                    Shot(
                        endId = endId,
                        shotNumber = shotNumber,
                        scoringRing = scoringRing,
                        xRatio = xRatio,
                        yRatio = yRatio
                    )
                )

                val rawShotId = row["shot_id"] as Long
                csvOutputLines.add(
                    listOf(
                        sessionId, dateMillis, escapeCsv(dateStrFormatted), escapeCsv(rawTitle),
                        roundId, gameNumber, escapeCsv(row["distance_raw"] as? String ?: "70m"), escapeCsv(bowTypes[row["bow_id"] as Long] ?: "CP"), targetTypeStr,
                        arrowsPerEnd, totalEnds, endId, endNumber, rawShotId, shotNumber, scoringRing,
                        if (xRatio != null) "%.4f".format(Locale.US, xRatio) else "",
                        if (yRatio != null) "%.4f".format(Locale.US, yRatio) else ""
                    ).joinToString(",")
                )

                importedCount++
            }

            try {
                val extDir = context.getExternalFilesDir(null)
                if (extDir != null) {
                    val outCsv = File(extDir, "MyTargets_converted_for_Score.csv")
                    FileWriter(outCsv, false).use { fw ->
                        csvOutputLines.forEach { fw.write(it + "\n") }
                    }
                    Log.d(TAG, "Successfully wrote debug CSV to: ${outCsv.absolutePath}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write debug CSV to extDir", e)
            }

            val csvContent = csvOutputLines.joinToString("\n")
            Log.d(TAG, "Successfully imported $importedCount shots from sqlite db")
            return ImportResult(importedCount, csvContent)
        } finally {
            db.close()
        }
    }

    internal fun convertMyTargetsXyToAppCanvas(
        xSpot: Float,
        ySpot: Float,
        shotIndex: Int,
        targetType: TargetType,
        arrowsPerEnd: Int
    ): Pair<Float?, Float?> {
        if (xSpot == 0.0f && ySpot == 0.0f) {
            return null to null
        }
        return if (targetType == TargetType.WA_3_SPOT) {
            if (arrowsPerEnd <= 3) {
                val spotR = 0.24f
                val spotIdx = shotIndex % 3
                val spotCy = when (spotIdx) {
                    0 -> -0.64f
                    1 -> 0.00f
                    else -> 0.64f
                }
                (xSpot * spotR) to (spotCy + ySpot * spotR)
            } else {
                val spotR = 0.26f
                val spotIdx = shotIndex % 6
                val spotCx = if (spotIdx < 3) -0.30f else 0.30f
                val spotSubIdx = spotIdx % 3
                val spotCy = when (spotSubIdx) {
                    0 -> -0.60f
                    1 -> 0.00f
                    else -> 0.60f
                }
                (spotCx + xSpot * spotR) to (spotCy + ySpot * spotR)
            }
        } else {
            xSpot to ySpot
        }
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    private fun cleanDistance(rawDist: String?): String {
        if (rawDist.isNullOrBlank() || rawDist.contains("null", ignoreCase = true) || rawDist.startsWith("-")) {
            return "Custom"
        }
        val lower = rawDist.lowercase()
        if (lower.contains("field")) return "Field"
        val clean = rawDist.replace(" ", "").replace(".0m", "m").replace(".0", "")
        val distWithM = if (!clean.endsWith("m") && clean.all { it.isDigit() }) "${clean}m" else clean
        val standard = setOf("70m", "60m", "50m", "30m", "18m", "Field", "Custom")
        return if (distWithM in standard) distWithM else "Custom"
    }

    private fun getFileName(context: Context, uri: Uri): String {
        var result = ""
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) {
                result = cursor.getString(nameIndex) ?: ""
            }
        }
        if (result.isBlank()) {
            result = uri.lastPathSegment ?: "backup.csv"
        }
        return result
    }
}
