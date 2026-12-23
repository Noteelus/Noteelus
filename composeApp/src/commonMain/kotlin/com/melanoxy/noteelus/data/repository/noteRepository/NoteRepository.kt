package com.melanoxy.noteelus.data.repository.noteRepository

import kotlin.uuid.Uuid
import kotlin.time.Clock
import kotlin.time.Instant
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.ExplorerNeighbour
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.services.SpacesZipManifest
import com.melanoxy.noteelus.data.services.ZipEntry
import com.melanoxy.noteelus.data.vault.ExitPass
import com.melanoxy.noteelus.data.vault.SealedFolderSource
import com.melanoxy.noteelus.data.vault.SealedImportOutcome
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

interface NoteRepository {

    // ---- SPACES (top level above containers, docs/design/spaces.md) ----
    val spacesFlow: Flow<List<SpaceEntity>> get() = flowOf(emptyList())
    val activeSpaceIdFlow: StateFlow<Long?> get() = MutableStateFlow(null)
    val activeSpaceFlow: Flow<SpaceEntity?> get() = flowOf(null)
    fun getSpacesTreeFlow(): Flow<SpacesTree> =
        getNotesTreeFlow().map { SpacesTree(listOf(SpaceBranch(SpaceEntity(id = 1, name = "Personal", uuid = DEFAULT_SPACE_UUID), it)), 1L) }
    fun getSpacesMetadataTreeFlow(): Flow<SpacesTree> = getSpacesTreeFlow()
    fun getSpaceNoteCountFlow(spaceId: Long): Flow<Int> = flowOf(0)
    suspend fun ensureDefaultSpace(defaultName: String, preferredSpaceId: Long? = null, reopenLastNote: Boolean = false): SpaceEntity =
        SpaceEntity(id = 1, name = defaultName, uuid = DEFAULT_SPACE_UUID)
    suspend fun selectSpace(spaceId: Long, reopenLastNote: Boolean = true) = Unit
    suspend fun createSpace(
        name: String,
        accentColor: AccentColor? = null,
        driveAccountEmail: String? = null,
        uuid: String = Uuid.random().toString(),
    ): Long = 1L
    suspend fun renameSpace(spaceId: Long, name: String) = Unit
    suspend fun setSpaceAccentColor(spaceId: Long, accentColor: AccentColor?) = Unit
    suspend fun setSpaceDriveAccount(spaceId: Long, email: String?) = Unit
    suspend fun reorderSpaces(orderedIds: List<Long>) = Unit
    suspend fun deleteSpace(spaceId: Long): Boolean = false
    suspend fun spaceOfNote(noteId: Long): Long? = null
    suspend fun openNoteAcrossSpaces(noteId: Long, withItsCaret: Boolean = false, byLink: Boolean = false) {
        noteEditorSession.openNote(noteId, withItsCaret, byLink)
    }
    suspend fun moveNoteToSpace(
        noteId: Long,
        targetSpaceId: Long,
        copySuffix: String = "(copie)",
        exits: List<ExitPass> = emptyList(),
    ): PasteOutcome = PasteOutcome.SourceGone
    suspend fun copyNoteToSpace(
        noteId: Long,
        targetSpaceId: Long,
        copySuffix: String = "(copie)",
        exits: List<ExitPass> = emptyList(),
    ): PasteOutcome = PasteOutcome.SourceGone
    suspend fun moveFolderToSpace(
        folderId: Long,
        targetSpaceId: Long,
        copySuffix: String = "(copie)",
        exits: List<ExitPass> = emptyList(),
    ): PasteOutcome = PasteOutcome.SourceGone
    suspend fun copyFolderToSpace(
        folderId: Long,
        targetSpaceId: Long,
        copySuffix: String = "(copie)",
        exits: List<ExitPass> = emptyList(),
    ): PasteOutcome = PasteOutcome.SourceGone
    suspend fun moveContainerToSpace(containerId: Long, targetSpaceId: Long): PasteOutcome = PasteOutcome.SourceGone
    suspend fun copyContainerToSpace(containerId: Long, targetSpaceId: Long, copySuffix: String = "(copie)"): PasteOutcome = PasteOutcome.SourceGone

