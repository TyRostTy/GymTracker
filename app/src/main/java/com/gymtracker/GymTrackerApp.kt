package com.gymtracker

import android.app.Application
import com.gymtracker.data.database.AppDatabase
import com.gymtracker.data.repository.*
class GymTrackerApp : Application() {
    val database by lazy { AppDatabase.getDatabase(this) }
    val equipmentRepository by lazy { EquipmentRepository(database.equipmentDao()) }
    val exerciseRepository by lazy { ExerciseRepository(database.exerciseDao()) }
    val workoutRepository by lazy { WorkoutRepository(database.workoutPlanDao(), database.sessionDao()) }
    val weightRepository by lazy { WeightRepository(database.weightDao()) }
    val userRepository by lazy { UserRepository(database.userProfileDao()) }
}
