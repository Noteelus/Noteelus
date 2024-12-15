package com.melanoxy.noteelus.data.repository

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface NoteRepository {

    // ---- FOLDER ----
    fun setSelectedFolder(folder: FolderEntity)
    val selectedFolderStateFlow: StateFlow<FolderEntity?>
    suspend fun createFolder(folder: FolderEntity): Long
    fun getAllFoldersFlow(): Flow<List<FolderEntity>>

    // ---- NOTE ----
    fun setSelectedNote(note: NoteEntity?)
    val selectedNoteStateFlow: StateFlow<NoteEntity?>
    suspend fun createNote(note: NoteEntity):Long
    suspend fun updateNote(note: NoteEntity)
    fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>>
    fun getNoteById(noteId: Long): Flow<NoteEntity?>

    // ---- HOOK ----

}