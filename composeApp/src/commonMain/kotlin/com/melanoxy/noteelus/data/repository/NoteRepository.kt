package com.melanoxy.noteelus.data.repository

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import kotlinx.coroutines.flow.Flow

interface NoteRepository {

    // ---- FOLDER ----
    suspend fun createFolder(folder: FolderEntity)
    fun getAllFoldersFlow(): Flow<List<FolderEntity>>

    // ---- NOTE ----
    suspend fun createNote(note: NoteEntity)
    suspend fun updateNote(note: NoteEntity)
    fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>>

    // ---- HOOK ----

}