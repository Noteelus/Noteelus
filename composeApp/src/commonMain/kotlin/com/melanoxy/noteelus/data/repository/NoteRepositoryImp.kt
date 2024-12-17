package com.melanoxy.noteelus.data.repository

import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.HookDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class NoteRepositoryImp(
    private val folderDao: FolderDao,
    private val noteDao: NoteDao,
    private val hookDao: HookDao,
) : NoteRepository {




    // ---- FOLDER ----

    private val selectedFolderMutableStateFlow = MutableStateFlow<Long?>(null)

    override fun setSelectedFolder(folderId: Long?) {
        selectedFolderMutableStateFlow.value = folderId
    }

    override val selectedFolderIdStateFlow = selectedFolderMutableStateFlow.asStateFlow()

            // ---- CRUD ----

    override suspend fun createFolder(folder: FolderEntity): Long {
       return folderDao.upsert(folder)
    }

    override suspend fun updateFolder(folder: FolderEntity) {
        folderDao.upsert(folder)
    }

    override suspend fun deleteFolder(folderId: Long) {
        folderDao.delete(folderId)
    }

    override fun getAllFoldersFlow(): Flow<List<FolderEntity>> {
        return folderDao.getAllFoldersFlow()
    }

    override fun getFolderById(folderId: Long): Flow<FolderEntity?> {
        return folderDao.getFolderById(folderId)
    }


    // ---- NOTE ----

    private val selectedNoteMutableStateFlow = MutableStateFlow<Long?>(null)
    override val selectedNoteIdStateFlow = selectedNoteMutableStateFlow.asStateFlow()

    override fun setSelectedNote(noteId: Long?) {
        selectedNoteMutableStateFlow.value = noteId
    }

            // ---- CRUD ----
    override suspend fun createNote(note: NoteEntity): Long {
        return noteDao.upsert(note)
    }

    override suspend fun updateNote(note: NoteEntity) {
        noteDao.upsert(note)
    }

    override suspend fun updateContentNote(noteId: Long, content: String, instant: Long) {
        noteDao.updateContentNote(noteId, content, instant)
    }

    override suspend fun deleteNote(noteId: Long) {
        noteDao.delete(noteId)
    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>> {
       return noteDao.getNotesAssociatedWithAFolderFlow(folderId)
    }

    override fun getNoteById(noteId: Long): Flow<NoteEntity?> {
        return noteDao.getNoteById(noteId)
    }


    // ---- HOOK ----


}