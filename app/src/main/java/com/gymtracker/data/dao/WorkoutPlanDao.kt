package com.gymtracker.data.dao

import androidx.room.*
import com.gymtracker.data.model.PlanExercise
import com.gymtracker.data.model.WorkoutPlan
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutPlanDao {
    @Query("SELECT * FROM workout_plans ORDER BY createdAt DESC")
    fun getAllPlans(): Flow<List<WorkoutPlan>>

    @Query("SELECT * FROM workout_plans WHERE id = :id")
    suspend fun getPlanById(id: Long): WorkoutPlan?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: WorkoutPlan): Long

    @Update
    suspend fun updatePlan(plan: WorkoutPlan)

    @Delete
    suspend fun deletePlan(plan: WorkoutPlan)

    @Query("SELECT * FROM plan_exercises WHERE planId = :planId ORDER BY orderIndex, id")
    fun getExercisesForPlan(planId: Long): Flow<List<PlanExercise>>

    @Query("SELECT * FROM plan_exercises WHERE planId = :planId ORDER BY orderIndex, id")
    suspend fun getExercisesForPlanSync(planId: Long): List<PlanExercise>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlanExercise(planExercise: PlanExercise): Long

    @Update
    suspend fun updatePlanExercise(planExercise: PlanExercise)

    @Delete
    suspend fun deletePlanExercise(planExercise: PlanExercise)

    @Query("DELETE FROM plan_exercises WHERE planId = :planId")
    suspend fun deleteAllExercisesForPlan(planId: Long)
}
