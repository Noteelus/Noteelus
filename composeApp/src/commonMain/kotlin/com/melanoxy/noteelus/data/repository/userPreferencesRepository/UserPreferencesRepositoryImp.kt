package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import com.melanoxy.noteelus.data.local.dao.UserPreferencesDao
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
}
