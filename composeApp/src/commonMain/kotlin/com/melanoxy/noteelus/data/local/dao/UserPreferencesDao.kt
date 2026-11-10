package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.USER_PREFERENCES_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserPreferencesDao {

    @Upsert // update or insert
    suspend fun upsert(userPreferencesEntity : UserPreferencesEntity) : Long

    // The first row: a second one, inserted by a race at the first launch, is never read
    @Query("SELECT * FROM $USER_PREFERENCES_TABLE_NAME ORDER BY id LIMIT 1")
    fun getUserPreferences() : Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM $USER_PREFERENCES_TABLE_NAME ORDER BY id LIMIT 1")
    suspend fun readUserPreferences() : UserPreferencesEntity?

    // The row is read and written back in one transaction, so no other change can come in
    // between and be undone. Before App has written the row, this writes it
    @Transaction
    suspend fun update(change: (UserPreferencesEntity) -> UserPreferencesEntity) {
        upsert(change(readUserPreferences() ?: UserPreferencesEntity()))
    }

}
