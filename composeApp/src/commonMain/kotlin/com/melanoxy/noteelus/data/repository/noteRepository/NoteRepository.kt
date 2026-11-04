package com.melanoxy.noteelus.data.repository.noteRepository

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface NoteRepository {

    // ---- FOLDER ----
    suspend fun createFolder(folder: FolderEntity): Long
    suspend fun renameFolder(folderId: Long, name: String)
    suspend fun deleteFolder(folderId: Long)
    fun getAllFoldersFlow(): Flow<List<FolderEntity>>
    fun getFolderById(folderId: Long): Flow<FolderEntity?>
    // ---- NOTE ----
    val noteEditorSession: NoteEditorSession
    fun provideEditorThemeForNote(): CodeTheme
    fun provideEditorParserForNote(): PrettifyParser
    fun setParseResultList(parseResultList: List<ParseResult>)
    val parseResultListStateFlow: StateFlow<List<ParseResult>>
    suspend fun createNewNote(folderId: Long):Long
    suspend fun importNotes(folderId: Long, notes: List<Pair<String, String>>): Boolean
    suspend fun renameNote(noteId: Long, title: String)
    suspend fun deleteNote(noteId: Long)
    fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>>
    fun getNoteById(noteId: Long): Flow<NoteEntity?>
    // ---- HOOK ----

}