    // ---- CONTAINER ----
    // A container holds folders, and notes directly; it never holds another container
    suspend fun createContainer(name: String, color: ContainerColor = ContainerColor.Grey, uuid: String = Uuid.random().toString()): Long // last among them
    suspend fun renameContainer(containerId: Long, name: String)
    suspend fun setContainerColor(containerId: Long, color: ContainerColor)
    // Its notes to the Corbeille, each remembering its folder or the container, its folders with them
    suspend fun deleteContainer(containerId: Long)
    fun getAllContainersFlow(): Flow<List<ContainerEntity>>
    fun getContainerById(containerId: Long): Flow<ContainerEntity?>
    fun getNotesDirectlyInContainerFlow(containerId: Long): Flow<List<NoteEntity>>
    fun getNotesMetadataDirectlyInContainerFlow(containerId: Long): Flow<List<NoteEntity>> =
        getNotesDirectlyInContainerFlow(containerId)
    // What its deletion sends to the Corbeille, for the question asked first
    fun getContainerNoteCountFlow(containerId: Long): Flow<Int>
    // ---- TREE ----
    // Every live container, folder and note, each level in the order of the sort, again at each change
    fun getNotesTreeFlow(): Flow<NotesTree>

    // ---- FOLDER ----
    suspend fun createFolder(folder: FolderEntity): Long // in folder.containerId, or at the root
    suspend fun renameFolder(folderId: Long, name: String)
    suspend fun deleteFolder(folderId: Long)
    fun getAllFoldersFlow(): Flow<List<FolderEntity>> // of every level
    fun getFolderById(folderId: Long): Flow<FolderEntity?>
    // ---- ORDER ----
    // Monter and Descendre, among the rows of its level. false at the top, at the bottom, or for a
    // row deleted meanwhile
    suspend fun moveContainer(containerId: Long, direction: MoveDirection): Boolean
    suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean
    suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean
    // ---- COLLER ----
    // Each in one transaction. A copy is named « <nom> <copySuffix> » and goes last at its target;
    // a cut item moves there. A note goes into a folder or directly into a container, a folder
    // into a container or to the root (containerId null). A cut container stays where it is,
    // since containers do not go into containers. A drag of the explorer cuts and pastes in one
    // go: with a neighbour, the cut item goes beside it instead of last, a container too
    // exits: the passwords typed for this action at the exit of encrypted containers (the owner's
    // decision of 14 November): a row that leaves one without its pass moves nothing (PasswordFirst)
    suspend fun pasteNote(
        noteId: Long, target: NotePlace, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour? = null,
        exits: List<com.melanoxy.noteelus.data.vault.ExitPass> = emptyList(),
    ): PasteOutcome
    suspend fun pasteNote(noteId: Long, folderId: Long, isCut: Boolean, copySuffix: String): PasteOutcome =
        pasteNote(noteId, NotePlace.Folder(folderId), isCut, copySuffix)
    suspend fun pasteFolder(
        folderId: Long, isCut: Boolean, copySuffix: String, containerId: Long? = null, beside: ExplorerNeighbour? = null,
        exits: List<com.melanoxy.noteelus.data.vault.ExitPass> = emptyList(),
        targetSpaceId: Long? = null,
    ): PasteOutcome
    suspend fun pasteContainer(containerId: Long, isCut: Boolean, copySuffix: String, beside: ExplorerNeighbour? = null, targetSpaceId: Long? = null): PasteOutcome
    // The border of the encrypted containers (lot K4): what Coller or a drop of these rows would
    // cross, asked before anything moves, so that the explorer asks a password or a question first
    suspend fun crossingOf(paste: com.melanoxy.noteelus.data.local.domain.model.RowsPaste): com.melanoxy.noteelus.data.local.domain.model.BorderCrossing =
        com.melanoxy.noteelus.data.local.domain.model.BorderCrossing.None
    // Rows of which some cross it: all of them in one transaction, all or nothing
    suspend fun pasteAcross(
        paste: com.melanoxy.noteelus.data.local.domain.model.RowsPaste, copySuffix: String,
        exits: List<com.melanoxy.noteelus.data.vault.ExitPass> = emptyList(),
    ): PasteOutcome = PasteOutcome.Encrypted
    // Whether a place is in an encrypted container: what is exported from it is not encrypted
    suspend fun isEncryptedPlace(place: NotePlace): Boolean = false
    suspend fun isKeychainPlace(place: NotePlace): Boolean = false
    // Dupliquer: a copy of the note beside it, last in its folder or its container, named as a copy
    // pasted there. The open note is saved first, so that its copy has its last keys. The copy's
    // id, null when the note is gone
    suspend fun duplicateNote(noteId: Long, copySuffix: String): Long?
    // ---- NOTE ----
    val noteEditorSession: NoteEditorSession
    fun provideEditorThemeForNote(): CodeTheme
    suspend fun createNewNote(folderId: Long):Long
    suspend fun createNewNote(place: NotePlace): Long
    // Resolves a default writable place (first plain folder, else first plain container, else a
    // newly created "Notes" folder) inside the active Space when no note or folder is selected yet.
    suspend fun defaultNotePlaceInActiveSpace(createFolderIfEmpty: Boolean = true): NotePlace? = null
    suspend fun defaultNotePlaceInSpace(spaceId: Long, createFolderIfEmpty: Boolean = true): NotePlace? = null
    suspend fun importNotes(folderId: Long, notes: List<Pair<String, String>>): Boolean
    suspend fun importNotes(place: NotePlace, notes: List<Pair<String, String>>): Boolean
    // The encrypted containers a zip holds, each back as a locked container (lot K6); one outcome each
    suspend fun importSealedFolders(folders: List<SealedFolderSource>): List<SealedImportOutcome>
    // Imports a global multi-Space ZIP archive carrying .noteelus-spaces.json, restoring Spaces,
    // plain containers, folders, notes, and locked encrypted containers into their Spaces.
    suspend fun importMultiSpaceZip(
        manifest: SpacesZipManifest,
        notesWithPaths: List<Triple<String, String, String>>,
        sealedFolders: List<SealedFolderSource>,
    ): MultiSpaceImportResult = MultiSpaceImportResult(0, 0, emptyList())
    // A note written whole, last at its place, and not opened: the demonstration notes, whose uuids
    // are fixed so that their ::note lines find each other
    suspend fun createNote(
        place: NotePlace,
        title: String,
        content: String,
        uuid: String,
        isFavorite: Boolean = false,
        updatedInstant: Instant = Clock.System.now(),
    ): Long
    suspend fun renameNote(noteId: Long, title: String)
    suspend fun setNoteMediaStorage(noteId: Long, mode: NoteMediaStorage) = Unit
    suspend fun setNoteIcon(noteId: Long, icon: String?, iconColor: String?) = Unit
    suspend fun restoreNoteSnapshot(
        noteId: Long,
        title: String,
        content: String,
        beforeApply: suspend (NoteEntity) -> Unit = {},
    ): Boolean = false
    suspend fun appendOrPrependNoteContent(
        noteId: Long,
        markdownSnippet: String,
        prepend: Boolean = false,
    ): Boolean = false
    suspend fun transformNoteContent(
        noteId: Long,
        transform: (currentContent: String) -> String?,
    ): Boolean = false
    suspend fun deleteNote(noteId: Long)
    fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>>
    fun getNotesMetadataAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>> =
        getNotesAssociatedWithAFolderFlow(folderId)
    fun getNoteById(noteId: Long): Flow<NoteEntity?>
    // The notes of these uuids, those of the Corbeille too, again each time one changes
    fun getNotesByUuidsFlow(uuids: List<String>): Flow<List<NoteEntity>>
    // Of these uuids, those of notes of encrypted containers that are locked
    fun getLockedUuidsFlow(uuids: List<String>): Flow<Set<String>> = kotlinx.coroutines.flow.flowOf(emptySet())
    // These notes with their texts, a sealed one's opened: what a download of a folder writes
    suspend fun withTheirTexts(notes: List<NoteEntity>): List<NoteEntity> = notes
    // ---- FAVORITE ----
    suspend fun setFavorite(noteId: Long, isFavorite: Boolean)
    fun getFavoriteNotesFlow(): Flow<List<NoteEntity>>
    // ---- TRASH ----
    // The Corbeille, newest deletion first. None of these opens a note or changes the open one
    fun getTrashFlow(): Flow<List<TrashedNote>>
    // The encrypted containers that are locked, deleted or not: one line each in the Corbeille
    fun getLockedContainersFlow(): Flow<List<ContainerEntity>> = kotlinx.coroutines.flow.flowOf(emptyList())
    fun hasDeletedEmptyParentsFlow(): Flow<Boolean> = kotlinx.coroutines.flow.flowOf(false)
    // Back where it was, with its folder and its container if they were deleted too. false for a
    // note no longer there
    suspend fun restoreNote(noteId: Long): Boolean
    suspend fun deleteNoteForever(noteId: Long) // a note of the Corbeille only, its row goes
    suspend fun emptyTrashDeletedBefore(cutoff: Instant) // the Corbeille's automatic emptying
    suspend fun emptyTrash() // every note of the Corbeille, then every folder deleted left empty
    // ---- EXPORT ----
    // Tout exporter: every container and folder as a folder of the zip, a container's folders
    // inside its own, one « <titre>.md » per note, the open note's last keys included. For zipOf, saved under exportFileBaseName() and « zip ».
    // untitled names a title with nothing left, as for Télécharger
    suspend fun exportAllEntries(untitled: String): List<ZipEntry>

}

