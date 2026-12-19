package com.gymtracker.data.repository

import com.gymtracker.data.dao.ExerciseDao
import com.gymtracker.data.model.Exercise
import kotlinx.coroutines.flow.Flow

class ExerciseRepository(private val dao: ExerciseDao) {
    val allExercises: Flow<List<Exercise>> = dao.getAllExercises()

    suspend fun getByName(name: String) = dao.getByName(name)
    fun search(query: String): Flow<List<Exercise>> = dao.search(query)
    fun getByEquipmentType(type: String): Flow<List<Exercise>> = dao.getByEquipmentType(type)

    suspend fun insert(exercise: Exercise) = dao.insert(exercise)
    suspend fun update(exercise: Exercise) = dao.update(exercise)
    suspend fun delete(exercise: Exercise) = dao.delete(exercise)
    suspend fun getById(id: Long) = dao.getById(id)
}
