package com.gymtracker.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exercises")
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val equipmentType: String,
    val muscleGroups: String,
    val movementPattern: String = "",  // Push, Pull, Squat, Hinge, Core, Full Body
    val movementCategory: String = "", // Compound, Isolated
    val instructions: String = "",
    val isCustom: Boolean = false
)

object ExerciseCategory {
    const val STRENGTH = "Strength"
    const val CALISTHENICS = "Calisthenics"
    const val CARDIO = "Cardio"
}

object EquipmentType {
    const val BODYWEIGHT = "Bodyweight"
    const val BARBELL = "Barbell"
    const val DUMBBELL = "Dumbbell"
    const val KETTLEBELL = "Kettlebell"
    const val MACHINE = "Machine"
    const val CABLE = "Cable"
    const val BAND = "Resistance Band"
}

object MovementPattern {
    const val PUSH = "Push"
    const val PULL = "Pull"
    const val SQUAT = "Squat"
    const val HINGE = "Hinge"
    const val CORE = "Core"
    const val FULL_BODY = "Full Body"
    val all = listOf(PUSH, PULL, SQUAT, HINGE, CORE, FULL_BODY)
}

object MovementCategory {
    const val COMPOUND = "Compound"
    const val ISOLATED = "Isolated"
    val all = listOf(COMPOUND, ISOLATED)
}

object MuscleGroup {
    const val CHEST = "Chest"
    const val BACK = "Back"
    const val SHOULDERS = "Shoulders"
    const val BICEPS = "Biceps"
    const val TRICEPS = "Triceps"
    const val LEGS = "Legs"
    const val GLUTES = "Glutes"
    const val HAMSTRINGS = "Hamstrings"
    const val QUADS = "Quads"
    const val CORE = "Core"
    const val TRAPS = "Traps"
    const val FOREARMS = "Forearms"
    const val FULL_BODY = "Full Body"
    const val CALVES = "Calves"
}
