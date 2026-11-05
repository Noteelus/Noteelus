package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import kotlinx.coroutines.flow.Flow

// The settings of this device. The database never leaves it, so none of them goes to Drive
interface UserPreferencesRepository {
    // The defaults of a fresh install until the first write
    val userPreferencesFlow: Flow<UserPreferencesEntity>
    suspend fun setSortMode(sortMode: SortMode) // Nom or Date sorts again and leaves manual mode
    suspend fun setReopenLastNoteAtLaunch(reopen: Boolean)
    suspend fun setLastOpenNoteId(noteId: Long?) // null for a draft
    suspend fun setEditorShowLineNumber(show: Boolean)
    suspend fun setEditorStartInMinimalistMode(minimalist: Boolean)
    suspend fun setAlwaysOnTop(alwaysOnTop: Boolean)
    suspend fun setTextScale(scale: Float) // brought into TEXT_SCALE_RANGE, NaN is ignored
}