data class MultiSpaceImportResult(
    val spacesCount: Int,
    val notesCount: Int,
    val sealedOutcomes: List<SealedImportOutcome>,
)

/**
 * Live notes in the open note's folder or directly in its container, sorted by [sortModeFlow].
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun NoteRepository.openNoteSiblingsFlow(sortModeFlow: Flow<SortMode>): Flow<List<NoteEntity>> =
    combine(
        noteEditorSession.editorStateFlow.map { it.place }.distinctUntilChanged(),
        sortModeFlow.distinctUntilChanged(),
    ) { place, sortMode -> place to sortMode }
        .flatMapLatest { (place, sortMode) ->
            val notes = when (place) {
                is NotePlace.Folder -> getNotesAssociatedWithAFolderFlow(place.folderId)
                is NotePlace.Container -> getNotesDirectlyInContainerFlow(place.containerId)
                null -> null
            }
            notes?.map { it.inExplorerOrder(sortMode) } ?: flowOf(emptyList())
        }

/**
 * Metadata-only live notes in the open note's folder or directly in its container, sorted by [sortModeFlow].
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun NoteRepository.openNoteSiblingMetasFlow(sortModeFlow: Flow<SortMode>): Flow<List<NoteEntity>> =
    combine(
        noteEditorSession.editorStateFlow.map { it.place }.distinctUntilChanged(),
        sortModeFlow.distinctUntilChanged(),
    ) { place, sortMode -> place to sortMode }
        .flatMapLatest { (place, sortMode) ->
            val notes = when (place) {
                is NotePlace.Folder -> getNotesMetadataAssociatedWithAFolderFlow(place.folderId)
                is NotePlace.Container -> getNotesMetadataDirectlyInContainerFlow(place.containerId)
                null -> null
            }
            notes?.map { it.inExplorerOrder(sortMode) } ?: flowOf(emptyList())
        }
