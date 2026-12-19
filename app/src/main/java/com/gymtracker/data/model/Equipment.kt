package com.gymtracker.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "equipment")
data class Equipment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val notes: String = ""
)

object EquipmentCategory {
    const val BARBELL = "Barbell"
    const val DUMBBELL = "Dumbbell"
    const val KETTLEBELL = "Kettlebell"
    const val MACHINE = "Machine"
    const val CABLE = "Cable"
    const val BAND = "Resistance Band"
    const val BENCH = "Bench"
    const val RACK = "Rack / Stand"
    const val PULLUP_BAR = "Pull-Up Bar"
    const val DIP_BAR = "Dip Bar"
    const val OTHER = "Other"

    val all = listOf(BARBELL, DUMBBELL, KETTLEBELL, MACHINE, CABLE, BAND, BENCH, RACK, PULLUP_BAR, DIP_BAR, OTHER)
}
