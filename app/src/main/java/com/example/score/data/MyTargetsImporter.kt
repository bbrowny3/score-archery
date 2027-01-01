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

    fun isCsvHeader(inputStream: InputStream): Boolean {
        return try {
            val bytes = ByteArray(512)
            var totalRead = 0
            while (totalRead < 512) {
                val read = inputStream.read(bytes, totalRead, 512 - totalRead)
                if (read <= 0) break
                totalRead += read
            }
            if (totalRead <= 0) return false
            val text = String(bytes, 0, totalRead, Charsets.UTF_8).removePrefix("\uFEFF")
            text.contains("session_id") || text.contains("session_title") || text.contains("round_id") || text.contains("scoring_ring")
        } catch (_: Exception) {
            false
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri, scoreDao: ScoreDao): ImportResult = withContext(Dispatchers.IO) {
        val isCsv = context.contentResolver.openInputStream(uri)?.use { isCsvHeader(it) } ?: false
        if (isCsv) {
            val count = context.contentResolver.openInputStream(uri)?.use { stream ->
                CsvExportImportHelper.importCsvWithTransaction(stream, AppDatabase.getInstance(context), scoreDao)
            } ?: 0
            return@withContext ImportResult(count = count, csvContent = null)
        }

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

    private suspend fun importFromSqliteDb(dbFile: File, scoreDao: ScoreDao, context: Context): ImportResult = withContext(Dispatchers.IO) {
        var count = 0
        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)

            val sessionMap = mutableMapOf<Long, Long>()
            val roundMap = mutableMapOf<Long, Long>()
            val endMap = mutableMapOf<Long, Long>()

            val sessionCursor = db.rawQuery("SELECT _id, title, date FROM training_sessions", null)
            sessionCursor.use { cursor ->
                val idIdx = cursor.getColumnIndex("_id")
                val titleIdx = cursor.getColumnIndex("title")
                val dateIdx = cursor.getColumnIndex("date")

                while (cursor.moveToNext()) {
                    val oldId = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx) ?: "練習記録" else "練習記録"
                    val dateStr = if (dateIdx >= 0) cursor.getString(dateIdx) else null
                    val dateMillis = parseDateStringToMillis(dateStr)

                    val newId = scoreDao.insertSession(
                        TrainingSession(title = title, dateMillis = dateMillis)
                    )
                    if (oldId != 0L) {
                        sessionMap[oldId] = newId
                    }
                }
            }

            val roundCursor = db.rawQuery("SELECT _id, session_id, distance, bow_type, target_type, arrows_per_end, ends FROM rounds", null)
            roundCursor.use { cursor ->
                val idIdx = cursor.getColumnIndex("_id")
                val sIdIdx = cursor.getColumnIndex("session_id")
                val distIdx = cursor.getColumnIndex("distance")
                val bowIdx = cursor.getColumnIndex("bow_type")
                val targetIdx = cursor.getColumnIndex("target_type")
                val arrowsIdx = cursor.getColumnIndex("arrows_per_end")
                val endsIdx = cursor.getColumnIndex("ends")

                val gameCounterMap = mutableMapOf<Long, Int>()

                while (cursor.moveToNext()) {
                    val oldRoundId = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val oldSessionId = if (sIdIdx >= 0) cursor.getLong(sIdIdx) else 0L
                    val newSessionId = sessionMap[oldSessionId] ?: continue

                    val distance = if (distIdx >= 0) cursor.getString(distIdx) ?: "70m" else "70m"
                    val bowType = if (bowIdx >= 0) cursor.getString(bowIdx) ?: "RC" else "RC"
                    val targetTypeName = if (targetIdx >= 0) cursor.getString(targetIdx) ?: "" else ""
                    val arrowsPerEnd = if (arrowsIdx >= 0) cursor.getInt(arrowsIdx) else 6
                    val totalEnds = if (endsIdx >= 0) cursor.getInt(endsIdx) else 6

                    val targetType = when {
                        targetTypeName.contains("FIELD", ignoreCase = true) -> TargetType.WA_FIELD
                        targetTypeName.contains("SIX", ignoreCase = true) || targetTypeName.contains("6", ignoreCase = true) -> TargetType.WA_6_RING
                        targetTypeName.contains("SPOT", ignoreCase = true) || targetTypeName.contains("3", ignoreCase = true) -> TargetType.WA_3_SPOT
                        else -> TargetType.WA_10_RING
                    }

                    val currentGameNumber = (gameCounterMap[newSessionId] ?: 0) + 1
                    gameCounterMap[newSessionId] = currentGameNumber

                    val newRoundId = scoreDao.insertRound(
                        Round(
                            sessionId = newSessionId,
                            roundTitle = "Round $currentGameNumber",
                            targetType = targetType,
                            arrowsPerEnd = arrowsPerEnd,
                            totalEnds = totalEnds,
                            gameNumber = currentGameNumber,
                            distance = distance,
                            bowType = bowType
                        )
                    )
                    if (oldRoundId != 0L) {
                        roundMap[oldRoundId] = newRoundId
                    }
                }
            }

            val endCursor = db.rawQuery("SELECT _id, round_id, end_number FROM ends", null)
            endCursor.use { cursor ->
                val idIdx = cursor.getColumnIndex("_id")
                val rIdIdx = cursor.getColumnIndex("round_id")
                val endNumIdx = cursor.getColumnIndex("end_number")

                while (cursor.moveToNext()) {
                    val oldEndId = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val oldRoundId = if (rIdIdx >= 0) cursor.getLong(rIdIdx) else 0L
                    val newRoundId = roundMap[oldRoundId] ?: continue
                    val endNumber = if (endNumIdx >= 0) cursor.getInt(endNumIdx) else 1

                    val newEndId = scoreDao.insertEnd(
                        End(roundId = newRoundId, endNumber = endNumber)
                    )
                    if (oldEndId != 0L) {
                        endMap[oldEndId] = newEndId
                    }
                }
            }

            val shotCursor = db.rawQuery("SELECT end_id, shot_number, scoring_ring, x_ratio, y_ratio FROM shots", null)
            shotCursor.use { cursor ->
                val endIdIdx = cursor.getColumnIndex("end_id")
                val shotNumIdx = cursor.getColumnIndex("shot_number")
                val ringIdx = cursor.getColumnIndex("scoring_ring")
                val xIdx = cursor.getColumnIndex("x_ratio")
                val yIdx = cursor.getColumnIndex("y_ratio")

                while (cursor.moveToNext()) {
                    val oldEndId = if (endIdIdx >= 0) cursor.getLong(endIdIdx) else 0L
                    val newEndId = endMap[oldEndId] ?: continue
                    val shotNumber = if (shotNumIdx >= 0) cursor.getInt(shotNumIdx) else 1
                    val scoringRing = if (ringIdx >= 0) cursor.getInt(ringIdx) else 0
                    val xRatio = if (xIdx >= 0 && !cursor.isNull(xIdx)) cursor.getFloat(xIdx) else null
                    val yRatio = if (yIdx >= 0 && !cursor.isNull(yIdx)) cursor.getFloat(yIdx) else null

                    scoreDao.insertShot(
                        Shot(
                            endId = newEndId,
                            shotNumber = shotNumber,
                            scoringRing = scoringRing,
                            xRatio = xRatio,
                            yRatio = yRatio
                        )
                    )
                    count++
                }
            }

            ImportResult(count = count)
        } catch (e: Exception) {
            Log.e(TAG, "Error importing MyTargets SQLite DB", e)
            throw IOException("MyTargetsのデータ解析に失敗しました: ${e.message}", e)
        } finally {
            db?.close()
        }
    }

    fun hasZipSignature(inputStream: InputStream): Boolean {
        return try {
            val bytes = ByteArray(4)
            var totalRead = 0
            while (totalRead < 4) {
                val read = inputStream.read(bytes, totalRead, 4 - totalRead)
                if (read <= 0) break
                totalRead += read
            }
            if (totalRead < 4) return false
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
                    (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())
        } catch (_: Exception) {
            false
        }
    }

    fun isZipFile(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { hasZipSignature(it) } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun sanitizeZipBytes(rawBytes: ByteArray): ByteArray {
        val sanitized = rawBytes.copyOf()
        var i = 0
        while (i < sanitized.size - 4) {
            if (sanitized[i] == 0x50.toByte() &&
                sanitized[i + 1] == 0x4B.toByte() &&
                sanitized[i + 2] == 0x03.toByte() &&
                sanitized[i + 3] == 0x04.toByte()
            ) {
                val fileNameLength = (sanitized[i + 26].toInt() and 0xFF) or
                        ((sanitized[i + 27].toInt() and 0xFF) shl 8)
                val extraFieldLength = (sanitized[i + 28].toInt() and 0xFF) or
                        ((sanitized[i + 29].toInt() and 0xFF) shl 8)

                val nameOffset = i + 30
                if (nameOffset + fileNameLength <= sanitized.size) {
                    for (j in nameOffset until (nameOffset + fileNameLength)) {
                        if (sanitized[j] == '/'.code.toByte() || sanitized[j] == '\\'.code.toByte()) {
                            sanitized[j] = '_'.code.toByte()
                        }
                    }
                }
                i += 30 + fileNameLength + extraFieldLength
            } else {
                i++
            }
        }
        return sanitized
    }
}
