package com.example.score.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class TargetType(val displayName: String, val maxScore: Int) {
    WA_10_RING("WA 10-Ring (122cm/80cm/60cm/40cm)", 10),
    WA_6_RING("WA 6-Ring (80cm/60cm)", 10),
    WA_3_SPOT("WA 3-Spot Vertical", 10),
    WA_FIELD("WA Field", 6)
}

@Entity(tableName = "training_sessions")
data class TrainingSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "練習記録",
    val dateMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rounds",
    foreignKeys = [
        ForeignKey(
            entity = TrainingSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class Round(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val distance: String = "70m", // "70m", "60m", "50m", "30m", "18m", "Field"
    val targetType: TargetType = TargetType.WA_10_RING,
    val arrowsPerEnd: Int = 6,
    val totalEnds: Int = 6,
    val gameNumber: Int = 1,
    val bowType: String = "RC" // "RC", "CP", "BB"
)

@Entity(
    tableName = "ends",
    foreignKeys = [
        ForeignKey(
            entity = Round::class,
            parentColumns = ["id"],
            childColumns = ["roundId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("roundId")]
)
data class End(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roundId: Long,
    val endNumber: Int = 1
)

@Entity(
    tableName = "shots",
    foreignKeys = [
        ForeignKey(
            entity = End::class,
            parentColumns = ["id"],
            childColumns = ["endId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("endId")]
)
data class Shot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val endId: Long,
    val shotNumber: Int = 1,
    val scoringRing: Int = 0, // 0: X/10, 1: 10, 2: 9, 3: 8, ... -1: Miss
    val xRatio: Float? = null,
    val yRatio: Float? = null
) {
    fun getScoreValue(round: Round): Int {
        return calculateScoreValue(scoringRing, round.targetType, round.bowType, round.distance)
    }

    fun getScoreText(round: Round): String {
        return calculateScoreText(scoringRing, round.targetType, round.bowType, round.distance)
    }
}

fun calculateScoreValue(scoringRing: Int, targetType: TargetType, bowType: String, distance: String): Int {
    if (scoringRing == -1) return 0
    val isIndoor = targetType == TargetType.WA_3_SPOT ||
                   targetType == TargetType.WA_6_RING ||
                   (targetType == TargetType.WA_10_RING && (distance == "18m" || distance == "25m"))

    return when (targetType) {
        TargetType.WA_FIELD -> {
            when (scoringRing) {
                0 -> 6
                1 -> 5
                2 -> 4
                3 -> 3
                4 -> 2
                5 -> 1
                else -> 0
            }
        }
        TargetType.WA_6_RING, TargetType.WA_3_SPOT -> {
            when (scoringRing) {
                0 -> 10
                1 -> 10
                2 -> 9
                3 -> 8
                4 -> 7
                5 -> 6
                else -> 0
            }
        }
        TargetType.WA_10_RING -> {
            if (bowType == "RC" || bowType == "BB") {
                when (scoringRing) {
                    0, 1 -> 10
                    2 -> 9
                    3 -> 8
                    4 -> 7
                    5 -> 6
                    6 -> 5
                    7 -> 4
                    8 -> 3
                    9 -> 2
                    10 -> 1
                    else -> 0
                }
            } else {
                when (scoringRing) {
                    0, 1 -> 10
                    2 -> 9
                    3 -> 8
                    4 -> 7
                    5 -> 6
                    6 -> 5
                    7 -> 4
                    8 -> 3
                    9 -> 2
                    10 -> 1
                    else -> 0
                }
            }
        }
    }
}

fun calculateScoreText(scoringRing: Int, targetType: TargetType, bowType: String, distance: String): String {
    if (scoringRing == -1) return "M"
    val isIndoor = targetType == TargetType.WA_3_SPOT ||
                   targetType == TargetType.WA_6_RING ||
                   (targetType == TargetType.WA_10_RING && (distance == "18m" || distance == "25m"))

    return when (targetType) {
        TargetType.WA_FIELD -> {
            when (scoringRing) {
                0 -> "6"
                1 -> "5"
                2 -> "4"
                3 -> "3"
                4 -> "2"
                5 -> "1"
                else -> "M"
            }
        }
        TargetType.WA_6_RING, TargetType.WA_3_SPOT -> {
            when (scoringRing) {
                0 -> "X"
                1 -> "10"
                2 -> "9"
                3 -> "8"
                4 -> "7"
                5 -> "6"
                else -> "M"
            }
        }
        TargetType.WA_10_RING -> {
            if (bowType == "RC" || bowType == "BB") {
                when (scoringRing) {
                    0 -> "X"
                    1 -> "10"
                    2 -> "9"
                    3 -> "8"
                    4 -> "7"
                    5 -> "6"
                    6 -> "5"
                    7 -> "4"
                    8 -> "3"
                    9 -> "2"
                    10 -> "1"
                    else -> "M"
                }
            } else {
                when (scoringRing) {
                    0 -> "X"
                    1 -> "10"
                    2 -> "9"
                    3 -> "8"
                    4 -> "7"
                    5 -> "6"
                    6 -> "5"
                    7 -> "4"
                    8 -> "3"
                    9 -> "2"
                    10 -> "1"
                    else -> "M"
                }
            }
        }
    }
}

data class SessionWithRounds(
    @Embedded val session: TrainingSession,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val rounds: List<Round>
)

data class SessionWithRoundsAndEnds(
    @Embedded val session: TrainingSession,
    @Relation(
        entity = Round::class,
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val roundsWithEnds: List<RoundWithEnds>
)

data class RoundWithEnds(
    @Embedded val round: Round,
    @Relation(
        entity = End::class,
        parentColumn = "id",
        entityColumn = "roundId"
    )
    val endsWithShots: List<EndWithShots>
)

data class EndWithShots(
    @Embedded val end: End,
    @Relation(
        parentColumn = "id",
        entityColumn = "endId"
    )
    val shots: List<Shot>
)

data class RoundWithSessionAndEnds(
    @Embedded val round: Round,
    @Relation(
        parentColumn = "sessionId",
        entityColumn = "id"
    )
    val session: TrainingSession,
    @Relation(
        entity = End::class,
        parentColumn = "id",
        entityColumn = "roundId"
    )
    val endsWithShots: List<EndWithShots>
)
