package com.melanoxy.noteelus.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.USER_PREFERENCES_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserPreferencesDao {

    @Upsert // update or insert
    suspend fun upsert(userPreferencesEntity : UserPreferencesEntity) : Long

    @Query("SELECT * FROM $USER_PREFERENCES_TABLE_NAME LIMIT 1")
    fun getUserPreferences() : Flow<UserPreferencesEntity?>

}