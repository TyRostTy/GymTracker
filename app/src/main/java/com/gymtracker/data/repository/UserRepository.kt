package com.gymtracker.data.repository

import com.gymtracker.data.dao.UserProfileDao
import com.gymtracker.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

class UserRepository(private val dao: UserProfileDao) {
    val profile: Flow<UserProfile?> = dao.getProfile()

    suspend fun save(profile: UserProfile) {
        if (dao.getProfileSync() == null) dao.insert(profile)
        else dao.update(profile)
    }
}
