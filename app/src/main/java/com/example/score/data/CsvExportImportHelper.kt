package com.example.score.data

import androidx.room.withTransaction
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

    suspend fun importCsvWithTransaction(inputStream: InputStream, database: AppDatabase, scoreDao: ScoreDao): Int {
        return database.withTransaction {
            importCsvFromStream(inputStream, scoreDao)
        }
    }

    suspend fun importCsvFromStream(inputStream: InputStream, scoreDao: ScoreDao): Int {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        val lines = reader.readLines()
        if (lines.isEmpty()) return 0

        val headerCols = parseCsvLine(lines.first()).map { it.trim().removePrefix("\uFEFF") }
        val colIndex = headerCols.withIndex().associate { it.value to it.index }

        val dataLines = lines.drop(1).filter { it.isNotBlank() }
        if (dataLines.isEmpty()) return 0

        class ParsedRow(
            val rawSessionId: Long,
            val dateMillis: Long,
            val sessionTitle: String,
            val rawRoundId: Long,
            val gameNumber: Int,
            val distance: String,
            val bowType: String,
            val targetType: TargetType,
            val csvTotalEnds: Int,
            val endNumber: Int,
            val shotNumber: Int,
            val scoringRing: Int,
            val xRatio: Float?,
            val yRatio: Float?
        )

        val parsedRows = mutableListOf<ParsedRow>()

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

            val dateMillis = if (dateMillisVal.isNotBlank() && dateMillisVal.toLongOrNull() != null && dateMillisVal.toLongOrNull()!! > 10000000000L) {
                dateMillisVal.toLongOrNull()!!
            } else {
                MyTargetsImporter.parseDateStringToMillis(dateStrVal.ifBlank { dateMillisVal })
            }

            val sessionTitle = getCol("session_title").ifBlank { "練習記録" }
            val rawRoundId = getCol("round_id").toLongOrNull() ?: 0L
            val gameNumber = getCol("game_number").toIntOrNull() ?: 1
            val distance = getCol("distance").ifBlank { "70m" }
            val bowType = getCol("bow_type").ifBlank { "RC" }
            val targetTypeName = getCol("target_type")
            val targetType = TargetType.entries.find { it.name == targetTypeName } ?: TargetType.WA_10_RING
            val csvTotalEnds = getCol("total_ends").toIntOrNull() ?: 0

            val endNumber = getCol("end_number").toIntOrNull() ?: 1
            val shotNumber = getCol("shot_number").toIntOrNull() ?: 1
            val scoringRing = getCol("scoring_ring").toIntOrNull() ?: 0

            val xRatio = getCol("x_ratio").toFloatOrNull()
            val yRatio = getCol("y_ratio").toFloatOrNull()

            parsedRows.add(
                ParsedRow(
                    rawSessionId, dateMillis, sessionTitle,
                    rawRoundId, gameNumber, distance, bowType, targetType,
                    csvTotalEnds, endNumber,
                    shotNumber, scoringRing, xRatio, yRatio
                )
            )
        }

        // Calculate max ends and actual max shots per end per round
        val roundStats = mutableMapOf<String, Pair<Int, Int>>() // roundKey -> Pair(maxEnds, maxShotsInAnyEnd)
        val roundShotsPerEnd = mutableMapOf<String, MutableMap<Int, Int>>() // roundKey -> Map(endNumber -> shotCount)

        for (row in parsedRows) {
            val sessionKey = if (row.rawSessionId > 0) "session_${row.rawSessionId}" else "${row.dateMillis}_${row.sessionTitle}"
            val roundKey = "${sessionKey}_${row.rawRoundId}"

            val endShotsMap = roundShotsPerEnd.getOrPut(roundKey) { mutableMapOf() }
            endShotsMap[row.endNumber] = (endShotsMap[row.endNumber] ?: 0) + 1

            val current = roundStats.getOrDefault(roundKey, Pair(0, 0))

            val newEnds = maxOf(current.first, row.csvTotalEnds, row.endNumber)
            val newArrows = maxOf(current.second, row.shotNumber, endShotsMap[row.endNumber]!!)
            roundStats[roundKey] = Pair(newEnds, newArrows)
        }

        val sessionMap = mutableMapOf<String, Long>()
        val roundMap = mutableMapOf<String, Long>()
        val endMap = mutableMapOf<String, Long>() // key = "${roundId}_${endNumber}" -> pre-populated endId

        var importedShotsCount = 0

        for (row in parsedRows) {
            val sessionKey = if (row.rawSessionId > 0) "session_${row.rawSessionId}" else "${row.dateMillis}_${row.sessionTitle}"

            val sessionId = sessionMap.getOrPut(sessionKey) {
                scoreDao.insertSession(
                    TrainingSession(
                        title = row.sessionTitle,
                        dateMillis = row.dateMillis
                    )
                )
            }

            val roundKey = "${sessionKey}_${row.rawRoundId}"

            val roundId = roundMap.getOrPut(roundKey) {
                val stats = roundStats[roundKey] ?: Pair(6, 6)
                val totalEnds = if (stats.first > 0) stats.first else 6
                val arrowsPerEnd = if (stats.second in 1..3) 3 else if (stats.second > 3) stats.second else 6

                val rId = scoreDao.insertRound(
                    Round(
                        sessionId = sessionId,
                        gameNumber = row.gameNumber,
                        roundTitle = "Round ${row.gameNumber}",
                        distance = row.distance,
                        bowType = row.bowType,
                        targetType = row.targetType,
                        arrowsPerEnd = arrowsPerEnd,
                        totalEnds = totalEnds
                    )
                )

                // Pre-populate all End entities 1..totalEnds and store their IDs in endMap
                for (eNum in 1..totalEnds) {
                    val eId = scoreDao.insertEnd(End(roundId = rId, endNumber = eNum))
                    endMap["${rId}_$eNum"] = eId
                }

                rId
            }

            // Use pre-populated endId from endMap to prevent duplicate/empty ends
            val endId = endMap["${roundId}_${row.endNumber}"] ?: scoreDao.insertEnd(
                End(roundId = roundId, endNumber = row.endNumber)
            ).also { endMap["${roundId}_${row.endNumber}"] = it }

            scoreDao.insertShot(
                Shot(
                    endId = endId,
                    shotNumber = row.shotNumber,
                    scoringRing = row.scoringRing,
                    xRatio = row.xRatio,
                    yRatio = row.yRatio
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
