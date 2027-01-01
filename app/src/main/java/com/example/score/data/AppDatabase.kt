package com.example.score.data

import android.content.ContentValues
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlin.math.sqrt

@Database(
    entities = [
        TrainingSession::class,
        Round::class,
        End::class,
        Shot::class
    ],
    version = 8,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun scoreDao(): ScoreDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        @Synchronized
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "score_archery.db"
                ).addMigrations(MIGRATION_6_7, MIGRATION_7_8)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val roundIds = mutableListOf<Long>()
                db.query(
                    "SELECT id FROM rounds WHERE targetType = ? AND arrowsPerEnd <= ?",
                    arrayOf<Any?>(TargetType.WA_3_SPOT.name, 3)
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        roundIds += cursor.getLong(0)
                    }
                }

                roundIds.forEach { roundId ->
                    val shots = mutableListOf<LegacyThreeSpotShot>()
                    db.query(
                        """
                        SELECT s.id, s.scoringRing, s.xRatio, s.yRatio
                        FROM shots s
                        JOIN ends e ON e.id = s.endId
                        WHERE e.roundId = ?
                        """.trimIndent(),
                        arrayOf<Any?>(roundId)
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            if (!cursor.isNull(2) && !cursor.isNull(3)) {
                                shots += LegacyThreeSpotShot(
                                    id = cursor.getLong(0),
                                    scoringRing = cursor.getInt(1),
                                    x = cursor.getFloat(2),
                                    y = cursor.getFloat(3)
                                )
                            }
                        }
                    }

                    val scoredShots = shots.filter { it.scoringRing >= 0 }
                    if (scoredShots.size < 12) return@forEach

                    val currentMatches = scoredShots.count { it.matchesRecordedRing(scale = 1f) }
                    val legacyMatches = scoredShots.count { it.matchesRecordedRing(scale = 0.8f) }
                    // Only rescale when stored scores strongly identify the legacy coordinate scale.
                    val enoughLegacyMatches = legacyMatches >= scoredShots.size * 0.95f
                    val scaleIsDistinct = legacyMatches - currentMatches >= scoredShots.size * 0.20f
                    if (!enoughLegacyMatches || !scaleIsDistinct) return@forEach

                    shots.forEach { shot ->
                        val centerY = shot.nearestThreeSpotCenterY()
                        val values = ContentValues().apply {
                            put("xRatio", shot.x * 0.8f)
                            put("yRatio", centerY + (shot.y - centerY) * 0.8f)
                        }
                        db.update("shots", 0, values, "id = ?", arrayOf<Any?>(shot.id))
                    }
                }
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rounds ADD COLUMN roundTitle TEXT NOT NULL DEFAULT 'Round 1'")
                db.execSQL("UPDATE rounds SET roundTitle = 'Round ' || gameNumber")
            }
        }

        private data class LegacyThreeSpotShot(
            val id: Long,
            val scoringRing: Int,
            val x: Float,
            val y: Float
        ) {
            fun nearestThreeSpotCenterY(): Float =
                listOf(-0.64f, 0f, 0.64f).minByOrNull { center ->
                    val dy = y - center
                    x * x + dy * dy
                } ?: 0f

            fun matchesRecordedRing(scale: Float): Boolean {
                val dx = x
                val dy = y - nearestThreeSpotCenterY()
                val distance = sqrt(dx * dx + dy * dy) / 0.30f * scale
                val calculatedRing = when {
                    distance <= 0.0833f -> 0
                    distance <= 0.1667f -> 1
                    distance <= 0.3333f -> 2
                    distance <= 0.5000f -> 3
                    distance <= 0.6667f -> 4
                    distance <= 0.8333f -> 5
                    distance <= 1.0000f -> 6
                    else -> -1
                }
                return calculatedRing == scoringRing
            }
        }
    }
}
