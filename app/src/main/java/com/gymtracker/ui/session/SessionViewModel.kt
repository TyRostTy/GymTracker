package com.gymtracker.ui.session

import androidx.lifecycle.*
import com.gymtracker.data.model.*
import com.gymtracker.data.repository.WorkoutRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SuggestedSet(val weight: Float, val reps: Int, val note: String)

class SessionViewModel(private val repo: WorkoutRepository) : ViewModel() {

    val allSessions = repo.allSessions

    fun getSetsForSession(sessionId: Long) = repo.getSetsForSession(sessionId)

    fun updateSet(set: SessionSet) = viewModelScope.launch { repo.updateSet(set) }

    fun addSetToSession(sessionId: Long, exerciseId: Long, exerciseName: String, setNumber: Int,
                        weight: Float = 0f, reps: Int = 0) {
        viewModelScope.launch {
            repo.insertSet(SessionSet(
                sessionId = sessionId, exerciseId = exerciseId, exerciseName = exerciseName,
                setNumber = setNumber, weight = weight, reps = reps
            ))
        }
    }

    fun deleteSet(set: SessionSet) = viewModelScope.launch { repo.deleteSet(set) }

    fun completeSession(sessionId: Long, notes: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repo.getSessionById(sessionId)?.let { session ->
                repo.updateSession(session.copy(endTime = System.currentTimeMillis(),
                    isCompleted = true, notes = notes))
            }
            onDone()
        }
    }

    fun abandonSession(sessionId: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repo.getSessionById(sessionId)?.let { repo.deleteSession(it) }
            onDone()
        }
    }

    fun deleteSession(session: WorkoutSession) = viewModelScope.launch { repo.deleteSession(session) }

    /** Returns a weight/rep suggestion based on the last completed session for this exercise. */
    suspend fun getSuggestedWeight(exerciseId: Long): SuggestedSet? {
        val previousSets = repo.getSetsForExercise(exerciseId).first()
            .filter { it.isCompleted }
            .sortedByDescending { it.timestamp }

        if (previousSets.isEmpty()) return null

        // Group by session (use timestamp proximity within 3 hours)
        val latestSessionSets = mutableListOf<SessionSet>()
        val latestTimestamp = previousSets.first().timestamp
        for (set in previousSets) {
            if (latestTimestamp - set.timestamp < 3 * 60 * 60 * 1000L) {
                latestSessionSets.add(set)
            } else break
        }

        if (latestSessionSets.isEmpty()) return null

        val avgReps = latestSessionSets.map { it.reps }.average().toInt()
        val maxWeight = latestSessionSets.maxOf { it.weight }
        val allHitTarget = latestSessionSets.all { it.reps >= avgReps }

        return when {
            maxWeight == 0f -> SuggestedSet(0f, avgReps, "Same as last time: $avgReps reps")
            allHitTarget -> {
                // Progressive overload: suggest slight weight increase
                val increment = if (maxWeight >= 100f) 5f else 2.5f
                SuggestedSet(maxWeight + increment, avgReps, "+${increment}lbs (progressive overload)")
            }
            else -> SuggestedSet(maxWeight, avgReps, "Same weight — hit target reps first")
        }
    }

    companion object {
        fun factory(repo: WorkoutRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>) = SessionViewModel(repo) as T
        }
    }
}
