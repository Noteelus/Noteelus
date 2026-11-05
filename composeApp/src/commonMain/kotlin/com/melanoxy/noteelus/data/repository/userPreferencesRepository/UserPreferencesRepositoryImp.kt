package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import com.melanoxy.noteelus.data.local.dao.UserPreferencesDao
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.TEXT_SCALE_RANGE
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UserPreferencesRepositoryImp(
    private val userPreferencesDao: UserPreferencesDao,
) : UserPreferencesRepository {

    override val userPreferencesFlow: Flow<UserPreferencesEntity> =
        userPreferencesDao.getUserPreferences().map { it ?: UserPreferencesEntity() }

    override suspend fun setSortMode(sortMode: SortMode) {
        userPreferencesDao.update { it.copy(sortMode = sortMode) }
    }

    override suspend fun setReopenLastNoteAtLaunch(reopen: Boolean) {
        userPreferencesDao.update { it.copy(reopenLastNoteAtLaunch = reopen) }
    }

    override suspend fun setLastOpenNoteId(noteId: Long?) {
        userPreferencesDao.update { it.copy(lastOpenNoteId = noteId) }
    }

    override suspend fun setEditorShowLineNumber(show: Boolean) {
        userPreferencesDao.update { it.copy(isEditorShowLineNumber = show) }
    }

    override suspend fun setEditorStartInMinimalistMode(minimalist: Boolean) {
        userPreferencesDao.update { it.copy(isEditorStartInMinimalistMode = minimalist) }
    }

    override suspend fun setAlwaysOnTop(alwaysOnTop: Boolean) {
        userPreferencesDao.update { it.copy(noteeIsAlwaysOnTop = alwaysOnTop) }
    }

    // NaN is no size, and SQLite would store it as NULL: the setting stays as it was
    override suspend fun setTextScale(scale: Float) {
        if (scale.isNaN()) return
        userPreferencesDao.update { it.copy(textScale = scale.coerceIn(TEXT_SCALE_RANGE)) }
    }
}
