package com.gymtracker.data.repository

import com.gymtracker.data.dao.SessionDao
import com.gymtracker.data.dao.WorkoutPlanDao
import com.gymtracker.data.model.*
import kotlinx.coroutines.flow.Flow

class WorkoutRepository(
    private val planDao: WorkoutPlanDao,
    private val sessionDao: SessionDao
) {
    val allPlans: Flow<List<WorkoutPlan>> = planDao.getAllPlans()
    val allSessions: Flow<List<WorkoutSession>> = sessionDao.getAllSessions()
    val activeSession: Flow<WorkoutSession?> = sessionDao.getActiveSession()

    /**
     * Creates a session for a plan. Weight/reps for each set are copied from the most recent
     * completed session of the same plan (falling back to the plan's target weight and 0 reps).
     */
    suspend fun createSessionFromPlan(planId: Long, fallbackName: String): Long {
        val plan = planDao.getPlanById(planId)
        val sessionId = sessionDao.insertSession(
            WorkoutSession(planId = planId, planName = plan?.name ?: fallbackName)
        )
        val previousSets = sessionDao.getLastCompletedSessionForPlan(planId)
            ?.let { sessionDao.getSetsForSessionSync(it.id) }
            ?: emptyList()

        planDao.getExercisesForPlanSync(planId).forEach { pe ->
            val prev = previousSets.filter { it.exerciseId == pe.exerciseId }.sortedBy { it.setNumber }
            repeat(pe.targetSets) { i ->
                val source = prev.getOrNull(i) ?: prev.lastOrNull()
                sessionDao.insertSet(
                    SessionSet(
                        sessionId = sessionId,
                        exerciseId = pe.exerciseId,
                        exerciseName = pe.exerciseName,
                        setNumber = i + 1,
                        weight = source?.weight ?: pe.targetWeight,
                        reps = source?.reps ?: 0
                    )
                )
            }
        }
        return sessionId
    }

    fun getExercisesForPlan(planId: Long): Flow<List<PlanExercise>> = planDao.getExercisesForPlan(planId)
    fun getSetsForSession(sessionId: Long): Flow<List<SessionSet>> = sessionDao.getSetsForSession(sessionId)
    fun getSetsForExercise(exerciseId: Long): Flow<List<SessionSet>> = sessionDao.getSetsForExercise(exerciseId)
    fun getCompletedSetsSince(since: Long): Flow<List<SessionSet>> = sessionDao.getCompletedSetsSince(since)
    val allCompletedSets: Flow<List<SessionSet>> = sessionDao.getAllCompletedSets()
    fun getRecentSessions(limit: Int = 10): Flow<List<WorkoutSession>> = sessionDao.getRecentSessions(limit)

    suspend fun getPlanById(id: Long) = planDao.getPlanById(id)
    suspend fun insertPlan(plan: WorkoutPlan) = planDao.insertPlan(plan)
    suspend fun updatePlan(plan: WorkoutPlan) = planDao.updatePlan(plan)
    suspend fun deletePlan(plan: WorkoutPlan) = planDao.deletePlan(plan)

    suspend fun insertPlanExercise(pe: PlanExercise) = planDao.insertPlanExercise(pe)
    suspend fun updatePlanExercise(pe: PlanExercise) = planDao.updatePlanExercise(pe)
    suspend fun deletePlanExercise(pe: PlanExercise) = planDao.deletePlanExercise(pe)
    suspend fun deleteAllExercisesForPlan(planId: Long) = planDao.deleteAllExercisesForPlan(planId)
    suspend fun getExercisesForPlanSync(planId: Long) = planDao.getExercisesForPlanSync(planId)

    suspend fun insertSession(session: WorkoutSession) = sessionDao.insertSession(session)
    suspend fun updateSession(session: WorkoutSession) = sessionDao.updateSession(session)
    suspend fun deleteSession(session: WorkoutSession) = sessionDao.deleteSession(session)
    suspend fun getSessionById(id: Long) = sessionDao.getSessionById(id)

    suspend fun insertSet(set: SessionSet) = sessionDao.insertSet(set)
    suspend fun updateSet(set: SessionSet) = sessionDao.updateSet(set)
    suspend fun deleteSet(set: SessionSet) = sessionDao.deleteSet(set)
    suspend fun getPersonalBest(exerciseId: Long) = sessionDao.getPersonalBest(exerciseId)
    suspend fun getSetsForSessionSync(sessionId: Long) = sessionDao.getSetsForSessionSync(sessionId)
}
