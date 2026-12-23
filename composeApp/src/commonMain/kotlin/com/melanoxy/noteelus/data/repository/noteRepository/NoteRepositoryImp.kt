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
import com.melanoxy.noteelus.data.local.dao.SpaceDao
import com.melanoxy.noteelus.data.local.dao.TrashDao
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.containerColorOf
import com.melanoxy.noteelus.data.local.domain.model.ExplorerNeighbour
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.containerId
import com.melanoxy.noteelus.data.local.domain.model.folderId
import com.melanoxy.noteelus.data.local.domain.model.place
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.notesTreeOf
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.local.domain.model.spacesTreeOf
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.services.markFilesGone
import com.melanoxy.noteelus.data.local.dao.TrashedNoteCleanup
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
import com.melanoxy.noteelus.data.services.ZipEntry
import com.melanoxy.noteelus.data.services.zipEntriesOfTree
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import com.melanoxy.noteelus.ui.components.codeDetector.utils.highlightNotee
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.ui.screens.composition.apiAnswersFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlin.uuid.Uuid
import com.melanoxy.noteelus.data.vault.ExitPass
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFolderSource
import com.melanoxy.noteelus.data.vault.SealedImportOutcome
import com.melanoxy.noteelus.data.vault.SealedImportRefusal
import com.melanoxy.noteelus.data.vault.importSealedContainer
import com.melanoxy.noteelus.data.vault.ContainerBorder
import com.melanoxy.noteelus.data.vault.sealedExportEntries
import com.melanoxy.noteelus.data.services.SPACES_MANIFEST_FILE
import com.melanoxy.noteelus.data.services.SpaceContainerZipMeta
import com.melanoxy.noteelus.data.services.SpaceZipEntryMeta
import com.melanoxy.noteelus.data.services.SpacesZipManifest
import com.melanoxy.noteelus.data.services.UniqueFileNames
import com.melanoxy.noteelus.data.services.fileNameFor
import com.melanoxy.noteelus.data.services.zipEntriesOfContainer
import com.melanoxy.noteelus.data.services.zipEntriesOfFolder
import kotlinx.serialization.json.Json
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
    private val applicationScope: CoroutineScope,
    autosaveDebounceMillis: Long = AUTOSAVE_DEBOUNCE_MILLIS, // longer only in tests
    private val appearanceState: AppearanceState = AppearanceState(), // the theme the editor colours with
    // Where a note's own files are kept, as its api answers, which go when it goes for good
    private val fileStorageManager: FileStorageManager? = null,
    // The encrypted containers' keys and seals (docs/design/encrypted-containers.md). None: every
    // container is plain, as in the tests that do not need one
    private val vault: ContainerVault? = null,
    // Nullable so isolated tests without a Space table continue compiling without extra wiring.
    private val spaceDao: SpaceDao? = null,
    // Seeded synchronously from DeviceSettings so Frame 0 already shows the last active Space.
    initialActiveSpaceId: Long? = null,
    private val defaultMediaStorage: () -> NoteMediaStorage = { NoteMediaStorage.LOCAL },
    private val noteVersionHistoryStore: NoteVersionHistoryStore? = null,
) : NoteRepository {

    // Every view of the rows is read again when a container opens or locks
    private val vaultState: Flow<VaultState> = vault?.state ?: flowOf(VaultState())

    private val activeSpaceIdMutableStateFlow = MutableStateFlow<Long?>(initialActiveSpaceId)
    override val activeSpaceIdFlow: StateFlow<Long?> = activeSpaceIdMutableStateFlow.asStateFlow()

    override val spacesFlow: Flow<List<SpaceEntity>> =
        spaceDao?.getAllSpacesFlow() ?: flowOf(emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    override val activeSpaceFlow: Flow<SpaceEntity?> = combine(
        spacesFlow,
        activeSpaceIdFlow,
    ) { spaces, activeId ->
        spaces.firstOrNull { it.id == activeId } ?: spaces.firstOrNull()
    }.distinctUntilChanged()

    private suspend fun resolvedLiveSpaceId(): Long? {
        val dao = spaceDao ?: return null
        val live = dao.liveSpaces()
        if (live.isEmpty()) return null
        val current = activeSpaceIdMutableStateFlow.value
        val valid = current?.takeIf { id -> live.any { it.id == id } } ?: live.first().id
        if (activeSpaceIdMutableStateFlow.value != valid) activeSpaceIdMutableStateFlow.value = valid
        return valid
    }

    override fun getSpaceNoteCountFlow(spaceId: Long): Flow<Int> =
        spaceDao?.liveNoteCountFlow(spaceId) ?: flowOf(0)

    override suspend fun ensureDefaultSpace(defaultName: String, preferredSpaceId: Long?, reopenLastNote: Boolean): SpaceEntity {
        val dao = spaceDao ?: return SpaceEntity(id = 1, name = defaultName, uuid = DEFAULT_SPACE_UUID)
        dao.ensureDefaultSpace(defaultName, Clock.System.now().toEpochMilliseconds())
        val live = dao.liveSpaces()
        val chosen = preferredSpaceId?.let { id -> live.firstOrNull { it.id == id } } ?: live.first()
        activeSpaceIdMutableStateFlow.value = chosen.id
        noteEditorSession.initializeSpaceId(chosen.id)
        if (reopenLastNote) {
            chosen.lastOpenNoteId?.let { noteEditorSession.reopenAtLaunch(it, chosen.id) }
        }
        return chosen
    }

    override suspend fun selectSpace(spaceId: Long, reopenLastNote: Boolean) {
        val dao = spaceDao ?: return
        val target = dao.spaceById(spaceId) ?: return
        val incomingNoteId = target.lastOpenNoteId?.takeIf { noteId ->
            val noteSpace = spaceOfNote(noteId)
            noteSpace == null || noteSpace == spaceId
        }
        noteEditorSession.switchSpace(
            targetSpaceId = spaceId,
            incomingNoteId = incomingNoteId,
            reopenIncoming = reopenLastNote,
        ) { outgoingSpaceId, outgoingNoteId ->
            if (outgoingSpaceId != null) dao.setLastOpenNoteId(outgoingSpaceId, outgoingNoteId)
            activeSpaceIdMutableStateFlow.value = spaceId
        }
        activeSpaceIdMutableStateFlow.value = spaceId
    }

    override suspend fun createSpace(
        name: String,
        accentColor: AccentColor?,
        driveAccountEmail: String?,
        uuid: String,
    ): Long {
        val dao = spaceDao ?: return 1L
        val now = Clock.System.now()
        val id = dao.insertLast(
            SpaceEntity(
                name = name,
                accentColor = accentColor,
                driveAccountEmail = driveAccountEmail,
                uuid = uuid,
                creationInstant = now,
                updatedInstant = now,
            )
        )
        return id
    }

    override suspend fun renameSpace(spaceId: Long, name: String) {
        spaceDao?.renameLocal(spaceId, name, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun setSpaceAccentColor(spaceId: Long, accentColor: AccentColor?) {
        spaceDao?.setAccentColorLocal(spaceId, accentColor, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun setSpaceDriveAccount(spaceId: Long, email: String?) {
        spaceDao?.updateSpaceDriveAccount(spaceId, email, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun reorderSpaces(orderedIds: List<Long>) {
        spaceDao?.reorderSpaces(orderedIds)
    }

    override suspend fun deleteSpace(spaceId: Long): Boolean {
        val dao = spaceDao ?: return false
        val live = dao.liveSpaces()
        val index = live.indexOfFirst { it.id == spaceId }
        if (index < 0 || live.size <= 1) return false
        val neighbor = live.getOrNull(index - 1) ?: live[index + 1]
        noteEditorSession.flush()
        val containers = containerDao.getAllContainersFlow().first()
        val folders = folderDao.getAllFoldersFlow().first()
        val notes = containerDao.liveNotesFlow().first()
        val spaceContainers = containers.filter { it.spaceId == spaceId }
        val spaceContainerIds = spaceContainers.mapTo(HashSet()) { it.id }
        val spaceFolderIds = folders.filter {
            (it.containerId == null && it.spaceId == spaceId) || (it.containerId != null && it.containerId in spaceContainerIds)
        }.mapTo(HashSet()) { it.id }
        val spaceNoteIds = notes.filter {
            it.containerId in spaceContainerIds || it.folderId in spaceFolderIds
        }.mapTo(HashSet()) { it.id }

        spaceContainers.filter { it.isEncrypted }.forEach { container ->
            vault?.lock(container.id)
        }
        val wasActive = activeSpaceIdMutableStateFlow.value == spaceId
        dao.softDeleteSpace(spaceId, Clock.System.now().toEpochMilliseconds())
        if (wasActive) {
            activeSpaceIdMutableStateFlow.value = neighbor.id
        }
        noteEditorSession.spaceDeleted(
            deletedSpaceId = spaceId,
            fallbackSpaceId = if (wasActive) neighbor.id else activeSpaceIdMutableStateFlow.value,
            fallbackNoteId = if (wasActive) neighbor.lastOpenNoteId else null,
            reopenFallback = wasActive,
        ) { noteId -> noteId in spaceNoteIds }
        return true
    }

    override suspend fun openNoteAcrossSpaces(noteId: Long, withItsCaret: Boolean, byLink: Boolean) {
        val targetSpaceId = spaceOfNote(noteId)
        val currentSpaceId = activeSpaceIdMutableStateFlow.value
        if (targetSpaceId != null && targetSpaceId != currentSpaceId) {
            val targetSpace = spaceDao?.spaceById(targetSpaceId)
            if (targetSpace != null) {
                selectSpace(targetSpaceId, reopenLastNote = false)
            }
        }
        noteEditorSession.openNote(noteId, withItsCaret = withItsCaret, byLink = byLink)
    }


    // ---- CONTAINER ----

    override suspend fun createContainer(name: String, color: ContainerColor, uuid: String): Long {
        val spaceId = resolvedLiveSpaceId()
        return containerDao.insertLast(ContainerEntity(name = name, color = color, uuid = uuid, spaceId = spaceId))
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

    override fun getNotesMetadataDirectlyInContainerFlow(containerId: Long): Flow<List<NoteEntity>> =
        combine(noteDao.getNotesMetadataDirectlyInContainerFlow(containerId), vaultState) { metas, _ ->
            headsOf(metas.map { it.toNoteEntity() })
        }

    // A sealed note with its head opened, its text not; those of a locked container left out
    private suspend fun headsOf(notes: List<NoteEntity>): List<NoteEntity> = vault?.headsOf(notes) ?: notes

    // The same, the texts opened too
    private suspend fun fullOf(notes: List<NoteEntity>): List<NoteEntity> = vault?.fullOf(notes) ?: notes

    override fun getContainerNoteCountFlow(containerId: Long): Flow<Int> = containerDao.liveNoteCountFlow(containerId)


    // ---- TREE ----

    // Four queries for the whole tree, each sent again by Room when its table changes. An open
    // encrypted container shows its rows with their heads opened, a locked one nothing under it:
    // the search and the favourites filter, which read this tree, find nothing in it but its name
    override fun getSpacesTreeFlow(): Flow<SpacesTree> =
        buildSpacesTreeFlow(containerDao.liveNotesFlow())

    override fun getSpacesMetadataTreeFlow(): Flow<SpacesTree> =
        buildSpacesTreeFlow(containerDao.liveNoteMetadataFlow().map { metas -> metas.map { it.toNoteEntity() } })

    private fun buildSpacesTreeFlow(notesSource: Flow<List<NoteEntity>>): Flow<SpacesTree> {
        val spacesSource = spaceDao?.getAllSpacesFlow() ?: flowOf(emptyList())
        return combine(
            combine(
                spacesSource,
                activeSpaceIdFlow,
                containerDao.getAllContainersFlow(),
                folderDao.getAllFoldersFlow(),
                notesSource,
            ) { spaces, activeId, containers, folders, notes ->
                arrayOf<Any?>(spaces, activeId, containers, folders, notes)
            },
            explorerOrderDao.sortModeFlow().map { it ?: SortMode.Manual }.distinctUntilChanged(),
            vaultState,
        ) { raw, sortMode, state ->
            @Suppress("UNCHECKED_CAST")
            val spaces = raw[0] as List<SpaceEntity>
            val activeId = raw[1] as Long?
            @Suppress("UNCHECKED_CAST")
            val containers = raw[2] as List<ContainerEntity>
            @Suppress("UNCHECKED_CAST")
            val folders = raw[3] as List<FolderEntity>
            @Suppress("UNCHECKED_CAST")
            val notes = raw[4] as List<NoteEntity>
            val (openFolders, openNotes) = vault?.treeRows(containers, folders, notes) ?: (folders to notes)
            if (spaces.isEmpty()) {
                SpacesTree(emptyList(), activeSpaceId = null)
            } else {
                spacesTreeOf(spaces, containers, openFolders, openNotes, sortMode, state.open, activeId)
            }
        }
    }

    override fun getNotesTreeFlow(): Flow<NotesTree> =
        if (spaceDao == null) {
            combine(
                containerDao.getAllContainersFlow(),
                folderDao.getAllFoldersFlow(),
                containerDao.liveNotesFlow(),
                explorerOrderDao.sortModeFlow().map { it ?: SortMode.Manual }.distinctUntilChanged(),
                vaultState,
            ) { containers, folders, notes, sortMode, state ->
                val (openFolders, openNotes) = vault?.treeRows(containers, folders, notes) ?: (folders to notes)
                notesTreeOf(containers, openFolders, openNotes, sortMode, state.open)
            }
        } else {
            combine(
                combine(
                    spacesFlow,
                    activeSpaceIdFlow,
                    containerDao.getAllContainersFlow(),
                    folderDao.getAllFoldersFlow(),
                    containerDao.liveNotesFlow(),
                ) { spaces, activeId, containers, folders, notes ->
                    arrayOf<Any?>(spaces, activeId, containers, folders, notes)
                },
                explorerOrderDao.sortModeFlow().map { it ?: SortMode.Manual }.distinctUntilChanged(),
                vaultState,
            ) { raw, sortMode, state ->
                @Suppress("UNCHECKED_CAST")
                val spaces = raw[0] as List<SpaceEntity>
                val activeId = raw[1] as Long?
                @Suppress("UNCHECKED_CAST")
                val containers = raw[2] as List<ContainerEntity>
                @Suppress("UNCHECKED_CAST")
                val folders = raw[3] as List<FolderEntity>
                @Suppress("UNCHECKED_CAST")
                val notes = raw[4] as List<NoteEntity>
                val (openFolders, openNotes) = vault?.treeRows(containers, folders, notes) ?: (folders to notes)
                if (spaces.isNotEmpty()) {
                    spacesTreeOf(spaces, containers, openFolders, openNotes, sortMode, state.open, activeId)
                        .activeBranch()?.tree ?: NotesTree()
                } else {
                    notesTreeOf(containers, openFolders, openNotes, sortMode, state.open)
                }
            }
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
        val effectiveFolder = if (containerId == null && folder.spaceId == null) {
            folder.copy(spaceId = resolvedLiveSpaceId())
        } else {
            folder
        }
        return folderDao.insertLast(effectiveFolder)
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
        val spaces = getSpacesTreeFlow().first().spaces
        val trees = if (spaces.isNotEmpty()) spaces.map { it.tree } else listOf(getNotesTreeFlow().first())
        if (trees.none { t -> t.containers.any { it.container.isEncrypted } }) return
        trees.forEach { tree ->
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

    override suspend fun isKeychainPlace(place: NotePlace): Boolean {
        val container = when (place) {
            is NotePlace.Container -> vault?.containerOf(place)
            is NotePlace.Folder -> vault?.containerOfFolder(place.folderId)
        }
        return container?.isKeychain == true
    }

    // One row that crosses the border goes through it, its questions asked by the explorer before
    private suspend fun acrossOrNull(paste: RowsPaste, copySuffix: String, exits: List<com.melanoxy.noteelus.data.vault.ExitPass>): PasteOutcome? {
        val border = border ?: return null
        return when (val crossing = border.crossingOf(paste)) {
            BorderCrossing.None -> null
            is BorderCrossing.Refused -> crossing.outcome
            else -> pasteAcross(paste, copySuffix, exits)
        }
    }

    override suspend fun pasteNote(
        noteId: Long, target: NotePlace, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour?, exits: List<com.melanoxy.noteelus.data.vault.ExitPass>,
    ): PasteOutcome {
        acrossOrNull(RowsPaste(listOf(PastedRow.Note(noteId)), isCut, target, null, beside), copySuffix, exits)?.let { return it }
        if (beside != null) freezeTheOrderOfEncryptedContainers()
        return noteEditorSession.afterSavingTheOpenNote {
            val fromContainer = vault?.containerOfNote(noteId)
            val toContainer = vault?.containerOf(target)
            val from = fromContainer?.uuid
            val to = toContainer?.uuid
            when {
                (fromContainer?.isKeychain == true) != (toContainer?.isKeychain == true) -> PasteOutcome.KeychainBoundary
                !sameSideOf(from, to) -> PasteOutcome.Encrypted
                isCut -> {
                    val previousPlace = if (from != null) explorerOrderDao.liveNote(noteId)?.place else null
                    explorerOrderDao.moveNoteTo(noteId, target, Clock.System.now(), beside).also {
                        if (it == PasteOutcome.Pasted) {
                            noteEditorSession.noteMoved(noteId, target)
                            if (from != null && previousPlace != null && previousPlace != target) {
                                checkNotNull(vault).changed()
                            }
                        }
                    }
                }
                from != null -> checkNotNull(vault).copyNote(noteId, target, copySuffix, Clock.System.now())
                else -> explorerOrderDao.copyNote(noteId, target, copySuffix, Clock.System.now())
            }
        }
    }

    // A folder moved keeps the open note open: the note still names the same folder
    override suspend fun pasteFolder(
        folderId: Long, isCut: Boolean, copySuffix: String, containerId: Long?, beside: ExplorerNeighbour?, exits: List<com.melanoxy.noteelus.data.vault.ExitPass>,
        targetSpaceId: Long?,
    ): PasteOutcome {
        val effectiveSpaceId = if (containerId == null) (targetSpaceId ?: resolvedLiveSpaceId()) else null
        acrossOrNull(RowsPaste(listOf(PastedRow.Folder(folderId)), isCut, null, containerId, beside, effectiveSpaceId), copySuffix, exits)?.let { return it }
        if (beside != null) freezeTheOrderOfEncryptedContainers()
        return noteEditorSession.afterSavingTheOpenNote {
            val fromContainer = vault?.containerOfFolder(folderId)
            val toContainer = containerId?.let { vault?.containerOf(NotePlace.Container(it)) }
            val from = fromContainer?.uuid
            val to = toContainer?.uuid
            when {
                (fromContainer?.isKeychain == true) != (toContainer?.isKeychain == true) -> PasteOutcome.KeychainBoundary
                !sameSideOf(from, to) -> PasteOutcome.Encrypted
                isCut -> explorerOrderDao.moveFolderTo(folderId, containerId, Clock.System.now(), beside, spaceId = effectiveSpaceId)
                from != null -> checkNotNull(vault).copyFolder(folderId, checkNotNull(containerId), copySuffix, Clock.System.now())
                else -> explorerOrderDao.copyFolder(folderId, containerId, copySuffix, Clock.System.now(), spaceId = effectiveSpaceId)
            }
        }
    }

    // An encrypted container is not copied: a copy would need a key, a password and a recovery key
    // of its own (§5)
    override suspend fun pasteContainer(containerId: Long, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour?, targetSpaceId: Long?): PasteOutcome {
        if (beside != null) freezeTheOrderOfEncryptedContainers()
        return noteEditorSession.afterSavingTheOpenNote {
            when {
                isCut && beside != null -> explorerOrderDao.moveContainerBeside(containerId, beside)
                isCut -> if (explorerOrderDao.liveContainer(containerId) == null) PasteOutcome.SourceGone else PasteOutcome.AlreadyThere
                vault?.containerOf(NotePlace.Container(containerId)) != null -> PasteOutcome.Encrypted
                else -> explorerOrderDao.copyContainer(containerId, copySuffix, Clock.System.now(), targetSpaceId = targetSpaceId ?: resolvedLiveSpaceId())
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

    // ---- CROSS-SPACE MOVE / COPY ----

    override suspend fun spaceOfNote(noteId: Long): Long? {
        val note = explorerOrderDao.liveNote(noteId) ?: return null
        val cId = note.containerId ?: note.folderId?.let { explorerOrderDao.liveFolder(it)?.containerId }
        return if (cId != null) {
            explorerOrderDao.liveContainer(cId)?.spaceId
        } else {
            note.folderId?.let { explorerOrderDao.liveFolder(it)?.spaceId }
        }
    }

    private suspend fun spaceOfFolder(folderId: Long): Long? {
        val folder = explorerOrderDao.liveFolder(folderId) ?: return null
        return folder.containerId?.let { explorerOrderDao.liveContainer(it)?.spaceId } ?: folder.spaceId
    }

    private suspend fun firstPlainFolderInSpace(spaceId: Long, createIfMissing: Boolean): Long? {
        val containers = containerDao.getAllContainersFlow().first()
        val folders = folderDao.getAllFoldersFlow().first()
        val encryptedIds = containers.filter { it.isEncrypted }.mapTo(HashSet()) { it.id }
        val spaceContainerIds = containers.filter { it.spaceId == spaceId && !it.isEncrypted }.mapTo(HashSet()) { it.id }
        val existing = folders.firstOrNull { f ->
            f.sealedHead == null && (
                (f.containerId == null && f.spaceId == spaceId) ||
                    (f.containerId != null && f.containerId in spaceContainerIds && f.containerId !in encryptedIds)
                )
        }
        if (existing != null) return existing.id
        if (!createIfMissing) return null
        return folderDao.insertLast(FolderEntity(name = "Notes", spaceId = spaceId))
    }

    override suspend fun defaultNotePlaceInSpace(spaceId: Long, createFolderIfEmpty: Boolean): NotePlace? {
        return firstPlainFolderInSpace(spaceId, createIfMissing = createFolderIfEmpty)?.let { NotePlace.Folder(it) }
    }

    override suspend fun moveNoteToSpace(noteId: Long, targetSpaceId: Long, copySuffix: String, exits: List<ExitPass>): PasteOutcome {
        if (spaceDao?.spaceById(targetSpaceId) == null) return PasteOutcome.TargetGone
        if (spaceOfNote(noteId) == targetSpaceId) return PasteOutcome.AlreadyThere
        val targetFolderId = firstPlainFolderInSpace(targetSpaceId, createIfMissing = true) ?: return PasteOutcome.TargetGone
        return pasteNote(noteId, NotePlace.Folder(targetFolderId), isCut = true, copySuffix = copySuffix, exits = exits)
    }

    override suspend fun copyNoteToSpace(noteId: Long, targetSpaceId: Long, copySuffix: String, exits: List<ExitPass>): PasteOutcome {
        if (spaceDao?.spaceById(targetSpaceId) == null) return PasteOutcome.TargetGone
        val targetFolderId = firstPlainFolderInSpace(targetSpaceId, createIfMissing = true) ?: return PasteOutcome.TargetGone
        val sourceTitle = explorerOrderDao.liveNote(noteId)?.title
        val outcome = pasteNote(noteId, NotePlace.Folder(targetFolderId), isCut = false, copySuffix = copySuffix, exits = exits)
        // If copying into a different Space from a plain folder, restore original title without copySuffix.
        if (outcome == PasteOutcome.Pasted && sourceTitle != null) {
            val expectedCopyTitle = if (sourceTitle.isBlank()) copySuffix else "$sourceTitle $copySuffix"
            val copied = explorerOrderDao.notesOf(targetFolderId).maxByOrNull { it.id }
            if (copied != null && copied.title == expectedCopyTitle) {
                noteDao.rename(copied.id, sourceTitle, Clock.System.now().toEpochMilliseconds())
            }
        }
        return outcome
    }

    override suspend fun moveFolderToSpace(folderId: Long, targetSpaceId: Long, copySuffix: String, exits: List<ExitPass>): PasteOutcome {
        if (spaceDao?.spaceById(targetSpaceId) == null) return PasteOutcome.TargetGone
        if (spaceOfFolder(folderId) == targetSpaceId) return PasteOutcome.AlreadyThere
        val now = Clock.System.now()
        val paste = RowsPaste(listOf(PastedRow.Folder(folderId)), isCut = true, notePlace = null, folderLevel = null, targetSpaceId = targetSpaceId)
        if (crossingOf(paste) != BorderCrossing.None) {
            return pasteAcross(paste, copySuffix, exits)
        }
        return noteEditorSession.afterSavingTheOpenNote {
            explorerOrderDao.moveFolderTo(folderId, containerId = null, now = now, spaceId = targetSpaceId)
        }
    }

    override suspend fun copyFolderToSpace(folderId: Long, targetSpaceId: Long, copySuffix: String, exits: List<ExitPass>): PasteOutcome {
        if (spaceDao?.spaceById(targetSpaceId) == null) return PasteOutcome.TargetGone
        val now = Clock.System.now()
        val paste = RowsPaste(listOf(PastedRow.Folder(folderId)), isCut = false, notePlace = null, folderLevel = null, targetSpaceId = targetSpaceId)
        if (crossingOf(paste) != BorderCrossing.None) {
            return pasteAcross(paste, copySuffix, exits)
        }
        return noteEditorSession.afterSavingTheOpenNote {
            explorerOrderDao.copyFolder(folderId, containerId = null, copySuffix = copySuffix, now = now, spaceId = targetSpaceId)
        }
    }

    override suspend fun moveContainerToSpace(containerId: Long, targetSpaceId: Long): PasteOutcome {
        val dao = spaceDao
        if (dao != null && dao.spaceById(targetSpaceId) == null) return PasteOutcome.TargetGone
        return noteEditorSession.afterSavingTheOpenNote {
            val container = containerDao.getContainerById(containerId).first() ?: return@afterSavingTheOpenNote PasteOutcome.SourceGone
            val sourceAccountKey = container.spaceId?.let { dao?.spaceById(it)?.driveAccountEmail }?.trim()?.lowercase().orEmpty()
            val targetAccountKey = dao?.spaceById(targetSpaceId)?.driveAccountEmail?.trim()?.lowercase().orEmpty()
            if (sourceAccountKey != targetAccountKey && container.isEncrypted && vault != null) {
                if (vault.hasOnlineOnlyFiles(container.uuid) || vault.missingSealedFileUuids(container.uuid).isNotEmpty()) {
                    return@afterSavingTheOpenNote PasteOutcome.FilesNotLocal
                }
            }
            val outcome = explorerOrderDao.moveContainerToSpace(containerId, targetSpaceId, Clock.System.now())
            if (outcome == PasteOutcome.Pasted && sourceAccountKey != targetAccountKey) {
                dao?.clearContainerConflictsForAccount(sourceAccountKey, containerId, container.uuid)
            }
            outcome
        }
    }

    override suspend fun copyContainerToSpace(containerId: Long, targetSpaceId: Long, copySuffix: String): PasteOutcome {
        if (spaceDao?.spaceById(targetSpaceId) == null) return PasteOutcome.TargetGone
        return noteEditorSession.afterSavingTheOpenNote {
            if (vault?.containerOf(NotePlace.Container(containerId)) != null) return@afterSavingTheOpenNote PasteOutcome.Encrypted
            explorerOrderDao.copyContainer(containerId, copySuffix, Clock.System.now(), targetSpaceId)
        }
    }


    // ---- NOTE ----

    override val noteEditorSession = NoteEditorSession(
        noteDao = noteDao,
        folderDao = folderDao,
        scope = applicationScope,
        debounceMillis = autosaveDebounceMillis,
        sortMode = { explorerOrderDao.sortMode() ?: SortMode.Manual },
        defaultFolderInActiveSpace = { spaceId ->
            val targetSpaceId = spaceId ?: resolvedLiveSpaceId()
            if (targetSpaceId == null) null else firstPlainFolderInSpace(targetSpaceId, createIfMissing = false)
        },
        defaultMediaStorage = defaultMediaStorage,
        highlight = { noteContent ->
            val colors = appearanceState.colorsStateFlow.value
            highlightNotee(noteContent, colors, codeThemeOf(colors))
        },
        sealed = vault ?: PlainNotesOnly,
    ).also { vault?.session = it }

    init {
        if (spaceDao != null) {
            applicationScope.launch {
                noteEditorSession.editorStateFlow.map { it.noteId }.distinctUntilChanged().drop(1).collect { noteId ->
                    val currentSpaceId = activeSpaceIdMutableStateFlow.value ?: resolvedLiveSpaceId() ?: return@collect
                    val targetSpaceId = noteId?.let { spaceOfNote(it) } ?: currentSpaceId
                    spaceDao.setLastOpenNoteId(targetSpaceId, noteId)
                }
            }
        }
    }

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

    override fun provideEditorThemeForNote(): CodeTheme {
        return codeThemeOf(appearanceState.colorsStateFlow.value)
    }

    // ---- CRUD ----

    override suspend fun createNewNote(selectedFolderId: Long):Long {
        return noteEditorSession.createNewNote(selectedFolderId)
    }

    override suspend fun createNewNote(place: NotePlace): Long {
        return noteEditorSession.createNewNote(place)
    }

    override suspend fun defaultNotePlaceInActiveSpace(createFolderIfEmpty: Boolean): NotePlace? {
        val spaceId = activeSpaceIdMutableStateFlow.value ?: resolvedLiveSpaceId()
        if (spaceId != null) {
            firstPlainFolderInSpace(spaceId, createIfMissing = false)?.let { return NotePlace.Folder(it) }
            val plainContainer = containerDao.getAllContainersFlow().first()
                .firstOrNull { it.spaceId == spaceId && !it.isEncrypted }
            if (plainContainer != null) return NotePlace.Container(plainContainer.id)
            if (!createFolderIfEmpty) return null
            val createdFolderId = firstPlainFolderInSpace(spaceId, createIfMissing = true) ?: return null
            return NotePlace.Folder(createdFolderId)
        }
        val containers = containerDao.getAllContainersFlow().first()
        val encryptedIds = containers.filter { it.isEncrypted }.mapTo(HashSet()) { it.id }
        val plainFolder = folderDao.getAllFoldersFlow().first()
            .firstOrNull { it.sealedHead == null && (it.containerId == null || it.containerId !in encryptedIds) }
        if (plainFolder != null) return NotePlace.Folder(plainFolder.id)
        val plainContainer = containers.firstOrNull { !it.isEncrypted }
        if (plainContainer != null) return NotePlace.Container(plainContainer.id)
        if (!createFolderIfEmpty) return null
        return NotePlace.Folder(folderDao.insertLast(FolderEntity(name = "Notes", spaceId = null)))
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
        val spaceId = resolvedLiveSpaceId()
        return folders.map { vault.importSealedContainer(it, spaceId) }
    }

    // Straight to the table: it opens nothing, so the open note and its save are not concerned.
    // Sealed in an encrypted container
    override suspend fun createNote(
        place: NotePlace,
        title: String,
        content: String,
        uuid: String,
        isFavorite: Boolean,
        updatedInstant: Instant,
    ): Long {
        val note = NoteEntity(
            folderId = place.folderId,
            containerId = place.containerId,
            title = title,
            content = content,
            uuid = uuid,
            isFavorite = isFavorite,
            updatedInstant = updatedInstant,
            mediaStorage = defaultMediaStorage().wireValue,
        )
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

    override suspend fun setNoteMediaStorage(noteId: Long, mode: NoteMediaStorage) {
        val vault = vault
        if (vault != null && vault.containerOfNote(noteId) != null) {
            noteEditorSession.afterSavingTheOpenNote { vault.setNoteMediaStorage(noteId, mode) }
        } else {
            noteDao.setMediaStorage(noteId, mode.wireValue)
        }
    }

    override suspend fun setNoteIcon(noteId: Long, icon: String?, iconColor: String?) {
        val vault = vault
        if (vault != null && vault.containerOfNote(noteId) != null) {
            noteEditorSession.afterSavingTheOpenNote { vault.setNoteIcon(noteId, icon, iconColor) }
        } else {
            noteDao.setIcon(noteId, icon, iconColor)
        }
    }

    override suspend fun restoreNoteSnapshot(
        noteId: Long,
        title: String,
        content: String,
        beforeApply: suspend (NoteEntity) -> Unit,
    ): Boolean {
        if (vault != null && vault.containerOfNote(noteId) != null) return false
        return noteEditorSession.holdForDrive {
            val current = noteDao.getNoteById(noteId).first() ?: return@holdForDrive false
            if (current.deletedAt != null || current.sealedHead != null) return@holdForDrive false
            if (current.title == title && current.content == content) return@holdForDrive true
            beforeApply(current)
            if (noteEditorSession.openNoteId == noteId && content != current.content) {
                if (!noteEditorSession.replaceOpenText(noteId, current.content, content)) return@holdForDrive false
            }
            val nowMs = Clock.System.now().toEpochMilliseconds()
            if (content != current.content) {
                noteDao.updateContentNote(noteId, content, nowMs)
            }
            if (title != current.title) {
                noteDao.rename(noteId, title, nowMs)
            }
            true
        }
    }

    override suspend fun appendOrPrependNoteContent(
        noteId: Long,
        markdownSnippet: String,
        prepend: Boolean,
    ): Boolean {
        val snippet = markdownSnippet.trim('\n', '\r')
        if (snippet.isEmpty()) return false
        return transformNoteContent(noteId) { current ->
            if (current.isBlank()) {
                snippet
            } else if (prepend) {
                val sep = if (snippet.endsWith("\n")) "\n" else "\n\n"
                snippet + sep + current.trimStart('\n', '\r')
            } else {
                val sep = if (current.endsWith("\n\n")) "" else if (current.endsWith("\n")) "\n" else "\n\n"
                current + sep + snippet
            }
        }
    }

    override suspend fun transformNoteContent(
        noteId: Long,
        transform: (currentContent: String) -> String?,
    ): Boolean {
        return noteEditorSession.holdForDrive {
            val raw = noteDao.getNoteById(noteId).first() ?: return@holdForDrive false
            if (raw.deletedAt != null) return@holdForDrive false
            val sealedContainer = vault?.containerOfNote(noteId)
            if (sealedContainer != null && !vault.isOpen(sealedContainer.uuid)) {
                throw ContainerLockedException()
            }
            val currentContent = if (noteEditorSession.openNoteId == noteId) {
                noteEditorSession.editorStateFlow.value.textFieldValue.text
            } else if (sealedContainer != null) {
                val opened = vault.opening(raw)
                (opened as? NoteOpening.Opened)?.note?.content ?: return@holdForDrive false
            } else {
                raw.content
            }
            val updated = transform(currentContent) ?: return@holdForDrive false
            if (updated == currentContent) return@holdForDrive true
            if (noteEditorSession.openNoteId == noteId) {
                return@holdForDrive noteEditorSession.replaceOpenText(noteId, currentContent, updated)
            }
            val nowMs = Clock.System.now().toEpochMilliseconds()
            if (sealedContainer != null) {
                vault.writeText(noteId, updated, nowMs)
            } else {
                noteDao.updateContentNote(noteId, updated, nowMs)
            }
            true
        }
    }

    override suspend fun deleteNote(noteId: Long) {
        noteEditorSession.deleteNote(noteId)
    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>> {
        return combine(noteDao.getNotesAssociatedWithAFolderFlow(folderId), vaultState) { notes, _ -> headsOf(notes) }
    }

    override fun getNotesMetadataAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>> {
        return combine(noteDao.getNotesMetadataAssociatedWithAFolderFlow(folderId), vaultState) { metas, _ ->
            headsOf(metas.map { it.toNoteEntity() })
        }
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

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun hasDeletedEmptyParentsFlow(): Flow<Boolean> {
        val vault = vault ?: return trashDao.hasDeletedParentsFlow()
        return combine(vault.encryptedContainersFlow(), vaultState) { containers, state ->
            containers.filter { it.uuid !in state.open }.map { it.id }
        }.distinctUntilChanged().flatMapLatest { kept ->
            if (kept.isEmpty()) trashDao.hasDeletedParentsFlow()
            else trashDao.hasDeletedParentsLeavingFlow(kept)
        }
    }

    override suspend fun restoreNote(noteId: Long): Boolean {
        return trashDao.restore(noteId, Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun deleteNoteForever(noteId: Long) {
        val kept = vault?.let { v -> v.encryptedContainers().filter { !v.isOpen(it.uuid) }.map { it.id } }.orEmpty()
        val cleanup = trashDao.trashedNoteCleanup(noteId)
        val gone = listOfNotNull(trashDao.trashedNoteId(noteId))
        val unlockedTrashedEnc = vault?.encryptedContainers()?.filter { it.deletedAt != null && vault.isOpen(it.uuid) }.orEmpty()
        trashDao.deleteForever(noteId, kept)
        deleteOwnFiles(gone)
        cleanup?.let { cleanDeletedNotesArtifacts(listOf(it)) }
        cleanupDeletedEncryptedContainers(unlockedTrashedEnc)
    }

    // « Vider la corbeille » leaves the notes of locked containers, whose line says only that
    override suspend fun emptyTrash() {
        val kept = vault?.let { v -> v.encryptedContainers().filter { !v.isOpen(it.uuid) }.map { it.id } }.orEmpty()
        val gone = if (kept.isEmpty()) trashDao.allTrashedNoteIds() else trashDao.trashedNoteIdsLeaving(kept)
        val cleanups = if (kept.isEmpty()) trashDao.allTrashedNotesCleanup() else trashDao.trashedNotesCleanupLeaving(kept)
        val unlockedTrashedEnc = vault?.encryptedContainers()?.filter { it.deletedAt != null && vault.isOpen(it.uuid) }.orEmpty()
        trashDao.emptyLeaving(kept)
        deleteOwnFiles(gone)
        cleanDeletedNotesArtifacts(cleanups)
        cleanupDeletedEncryptedContainers(unlockedTrashedEnc)
    }

    override suspend fun emptyTrashDeletedBefore(cutoff: Instant) {
        val kept = vault?.let { v -> v.encryptedContainers().filter { !v.isOpen(it.uuid) }.map { it.id } }.orEmpty()
        val cutoffMillis = cutoff.toEpochMilliseconds()
        val gone = if (kept.isEmpty()) trashDao.trashedNoteIdsBefore(cutoffMillis) else trashDao.trashedNoteIdsBeforeLeaving(cutoffMillis, kept)
        val cleanups = if (kept.isEmpty()) trashDao.trashedNotesCleanupBefore(cutoffMillis) else trashDao.trashedNotesCleanupBeforeLeaving(cutoffMillis, kept)
        val unlockedTrashedEnc = vault?.encryptedContainers()?.filter { it.deletedAt != null && vault.isOpen(it.uuid) }.orEmpty()
        trashDao.emptyDeletedBefore(cutoffMillis, kept)
        deleteOwnFiles(gone)
        cleanDeletedNotesArtifacts(cleanups)
        cleanupDeletedEncryptedContainers(unlockedTrashedEnc)
    }

    private suspend fun cleanDeletedNotesArtifacts(deleted: List<TrashedNoteCleanup>) {
        for (row in deleted) {
            runCatching { noteVersionHistoryStore?.deleteForNote(row.uuid) }
            runCatching { noteVersionHistoryStore?.clearExternalConflictsForNote(row.uuid) }
        }
        val storage = fileStorageManager ?: return
        val candidatePlain = deleted.filter { it.isPlain }.flatMapTo(HashSet()) { attachmentNamesOf(it.content) }
        if (candidatePlain.isEmpty()) return
        val openEditorNames = mutableSetOf<String>()
        noteEditorSession.editorStateFlow.value.let { open ->
            openEditorNames += attachmentNamesOf(open.textFieldValue.text)
            open.undoHistory.undoSteps.forEach { openEditorNames += attachmentNamesOf(it.text) }
            open.undoHistory.redoSteps.forEach { openEditorNames += attachmentNamesOf(it.text) }
        }
        val unreferenced = candidatePlain.filter { name ->
            name !in openEditorNames && !trashDao.isPlainAttachmentReferenced(name)
        }
        if (unreferenced.isEmpty()) return
        val borderKept = vault?.plainFilesTheBorderKeeps(unreferenced).orEmpty()
        val orphans = unreferenced - borderKept
        if (orphans.isNotEmpty()) {
            runCatching { storage.markFilesGone(orphans) }
        }
    }

    private suspend fun cleanupDeletedEncryptedContainers(candidates: List<ContainerEntity>) {
        val v = vault ?: return
        for (container in candidates) {
            if (v.dao.container(container.id) == null) {
                runCatching { v.lock(container.id) }
                runCatching { v.disableSystemUnlock(container.uuid) }
                runCatching { v.forgetSealedFiles(container.uuid) }
            }
        }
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
    // backup folder in clear. Its folder is « <nom> (chiffré) », never the name of a plain one's.
    // When 2+ Spaces exist, writes `.noteelus-spaces.json` + one folder per Space (`<Space>/...`).
    override suspend fun exportAllEntries(untitled: String): List<ZipEntry> {
        noteEditorSession.flush()
        val spacesTree = getSpacesTreeFlow().first()
        if (spacesTree.spaces.size <= 1) {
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

        val at = Clock.System.now()
        val spaceNames = UniqueFileNames(untitled, "zip")
        val knownSpaceIds = spacesTree.spaces.mapTo(HashSet()) { it.space.id }
        val fallbackSpaceId = spacesTree.spaces.first().space.id
        val allEncrypted = vault?.encryptedContainers()?.filter { it.deletedAt == null }?.sortedBy { it.id }.orEmpty()
        val readmes = allEncrypted.associate { it.name to getString(Res.string.sealed_export_readme, it.name) }
        val rawSealedFolderNames = allEncrypted.associate { it.id to getString(Res.string.sealed_export_folder, it.name) }

        val plainEntries = mutableListOf<ZipEntry>()
        val spaceMetas = mutableListOf<SpaceZipEntryMeta>()
        val sealedPathByContainerId = mutableMapOf<Long, String>()

        for ((index, branch) in spacesTree.spaces.withIndex()) {
            val space = branch.space
            val spaceDir = spaceNames.next(space.name)
            val itemNames = UniqueFileNames(untitled, "zip")
            val containerMetas = mutableListOf<SpaceContainerZipMeta>()
            var spaceHasEntries = false

            for (cBranch in branch.tree.containers.filter { !it.container.isEncrypted }.sortedBy { it.container.id }) {
                val cDir = itemNames.next(cBranch.container.name)
                plainEntries += zipEntriesOfContainer("$spaceDir/$cDir", cBranch, untitled)
                containerMetas += SpaceContainerZipMeta(
                    folder = cDir,
                    name = cBranch.container.name,
                    color = cBranch.container.color.name,
                )
                spaceHasEntries = true
            }
            for (fBranch in branch.tree.folders.sortedBy { it.folder.id }) {
                val fDir = itemNames.next(fBranch.folder.name)
                val entries = zipEntriesOfFolder("$spaceDir/$fDir", fBranch.notes, untitled)
                    .ifEmpty { listOf(ZipEntry("$spaceDir/$fDir/", ByteArray(0), fBranch.folder.updatedInstant)) }
                plainEntries += entries
                spaceHasEntries = true
            }
            for (enc in allEncrypted.filter { (it.spaceId?.takeIf { id -> id in knownSpaceIds } ?: fallbackSpaceId) == space.id }) {
                val encDir = itemNames.next(rawSealedFolderNames[enc.id] ?: enc.name)
                sealedPathByContainerId[enc.id] = "$spaceDir/$encDir"
                spaceHasEntries = true
            }
            if (!spaceHasEntries) {
                plainEntries += ZipEntry("$spaceDir/", ByteArray(0), space.updatedInstant)
            }
            spaceMetas += SpaceZipEntryMeta(
                folder = spaceDir,
                uuid = space.uuid,
                name = space.name,
                accentColor = space.accentColor?.name,
                position = index,
                containers = containerMetas,
            )
        }

        val fallbackByName = allEncrypted.associate { it.name to (rawSealedFolderNames[it.id] ?: it.name) }
        val sealedEntries = vault?.sealedExportEntries(
            folderName = { name -> fileNameFor(fallbackByName[name] ?: name, untitled, "zip") },
            readmeName = getString(Res.string.sealed_export_readme_name),
            readme = { name -> readmes[name].orEmpty() },
            at = at,
            folderPath = { container ->
                sealedPathByContainerId[container.id]
                    ?: "${spaceMetas.first().folder}/${fileNameFor(rawSealedFolderNames[container.id] ?: container.name, untitled, "zip")}"
            },
        ).orEmpty()

        val manifestBytes = Json.encodeToString(SpacesZipManifest.serializer(), SpacesZipManifest(spaces = spaceMetas)).encodeToByteArray()
        return listOf(ZipEntry(SPACES_MANIFEST_FILE, manifestBytes, at)) + plainEntries + sealedEntries
    }

    override suspend fun importMultiSpaceZip(
        manifest: SpacesZipManifest,
        notesWithPaths: List<Triple<String, String, String>>,
        sealedFolders: List<SealedFolderSource>,
    ): MultiSpaceImportResult {
        val sDao = spaceDao ?: return MultiSpaceImportResult(0, 0, emptyList())
        val now = Clock.System.now()
        val spaceIdByFolder = linkedMapOf<String, Long>()
        val containerIdBySpaceAndFolder = linkedMapOf<String, MutableMap<String, Long>>()

        val notesCount = noteEditorSession.afterSavingTheOpenNote {
            val liveContainersBySpace = mutableMapOf<Long, MutableList<ContainerEntity>>()
            suspend fun containersIn(spaceId: Long): MutableList<ContainerEntity> =
                liveContainersBySpace.getOrPut(spaceId) {
                    containerDao.getAllContainersFlow().first()
                        .filter { it.spaceId == spaceId && !it.isEncrypted }
                        .toMutableList()
                }

            val liveRootFoldersBySpace = mutableMapOf<Long, MutableList<FolderEntity>>()
            suspend fun rootFoldersIn(spaceId: Long): MutableList<FolderEntity> =
                liveRootFoldersBySpace.getOrPut(spaceId) {
                    folderDao.getAllFoldersFlow().first()
                        .filter { it.containerId == null && it.spaceId == spaceId }
                        .toMutableList()
                }

            val liveContainerFoldersById = mutableMapOf<Long, MutableList<FolderEntity>>()
            suspend fun foldersIn(containerId: Long): MutableList<FolderEntity> =
                liveContainerFoldersById.getOrPut(containerId) {
                    folderDao.getAllFoldersFlow().first()
                        .filter { it.containerId == containerId }
                        .toMutableList()
                }

            for (meta in manifest.spaces.sortedBy { it.position }) {
                val existing = sDao.spaceByUuid(meta.uuid)
                val spaceId = if (existing != null) {
                    if (existing.deletedAt != null) sDao.restoreSpaceRow(existing.id, now.toEpochMilliseconds())
                    existing.id
                } else {
                    val accent = AccentColor.entries.firstOrNull { it.name.equals(meta.accentColor, ignoreCase = true) }
                    createSpace(name = meta.name, accentColor = accent, driveAccountEmail = null, uuid = meta.uuid)
                }
                spaceIdByFolder[meta.folder] = spaceId
                val containers = containersIn(spaceId)
                val mapForSpace = containerIdBySpaceAndFolder.getOrPut(meta.folder) { mutableMapOf() }
                for (cMeta in meta.containers) {
                    val matched = containers.firstOrNull { it.name == cMeta.name }
                    val containerId = matched?.id ?: run {
                        val color = containerColorOf(cMeta.color)
                        val entity = ContainerEntity(
                            name = cMeta.name,
                            color = color,
                            spaceId = spaceId,
                            creationInstant = now,
                            updatedInstant = now,
                        )
                        val insertedId = containerDao.insertLast(entity)
                        containers += entity.copy(id = insertedId)
                        insertedId
                    }
                    mapForSpace[cMeta.folder] = containerId
                }
            }

            val fallbackSpaceId = resolvedLiveSpaceId()
                ?: spaceIdByFolder.values.firstOrNull()
                ?: ensureDefaultSpace("Personal").id

            suspend fun getOrCreateRootFolder(spaceId: Long, name: String): Long {
                val list = rootFoldersIn(spaceId)
                list.firstOrNull { it.name == name }?.let { return it.id }
                val entity = FolderEntity(name = name, spaceId = spaceId, creationInstant = now, updatedInstant = now)
                val id = folderDao.insertLast(entity)
                list += entity.copy(id = id)
                return id
            }

            suspend fun getOrCreateContainer(spaceId: Long, spaceFolder: String, folderKey: String): Long {
                val cached = containerIdBySpaceAndFolder[spaceFolder]?.get(folderKey)
                if (cached != null) return cached
                val list = containersIn(spaceId)
                list.firstOrNull { it.name == folderKey }?.let {
                    containerIdBySpaceAndFolder.getOrPut(spaceFolder) { mutableMapOf() }[folderKey] = it.id
                    return it.id
                }
                val entity = ContainerEntity(name = folderKey, spaceId = spaceId, creationInstant = now, updatedInstant = now)
                val id = containerDao.insertLast(entity)
                list += entity.copy(id = id)
                containerIdBySpaceAndFolder.getOrPut(spaceFolder) { mutableMapOf() }[folderKey] = id
                return id
            }

            suspend fun getOrCreateContainerFolder(containerId: Long, name: String): Long {
                val list = foldersIn(containerId)
                list.firstOrNull { it.name == name }?.let { return it.id }
                val entity = FolderEntity(name = name, containerId = containerId, creationInstant = now, updatedInstant = now)
                val id = folderDao.insertLast(entity)
                list += entity.copy(id = id)
                return id
            }

            var count = 0
            for ((rawPath, title, text) in notesWithPaths) {
                val segments = rawPath.split('/').filter { it.isNotEmpty() }
                val first = segments.firstOrNull()
                val hasSpacePrefix = first != null && first in spaceIdByFolder
                val spaceFolder = if (hasSpacePrefix) first!! else ""
                val spaceId = if (hasSpacePrefix) spaceIdByFolder.getValue(spaceFolder) else fallbackSpaceId
                val rel = if (hasSpacePrefix) segments.drop(1) else segments

                val place: NotePlace = when {
                    rel.size <= 1 -> NotePlace.Folder(getOrCreateRootFolder(spaceId, "Notes"))
                    rel.size == 2 -> {
                        val cId = containerIdBySpaceAndFolder[spaceFolder]?.get(rel[0])
                        if (cId != null) NotePlace.Container(cId)
                        else NotePlace.Folder(getOrCreateRootFolder(spaceId, rel[0]))
                    }
                    else -> {
                        val cId = getOrCreateContainer(spaceId, spaceFolder, rel[0])
                        NotePlace.Folder(getOrCreateContainerFolder(cId, rel[1]))
                    }
                }

                noteDao.insertLast(
                    NoteEntity(
                        folderId = place.folderId,
                        containerId = place.containerId,
                        title = title,
                        content = text,
                        creationInstant = now,
                        updatedInstant = now,
                    )
                )
                count++
            }
            count
        }

        val sealedOutcomes = sealedFolders.map { folder ->
            val topDir = folder.zipDirPath.substringBefore('/', "")
            val targetSpaceId = spaceIdByFolder[topDir] ?: resolvedLiveSpaceId()
            vault?.importSealedContainer(folder, targetSpaceId)
                ?: SealedImportOutcome.Refused(folder.displayName, SealedImportRefusal.Unavailable)
        }

        return MultiSpaceImportResult(
            spacesCount = spaceIdByFolder.size,
            notesCount = notesCount,
            sealedOutcomes = sealedOutcomes,
        )
    }
}
