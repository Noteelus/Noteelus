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
import kotlinx.coroutines.flow.flowOf
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFolderSource
import com.melanoxy.noteelus.data.vault.SealedImportOutcome
import com.melanoxy.noteelus.data.vault.SealedImportRefusal
import com.melanoxy.noteelus.data.vault.importSealedContainer
import com.melanoxy.noteelus.data.vault.ContainerBorder
import com.melanoxy.noteelus.data.vault.sealedExportEntries
import com.melanoxy.noteelus.data.services.fileNameFor
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.sealed_export_folder
import noteelus.composeapp.generated.resources.sealed_export_readme
import noteelus.composeapp.generated.resources.sealed_export_readme_name
import com.melanoxy.noteelus.utils.getString
import com.melanoxy.noteelus.data.vault.VaultState
import com.melanoxy.noteelus.data.local.domain.model.BorderCrossing
import com.melanoxy.noteelus.data.local.domain.model.PastedRow
import com.melanoxy.noteelus.data.local.domain.model.RowsPaste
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
    // The encrypted containers' keys and seals (docs/design/encrypted-containers.md). None: every
    // container is plain, as in the tests that do not need one
    private val vault: ContainerVault? = null,
) : NoteRepository {

    // Every view of the rows is read again when a container opens or locks
    private val vaultState: Flow<VaultState> = vault?.state ?: flowOf(VaultState())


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
        combine(noteDao.getNotesDirectlyInContainerFlow(containerId), vaultState) { notes, _ -> headsOf(notes) }

    // A sealed note with its head opened, its text not; those of a locked container left out
    private suspend fun headsOf(notes: List<NoteEntity>): List<NoteEntity> = vault?.headsOf(notes) ?: notes

    // The same, the texts opened too
    private suspend fun fullOf(notes: List<NoteEntity>): List<NoteEntity> = vault?.fullOf(notes) ?: notes

    override fun getContainerNoteCountFlow(containerId: Long): Flow<Int> = containerDao.liveNoteCountFlow(containerId)


    // ---- TREE ----

    // Four queries for the whole tree, each sent again by Room when its table changes. An open
    // encrypted container shows its rows with their heads opened, a locked one nothing under it:
    // the search and the favourites filter, which read this tree, find nothing in it but its name
    override fun getNotesTreeFlow(): Flow<NotesTree> = combine(
        containerDao.getAllContainersFlow(),
        folderDao.getAllFoldersFlow(),
        containerDao.liveNotesFlow(),
        explorerOrderDao.sortModeFlow().map { it ?: SortMode.Manual }.distinctUntilChanged(),
        vaultState,
    ) { containers, folders, notes, sortMode, state ->
        val (openFolders, openNotes) = vault?.treeRows(containers, folders, notes) ?: (folders to notes)
        notesTreeOf(containers, openFolders, openNotes, sortMode, state.open)
    }


    // ---- FOLDER ----

    // ---- CRUD ----

    // Sealed from its first write in an encrypted container, in the session's order, where the
    // lock's wipe runs too: a seal can never meet a key being zeroed. -1, with nothing written, for
    // a locked container
    override suspend fun createFolder(folder: FolderEntity): Long {
        val vault = vault
        val containerId = folder.containerId
        if (vault != null && containerId != null && vault.containerOf(NotePlace.Container(containerId)) != null) {
            return noteEditorSession.afterSavingTheOpenNote { checkNotNull(vault.insertFolder(folder)) }
        }
        return folderDao.insertLast(folder)
    }

    override suspend fun renameFolder(folderId: Long, name: String) {
        val vault = vault
        if (vault != null && vault.containerOfFolder(folderId) != null) {
            noteEditorSession.afterSavingTheOpenNote { vault.renameFolder(folderId, name) }
        } else {
            folderDao.rename(folderId, name, Clock.System.now().toEpochMilliseconds())
        }
    }

    override suspend fun deleteFolder(folderId: Long) {
        noteEditorSession.deleteFolder(folderId)
    }

    override fun getAllFoldersFlow(): Flow<List<FolderEntity>> {
        return combine(folderDao.getAllFoldersFlow(), vaultState) { folders, _ -> vault?.foldersOf(folders) ?: folders }
    }

    override fun getFolderById(folderId: Long): Flow<FolderEntity?> {
        return combine(folderDao.getFolderById(folderId), vaultState) { folder, _ -> folder?.let { vault?.foldersOf(listOf(it))?.firstOrNull() ?: it.takeIf { vault == null } } }
    }


    // ---- ORDER ----

    override suspend fun moveContainer(containerId: Long, direction: MoveDirection): Boolean {
        freezeTheOrderOfEncryptedContainers()
        return explorerOrderDao.moveContainer(containerId, direction)
    }

    override suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean {
        freezeTheOrderOfEncryptedContainers()
        return explorerOrderDao.moveFolder(folderId, direction)
    }

    override suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean {
        freezeTheOrderOfEncryptedContainers()
        return explorerOrderDao.moveNote(noteId, direction)
    }

    // Under Nom or Date a move freezes the order shown into the positions (decision 5A), but the
    // DAO sorts the sealed rows by their empty names and dates. So while an encrypted container is
    // there, the order shown, its heads opened, is frozen here first and the sort turns to manual;
    // the move then runs in it. A locked container's rows keep their positions
    private suspend fun freezeTheOrderOfEncryptedContainers() {
        if (vault == null) return
        val sortMode = explorerOrderDao.sortMode() ?: SortMode.Manual
        if (sortMode == SortMode.Manual) return
        val tree = getNotesTreeFlow().first()
        if (tree.containers.none { it.container.isEncrypted }) return
        tree.containers.forEachIndexed { position, branch ->
            explorerOrderDao.writeContainerPosition(branch.container.id, position)
            branch.notes.forEachIndexed { notePosition, note -> explorerOrderDao.writeNotePosition(note.id, notePosition) }
            branch.folders.forEachIndexed { folderPosition, folder ->
                explorerOrderDao.writeFolderPosition(folder.folder.id, folderPosition)
                folder.notes.forEachIndexed { notePosition, note -> explorerOrderDao.writeNotePosition(note.id, notePosition) }
            }
        }
        tree.folders.forEachIndexed { folderPosition, folder ->
            explorerOrderDao.writeFolderPosition(folder.folder.id, folderPosition)
            folder.notes.forEachIndexed { notePosition, note -> explorerOrderDao.writeNotePosition(note.id, notePosition) }
        }
        explorerOrderDao.writeSortMode(SortMode.Manual)
    }

    // Whether a note or a folder may go from one place to another in the paste of before K4: both
    // plain, or both in one open encrypted container. Across the border, the border carries it
    private suspend fun sameSideOf(from: String?, to: String?): Boolean = from == to && (from == null || vault?.isOpen(from) == true)

    // The border of the encrypted containers (lot K4), none without a vault
    internal val border = vault?.let { ContainerBorder(it) }


    // ---- COLLER ----

    override suspend fun crossingOf(paste: RowsPaste): BorderCrossing = border?.crossingOf(paste) ?: BorderCrossing.None

    // In the vault's turn then the session's order, never inside the session's order: a lock takes
    // them in that order
    override suspend fun pasteAcross(paste: RowsPaste, copySuffix: String, exits: List<com.melanoxy.noteelus.data.vault.ExitPass>): PasteOutcome {
        val border = border ?: return PasteOutcome.Encrypted
        if (paste.beside != null) freezeTheOrderOfEncryptedContainers()
        return border.paste(paste, copySuffix, Clock.System.now(), exits)
    }

    override suspend fun isEncryptedPlace(place: NotePlace): Boolean = vault?.containerOf(place) != null

    // One row that crosses the border goes through it, its questions asked by the explorer before
    private suspend fun acrossOrNull(paste: RowsPaste, copySuffix: String, exits: List<com.melanoxy.noteelus.data.vault.ExitPass>): PasteOutcome? {
        val border = border ?: return null
        if (border.crossingOf(paste) == BorderCrossing.None) return null
        return pasteAcross(paste, copySuffix, exits)
    }

    override suspend fun pasteNote(
        noteId: Long, target: NotePlace, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour?, exits: List<com.melanoxy.noteelus.data.vault.ExitPass>,
    ): PasteOutcome {
        acrossOrNull(RowsPaste(listOf(PastedRow.Note(noteId)), isCut, target, null, beside), copySuffix, exits)?.let { return it }
        if (beside != null) freezeTheOrderOfEncryptedContainers()
        return noteEditorSession.afterSavingTheOpenNote {
            val from = vault?.containerOfNote(noteId)?.uuid
            val to = vault?.containerOf(target)?.uuid
            when {
                !sameSideOf(from, to) -> PasteOutcome.Encrypted
                isCut -> explorerOrderDao.moveNoteTo(noteId, target, Clock.System.now(), beside).also {
                    if (it == PasteOutcome.Pasted) noteEditorSession.noteMoved(noteId, target)
                }
                from != null -> checkNotNull(vault).copyNote(noteId, target, copySuffix, Clock.System.now())
                else -> explorerOrderDao.copyNote(noteId, target, copySuffix, Clock.System.now())
            }
        }
    }

    // A folder moved keeps the open note open: the note still names the same folder
    override suspend fun pasteFolder(
        folderId: Long, isCut: Boolean, copySuffix: String, containerId: Long?, beside: ExplorerNeighbour?, exits: List<com.melanoxy.noteelus.data.vault.ExitPass>,
    ): PasteOutcome {
        acrossOrNull(RowsPaste(listOf(PastedRow.Folder(folderId)), isCut, null, containerId, beside), copySuffix, exits)?.let { return it }
        if (beside != null) freezeTheOrderOfEncryptedContainers()
        return noteEditorSession.afterSavingTheOpenNote {
            val from = vault?.containerOfFolder(folderId)?.uuid
            val to = containerId?.let { vault?.containerOf(NotePlace.Container(it))?.uuid }
            when {
                !sameSideOf(from, to) -> PasteOutcome.Encrypted
                isCut -> explorerOrderDao.moveFolderTo(folderId, containerId, Clock.System.now(), beside)
                from != null -> checkNotNull(vault).copyFolder(folderId, checkNotNull(containerId), copySuffix, Clock.System.now())
                else -> explorerOrderDao.copyFolder(folderId, containerId, copySuffix, Clock.System.now())
            }
        }
    }

    // An encrypted container is not copied: a copy would need a key, a password and a recovery key
    // of its own (§5)
    override suspend fun pasteContainer(containerId: Long, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour?): PasteOutcome {
        if (beside != null) freezeTheOrderOfEncryptedContainers()
        return noteEditorSession.afterSavingTheOpenNote {
            when {
                isCut && beside != null -> explorerOrderDao.moveContainerBeside(containerId, beside)
                isCut -> if (explorerOrderDao.liveContainer(containerId) == null) PasteOutcome.SourceGone else PasteOutcome.AlreadyThere
                vault?.containerOf(NotePlace.Container(containerId)) != null -> PasteOutcome.Encrypted
                else -> explorerOrderDao.copyContainer(containerId, copySuffix, Clock.System.now())
            }
        }
    }

    override suspend fun duplicateNote(noteId: Long, copySuffix: String): Long? {
        return noteEditorSession.afterSavingTheOpenNote {
            // null for a note of a container locked meanwhile, as for one that is gone
            if (vault?.containerOfNote(noteId) != null) try { vault.duplicateNote(noteId, copySuffix, Clock.System.now()) } catch (e: ContainerLockedException) { null }
            else explorerOrderDao.duplicateNote(noteId, copySuffix, Clock.System.now())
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
        sealed = vault ?: PlainNotesOnly,
    ).also { vault?.session = it }

    // The opened copies of a sealed note's files go when another note opens
    init {
        if (vault != null) applicationScope.launch {
            noteEditorSession.editorStateFlow.map { it.noteId }.distinctUntilChanged().drop(1).collect { vault.emptyOpenFoldersBut(it) }
        }
    }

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

    // Importer of a zip (lot K6): each sealed container's folder comes back locked, one after the
    // other, in the vault's turn; none opens, so the session and the open note are not concerned
    override suspend fun importSealedFolders(folders: List<SealedFolderSource>): List<SealedImportOutcome> {
        val vault = vault ?: return folders.map { SealedImportOutcome.Refused(it.displayName, SealedImportRefusal.Unavailable) }
        return folders.map { vault.importSealedContainer(it) }
    }

    // Straight to the table: it opens nothing, so the open note and its save are not concerned.
    // Sealed in an encrypted container
    override suspend fun createNote(place: NotePlace, title: String, content: String, uuid: String, isFavorite: Boolean): Long {
        val note = NoteEntity(folderId = place.folderId, containerId = place.containerId, title = title, content = content, uuid = uuid, isFavorite = isFavorite)
        return when (val insertion = vault?.insert(note) ?: Insertion.Plain) {
            Insertion.Plain -> noteDao.insertLast(note)
            is Insertion.Sealed -> insertion.id
            Insertion.Locked -> throw ContainerLockedException()
        }
    }

    // A sealed note's head is sealed again in the session's order, so that a save of it writes no
    // older head over the new title
    override suspend fun renameNote(noteId: Long, title: String) {
        val vault = vault
        if (vault != null && vault.containerOfNote(noteId) != null) {
            noteEditorSession.afterSavingTheOpenNote { vault.renameNote(noteId, title) }
        } else {
            noteDao.rename(noteId, title, Clock.System.now().toEpochMilliseconds())
        }
    }

    override suspend fun deleteNote(noteId: Long) {
        noteEditorSession.deleteNote(noteId)
    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>> {
        return combine(noteDao.getNotesAssociatedWithAFolderFlow(folderId), vaultState) { notes, _ -> headsOf(notes) }
    }

    // Opened whole: null for a note of a locked container, or one that does not open
    override fun getNoteById(noteId: Long): Flow<NoteEntity?> {
        return combine(noteDao.getNoteById(noteId), vaultState) { note, _ -> note?.let { fullOf(listOf(it)).firstOrNull() } }
    }

    // A ::note link reads nothing of a note of a locked container: it is not among them
    override fun getNotesByUuidsFlow(uuids: List<String>): Flow<List<NoteEntity>> =
        combine(noteDao.getNotesByUuidsFlow(uuids), vaultState) { notes, _ -> fullOf(notes) }

    // Of these uuids, those of notes of locked containers: for the chip « ↗ <label> · verrouillée »
    override fun getLockedUuidsFlow(uuids: List<String>): Flow<Set<String>> =
        combine(noteDao.getNotesByUuidsFlow(uuids), vaultState) { notes, _ ->
            val shown = fullOf(notes).map { it.uuid }.toSet()
            val vault = vault ?: return@combine emptySet()
            notes.filter { it.uuid !in shown && it.sealedHead != null && vault.containerOfNote(it.id)?.uuid?.let(vault::isOpen) == false }
                .map { it.uuid }.toSet()
        }

    // The texts of these notes, for a download of a folder or a container: a sealed note's opened
    override suspend fun withTheirTexts(notes: List<NoteEntity>): List<NoteEntity> {
        val vault = vault ?: return notes
        if (notes.all { it.sealedHead == null && it.sealedBody == null }) return notes
        val rows = notes.mapNotNull { noteDao.getNoteById(it.id).first() }
        return vault.fullOf(rows)
    }


    // ---- FAVORITE ----

    override suspend fun setFavorite(noteId: Long, isFavorite: Boolean) {
        noteDao.setFavorite(noteId, isFavorite)
    }

    // Those of a locked container are not among them: a favourite would tell something of it
    override fun getFavoriteNotesFlow(): Flow<List<NoteEntity>> {
        return combine(noteDao.getFavoriteNotesFlow(), vaultState) { notes, _ -> headsOf(notes) }
    }


    // ---- TRASH ----

    // Not through the session: the open note is never in the Corbeille, and nothing here opens one.
    // A note that is restored shows in the explorer at once, its lists read the tables live
    // A sealed note of an open container shows its title and its folder's name opened. Those of a
    // locked one are left out: the Corbeille shows one line per locked container instead
    override fun getTrashFlow(): Flow<List<TrashedNote>> {
        val vault = vault ?: return trashDao.getTrashedNotesFlow()
        return combine(trashDao.getTrashedNotesFlow(), vaultState) { trashed, _ ->
            if (trashed.none { it.title.isEmpty() }) return@combine trashed
            val rows = trashed.mapNotNull { trashDao.trashedNote(it.noteId) }
            val opened = vault.headsOf(rows).associateBy { it.id }
            val sealedIds = rows.filter { it.sealedHead != null }.map { it.id }.toSet()
            trashed.mapNotNull { line ->
                if (line.noteId !in sealedIds) return@mapNotNull line
                val note = opened[line.noteId] ?: return@mapNotNull null
                val folderName = note.folderId?.let { folderId -> vault.foldersOf(listOfNotNull(trashDao.folderRow(folderId))).firstOrNull()?.name }
                line.copy(title = note.title, folderName = folderName ?: line.folderName)
            }
        }
    }

    // One line per encrypted container that is locked, deleted or not, whatever it holds: a line
    // that only showed with trashed notes would tell they are there (§4)
    override fun getLockedContainersFlow(): Flow<List<ContainerEntity>> {
        val vault = vault ?: return flowOf(emptyList())
        return combine(vault.encryptedContainersFlow(), vaultState) { containers, state -> containers.filter { it.uuid !in state.open } }
    }

    override suspend fun restoreNote(noteId: Long): Boolean {
        return trashDao.restore(noteId, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun deleteNoteForever(noteId: Long) {
        val gone = listOfNotNull(trashDao.trashedNoteId(noteId))
        trashDao.deleteForever(noteId)
        deleteOwnFiles(gone)
    }

    // « Vider la corbeille » leaves the notes of locked containers, whose line says only that
    override suspend fun emptyTrash() {
        val kept = vault?.let { v -> v.encryptedContainers().filter { !v.isOpen(it.uuid) }.map { it.id } }.orEmpty()
        val gone = trashDao.trashedNoteIdsLeaving(kept)
        trashDao.emptyLeaving(kept)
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

    // The notes are read once the open one is saved, so its last keys are in the zip. An encrypted
    // container goes in as it is stored, sealed, open or locked (lot K4): its text never reaches the
    // backup folder in clear. Its folder is « <nom> (chiffré) », never the name of a plain one's
    override suspend fun exportAllEntries(untitled: String): List<ZipEntry> {
        noteEditorSession.flush()
        val tree = getNotesTreeFlow().first()
        val plain = zipEntriesOfTree(tree.copy(containers = tree.containers.filter { !it.container.isEncrypted }), untitled)
        val vault = vault ?: return plain
        val taken = plain.map { it.path.substringBefore('/').lowercase() }.toMutableSet()
        val encrypted = vault.encryptedContainers()
        val folderNames = encrypted.associate { it.name to getString(Res.string.sealed_export_folder, it.name) }
        val readmes = encrypted.associate { it.name to getString(Res.string.sealed_export_readme, it.name) }
        val sealed = vault.sealedExportEntries(
            folderName = { name ->
                val base = fileNameFor(folderNames[name] ?: name, untitled, "zip")
                var unique = base
                var number = 2
                while (!taken.add(unique.lowercase())) unique = "$base (${number++})"
                unique
            },
            readmeName = getString(Res.string.sealed_export_readme_name),
            readme = { name -> readmes[name].orEmpty() },
            at = Clock.System.now(),
        )
        return plain + sealed
    }
}
