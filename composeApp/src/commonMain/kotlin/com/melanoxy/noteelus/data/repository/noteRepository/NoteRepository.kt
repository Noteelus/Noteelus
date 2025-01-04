package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.input.TextFieldValue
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
    fun setSelectedFolder(folderId: Long?)
    val selectedFolderIdStateFlow: StateFlow<Long?>
    suspend fun createFolder(folder: FolderEntity): Long
    suspend fun updateFolder(folder: FolderEntity)
    suspend fun deleteFolder(folderId: Long)
    fun getAllFoldersFlow(): Flow<List<FolderEntity>>
    fun getFolderById(folderId: Long): Flow<FolderEntity?>
    // ---- NOTE ----
    fun setSelectedNote(noteId: Long?)
    val selectedNoteIdStateFlow: StateFlow<Long?>
    fun setCurrentEditorNoteContent(noteContent: String)
    fun insertContentAtCursorPosition(content: String)
    fun updateCurrentTextFieldEditorNote(textFieldValue: TextFieldValue)
    fun setCurrentTextFieldEditorNote(textFieldValue: TextFieldValue)
    fun provideEditorThemeForNote(): CodeTheme
    fun provideEditorParserForNote(): PrettifyParser
    val currentNoteContentStateFlow: StateFlow<TextFieldValue>
    fun setParseResultList(parseResultList: List<ParseResult>)
    val parseResultListStateFlow: StateFlow<List<ParseResult>>
    suspend fun createNewNote(folderId: Long):Long
    suspend fun updateNote(note: NoteEntity)
    suspend fun updateContentNote(noteId: Long, content: String, instant: Long)
    suspend fun deleteNote(noteId: Long)
    fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteWithHooksEntity>>
    fun getNoteById(noteId: Long): Flow<NoteEntity?>
    // ---- HOOK ----

}