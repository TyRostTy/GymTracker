package com.gymtracker.ui.weight

import androidx.lifecycle.*
import com.gymtracker.data.model.UserProfile
import com.gymtracker.data.model.WeightEntry
import com.gymtracker.data.repository.UserRepository
import com.gymtracker.data.repository.WeightRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class WeightViewModel(
    private val weightRepo: WeightRepository,
    private val userRepo: UserRepository
) : ViewModel() {
    val allEntries = weightRepo.allEntries
    val latestEntry = weightRepo.latestEntry
    val profile = userRepo.profile
    val recentEntries = weightRepo.recentEntries(60)

    fun addEntry(weight: Float, notes: String) = viewModelScope.launch {
        weightRepo.insert(WeightEntry(weight = weight, notes = notes))
    }

    fun updateEntry(entry: WeightEntry) = viewModelScope.launch { weightRepo.update(entry) }
    fun deleteEntry(entry: WeightEntry) = viewModelScope.launch { weightRepo.delete(entry) }

    fun updateWeightGoalAndHeight(goal: Float, unit: String, heightFeet: Int, heightInches: Int) {
        viewModelScope.launch {
            val current = userRepo.profile.firstOrNull()
            userRepo.save((current ?: UserProfile()).copy(
                weightGoal = goal, weightUnit = unit,
                heightFeet = heightFeet, heightInches = heightInches
            ))
        }
    }

    companion object {
        fun factory(weightRepo: WeightRepository, userRepo: UserRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>) =
                    WeightViewModel(weightRepo, userRepo) as T
            }
    }
}
