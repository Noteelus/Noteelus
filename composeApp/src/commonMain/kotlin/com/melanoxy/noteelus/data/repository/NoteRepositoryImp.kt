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

    private val selectedFolderMutableStateFlow = MutableStateFlow<FolderEntity?>(null)

    override fun setSelectedFolder(folder: FolderEntity) {
        selectedFolderMutableStateFlow.value = folder
    }

    override val selectedFolderStateFlow = selectedFolderMutableStateFlow.asStateFlow()

            // ---- CRUD ----

    override suspend fun createFolder(folder: FolderEntity): Long {
       return folderDao.upsert(folder)
    }

    override fun getAllFoldersFlow(): Flow<List<FolderEntity>> {
        return folderDao.getFoldersWithNotesAndHooks()
    }


    // ---- NOTE ----

    private val selectedNoteMutableStateFlow = MutableStateFlow<NoteEntity?>(null)
    override val selectedNoteStateFlow = selectedNoteMutableStateFlow.asStateFlow()

    override fun setSelectedNote(note: NoteEntity?) {
        selectedNoteMutableStateFlow.value = note
    }

            // ---- CRUD ----
    override suspend fun createNote(note: NoteEntity): Long {
        return noteDao.upsert(note)
    }

    override suspend fun updateNote(note: NoteEntity) {
        noteDao.upsert(note)
    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>> {
       return noteDao.getNotesAssociatedWithAFolderFlow(folderId)
    }

    override fun getNoteById(noteId: Long): Flow<NoteEntity?> {
        return noteDao.getNoteById(noteId)
    }


    // ---- HOOK ----


}