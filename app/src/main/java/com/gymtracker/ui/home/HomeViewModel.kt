package com.gymtracker.ui.home

import androidx.lifecycle.*
import com.gymtracker.data.model.*
import com.gymtracker.data.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class HomeViewModel(
    private val workoutRepo: WorkoutRepository,
    private val weightRepo: WeightRepository,
    private val userRepo: UserRepository
) : ViewModel() {
    val recentSessions = workoutRepo.getRecentSessions(5)
    val latestWeight = weightRepo.latestEntry
    val profile = userRepo.profile
    val activeSession = workoutRepo.activeSession
    val plans = workoutRepo.allPlans

    fun startSession(plan: WorkoutPlan, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            onCreated(workoutRepo.createSessionFromPlan(plan.id, plan.name))
        }
    }

    fun startQuickSession(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val sessionId = workoutRepo.insertSession(WorkoutSession(planName = "Quick Workout"))
            onCreated(sessionId)
        }
    }

    companion object {
        fun factory(
            workoutRepo: WorkoutRepository,
            weightRepo: WeightRepository,
            userRepo: UserRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>) =
                HomeViewModel(workoutRepo, weightRepo, userRepo) as T
        }
    }
}
