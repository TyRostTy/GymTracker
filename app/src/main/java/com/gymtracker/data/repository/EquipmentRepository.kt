package com.gymtracker.data.repository

import com.gymtracker.data.dao.EquipmentDao
import com.gymtracker.data.model.Equipment
import kotlinx.coroutines.flow.Flow

class EquipmentRepository(private val dao: EquipmentDao) {
    val allEquipment: Flow<List<Equipment>> = dao.getAllEquipment()

    suspend fun insert(equipment: Equipment) = dao.insert(equipment)
    suspend fun update(equipment: Equipment) = dao.update(equipment)
    suspend fun delete(equipment: Equipment) = dao.delete(equipment)
}
