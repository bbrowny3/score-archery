package com.example.score.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

data class ImportResult(
    val count: Int,
    val csvContent: String? = null
)

object MyTargetsImporter {

    private const val TAG = "MyTargetsImporter"

    fun parseDateStringToMillis(dateStr: String?): Long {
        if (dateStr.isNullOrBlank()) return System.currentTimeMillis()
        val raw = dateStr.trim()

        raw.toLongOrNull()?.let {
            return if (it < 10000000000L) it * 1000L else it
        }
        raw.toDoubleOrNull()?.toLong()?.let {
            return if (it < 10000000000L) it * 1000L else it
        }

        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy/MM/dd HH:mm",
            "yyyy/MM/dd",
            "yyyy.MM.dd HH:mm:ss",
            "yyyy.MM.dd"
        )

        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.JAPAN)
                val d = sdf.parse(raw)
                if (d != null) return d.time
            } catch (_: Exception) {}
        }

        return System.currentTimeMillis()
    }

    suspend fun importFromUri(context: Context, uri: Uri, scoreDao: ScoreDao): ImportResult = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "my_targets_temp_${System.currentTimeMillis()}")
        if (!tempDir.mkdirs() && !tempDir.isDirectory) {
            throw IOException("一時ファイル用のフォルダーを作成できません")
        }

        try {
            val isZip = isZipFile(context, uri)
            var sqliteDbFile: File? = null

            if (isZip) {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IOException("選択したZIPファイルを開けません")
                val sanitizedBytes = sanitizeZipBytes(rawBytes)
                val zipFileTemp = File(tempDir, "backup.zip")
                FileOutputStream(zipFileTemp).use { it.write(sanitizedBytes) }

                ZipInputStream(zipFileTemp.inputStream()).use { zipStream ->
                    var selectedPriority = 0
                    var entry = zipStream.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory) {
                            val cleanName = name.removePrefix("/").removePrefix("\\").removePrefix("_")
                            val isDatabase = cleanName.endsWith(".db", ignoreCase = true)
                            val priority = when {
                                cleanName.equals("data.db", ignoreCase = true) -> 2
                                isDatabase -> 1
                                else -> 0
                            }
                            if (priority >= selectedPriority) {
                                val outFile = File(tempDir, "data.db")
                                FileOutputStream(outFile).use { out ->
                                    zipStream.copyTo(out)
                                }
                                sqliteDbFile = outFile
                                selectedPriority = priority
                            }
                        }
                        entry = zipStream.nextEntry
                    }
                }
            } else {
                val outFile = File(tempDir, "data.db")
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("選択したファイルを開けません")
                inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                sqliteDbFile = outFile
            }

            val targetFile = sqliteDbFile
            if (targetFile != null && targetFile.exists()) {
                importFromSqliteDb(targetFile, scoreDao, context)
            } else {
                throw IOException("ZIP内にMyTargetsのdata.dbが見つかりません")
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    internal fun sanitizeZipBytes(inputBytes: ByteArray): ByteArray {
        val target1 = "/data.db".toByteArray(Charsets.UTF_8)
        val replacement1 = "_data.db".toByteArray(Charsets.UTF_8)
        val target2 = "\\data.db".toByteArray(Charsets.UTF_8)

        var bytes = replaceBytes(inputBytes, target1, replacement1)
        bytes = replaceBytes(bytes, target2, replacement1)
        return bytes
    }

    private fun replaceBytes(inputBytes: ByteArray, target: ByteArray, replacement: ByteArray): ByteArray {
        val output = mutableListOf<Byte>()
        var i = 0
        while (i < inputBytes.size) {
            var matched = true
            if (i <= inputBytes.size - target.size) {
                for (j in target.indices) {
                    if (inputBytes[i + j] != target[j]) {
                        matched = false
                        break
                    }
                }
            } else {
                matched = false
            }

            if (matched) {
                for (b in replacement) {
                    output.add(b)
                }
                i += target.size
            } else {
                output.add(inputBytes[i])
                i++
            }
        }
        return output.toByteArray()
    }

    private fun isZipFile(context: Context, uri: Uri): Boolean {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("選択したファイルを開けません")
        return inputStream.use(::hasZipSignature)
    }

    internal fun hasZipSignature(input: InputStream): Boolean {
        val header = ByteArray(4)
        var offset = 0
        while (offset < header.size) {
            val read = input.read(header, offset, header.size - offset)
            if (read < 0) return false
            if (read == 0) {
                val nextByte = input.read()
                if (nextByte < 0) return false
                header[offset++] = nextByte.toByte()
            } else {
                offset += read
            }
        }

        return header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                (
                        (header[2] == 0x03.toByte() && header[3] == 0x04.toByte()) ||
                                (header[2] == 0x05.toByte() && header[3] == 0x06.toByte()) ||
                                (header[2] == 0x07.toByte() && header[3] == 0x08.toByte())
                        )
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

            // 2. Query all shots joined with end, round, training + actual end count & max shots per end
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
                    (SELECT MAX(cnt) FROM (SELECT COUNT(*) AS cnt FROM Shot s2 JOIN [End] e3 ON s2.endId = e3.id WHERE e3.roundId = r.id GROUP BY s2.endId)) AS max_shots_per_end,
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
                            "max_shots_per_end" to (if (it.isNull(10)) 0 else it.getInt(10)),
                            "target_id" to it.getInt(11),
                            "end_id" to it.getLong(12),
                            "end_index" to it.getInt(13),
                            "shot_id" to it.getLong(14),
                            "shot_index" to it.getInt(15),
                            "scoring_ring" to it.getInt(16),
                            "x_val" to it.getFloat(17),
                            "y_val" to it.getFloat(18)
                        )
                    )
                }
            }

            Log.d(TAG, "Fetched ${rows.size} rows from MyTargets sqlite db")

            val sessionMap = mutableMapOf<Long, Long>()
            val roundMap = mutableMapOf<String, Long>()
            val endMap = mutableMapOf<String, Long>()
            val roundEndCounters = mutableMapOf<Long, MutableMap<Long, Int>>()

            var importedCount = 0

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
                val dateRaw = (row["date_str_raw"] as? String)?.trim()
                val dateMillis = parseDateStringToMillis(dateRaw)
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

                    val rawShotsPerEnd = (row["arrows_per_end"] as? Int) ?: 0
                    val maxShotsPerEnd = (row["max_shots_per_end"] as? Int) ?: 0
                    val arrowsPerEnd = if (rawShotsPerEnd > 0) rawShotsPerEnd else if (maxShotsPerEnd > 0) maxShotsPerEnd else 6

                    val rId = scoreDao.insertRound(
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

                    for (eNum in 1..totalEnds) {
                        val eId = scoreDao.insertEnd(End(roundId = rId, endNumber = eNum))
                        endMap["${rId}_$eNum"] = eId
                    }

                    rId
                }

                val rawEndId = row["end_id"] as Long
                val endMapForRound = roundEndCounters.getOrPut(roundId) { mutableMapOf() }
                val endNumber = endMapForRound.getOrPut(rawEndId) { endMapForRound.size + 1 }

                val endId = endMap["${roundId}_$endNumber"] ?: scoreDao.insertEnd(
                    End(roundId = roundId, endNumber = endNumber)
                ).also { endMap["${roundId}_$endNumber"] = it }

                val shotIndex = row["shot_index"] as Int
                val shotNumber = shotIndex + 1
                val scoringRing = row["scoring_ring"] as Int

                val xVal = row["x_val"] as Float
                val yVal = row["y_val"] as Float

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
                val rawShotsPerEnd = (row["arrows_per_end"] as? Int) ?: 0
                val maxShotsPerEnd = (row["max_shots_per_end"] as? Int) ?: 0
                val arrowsPerEnd = if (rawShotsPerEnd > 0) rawShotsPerEnd else if (maxShotsPerEnd > 0) maxShotsPerEnd else 6

                val (xRatio, yRatio) = convertMyTargetsXyToAppCanvas(xVal, yVal, shotIndex, targetType, arrowsPerEnd)

                scoreDao.insertShot(
                    Shot(
                        endId = endId,
                        shotNumber = shotNumber,
                        scoringRing = scoringRing,
                        xRatio = xRatio,
                        yRatio = yRatio
                    )
                )
                importedCount++

                val rawTotalEnds = (row["total_ends"] as? Int) ?: 0
                val actualEndCount = (row["actual_end_count"] as? Int) ?: 0
                val totalEnds = if (rawTotalEnds > 0) rawTotalEnds else if (actualEndCount > 0) actualEndCount else 6

                val csvLine = listOf(
                    sessionId,
                    dateMillis,
                    escapeCsv(dateStrFormatted),
                    escapeCsv(rawTitle),
                    roundId,
                    gameNumber,
                    escapeCsv(distance),
                    escapeCsv(bowType),
                    targetType.name,
                    arrowsPerEnd,
                    totalEnds,
                    endId,
                    endNumber,
                    shotIndex,
                    shotNumber,
                    scoringRing,
                    xRatio?.toString() ?: "",
                    yRatio?.toString() ?: ""
                ).joinToString(",")
                csvOutputLines.add(csvLine)
            }

            val csvContent = csvOutputLines.joinToString("\n")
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
        val regex = Regex("(\\d+)\\s*m?")
        val match = regex.find(rawDist)
        return if (match != null) {
            "${match.groupValues[1]}m"
        } else {
            rawDist
        }
    }
}
