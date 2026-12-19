package com.gymtracker.data.dao

import androidx.room.*
import com.gymtracker.data.model.SessionSet
import com.gymtracker.data.model.WorkoutSession
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM workout_sessions ORDER BY date DESC")
    fun getAllSessions(): Flow<List<WorkoutSession>>

    @Query("SELECT * FROM workout_sessions WHERE isCompleted = 0 LIMIT 1")
    fun getActiveSession(): Flow<WorkoutSession?>

    @Query("SELECT * FROM workout_sessions WHERE planId = :planId AND isCompleted = 1 ORDER BY date DESC LIMIT 1")
    suspend fun getLastCompletedSessionForPlan(planId: Long): WorkoutSession?

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun getSessionById(id: Long): WorkoutSession?

    @Query("SELECT * FROM workout_sessions ORDER BY date DESC LIMIT :limit")
    fun getRecentSessions(limit: Int = 10): Flow<List<WorkoutSession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSession): Long

    @Update
    suspend fun updateSession(session: WorkoutSession)

    @Delete
    suspend fun deleteSession(session: WorkoutSession)

    @Query("SELECT * FROM session_sets WHERE isCompleted = 1 AND timestamp >= :since")
    fun getCompletedSetsSince(since: Long): Flow<List<SessionSet>>

    @Query("SELECT * FROM session_sets WHERE isCompleted = 1")
    fun getAllCompletedSets(): Flow<List<SessionSet>>

    @Query("SELECT * FROM session_sets WHERE sessionId = :sessionId ORDER BY exerciseName, setNumber")
    fun getSetsForSession(sessionId: Long): Flow<List<SessionSet>>

    @Query("SELECT * FROM session_sets WHERE sessionId = :sessionId ORDER BY exerciseName, setNumber")
    suspend fun getSetsForSessionSync(sessionId: Long): List<SessionSet>

    @Query("SELECT * FROM session_sets WHERE exerciseId = :exerciseId ORDER BY timestamp DESC")
    fun getSetsForExercise(exerciseId: Long): Flow<List<SessionSet>>

    @Query("SELECT * FROM session_sets WHERE exerciseId = :exerciseId AND isCompleted = 1 ORDER BY weight DESC, reps DESC LIMIT 1")
    suspend fun getPersonalBest(exerciseId: Long): SessionSet?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(set: SessionSet): Long

    @Update
    suspend fun updateSet(set: SessionSet)

    @Delete
    suspend fun deleteSet(set: SessionSet)

    @Query("DELETE FROM session_sets WHERE sessionId = :sessionId")
    suspend fun deleteSetsForSession(sessionId: Long)
}
