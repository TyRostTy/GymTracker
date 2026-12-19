package com.gymtracker.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    val weightUnit: String = "lbs",
    val weightGoal: Float = 0f,
    val heightFeet: Int = 0,
    val heightInches: Int = 0,
    val preferredRestSeconds: Int = 90,
    val preferenceNotes: String = ""
)

fun UserProfile.heightTotalInches(): Int = (heightFeet * 12) + heightInches

fun UserProfile.bmi(weightLbs: Float): Float? {
    val inches = heightTotalInches()
    if (inches <= 0 || weightLbs <= 0f) return null
    return (weightLbs * 703f) / (inches * inches).toFloat()
}

fun Float.bmiCategory(): String = when {
    this < 18.5f -> "Underweight"
    this < 25.0f -> "Normal"
    this < 30.0f -> "Overweight"
    else -> "Obese"
}
