package com.melanoxy.noteelus.data.repository.noteRepository

import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.ui.theme.codeThemeOf
import com.melanoxy.noteelus.ui.theme.AppearanceState
import kotlin.time.Instant
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.dao.ExplorerOrderDao
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.dao.TrashDao
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
import com.melanoxy.noteelus.data.services.ZipEntry
import com.melanoxy.noteelus.data.services.zipEntriesOfAllFolders
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType
import com.melanoxy.noteelus.ui.components.codeDetector.utils.parseCodeAsAnnotatedString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlin.time.Clock

internal const val AUTOSAVE_DEBOUNCE_MILLIS = 500L

class NoteRepositoryImp(
    private val folderDao: FolderDao,
    private val noteDao: NoteDao,
    private val explorerOrderDao: ExplorerOrderDao,
    private val trashDao: TrashDao,
    applicationScope: CoroutineScope,
    autosaveDebounceMillis: Long = AUTOSAVE_DEBOUNCE_MILLIS, // longer only in tests
    private val appearanceState: AppearanceState = AppearanceState(), // the theme the editor colours with
) : NoteRepository {


    // ---- FOLDER ----

    // ---- CRUD ----

    override suspend fun createFolder(folder: FolderEntity): Long {
        return folderDao.insertLast(folder)
    }

    override suspend fun renameFolder(folderId: Long, name: String) {
        folderDao.rename(folderId, name, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun deleteFolder(folderId: Long) {
        noteEditorSession.deleteFolder(folderId)
    }

    override fun getAllFoldersFlow(): Flow<List<FolderEntity>> {
        return folderDao.getAllFoldersFlow()
    }

    override fun getFolderById(folderId: Long): Flow<FolderEntity?> {
        return folderDao.getFolderById(folderId)
    }


    // ---- ORDER ----

    override suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean {
        return explorerOrderDao.moveFolder(folderId, direction)
    }

    override suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean {
        return explorerOrderDao.moveNote(noteId, direction)
    }


    // ---- COLLER ----

    override suspend fun pasteNote(noteId: Long, folderId: Long, isCut: Boolean, copySuffix: String): PasteOutcome {
        return noteEditorSession.afterSavingTheOpenNote {
            if (isCut) {
                explorerOrderDao.moveNoteTo(noteId, folderId, Clock.System.now()).also {
                    if (it == PasteOutcome.Pasted) noteEditorSession.noteMoved(noteId, folderId)
                }
            } else {
                explorerOrderDao.copyNote(noteId, folderId, copySuffix, Clock.System.now())
            }
        }
    }

    override suspend fun pasteFolder(folderId: Long, isCut: Boolean, copySuffix: String): PasteOutcome {
        return noteEditorSession.afterSavingTheOpenNote {
            when {
                isCut -> if (explorerOrderDao.liveFolder(folderId) == null) PasteOutcome.SourceGone else PasteOutcome.AlreadyThere
                else -> explorerOrderDao.copyFolder(folderId, copySuffix, Clock.System.now())
            }
        }
    }


    // ---- NOTE ----

    private val editorParser = PrettifyParser()
    private val editorLang = CodeLang.Notee


    override val noteEditorSession = NoteEditorSession(
        noteDao = noteDao,
        folderDao = folderDao,
        scope = applicationScope,
        debounceMillis = autosaveDebounceMillis,
        sortMode = { explorerOrderDao.sortMode() ?: SortMode.Manual },
        highlight = { noteContent ->
            parseCodeAsAnnotatedString(
                parser = editorParser,
                theme = codeThemeOf(appearanceState.colorsStateFlow.value),
                lang = editorLang,
                code = noteContent,
            )
        },
    )

    // A new theme colours the open note again
    init {
        applicationScope.launch {
            appearanceState.colorsStateFlow.map { it.isDark }.distinctUntilChanged().drop(1)
                .collect { noteEditorSession.restyle() }
        }
    }

    private val parseResultListMutableStateFlow = MutableStateFlow<List<ParseResult>>(emptyList())
    override val parseResultListStateFlow = parseResultListMutableStateFlow.asStateFlow()
    override fun setParseResultList(parseResultList: List<ParseResult>) {
        parseResultListMutableStateFlow.value = parseResultList
    }

    override fun provideEditorThemeForNote(): CodeTheme {
        return codeThemeOf(appearanceState.colorsStateFlow.value)
    }

    override fun provideEditorParserForNote(): PrettifyParser {
        return editorParser
    }


    // ---- CRUD ----
/*    override suspend fun createNote(note: NoteEntity): Long {
        val newNoteId= noteDao.upsert(note)
        setTempNoteContent("")
        setSelectedNote(null)
        return newNoteId
    }*/

    override suspend fun createNewNote(selectedFolderId: Long):Long {
        return noteEditorSession.createNewNote(selectedFolderId)
    }

    // Title to text. Through the session, so the inserts wait for the open note's save. false
    // when the folder has been deleted in the meantime
    override suspend fun importNotes(folderId: Long, notes: List<Pair<String, String>>): Boolean {
        return noteEditorSession.importNotes(folderId, notes)
    }

    override suspend fun renameNote(noteId: Long, title: String) {
        noteDao.rename(noteId, title, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun deleteNote(noteId: Long) {
        noteEditorSession.deleteNote(noteId)
    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>> {
        return noteDao.getNotesAssociatedWithAFolderFlow(folderId)
    }

    override fun getNoteById(noteId: Long): Flow<NoteEntity?> {
        return noteDao.getNoteById(noteId)
    }

    override fun getNotesByUuidsFlow(uuids: List<String>): Flow<List<NoteEntity>> = noteDao.getNotesByUuidsFlow(uuids)


    // ---- FAVORITE ----

    override suspend fun setFavorite(noteId: Long, isFavorite: Boolean) {
        noteDao.setFavorite(noteId, isFavorite)
    }

    override fun getFavoriteNotesFlow(): Flow<List<NoteEntity>> {
        return noteDao.getFavoriteNotesFlow()
    }


    // ---- TRASH ----

    // Not through the session: the open note is never in the Corbeille, and nothing here opens one.
    // A note that is restored shows in the explorer at once, its lists read the tables live
    override fun getTrashFlow(): Flow<List<TrashedNote>> {
        return trashDao.getTrashedNotesFlow()
    }

    override suspend fun restoreNote(noteId: Long): Boolean {
        return trashDao.restore(noteId, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun deleteNoteForever(noteId: Long) {
        trashDao.deleteForever(noteId)
    }

    override suspend fun emptyTrash() {
        trashDao.empty()
    }

    override suspend fun emptyTrashDeletedBefore(cutoff: Instant) {
        trashDao.emptyDeletedBefore(cutoff.toEpochMilliseconds())
    }


    // ---- EXPORT ----

    // The notes are read once the open one is saved, so its last keys are in the zip
    override suspend fun exportAllEntries(untitled: String): List<ZipEntry> {
        noteEditorSession.flush()
        val folders = folderDao.getAllFoldersFlow().first().map { folder ->
            folder to noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first()
        }
        return zipEntriesOfAllFolders(folders, untitled)
    }
}
