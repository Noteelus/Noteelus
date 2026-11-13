package com.melanoxy.noteelus.data.repository.noteRepository

import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.ui.theme.codeThemeOf
import com.melanoxy.noteelus.ui.theme.AppearanceState
import kotlin.time.Instant
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.dao.ContainerDao
import com.melanoxy.noteelus.data.local.dao.ExplorerOrderDao
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.dao.TrashDao
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.ExplorerNeighbour
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.containerId
import com.melanoxy.noteelus.data.local.domain.model.folderId
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.notesTreeOf
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
import com.melanoxy.noteelus.data.services.ZipEntry
import com.melanoxy.noteelus.data.services.zipEntriesOfTree
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType
import com.melanoxy.noteelus.ui.components.codeDetector.utils.highlightNotee
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.ui.screens.composition.apiAnswersFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlin.time.Clock

internal const val AUTOSAVE_DEBOUNCE_MILLIS = 500L

class NoteRepositoryImp(
    private val folderDao: FolderDao,
    private val noteDao: NoteDao,
    private val explorerOrderDao: ExplorerOrderDao,
    private val trashDao: TrashDao,
    private val containerDao: ContainerDao,
    applicationScope: CoroutineScope,
    autosaveDebounceMillis: Long = AUTOSAVE_DEBOUNCE_MILLIS, // longer only in tests
    private val appearanceState: AppearanceState = AppearanceState(), // the theme the editor colours with
    // Where a note's own files are kept, as its api answers, which go when it goes for good
    private val fileStorageManager: FileStorageManager? = null,
) : NoteRepository {


    // ---- CONTAINER ----

    override suspend fun createContainer(name: String, color: ContainerColor, uuid: String): Long {
        return containerDao.insertLast(ContainerEntity(name = name, color = color, uuid = uuid))
    }

    override suspend fun renameContainer(containerId: Long, name: String) {
        containerDao.rename(containerId, name, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun setContainerColor(containerId: Long, color: ContainerColor) {
        containerDao.setColor(containerId, color, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun deleteContainer(containerId: Long) {
        noteEditorSession.deleteContainer(containerId)
    }

    override fun getAllContainersFlow(): Flow<List<ContainerEntity>> = containerDao.getAllContainersFlow()

    override fun getContainerById(containerId: Long): Flow<ContainerEntity?> = containerDao.getContainerById(containerId)

    override fun getNotesDirectlyInContainerFlow(containerId: Long): Flow<List<NoteEntity>> =
        noteDao.getNotesDirectlyInContainerFlow(containerId)

    override fun getContainerNoteCountFlow(containerId: Long): Flow<Int> = containerDao.liveNoteCountFlow(containerId)


    // ---- TREE ----

    // Four queries for the whole tree, each sent again by Room when its table changes
    override fun getNotesTreeFlow(): Flow<NotesTree> = combine(
        containerDao.getAllContainersFlow(),
        folderDao.getAllFoldersFlow(),
        containerDao.liveNotesFlow(),
        explorerOrderDao.sortModeFlow().map { it ?: SortMode.Manual }.distinctUntilChanged(),
    ) { containers, folders, notes, sortMode -> notesTreeOf(containers, folders, notes, sortMode) }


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

    override suspend fun moveContainer(containerId: Long, direction: MoveDirection): Boolean {
        return explorerOrderDao.moveContainer(containerId, direction)
    }

    override suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean {
        return explorerOrderDao.moveFolder(folderId, direction)
    }

    override suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean {
        return explorerOrderDao.moveNote(noteId, direction)
    }


    // ---- COLLER ----

    override suspend fun pasteNote(noteId: Long, target: NotePlace, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour?): PasteOutcome {
        return noteEditorSession.afterSavingTheOpenNote {
            if (isCut) {
                explorerOrderDao.moveNoteTo(noteId, target, Clock.System.now(), beside).also {
                    if (it == PasteOutcome.Pasted) noteEditorSession.noteMoved(noteId, target)
                }
            } else {
                explorerOrderDao.copyNote(noteId, target, copySuffix, Clock.System.now())
            }
        }
    }

    // A folder moved keeps the open note open: the note still names the same folder
    override suspend fun pasteFolder(folderId: Long, isCut: Boolean, copySuffix: String, containerId: Long?, beside: ExplorerNeighbour?): PasteOutcome {
        return noteEditorSession.afterSavingTheOpenNote {
            if (isCut) {
                explorerOrderDao.moveFolderTo(folderId, containerId, Clock.System.now(), beside)
            } else {
                explorerOrderDao.copyFolder(folderId, containerId, copySuffix, Clock.System.now())
            }
        }
    }

    override suspend fun pasteContainer(containerId: Long, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour?): PasteOutcome {
        return noteEditorSession.afterSavingTheOpenNote {
            when {
                isCut && beside != null -> explorerOrderDao.moveContainerBeside(containerId, beside)
                isCut -> if (explorerOrderDao.liveContainer(containerId) == null) PasteOutcome.SourceGone else PasteOutcome.AlreadyThere
                else -> explorerOrderDao.copyContainer(containerId, copySuffix, Clock.System.now())
            }
        }
    }

    override suspend fun duplicateNote(noteId: Long, copySuffix: String): Long? {
        return noteEditorSession.afterSavingTheOpenNote {
            explorerOrderDao.duplicateNote(noteId, copySuffix, Clock.System.now())
        }
    }


    // ---- NOTE ----

    private val editorParser = PrettifyParser()


    override val noteEditorSession = NoteEditorSession(
        noteDao = noteDao,
        folderDao = folderDao,
        scope = applicationScope,
        debounceMillis = autosaveDebounceMillis,
        sortMode = { explorerOrderDao.sortMode() ?: SortMode.Manual },
        highlight = { noteContent ->
            val colors = appearanceState.colorsStateFlow.value
            highlightNotee(noteContent, colors, codeThemeOf(colors))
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

    override suspend fun createNewNote(place: NotePlace): Long {
        return noteEditorSession.createNewNote(place)
    }

    // Title to text. Through the session, so the inserts wait for the open note's save. false
    // when the folder has been deleted in the meantime
    override suspend fun importNotes(folderId: Long, notes: List<Pair<String, String>>): Boolean {
        return noteEditorSession.importNotes(folderId, notes)
    }

    override suspend fun importNotes(place: NotePlace, notes: List<Pair<String, String>>): Boolean {
        return noteEditorSession.importNotes(place, notes)
    }

    // Straight to the table: it opens nothing, so the open note and its save are not concerned
    override suspend fun createNote(place: NotePlace, title: String, content: String, uuid: String, isFavorite: Boolean): Long {
        return noteDao.insertLast(
            NoteEntity(folderId = place.folderId, containerId = place.containerId, title = title, content = content, uuid = uuid, isFavorite = isFavorite)
        )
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
        val gone = listOfNotNull(trashDao.trashedNoteId(noteId))
        trashDao.deleteForever(noteId)
        deleteOwnFiles(gone)
    }

    override suspend fun emptyTrash() {
        val gone = trashDao.trashedNoteIds()
        trashDao.empty()
        deleteOwnFiles(gone)
    }

    override suspend fun emptyTrashDeletedBefore(cutoff: Instant) {
        val gone = trashDao.trashedNoteIdsBefore(cutoff.toEpochMilliseconds())
        trashDao.emptyDeletedBefore(cutoff.toEpochMilliseconds())
        deleteOwnFiles(gone)
    }

    // The small files kept beside notes gone for good. A file left behind takes no note with it:
    // a failure is swallowed so that the Corbeille still empties
    private suspend fun deleteOwnFiles(noteIds: List<Long>) {
        val storage = fileStorageManager ?: return
        for (noteId in noteIds) {
            try {
                storage.deleteFile("${storage.getStoragePath()}/${apiAnswersFileName(noteId)}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nothing to do: the next answer of a note with this id would replace it
            }
        }
    }


    // ---- EXPORT ----

    // The notes are read once the open one is saved, so its last keys are in the zip
    override suspend fun exportAllEntries(untitled: String): List<ZipEntry> {
        noteEditorSession.flush()
        return zipEntriesOfTree(getNotesTreeFlow().first(), untitled)
    }
}
