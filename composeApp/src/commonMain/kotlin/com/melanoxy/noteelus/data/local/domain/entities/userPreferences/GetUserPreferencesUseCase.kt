package com.melanoxy.noteelus.data.local.domain.entities.userPreferences

import com.melanoxy.noteelus.data.local.dao.UserPreferencesDao
import kotlinx.coroutines.flow.Flow

class GetUserPreferencesUseCase(
    private val userPreferencesDao: UserPreferencesDao,
) {
    fun invoke(): Flow<UserPreferencesEntity?> = userPreferencesDao.getUserPreferences()
}