package com.gymtracker.data.repository

import com.gymtracker.data.dao.WeightDao
import com.gymtracker.data.model.WeightEntry
import kotlinx.coroutines.flow.Flow

class WeightRepository(private val dao: WeightDao) {
    val allEntries: Flow<List<WeightEntry>> = dao.getAllEntries()
    val latestEntry: Flow<WeightEntry?> = dao.getLatestEntry()
    fun recentEntries(limit: Int = 30): Flow<List<WeightEntry>> = dao.getRecentEntries(limit)

    suspend fun insert(entry: WeightEntry) = dao.insert(entry)
    suspend fun update(entry: WeightEntry) = dao.update(entry)
    suspend fun delete(entry: WeightEntry) = dao.delete(entry)
}
