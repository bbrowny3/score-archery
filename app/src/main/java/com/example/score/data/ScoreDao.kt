package com.example.score.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ScoreDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: TrainingSession): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRound(round: Round): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnd(end: End): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShot(shot: Shot): Long

    @Query("DELETE FROM shots WHERE id = :shotId")
    suspend fun deleteShot(shotId: Long)

    @Transaction
    @Query("SELECT * FROM rounds WHERE id = :roundId")
    fun getRoundWithEnds(roundId: Long): Flow<RoundWithEnds?>

    @Transaction
    @Query("SELECT * FROM rounds WHERE id = :roundId")
    suspend fun getRoundWithEndsSync(roundId: Long): RoundWithEnds?

    @Transaction
    @Query("SELECT * FROM rounds WHERE sessionId = :sessionId ORDER BY gameNumber ASC")
    suspend fun getRoundsForSessionSync(sessionId: Long): List<Round>

    @Transaction
    @Query("SELECT * FROM rounds WHERE sessionId = :sessionId ORDER BY gameNumber ASC")
    fun getRoundsWithEndsForSession(sessionId: Long): Flow<List<RoundWithEnds>>

    @Query("SELECT * FROM training_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): TrainingSession?

    @Transaction
    @Query("SELECT * FROM training_sessions ORDER BY dateMillis DESC, id DESC")
    fun getAllSessionsWithRounds(): Flow<List<SessionWithRounds>>

    @Transaction
    @Query("SELECT * FROM training_sessions ORDER BY dateMillis DESC, id DESC")
    fun getAllSessionsWithRoundsAndEnds(): Flow<List<SessionWithRoundsAndEnds>>

    @Transaction
    @Query("SELECT * FROM training_sessions ORDER BY dateMillis ASC, id ASC")
    suspend fun getAllSessionsWithRoundsAndEndsSync(): List<SessionWithRoundsAndEnds>

    @Transaction
    @Query("SELECT rounds.* FROM rounds INNER JOIN training_sessions ON rounds.sessionId = training_sessions.id ORDER BY training_sessions.dateMillis DESC")
    fun getAllRoundsWithSessionAndEnds(): Flow<List<RoundWithSessionAndEnds>>

    @Query("DELETE FROM training_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM training_sessions")
    suspend fun deleteAllSessions()

    @Query("UPDATE rounds SET distance = :distance, bowType = :bowType, targetType = :targetType, arrowsPerEnd = :arrowsPerEnd, totalEnds = :totalEnds, roundTitle = :roundTitle WHERE id = :roundId")
    suspend fun updateRoundFields(roundId: Long, distance: String, bowType: String, targetType: TargetType, arrowsPerEnd: Int, totalEnds: Int, roundTitle: String)

    @Query("UPDATE training_sessions SET title = :title, dateMillis = :dateMillis WHERE id = :sessionId")
    suspend fun updateSessionFields(sessionId: Long, title: String, dateMillis: Long)
}
