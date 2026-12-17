package com.example.score.data

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExportImportHelper {

    private val CSV_HEADER = listOf(
        "session_id",
        "date_millis",
        "date_str",
        "session_title",
        "round_id",
        "game_number",
        "distance",
        "bow_type",
        "target_type",
        "arrows_per_end",
        "total_ends",
        "end_id",
        "end_number",
        "shot_id",
        "shot_number",
        "scoring_ring",
        "x_ratio",
        "y_ratio"
    ).joinToString(",")

    suspend fun exportCsvToStream(outputStream: OutputStream, scoreDao: ScoreDao) {
        val sessionsList = scoreDao.getAllSessionsWithRoundsAndEndsSync()
        val dateFormat = SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.JAPAN)
        val writer = OutputStreamWriter(outputStream, Charsets.UTF_8)

        writer.write(CSV_HEADER)
        writer.write("\n")

        for (sessionItem in sessionsList) {
            val session = sessionItem.session
            val dateStr = dateFormat.format(Date(session.dateMillis))

            for (roundItem in sessionItem.roundsWithEnds) {
                val round = roundItem.round
                for (endItem in roundItem.endsWithShots) {
                    val end = endItem.end
                    for (shot in endItem.shots) {
                        val scoringRing = shot.scoringRing
                        val line = listOf(
                            session.id,
                            session.dateMillis,
                            escapeCsv(dateStr),
                            escapeCsv(session.title),
                            round.id,
                            round.gameNumber,
                            escapeCsv(round.distance),
                            escapeCsv(round.bowType),
                            round.targetType.name,
                            round.arrowsPerEnd,
                            round.totalEnds,
                            end.id,
                            end.endNumber,
                            shot.id,
                            shot.shotNumber,
                            scoringRing,
                            shot.xRatio?.toString() ?: "",
                            shot.yRatio?.toString() ?: ""
                        ).joinToString(",")
                        writer.write(line)
                        writer.write("\n")
                    }
                }
            }
        }
        writer.flush()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    suspend fun importCsvFromStream(inputStream: InputStream, scoreDao: ScoreDao): Int {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        val lines = reader.readLines()
        if (lines.isEmpty()) return 0

        val headerCols = parseCsvLine(lines.first()).map { it.trim().removePrefix("\uFEFF") }
        val colIndex = headerCols.withIndex().associate { it.value to it.index }

        val dataLines = lines.drop(1).filter { it.isNotBlank() }
        var importedShotsCount = 0

        val sessionMap = mutableMapOf<String, Long>()
        val roundMap = mutableMapOf<String, Long>()
        val endMap = mutableMapOf<String, Long>()

        for (line in dataLines) {
            val cols = parseCsvLine(line)
            if (cols.isEmpty()) continue

            fun getCol(name: String): String {
                val idx = colIndex[name] ?: return ""
                return cols.getOrNull(idx) ?: ""
            }

            val rawSessionId = getCol("session_id").toLongOrNull() ?: 0L
            val dateMillisVal = getCol("date_millis")
            val dateStrVal = getCol("date_str").ifBlank { getCol("date") }

            val dateMillis = dateMillisVal.toLongOrNull()
                ?: dateMillisVal.toDoubleOrNull()?.toLong()
                ?: run {
                    if (dateStrVal.isNotBlank()) {
                        val dateFormats = listOf(
                            "yyyy/M/d H:mm:ss",
                            "yyyy/M/d H:mm",
                            "yyyy/M/d",
                            "yyyy/MM/dd HH:mm:ss",
                            "yyyy/MM/dd HH:mm",
                            "yyyy/MM/dd",
                            "yyyy-M-d H:mm:ss",
                            "yyyy-M-d H:mm",
                            "yyyy-M-d",
                            "yyyy-MM-dd HH:mm:ss",
                            "yyyy-MM-dd"
                        )
                        var parsedTime: Long? = null
                        for (pattern in dateFormats) {
                            try {
                                val sdf = SimpleDateFormat(pattern, Locale.JAPAN)
                                val d = sdf.parse(dateStrVal)
                                if (d != null) {
                                    parsedTime = d.time
                                    break
                                }
                            } catch (_: Exception) {
                            }
                        }
                        parsedTime ?: System.currentTimeMillis()
                    } else {
                        System.currentTimeMillis()
                    }
                }

            val sessionTitle = getCol("session_title").ifBlank { "練習記録" }

            val sessionKey = if (rawSessionId > 0) "session_$rawSessionId" else "${dateMillis}_$sessionTitle"

            val sessionId = sessionMap.getOrPut(sessionKey) {
                scoreDao.insertSession(
                    TrainingSession(
                        title = sessionTitle,
                        dateMillis = dateMillis
                    )
                )
            }

            val rawRoundId = getCol("round_id").toLongOrNull() ?: 0L
            val gameNumber = getCol("game_number").toIntOrNull() ?: 1
            val roundKey = "${sessionId}_$rawRoundId"

            val roundId = roundMap.getOrPut(roundKey) {
                val targetTypeName = getCol("target_type")
                val targetType = TargetType.entries.find { it.name == targetTypeName } ?: TargetType.WA_10_RING
                scoreDao.insertRound(
                    Round(
                        sessionId = sessionId,
                        gameNumber = gameNumber,
                        distance = getCol("distance").ifBlank { "70m" },
                        bowType = getCol("bow_type").ifBlank { "RC" },
                        targetType = targetType,
                        arrowsPerEnd = getCol("arrows_per_end").toIntOrNull() ?: 6,
                        totalEnds = getCol("total_ends").toIntOrNull() ?: 6
                    )
                )
            }

            val rawEndId = getCol("end_id").toLongOrNull() ?: 0L
            val endNumber = getCol("end_number").toIntOrNull() ?: 1
            val endKey = if (rawEndId > 0) "end_$rawEndId" else "${roundId}_$endNumber"

            val endId = endMap.getOrPut(endKey) {
                scoreDao.insertEnd(
                    End(
                        roundId = roundId,
                        endNumber = endNumber
                    )
                )
            }

            val shotNumber = getCol("shot_number").toIntOrNull() ?: (importedShotsCount + 1)
            val scoringRing = getCol("scoring_ring").toIntOrNull() ?: 0

            val xRatio = getCol("x_ratio").toFloatOrNull()
            val yRatio = getCol("y_ratio").toFloatOrNull()

            scoreDao.insertShot(
                Shot(
                    endId = endId,
                    shotNumber = shotNumber,
                    scoringRing = scoringRing,
                    xRatio = xRatio,
                    yRatio = yRatio
                )
            )
            importedShotsCount++
        }

        return importedShotsCount
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    sb.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == ',' && !inQuotes) {
                result.add(sb.toString().trim())
                sb.clear()
            } else {
                sb.append(c)
            }
            i++
        }
        result.add(sb.toString().trim())
        return result
    }
}
