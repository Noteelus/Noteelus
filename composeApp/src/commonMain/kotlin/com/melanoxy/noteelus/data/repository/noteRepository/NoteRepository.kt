package com.melanoxy.noteelus.data.repository.noteRepository

import kotlin.time.Instant
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
import com.melanoxy.noteelus.data.services.ZipEntry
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
    // ---- ORDER ----
    // Monter and Descendre. false at the top, at the bottom, or for a row deleted meanwhile
    suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean
    suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean
    // ---- COLLER ----
    // Each in one transaction. A copy is named « <nom> <copySuffix> »; a cut note moves, a cut
    // folder stays where it is, since folders do not go into folders
    suspend fun pasteNote(noteId: Long, folderId: Long, isCut: Boolean, copySuffix: String): PasteOutcome
    suspend fun pasteFolder(folderId: Long, isCut: Boolean, copySuffix: String): PasteOutcome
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
    fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>>
    fun getNoteById(noteId: Long): Flow<NoteEntity?>
    // The notes of these uuids, those of the Corbeille too, again each time one changes
    fun getNotesByUuidsFlow(uuids: List<String>): Flow<List<NoteEntity>>
    // ---- FAVORITE ----
    suspend fun setFavorite(noteId: Long, isFavorite: Boolean)
    fun getFavoriteNotesFlow(): Flow<List<NoteEntity>>
    // ---- TRASH ----
    // The Corbeille, newest deletion first. None of these opens a note or changes the open one
    fun getTrashFlow(): Flow<List<TrashedNote>>
    // Back where it was, with its folder if that was deleted too. false for a note no longer there
    suspend fun restoreNote(noteId: Long): Boolean
    suspend fun deleteNoteForever(noteId: Long) // a note of the Corbeille only, its row goes
    suspend fun emptyTrashDeletedBefore(cutoff: Instant) // the Corbeille's automatic emptying
    suspend fun emptyTrash() // every note of the Corbeille, then every folder deleted left empty
    // ---- EXPORT ----
    // Tout exporter: every folder as a folder of the zip, one « <titre>.md » per note, the open
    // note's last keys included. For zipOf, saved under exportFileBaseName() and « zip ».
    // untitled names a title with nothing left, as for Télécharger
    suspend fun exportAllEntries(untitled: String): List<ZipEntry>

}