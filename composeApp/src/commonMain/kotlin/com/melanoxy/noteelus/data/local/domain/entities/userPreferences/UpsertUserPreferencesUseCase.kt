package com.melanoxy.noteelus.data.local.domain.entities.userPreferences

import com.melanoxy.noteelus.data.local.dao.UserPreferencesDao

class UpsertUserPreferencesUseCase(
    private val userPreferencesDao: UserPreferencesDao,
) {
    suspend fun invoke(userPreferencesEntity: UserPreferencesEntity) {
        userPreferencesDao.upsert(userPreferencesEntity)
    }
}