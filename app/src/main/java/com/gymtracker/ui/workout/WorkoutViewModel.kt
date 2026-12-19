package com.gymtracker.ui.workout

import androidx.lifecycle.*
import com.gymtracker.data.model.*
import com.gymtracker.data.repository.*
import com.gymtracker.data.templates.RoutineTemplate
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class WorkoutViewModel(
    private val workoutRepo: WorkoutRepository,
    private val exerciseRepo: ExerciseRepository,
    private val equipmentRepo: EquipmentRepository
) : ViewModel() {
    val plans = workoutRepo.allPlans
    val allExercises = exerciseRepo.allExercises

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    val filteredExercises: Flow<List<Exercise>> = _searchQuery
        .debounce(300)
        .flatMapLatest { query ->
            if (query.isBlank()) exerciseRepo.allExercises
            else exerciseRepo.search(query)
        }

    fun setSearchQuery(q: String) { _searchQuery.value = q }

    fun getExercisesForPlan(planId: Long) = workoutRepo.getExercisesForPlan(planId)

    fun createPlan(name: String, description: String, daysPerWeek: Int, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = workoutRepo.insertPlan(WorkoutPlan(name = name, description = description, daysPerWeek = daysPerWeek))
            onCreated(id)
        }
    }

    fun updatePlan(plan: WorkoutPlan) = viewModelScope.launch { workoutRepo.updatePlan(plan) }

    fun deletePlan(plan: WorkoutPlan) = viewModelScope.launch { workoutRepo.deletePlan(plan) }

    fun addExerciseToPlan(planId: Long, exercise: Exercise, sets: Int, reps: String, weight: Float, rest: Int) {
        viewModelScope.launch {
            // Always append to the end of the plan.
            val order = (workoutRepo.getExercisesForPlanSync(planId).maxOfOrNull { it.orderIndex } ?: -1) + 1
            workoutRepo.insertPlanExercise(
                PlanExercise(
                    planId = planId,
                    exerciseId = exercise.id,
                    exerciseName = exercise.name,
                    targetSets = sets,
                    targetReps = reps,
                    targetWeight = weight,
                    restSeconds = rest,
                    orderIndex = order
                )
            )
        }
    }

    /** Moves an exercise up (-1) or down (+1) within its plan, renumbering the whole plan cleanly. */
    fun movePlanExercise(planId: Long, exerciseRowId: Long, direction: Int) {
        viewModelScope.launch {
            val ordered = workoutRepo.getExercisesForPlanSync(planId).toMutableList()
            val from = ordered.indexOfFirst { it.id == exerciseRowId }
            val to = from + direction
            if (from < 0 || to !in ordered.indices) return@launch
            val moved = ordered.removeAt(from)
            ordered.add(to, moved)
            ordered.forEachIndexed { index, pe ->
                if (pe.orderIndex != index) workoutRepo.updatePlanExercise(pe.copy(orderIndex = index))
            }
        }
    }

    fun updatePlanExercise(pe: PlanExercise) = viewModelScope.launch { workoutRepo.updatePlanExercise(pe) }
    fun deletePlanExercise(pe: PlanExercise) = viewModelScope.launch { workoutRepo.deletePlanExercise(pe) }

    fun addCustomExercise(name: String, category: String, equipmentType: String, muscleGroups: String,
                          movementPattern: String = "", movementCategory: String = "") {
        viewModelScope.launch {
            exerciseRepo.insert(Exercise(name = name, category = category, equipmentType = equipmentType,
                muscleGroups = muscleGroups, movementPattern = movementPattern,
                movementCategory = movementCategory, isCustom = true))
        }
    }

    /** Returns exercises with same muscle groups or same movementPattern, excluding the current exercise. */
    suspend fun getAlternativeExercises(exercise: Exercise): List<Exercise> {
        val all = exerciseRepo.allExercises.first()
        val primaryMuscles = exercise.muscleGroups.split(",").map { it.trim().lowercase() }

        // Only suggest gear the user owns (bodyweight is always allowed). If no equipment
        // has been added in Settings, don't filter at all.
        val owned = equipmentRepo.allEquipment.first().map { it.category }.toSet()
        val usableTypes = if (owned.isEmpty()) null else owned + EquipmentType.BODYWEIGHT

        return all
            .filter { it.id != exercise.id }
            .filter { usableTypes == null || it.equipmentType in usableTypes }
            .map { candidate ->
                val candidateMuscles = candidate.muscleGroups.split(",").map { it.trim().lowercase() }
                val muscleOverlap = primaryMuscles.count { it in candidateMuscles }
                val patternMatch = candidate.movementPattern == exercise.movementPattern
                val categoryMatch = candidate.movementCategory == exercise.movementCategory
                val differentEquipment = candidate.equipmentType != exercise.equipmentType
                val score = muscleOverlap * 3 + (if (patternMatch) 2 else 0) + (if (categoryMatch) 1 else 0) + (if (differentEquipment) 1 else 0)
                candidate to score
            }
            .filter { (_, score) -> score >= 2 }
            .sortedByDescending { (_, score) -> score }
            .take(8)
            .map { (e, _) -> e }
    }

    /** Creates one editable plan per workout in the template. Returns the number of plans created. */
    fun addRoutineTemplate(template: RoutineTemplate, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            var created = 0
            template.workouts.forEach { workout ->
                val planName = if (template.workouts.size == 1) template.title
                               else "${template.title} - ${workout.name}"
                val planId = workoutRepo.insertPlan(
                    WorkoutPlan(
                        name = planName,
                        description = template.summary,
                        daysPerWeek = template.daysPerWeek
                    )
                )
                workout.exercises.forEachIndexed { index, te ->
                    val exercise = exerciseRepo.getByName(te.name) ?: return@forEachIndexed
                    workoutRepo.insertPlanExercise(
                        PlanExercise(
                            planId = planId,
                            exerciseId = exercise.id,
                            exerciseName = exercise.name,
                            targetSets = te.sets,
                            targetReps = te.reps,
                            restSeconds = te.restSeconds,
                            orderIndex = index,
                            notes = te.note
                        )
                    )
                }
                created++
            }
            onDone(created)
        }
    }

    fun startPlanSession(planId: Long, planName: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            onCreated(workoutRepo.createSessionFromPlan(planId, planName))
        }
    }

    companion object {
        fun factory(
            workoutRepo: WorkoutRepository,
            exerciseRepo: ExerciseRepository,
            equipmentRepo: EquipmentRepository
        ) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>) =
                    WorkoutViewModel(workoutRepo, exerciseRepo, equipmentRepo) as T
            }
    }
}
