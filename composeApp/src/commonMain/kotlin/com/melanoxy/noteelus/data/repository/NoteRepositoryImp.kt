package com.melanoxy.noteelus.data.repository

import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.HookDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import kotlinx.coroutines.flow.Flow

class NoteRepositoryImp(
    private val folderDao: FolderDao,
    private val noteDao: NoteDao,
    private val hookDao: HookDao
) : NoteRepository {


    // ---- FOLDER ----

    override suspend fun createFolder(folder: FolderEntity) {
       folderDao.upsert(folder)
    }

    override fun getAllFoldersFlow(): Flow<List<FolderEntity>> {
        return folderDao.getFoldersWithNotesAndHooks()
    }

    // ---- NOTE ----

    override suspend fun createNote(note: NoteEntity) {
        noteDao.upsert(note)
    }

    override suspend fun updateNote(note: NoteEntity) {
        noteDao.upsert(note)
    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>> {
       return noteDao.getNotesAssociatedWithAFolderFlow(folderId)
    }


    // ---- HOOK ----


}