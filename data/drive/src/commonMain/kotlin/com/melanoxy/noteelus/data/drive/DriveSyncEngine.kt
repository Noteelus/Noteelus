package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.drive.DRIVE_ITEM_KINDS
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ROOT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SPACE
import com.melanoxy.noteelus.core.drive.DRIVE_TRACKED_KINDS
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.FULL_SYNC_RECONCILE_INTERVAL_MS
import com.melanoxy.noteelus.core.drive.NOTE_CONTENT_MD5
import com.melanoxy.noteelus.core.drive.NOTE_ICON
import com.melanoxy.noteelus.core.drive.NOTE_ICON_COLOR
import com.melanoxy.noteelus.core.drive.NOTE_MEDIA_STORAGE
import com.melanoxy.noteelus.core.drive.NOTE_SYNC_ID
import com.melanoxy.noteelus.core.drive.SPACE_COLOR
import com.melanoxy.noteelus.core.drive.SPACE_DEFAULT_COLOR
import com.melanoxy.noteelus.core.drive.SPACE_POSITION
import com.melanoxy.noteelus.core.drive.applyDriveChanges
import com.melanoxy.noteelus.core.drive.changedSinceTheListing
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.core.drive.toDriveFile
import com.melanoxy.noteelus.core.drive.toRemoteEntity
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.data.notes.demo.DEMO_NOTE_UUIDS
import com.melanoxy.noteelus.data.notes.demo.DEMO_PLACE_UUID_SET
import com.melanoxy.noteelus.data.notes.demo.DEMO_SEED_UPDATED_INSTANT_MS
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.dao.SyncedNoteRow
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.ContainerSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveAccountRootEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.entities.drive.FOLDER_SYNC_UNKNOWN_BASE
import com.melanoxy.noteelus.core.database.entities.drive.NOTE_SYNC_UNKNOWN_BASE
import com.melanoxy.noteelus.core.database.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.SpaceSyncEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.syncUuid
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_LOCAL
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_ONLINE_ONLY
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.noteMediaStorageOf
import com.melanoxy.noteelus.core.database.model.containerColorOf
import com.melanoxy.noteelus.core.database.model.containerId
import com.melanoxy.noteelus.core.database.model.folderId
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.core.common.randomUUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

const val DRIVE_ROOT_NAME = "Noteelus"
const val NOTE_FILE_EXTENSION = ".md" // as Tout exporter names them

// A folder in the Corbeille stays a folder on Drive, marked: Drive's own trash would take its
// notes with it. A folder deleted for good goes to Drive's trash, marked gone, so that no device
// takes it for a folder in the Corbeille. A container is marked the same ways
internal const val FOLDER_DELETED = "deleted"
internal const val FOLDER_GONE = "gone"

// A container's colour, by its name: a container is a folder of « Noteelus » marked as one
internal const val CONTAINER_COLOR = "color"
internal const val CONTAINER_KEYCHAIN = "noteelusKeychain"

// When the note was last edited, by the device that sent it: Drive's own time is when it was sent,
// and « keep the most recent » is about the edits
internal const val NOTE_EDITED_AT = "editedAt"

// Time window (30 minutes) within which an external Drive overwrite is always treated as competing
// with recent user edits even if the local note already synced cleanly to Drive.
internal const val EXTERNAL_EDIT_RECENT_WINDOW_MS = 30L * 60 * 1000

private val EXTERNAL_GUARD_URL_REGEX = Regex("https?://[^\\s\\])>\"']+")

internal fun nextNoteSyncId(remote: DriveFile?): String =
    ((remote?.appProperties?.get(NOTE_SYNC_ID)?.toLongOrNull() ?: 0L) + 1L).toString()

internal fun isExternalContentEdit(remote: DriveFile, downloadedContent: String): Boolean {
    val appMd5 = remote.appProperties[NOTE_CONTENT_MD5] ?: return false
    return !md5Hex(downloadedContent).equals(appMd5, ignoreCase = true)
}

internal fun isRecentlyEditedForExternalGuard(
    localUpdatedMillis: Long,
    remoteModifiedMillis: Long,
    nowMillis: Long,
): Boolean {
    val sinceLocalEdit = nowMillis - localUpdatedMillis
    if (sinceLocalEdit in 0L..EXTERNAL_EDIT_RECENT_WINDOW_MS) return true
    return abs(remoteModifiedMillis - localUpdatedMillis) <= EXTERNAL_EDIT_RECENT_WINDOW_MS
}

internal fun externalEditLosesContent(localContent: String, remoteContent: String): Boolean {
    if (localContent.isBlank()) return false
    if (remoteContent.isBlank()) return true
    val localTrim = localContent.trim()
    val remoteTrim = remoteContent.trim()
    val droppedChars = localTrim.length - remoteTrim.length
    if (droppedChars >= 20 || (localTrim.isNotEmpty() && droppedChars > 0 && droppedChars * 10 >= localTrim.length)) {
        return true
    }
    val localLines = localContent.lineSequence().count { it.isNotBlank() }
    val remoteLines = remoteContent.lineSequence().count { it.isNotBlank() }
    if (remoteLines < localLines) return true
    val localUrls = EXTERNAL_GUARD_URL_REGEX.findAll(localContent).map { it.value }.toSet()
    if (localUrls.any { url -> url !in remoteContent }) return true
    return false
}

// A note on one side, what sync compares with its sync row
internal data class NoteState(
    val title: String,
    val content: String,
    val folderUuid: String,
    val deleted: Boolean,
    val mediaStorage: String = MEDIA_STORAGE_LOCAL,
    val icon: String? = null,
    val iconColor: String? = null,
)

// containerUuid: the container it is in, null at the Space/Drive root
internal data class FolderState(val name: String, val deleted: Boolean, val containerUuid: String? = null, val spaceUuid: String? = null)

// color: a ContainerColor's name
internal data class ContainerState(val name: String, val color: String, val deleted: Boolean, val spaceUuid: String? = null)

// color: AccentColor.name or SPACE_DEFAULT_COLOR
internal data class SpaceState(val name: String, val color: String, val deleted: Boolean)

fun noteFileName(title: String) = title + NOTE_FILE_EXTENSION

fun noteTitleOf(fileName: String) = fileName.removeSuffix(NOTE_FILE_EXTENSION)

private object Clash

// Each part as the side that changed it left it, both sides' when they agree
private fun <T> mergedPart(base: T, local: T, drive: T): Any? = when {
    local == base -> drive
    drive == base -> local
    local == drive -> local
    else -> Clash
}

private fun <T> keptPart(base: T, local: T, drive: T): T {
    val merged = mergedPart(base, local, drive)
    @Suppress("UNCHECKED_CAST")
    return if (merged === Clash) local else merged as T
}

// Folders hold no text: their changes always go together. A name, container, or Space changed on both
// sides keeps this device's, and a folder renamed or moved on one side stays out of the Corbeille
internal fun mergeFolderStates(base: FolderState, local: FolderState, drive: FolderState): FolderState {
    val trashedHere = !base.deleted && local.deleted && !drive.deleted
    val trashedThere = !base.deleted && drive.deleted && !local.deleted
    fun FolderState.changed() = name != base.name || containerUuid != base.containerUuid || spaceUuid != base.spaceUuid
    val changedAgainst = (trashedHere && drive.changed()) || (trashedThere && local.changed())
    val mergedContainer = keptPart(base.containerUuid, local.containerUuid, drive.containerUuid)
    return FolderState(
        name = keptPart(base.name, local.name, drive.name),
        deleted = keptPart(base.deleted, local.deleted, drive.deleted) && !changedAgainst,
        containerUuid = mergedContainer,
        spaceUuid = if (mergedContainer == null) keptPart(base.spaceUuid, local.spaceUuid, drive.spaceUuid) else null,
    )
}

// The same for a container, its colour and Space as its name
internal fun mergeContainerStates(base: ContainerState, local: ContainerState, drive: ContainerState): ContainerState {
    val trashedHere = !base.deleted && local.deleted && !drive.deleted
    val trashedThere = !base.deleted && drive.deleted && !local.deleted
    fun ContainerState.changed() = name != base.name || color != base.color || spaceUuid != base.spaceUuid
    val changedAgainst = (trashedHere && drive.changed()) || (trashedThere && local.changed())
    return ContainerState(
        name = keptPart(base.name, local.name, drive.name),
        color = keptPart(base.color, local.color, drive.color),
        deleted = keptPart(base.deleted, local.deleted, drive.deleted) && !changedAgainst,
        spaceUuid = keptPart(base.spaceUuid, local.spaceUuid, drive.spaceUuid),
    )
}

internal fun mergeSpaceStates(base: SpaceState, local: SpaceState, drive: SpaceState): SpaceState {
    val trashedHere = !base.deleted && local.deleted && !drive.deleted
    val trashedThere = !base.deleted && drive.deleted && !local.deleted
    fun SpaceState.changed() = name != base.name || color != base.color
    val changedAgainst = (trashedHere && drive.changed()) || (trashedThere && local.changed())
    return SpaceState(
        name = keptPart(base.name, local.name, drive.name),
        color = keptPart(base.color, local.color, drive.color),
        deleted = keptPart(base.deleted, local.deleted, drive.deleted) && !changedAgainst,
    )
}

private fun spaceColorName(color: AccentColor?): String = color?.name ?: SPACE_DEFAULT_COLOR

private fun SpaceEntity.spaceState() = SpaceState(name, spaceColorName(accentColor), deletedAt != null)

private fun SpaceSyncEntity.spaceState() = SpaceState(name, color, deleted)

private fun ContainerEntity.state(spaceUuid: String? = null) = ContainerState(name, color.name, deletedAt != null, spaceUuid)

private fun ContainerSyncEntity.state(defaultSpaceUuid: String? = null) =
    ContainerState(name, color, deleted, if (defaultSpaceUuid != null) spaceUuid ?: defaultSpaceUuid else spaceUuid)

private fun SyncedNoteRow.state() = NoteState(title, content, folderUuid, deletedAt != null, mediaStorage, icon, iconColor)

private fun NoteSyncEntity.state() = NoteState(title, content, folderUuid, deleted, mediaStorage, icon, iconColor)

private val DriveFile.uuid: String? get() = appProperties[DRIVE_UUID]

private val DriveFile.mediaStorage: String
    get() = noteMediaStorageOf(appProperties[NOTE_MEDIA_STORAGE]).wireValue

private val DriveFile.noteIcon: String?
    get() = appProperties[NOTE_ICON]?.takeIf { it.isNotBlank() }

private val DriveFile.noteIconColor: String?
    get() = appProperties[NOTE_ICON_COLOR]?.takeIf { it.isNotBlank() }

private val DriveFile.editedAt: Long
    get() {
        val appEdited = appProperties[NOTE_EDITED_AT]?.toLongOrNull()
        val remoteModified = modifiedTime.toEpochMilliseconds()
        val appMd5 = appProperties[NOTE_CONTENT_MD5]
        if (appEdited != null) {
            // An external client (e.g. Google Drive MCP) cannot update Noteelus's private appProperties:
            // when Drive's md5Checksum no longer matches the last content Noteelus wrote, fall forward to modifiedTime.
            if (appMd5 != null && md5Checksum.isNotEmpty() && !md5Checksum.equals(appMd5, ignoreCase = true)) {
                return maxOf(appEdited, remoteModified)
            }
            return appEdited
        }
        return remoteModified
    }

private val DriveFile.isDeleted get() = trashed || appProperties[FOLDER_DELETED] == "1"

private fun DriveFile.containerState(spaceUuid: String? = null) =
    ContainerState(name, appProperties[CONTAINER_COLOR] ?: ContainerColor.Grey.name, isDeleted, spaceUuid)

private val DriveFile.spaceState
    get() = SpaceState(name, appProperties[SPACE_COLOR] ?: SPACE_DEFAULT_COLOR, isDeleted)

// What sync can see of Drive in one listing: the containers of the « Noteelus » folder, the folders
// in it or in a container, and the notes in a folder or directly in a container, by uuid. A note
// whose synced file sits elsewhere (moved by hand on Drive) is left alone on both sides: from there
// it could only look deleted. A file sync no longer knows, as in an old « Noteelus » folder, counts
// for nothing, so that the note goes to the new one
private class DriveTree(
    rootId: String,
    files: List<DriveFile>,
    noteFileIds: Map<String, String>,
    folderFileIds: Map<String, String>,
    containerFileIds: Map<String, String>,
    // The sealed folders of containers whose encryption this device removed: still sealed on Drive,
    // they are those containers' folders all the same, which the plain pass fills (lot K5)
    unsealing: Map<String, DriveFile> = emptyMap(),
    private val spaceContext: DriveSpaceContext = DriveSpaceContext.Legacy,
) {
    val containers: Map<String, DriveFile>
    val folders: Map<String, DriveFile>
    private val containerUuidOfFile: Map<String, String>
    private val parentUuidOfFile: Map<String, String> // the folders' and the containers'
    val notes: Map<String, DriveFile>
    val elsewhere: Set<String>
    private val validSpaceRoots: Set<String> =
        if (!spaceContext.active) setOf(rootId) else spaceContext.spaceUuidOfFolderId.keys + rootId

    init {
        fun DriveFile.isLive(kind: String) = appProperties[DRIVE_KIND] == kind && appProperties[FOLDER_GONE] != "1"
        containers = files.filter { file ->
            file.isLive(DRIVE_KIND_CONTAINER) && file.parents.any { it in validSpaceRoots }
        }.byUuid(containerFileIds) + unsealing
        containerUuidOfFile = containers.entries.associate { (uuid, file) -> file.id to uuid }
        folders = files
            .filter { file ->
                file.isLive(DRIVE_KIND_FOLDER) && file.parents.any { it in validSpaceRoots || it in containerUuidOfFile }
            }
            .byUuid(folderFileIds)
        parentUuidOfFile = containerUuidOfFile + folders.entries.associate { (uuid, file) -> file.id to uuid }
        val noteFiles = files.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }
        val goneFolderIds = files.filter { it.appProperties[FOLDER_GONE] == "1" }.mapTo(HashSet()) { it.id }
        notes = noteFiles.filter { file -> file.parents.any { it in parentUuidOfFile } }.byUuid(noteFileIds)
        elsewhere = noteFiles.filter {
            it.uuid != null && noteFileIds[it.uuid] == it.id && it.parents.none { p -> p in goneFolderIds }
        }.mapNotNull { it.uuid }.toSet() - notes.keys
    }

    // Its folder's uuid, or its container's for a note directly in one
    fun folderUuidOf(note: DriveFile): String = note.parents.firstNotNullOf { parentUuidOfFile[it] }

    fun hasParent(note: DriveFile): Boolean = note.parents.any { it in parentUuidOfFile }

    fun folderState(folder: DriveFile): FolderState {
        val containerUuid = folder.parents.firstNotNullOfOrNull { containerUuidOfFile[it] }
        val spaceUuid = if (containerUuid == null) spaceContext.remoteSpaceUuidOf(folder) else null
        return FolderState(folder.name, folder.isDeleted, containerUuid, spaceUuid)
    }

    // Two files with one uuid (a copy made on Drive): the one sync knows, otherwise the oldest
    private fun List<DriveFile>.byUuid(knownFileIds: Map<String, String>): Map<String, DriveFile> {
        return filter { it.uuid != null }.groupBy { it.uuid!! }.mapValues { (uuid, same) ->
            same.firstOrNull { it.id == knownFileIds[uuid] }
                ?: same.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })
        }
    }
}

internal data class NotesSyncResult(
    val fullSync: Boolean,
    val remoteItemsChanged: Boolean,
    val remoteMediaChanged: Boolean,
    val hasDeferredCrossAccountCollision: Boolean = false,
)

// One sync, both ways, by uuid. A side changed since the last sync is one that differs from the
// sync row; a note changed on both is set aside as a conflict and written on neither. Every change
// is saved in the sync rows as soon as Drive took it, so a sync cut anywhere picks up where it was
internal class DriveSyncEngine(
    private val drive: DriveClient,
    private val dao: DriveDao,
    private val session: NoteEditorSession,
    private val clock: Clock = Clock.System,
    // The encrypted containers' pass (lot K5); none on a device without them, as in some tests
    private val sealed: SealedDrivePass? = null,
    private val onRemoteMediaStorageChanged: suspend (Set<String>, NoteMediaStorage) -> Unit = { _, _ -> },
    private val versionHistory: NoteVersionHistoryStore? = null,
    private val cacheMutex: Mutex = Mutex(),
) {
    private val rawDao: DriveDao = (dao as? AccountDriveDao)?.raw ?: dao
    private val accountKey: String = (dao as? AccountDriveDao)?.accountKey.orEmpty()
    private val agentPass = DriveAgentPass(drive, dao, rawDao, accountKey, session, clock, versionHistory, cacheMutex)
    private val orderPass = DriveOrderPass(drive, dao, rawDao, accountKey, cacheMutex)

    // The encrypted containers of this device and all they hold, by uuid: the plain pass leaves them
    // out on both sides, so that it never takes one for a container deleted on Drive, never sends
    // its emptied rows as empty notes, and never brings a plain note into it: the sealed pass syncs
    // them. The same for what was encrypted here and is not sealed on Drive yet, deleted for good
    // here since or not: Drive's plain files of before the encryption must not be read as new notes
    private class SealedHere(val containers: Set<String> = emptySet(), val folders: Set<String> = emptySet(), val notes: Set<String> = emptySet()) {
        val places: Set<String> get() = containers + folders
    }

    private var sealedHere = SealedHere()

    private suspend fun currentSealedHere(): SealedHere = SealedHere(
        (dao.encryptedContainerUuids() + dao.oldPlainUuids("container")).toSet(),
        (dao.sealedFolderUuids() + dao.oldPlainUuids("folder")).toSet() + sealed?.crossings?.crossingFolders.orEmpty(),
        (dao.sealedNoteUuids() + dao.oldPlainUuids("note")).toSet() + sealed?.crossings?.crossingNotes.orEmpty(),
    )

    private fun isUntouchedFirstLaunchDemo(local: SyncedNoteRow): Boolean =
        local.uuid in DEMO_NOTE_UUIDS && local.updatedInstant == DEMO_SEED_UPDATED_INSTANT_MS && local.deletedAt == null

    // The files of the listing this pass changed or deleted: the sealed pass, which reads the same
    // listing after it, must not take them as they were (a note deleted for good here, read again
    // under a folder that crossed into an encrypted container, would come back)
    private val touched = mutableSetOf<String>()

    // The files this pass made: not in its listing, on Drive all the same (the sealed pass deletes an
    // old side's file only once the new side's is there)
    private val made = mutableSetOf<String>()

    private class LoadedRemoteItems(
        val rootId: String,
        val files: List<DriveFile>,
        val fullSync: Boolean,
        val remoteItemsChanged: Boolean,
        val remoteMediaChanged: Boolean,
    )

    private var deferredCrossAccountCollision = false

    suspend fun syncOnce(signedInEmail: String? = null): NotesSyncResult {
        session.flush()
        deferredCrossAccountCollision = false
        val previousChangePageToken = dao.accountRoot()?.changePageToken
        val loaded = loadRemoteItems(signedInEmail)
        val rootId = loaded.rootId
        val files = loaded.files
        val remoteSpacesBefore = files.filter {
            it.appProperties[DRIVE_KIND] == DRIVE_KIND_SPACE && it.appProperties[FOLDER_GONE] != "1" && rootId in it.parents
        }
        val spacesMode = rawDao.allSpaces().isNotEmpty() || remoteSpacesBefore.isNotEmpty()
        var createdSpaces = emptySet<String>()
        var remoteSpaceFiles = emptyMap<String, DriveFile>()
        val spaceContext = if (!spacesMode) {
            DriveSpaceContext.Legacy
        } else {
            if (accountKey.isNotEmpty() && rawDao.allSpacesForAccount(accountKey).isEmpty() && remoteSpacesBefore.isEmpty()) {
                val hasLegacyUnderRoot = files.any {
                    it.appProperties[FOLDER_GONE] != "1" &&
                        rootId in it.parents &&
                        it.appProperties[DRIVE_KIND] in setOf(DRIVE_KIND_CONTAINER, DRIVE_KIND_FOLDER, DRIVE_KIND_SEALED_CONTAINER)
                }
                if (hasLegacyUnderRoot) {
                    val nowInstant = clock.now()
                    rawDao.insertSpace(
                        SpaceEntity(
                            name = accountKey.substringBefore('@').ifBlank { "Drive" },
                            driveAccountEmail = accountKey,
                            position = rawDao.nextSpacePosition(),
                            creationInstant = nowInstant,
                            updatedInstant = nowInstant,
                        )
                    )
                }
            }
            val spacePass = syncSpaces(rootId, files)
            createdSpaces = spacePass.created
            remoteSpaceFiles = spacePass.remotes
            spacePass.context
        }
        // A container another device encrypted turns encrypted here, and one whose encryption was
        // removed here or elsewhere plain, before the plain pass looks at anything (§6)
        val unsealing = sealed?.beforePlainPass(rootId, files, spaceContext) ?: emptyMap()
        // What crossed the border on another device is the sealed pass's too, until it takes it
        sealedHere = currentSealedHere()
        touched.clear()
        made.clear()
        val tree = DriveTree(
            rootId,
            files,
            dao.noteSyncRows().associate { it.uuid to it.fileId },
            dao.folderSyncRows().associate { it.uuid to it.fileId },
            dao.containerSyncRows().associate { it.uuid to it.fileId },
            unsealing,
            spaceContext,
        )
        // If Drive already holds notes/folders/containers, untouched demo notes seeded on a brand-new
        // install must yield to Drive (never trigger conflicts or resurrect deleted demo notes).
        val hasRemoteContent = tree.containers.isNotEmpty() ||
            tree.folders.isNotEmpty() ||
            tree.notes.isNotEmpty() ||
            files.any { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_CONTAINER && it.appProperties[FOLDER_GONE] != "1" }
        if (hasRemoteContent) pruneUntouchedFirstLaunchDemo(tree)
        // Remember which plain notes had uncommitted local edits before syncNotes() pushes them,
        // so an INBOX.md `uuid:` update arriving in the same sync still triggers DriveConflict.
        val basesBeforePlainSync = dao.noteSyncRows().associateBy { it.uuid }
        val locallyModifiedNoteUuids = dao.allNotes()
            .filter { local ->
                local.uuid !in sealedHere.notes &&
                    basesBeforePlainSync[local.uuid]?.let { base ->
                        base.revision != NOTE_SYNC_UNKNOWN_BASE && local.state() != base.state()
                    } == true
            }
            .mapTo(HashSet()) { it.uuid }
        // Each level before the one it holds, the deletions for good the other way round
        val createdContainers = syncContainers(rootId, tree, spaceContext)
        val containerFileIds = tree.containers.mapValues { it.value.id } + createdContainers
        val createdFolders = syncFolders(rootId, tree, containerFileIds, spaceContext)
        val deletedOnDrive = syncNotes(tree, tree.folders.mapValues { it.value.id } + createdFolders + containerFileIds)
        val goneFolders = finishFolders(tree, createdFolders.keys, deletedOnDrive)
        val goneContainers = finishContainers(tree, createdContainers.keys, deletedOnDrive, goneFolders)
        val sealedDeletedFolderIds = sealed?.pass(rootId, files.filter { it.id !in touched }, unsealing, made, spaceContext).orEmpty()
        if (spaceContext.active) {
            finishSpaces(createdSpaces, remoteSpaceFiles, tree, goneFolders, goneContainers, files, sealedDeletedFolderIds)
        }
        dao.restoreFoldersOfLiveNotes(now())
        val sealedContainersNow = (dao.encryptedContainerUuids() + dao.oldPlainUuids("container")).toSet()
        val sealedFoldersNow = (dao.sealedFolderUuids() + dao.oldPlainUuids("folder")).toSet() + sealed?.crossings?.waitingFolders.orEmpty()
        val sealedNotesNow = (dao.sealedNoteUuids() + dao.oldPlainUuids("note")).toSet() + sealed?.crossings?.waitingNotes.orEmpty()
        val skipIndexWrite = sealed?.crossings?.let {
            it.waitingNotes.isNotEmpty() || it.waitingFolders.isNotEmpty() || it.takenOut.value.isNotEmpty()
        } == true || sealed?.keptOutOfDrive?.value?.isNotEmpty() == true
        agentPass.sync(
            rootId = rootId,
            files = files,
            spaceContext = spaceContext,
            sealedContainers = sealedContainersNow,
            sealedFolders = sealedFoldersNow,
            sealedNotes = sealedNotesNow,
            locallyModifiedNoteUuids = locallyModifiedNoteUuids,
            skipIndexWrite = skipIndexWrite,
        )
        orderPass.sync(
            rootId = rootId,
            files = files,
            spaceContext = spaceContext,
            keptOutContainers = sealed?.keptOutOfDrive?.value.orEmpty(),
        )
        if (deferredCrossAccountCollision) {
            cacheMutex.withLock { dao.updateChangePageToken(previousChangePageToken) }
        }
        return NotesSyncResult(
            fullSync = loaded.fullSync,
            remoteItemsChanged = loaded.remoteItemsChanged,
            remoteMediaChanged = loaded.remoteMediaChanged,
            hasDeferredCrossAccountCollision = deferredCrossAccountCollision,
        )
    }

    // Whether a row here differs from its sync row and would be sent by the next sync
    suspend fun hasChangesToPush(): Boolean {
        val spacesMode = rawDao.allSpaces().isNotEmpty()
        val allSpacesForAcc = if (spacesMode) rawDao.allSpacesForAccount(accountKey) else emptyList()
        val spaceUuidById = allSpacesForAcc.associate { it.id to it.syncUuid }
        val defaultSpaceUuid = (allSpacesForAcc.firstOrNull { it.deletedAt == null } ?: allSpacesForAcc.firstOrNull())?.syncUuid
        if (spacesMode) {
            val localSpaces = allSpacesForAcc.associateBy { it.syncUuid }
            val spaceBases = rawDao.spaceSyncRows(accountKey).associateBy { it.uuid }
            if (localSpaces.keys != spaceBases.keys || localSpaces.any { (uuid, local) ->
                    local.spaceState() != spaceBases.getValue(uuid).spaceState()
                }) {
                return true
            }
        }

        val sealedContainers = (dao.encryptedContainerUuids() + dao.oldPlainUuids("container")).toSet()
        val sealedFolders = (dao.sealedFolderUuids() + dao.oldPlainUuids("folder")).toSet() + sealed?.crossings?.crossingFolders.orEmpty()
        val sealedNotes = (dao.sealedNoteUuids() + dao.oldPlainUuids("note")).toSet() + sealed?.crossings?.crossingNotes.orEmpty()

        val allContainers = dao.allContainers()
        val containers = allContainers.filter { it.uuid !in sealedContainers }.associateBy { it.uuid }
        val containerBases = dao.containerSyncRows().filter { it.uuid !in sealedContainers }.associateBy { it.uuid }
        if (containers.keys != containerBases.keys || containers.any { (uuid, local) ->
                val spaceUuid = if (spacesMode) local.spaceId?.let { spaceUuidById[it] } ?: defaultSpaceUuid else null
                local.state(spaceUuid) != containerBases.getValue(uuid).state(if (spacesMode) defaultSpaceUuid else null)
            }) {
            return true
        }

        val containerUuids = allContainers.associate { it.id to it.uuid }
        val folders = dao.allFolders().filter { it.uuid !in sealedFolders }.associateBy { it.uuid }
        val folderBases = dao.folderSyncRows().filter { it.uuid !in sealedFolders }.associateBy { it.uuid }
        if (folders.keys != folderBases.keys || folders.any { (uuid, local) ->
                val base = folderBases.getValue(uuid)
                val containerUuid = local.containerId?.let { containerUuids[it] }
                val localSpaceUuid = if (spacesMode && containerUuid == null) local.spaceId?.let { spaceUuidById[it] } ?: defaultSpaceUuid else null
                val baseSpaceUuid = if (spacesMode && base.containerUuid == null) base.spaceUuid ?: defaultSpaceUuid else null
                base.name == FOLDER_SYNC_UNKNOWN_BASE ||
                    FolderState(local.name, local.deletedAt != null, containerUuid, localSpaceUuid) !=
                    FolderState(base.name, base.deleted, base.containerUuid, baseSpaceUuid)
            }) {
            return true
        }

        val conflicts = dao.conflicts().associateBy { it.noteUuid }
        val notes = dao.allNotes().filter { it.uuid !in sealedNotes }.associateBy { it.uuid }
        val noteBases = dao.noteSyncRows().filter { it.uuid !in sealedNotes }.associateBy { it.uuid }
        for (uuid in notes.keys + noteBases.keys) {
            val local = notes[uuid]
            val conflict = conflicts[uuid]
            if (conflict != null && !(conflict.mergingByHand && local != null && !hasConflictMarkers(local.content))) continue
            val base = noteBases[uuid]?.takeIf { it.revision != NOTE_SYNC_UNKNOWN_BASE } ?: return true
            if (local == null) return true
            if (local.state() != base.state()) return true
        }
        if (sealed?.hasChangesToPush() == true) return true
        return orderPass.hasChangesToPush(sealed?.keptOutOfDrive?.value.orEmpty())
    }

    private fun now(): Long = clock.now().toEpochMilliseconds()

    private suspend fun cacheRemote(file: DriveFile): DriveFile {
        if (file.appProperties[DRIVE_KIND] in DRIVE_TRACKED_KINDS) {
            cacheMutex.withLock {
                dao.upsertRemoteFiles(listOf(file.toRemoteEntity(accountKey)))
            }
        }
        return file
    }

    private suspend fun deleteCachedRemote(fileIds: List<String>) {
        if (fileIds.isEmpty()) return
        cacheMutex.withLock {
            dao.deleteRemoteFiles(fileIds)
        }
    }

    private suspend fun loadRemoteItems(signedInEmail: String?): LoadedRemoteItems {
        val accountRoot = dao.accountRoot()
        val nowMs = now()
        val sameEmail = accountRoot?.accountEmail == null ||
            signedInEmail == null ||
            accountRoot.accountEmail.equals(signedInEmail, ignoreCase = true)
        val deltaEligible = accountRoot != null &&
            !accountRoot.changePageToken.isNullOrBlank() &&
            sameEmail &&
            (nowMs - accountRoot.lastFullSyncMillis) < FULL_SYNC_RECONCILE_INTERVAL_MS

        if (deltaEligible) {
            val delta = applyDriveChanges(drive, dao, accountRoot, accountKey, cacheMutex)
            if (!delta.requiresFullSync) {
                val cachedRoot = dao.remoteFile(accountRoot.rootFolderId)?.toDriveFile()
                if (cachedRoot != null && !cachedRoot.trashed && cachedRoot.appProperties[DRIVE_KIND] == DRIVE_KIND_ROOT) {
                    val cachedItems = dao.remoteFilesByKinds(DRIVE_ITEM_KINDS).map { it.toDriveFile() }
                    return LoadedRemoteItems(
                        rootId = cachedRoot.id,
                        files = cachedItems,
                        fullSync = false,
                        remoteItemsChanged = delta.remoteItemsChanged,
                        remoteMediaChanged = delta.remoteMediaChanged,
                    )
                }
            }
        }

        // Full sync: obtain the startPageToken BEFORE listing so changes made mid-listing are never missed.
        val startToken = drive.getStartPageToken()
        val listed = drive.listSyncItems()
        val existingRoot = listed
            .filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_ROOT && !it.trashed }
            .minWithOrNull(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })
        val root = existingRoot ?: drive.createFolder(DRIVE_ROOT_NAME, null, mapOf(DRIVE_KIND to DRIVE_KIND_ROOT))
        // If we just created the root folder ourselves, refresh the startPageToken so the root's own
        // creation is inside the token's baseline (if it gets deleted before next sync, changes.list reports it).
        val effectiveStartToken = if (existingRoot == null) drive.getStartPageToken() else startToken
        val rootChanged = accountRoot?.rootFolderId != root.id ||
            (accountRoot.accountEmail != null && signedInEmail != null && !accountRoot.accountEmail.equals(signedInEmail, ignoreCase = true))
        val itemsWithoutRoot = listed.filter { it.appProperties[DRIVE_KIND] != DRIVE_KIND_ROOT }
        val toCache = (itemsWithoutRoot + root).distinctBy { it.id }.map { it.toRemoteEntity(accountKey) }
        cacheMutex.withLock {
            if (rootChanged) {
                dao.startOverWithRoot(root.id)
                sealed?.startOver()
            }
            dao.replaceRemoteFilesByKinds(DRIVE_ITEM_KINDS + DRIVE_KIND_ROOT, toCache)
            dao.setAccountRoot(
                DriveAccountRootEntity(
                    accountKey = accountKey,
                    rootFolderId = root.id,
                    changePageToken = effectiveStartToken,
                    lastFullSyncMillis = nowMs,
                    attachmentsCacheSeeded = false,
                    accountEmail = signedInEmail ?: accountRoot?.accountEmail,
                )
            )
        }
        return LoadedRemoteItems(
            rootId = root.id,
            files = itemsWithoutRoot,
            fullSync = true,
            remoteItemsChanged = true,
            remoteMediaChanged = true,
        )
    }

    // ---- SPACES ----

    private class SpacePassResult(
        val context: DriveSpaceContext,
        val created: Set<String>,
        val remotes: Map<String, DriveFile>,
    )

    private fun spaceProperties(space: SpaceEntity): Map<String, String> =
        mapOf(
            DRIVE_KIND to DRIVE_KIND_SPACE,
            DRIVE_UUID to space.syncUuid,
            SPACE_COLOR to spaceColorName(space.accentColor),
            SPACE_POSITION to space.position.toString(),
        ) + (if (space.deletedAt != null) mapOf(FOLDER_DELETED to "1") else emptyMap())

    private suspend fun syncSpaces(rootId: String, files: List<DriveFile>): SpacePassResult {
        val bases = rawDao.spaceSyncRows(accountKey).associateBy { it.uuid }
        val remotes = files.filter {
            it.appProperties[DRIVE_KIND] == DRIVE_KIND_SPACE &&
                it.appProperties[FOLDER_GONE] != "1" &&
                rootId in it.parents &&
                it.uuid != null
        }.groupBy { it.uuid!! }.mapValues { (_, same) ->
            same.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })
        }
        val locals = rawDao.allSpacesForAccount(accountKey).associateBy { it.syncUuid }
        val created = mutableSetOf<String>()
        val spaceFolderIds = mutableMapOf<String, String>()

        for (uuid in locals.keys + bases.keys + remotes.keys) {
            val local = locals[uuid]
            val base = bases[uuid]
            val remote = remotes[uuid]
            when {
                local == null -> if (base == null && remote != null) {
                    if (importSpace(uuid, remote)) {
                        spaceFolderIds[uuid] = remote.id
                    }
                }
                remote == null -> {
                    val recreateTombstone = base != null && base.fileId.isEmpty() && (
                        local.deletedAt == null ||
                            local.name != base.name ||
                            spaceColorName(local.accentColor) != base.color
                        )
                    if (base == null || recreateTombstone) {
                        if (base != null) rawDao.deleteSpaceSyncRow(uuid, accountKey)
                        spaceFolderIds[uuid] = createSpace(rootId, local)
                        created += uuid
                    }
                }
                else -> {
                    spaceFolderIds[uuid] = remote.id
                    mergeSpace(local, base, remote)
                }
            }
        }
        val finalLocals = rawDao.allSpacesForAccount(accountKey)
        val defaultSpace = finalLocals.firstOrNull { it.deletedAt == null } ?: finalLocals.firstOrNull()
        val context = DriveSpaceContext(
            active = true,
            spaceFolderIds = spaceFolderIds,
            spaceUuidOfFolderId = spaceFolderIds.entries.associate { (uuid, fileId) -> fileId to uuid },
            spaceIdByUuid = finalLocals.associate { it.syncUuid to it.id },
            spaceUuidById = finalLocals.associate { it.id to it.syncUuid },
            defaultSpaceId = defaultSpace?.id,
            defaultSpaceUuid = defaultSpace?.syncUuid,
        )
        return SpacePassResult(context, created, remotes)
    }

    private suspend fun createSpace(rootId: String, local: SpaceEntity): String {
        val syncUuid = local.syncUuid
        val file = cacheRemote(drive.createFolder(local.name, rootId, spaceProperties(local)))
        made += file.id
        rawDao.upsertSpaceSyncRow(
            SpaceSyncEntity(
                uuid = syncUuid,
                fileId = file.id,
                name = local.name,
                color = spaceColorName(local.accentColor),
                position = local.position,
                deleted = local.deletedAt != null,
                accountKey = accountKey,
            )
        )
        return file.id
    }

    private suspend fun importSpace(uuid: String, remote: DriveFile): Boolean {
        if (rawDao.spaceByRemoteUuid(uuid, accountKey) != null) {
            return true
        }
        val state = remote.spaceState
        val color = AccentColor.fromWire(state.color)
        val collides = rawDao.anySpaceByUuid(uuid) != null
        val localUuid = if (collides) Uuid.random().toString() else uuid
        val remoteUuid = if (collides) uuid else null
        rawDao.insertSpace(
            SpaceEntity(
                name = state.name,
                accentColor = color,
                driveAccountEmail = accountKey.ifEmpty { null },
                position = rawDao.nextSpacePosition(),
                deletedAt = if (state.deleted) remote.modifiedTime else null,
                updatedInstant = remote.modifiedTime,
                creationInstant = remote.createdTime,
                uuid = localUuid,
                remoteUuid = remoteUuid,
            )
        )
        rawDao.upsertSpaceSyncRow(
            SpaceSyncEntity(
                uuid = uuid,
                fileId = remote.id,
                name = state.name,
                color = state.color,
                position = 0,
                deleted = state.deleted,
                accountKey = accountKey,
            )
        )
        return true
    }

    private suspend fun mergeSpace(local: SpaceEntity, base: SpaceSyncEntity?, remote: DriveFile) {
        val localState = local.spaceState()
        val driveState = remote.spaceState
        val merged = mergeSpaceStates(base?.spaceState() ?: driveState, localState, driveState)
        if (merged != localState) {
            val deletedAt = if (merged.deleted) local.deletedAt?.toEpochMilliseconds() ?: now() else null
            val written = rawDao.updateSpaceIfUnchanged(
                local.id,
                merged.name,
                AccentColor.fromWire(merged.color),
                local.position,
                deletedAt,
                now(),
                local.name,
                local.accentColor,
                local.position,
                local.deletedAt?.toEpochMilliseconds(),
            )
            if (written == 0) return
        }
        if (merged != driveState) {
            touched += remote.id
            cacheRemote(
                drive.update(
                    remote.id,
                    name = merged.name,
                    trashed = if (remote.trashed && !merged.deleted) false else null,
                    appProperties = mapOf(
                        FOLDER_DELETED to if (merged.deleted) "1" else null,
                        SPACE_COLOR to merged.color,
                    ),
                )
            )
        }
        val row = SpaceSyncEntity(
            uuid = local.syncUuid,
            fileId = remote.id,
            name = merged.name,
            color = merged.color,
            position = local.position,
            deleted = merged.deleted,
            accountKey = accountKey,
        )
        if (row != base) rawDao.upsertSpaceSyncRow(row)
    }

    private suspend fun finishSpaces(
        created: Set<String>,
        remoteSpaces: Map<String, DriveFile>,
        tree: DriveTree,
        goneFolders: Set<String>,
        goneContainers: Set<String>,
        files: List<DriveFile>,
        sealedDeletedFolderIds: Set<String>,
    ) {
        val locals = rawDao.allSpacesForAccount(accountKey).associateBy { it.syncUuid }
        for (base in rawDao.spaceSyncRows(accountKey).filter { it.uuid !in created }) {
            val local = locals[base.uuid]
            val remote = remoteSpaces[base.uuid]
            when {
                local == null && remote == null -> rawDao.deleteSpaceSyncRow(base.uuid, accountKey)
                local == null -> {
                    val holdsPlain = tree.containers.any { (uuid, f) -> remote!!.id in f.parents && uuid !in goneContainers } ||
                        tree.folders.any { (uuid, f) -> remote!!.id in f.parents && uuid !in goneFolders }
                    val holdsSealed = files.any {
                        it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_CONTAINER &&
                            it.appProperties[FOLDER_GONE] != "1" &&
                            it.id !in sealedDeletedFolderIds &&
                            remote!!.id in it.parents
                    }
                    if (!holdsPlain && !holdsSealed) {
                        cacheRemote(drive.update(remote!!.id, trashed = true, appProperties = mapOf(FOLDER_GONE to "1")))
                    }
                    rawDao.deleteSpaceSyncRow(base.uuid, accountKey)
                }
                remote == null -> {
                    if (rawDao.deleteSpaceIfEmpty(local.id) > 0) {
                        rawDao.deleteSpaceSyncRow(base.uuid, accountKey)
                    } else if (!rawDao.hasLiveChildrenInSpace(local.id)) {
                        val ts = now()
                        rawDao.softDeleteSpace(local.id, ts, ts)
                        rawDao.upsertSpaceSyncRow(
                            base.copy(
                                fileId = "",
                                name = local.name,
                                color = spaceColorName(local.accentColor),
                                position = local.position,
                                deleted = true,
                            )
                        )
                    } else {
                        rawDao.deleteSpaceSyncRow(base.uuid, accountKey)
                    }
                }
            }
        }
    }

    // ---- CONTAINERS ----

    // The file ids of the containers it made. As for the folders, see syncFolders
    private suspend fun syncContainers(rootId: String, tree: DriveTree, spaceContext: DriveSpaceContext): Map<String, String> {
        val created = mutableMapOf<String, String>()
        val locals = dao.allContainers().associateBy { it.uuid }
        val bases = dao.containerSyncRows().associateBy { it.uuid }
        for (uuid in locals.keys + bases.keys + tree.containers.keys - sealedHere.containers) {
            val local = locals[uuid]
            val base = bases[uuid]
            val remote = tree.containers[uuid]
            when {
                local == null -> if (base == null && remote != null) importContainer(uuid, remote, spaceContext)
                remote == null -> {
                    val recreateTombstone = base != null && base.fileId.isEmpty() && (
                        local.deletedAt == null ||
                            local.name != base.name ||
                            local.color.name != base.color
                        )
                    if (base == null || recreateTombstone) {
                        if (base != null) dao.deleteContainerSyncRow(uuid)
                        createContainer(rootId, local, spaceContext)?.let { created[uuid] = it }
                    }
                }
                else -> mergeContainer(local, base, remote, rootId, spaceContext)
            }
        }
        return created
    }

    private suspend fun createContainer(rootId: String, local: ContainerEntity, spaceContext: DriveSpaceContext): String? {
        val spaceUuid = spaceContext.localSpaceUuidOf(local.spaceId)
        val parent = if (spaceContext.active) {
            spaceUuid?.let { spaceContext.spaceFolderIds[it] } ?: return null
        } else {
            rootId
        }
        val state = local.state(spaceUuid)
        val properties = mapOf(DRIVE_KIND to DRIVE_KIND_CONTAINER, DRIVE_UUID to local.uuid, CONTAINER_COLOR to state.color) +
            (if (state.deleted) mapOf(FOLDER_DELETED to "1") else emptyMap())
        val file = cacheRemote(drive.createFolder(local.name, parent, properties))
        made += file.id
        dao.upsertContainerSyncRow(ContainerSyncEntity(local.uuid, file.id, state.name, state.color, state.deleted, spaceUuid = state.spaceUuid))
        return file.id
    }

    private suspend fun importContainer(uuid: String, remote: DriveFile, spaceContext: DriveSpaceContext) {
        val spaceUuid = spaceContext.remoteSpaceUuidOf(remote)
        val spaceId = spaceContext.localSpaceIdForRemoteUuid(spaceUuid)
        if (accountKey.isNotEmpty() && spaceId == null) return
        val existing = rawDao.container(uuid)
        val state = remote.containerState(spaceUuid)
        if (existing != null) {
            val owner = rawDao.containerAccountKey(uuid)
            if (owner != null && owner != accountKey) {
                if (existing.deletedAt != null && !existing.isEncrypted) {
                    val relocated = rawDao.relocateContainerByUuid(
                        uuid = uuid,
                        name = state.name,
                        color = containerColorOf(state.color),
                        deletedAt = if (state.deleted) remote.modifiedTime.toEpochMilliseconds() else null,
                        spaceId = spaceId,
                        updatedAt = remote.modifiedTime.toEpochMilliseconds(),
                        position = dao.nextContainerPosition(spaceId),
                    )
                    if (relocated == 1) {
                        rawDao.deleteContainerSyncRowInOtherAccounts(uuid, accountKey)
                        dao.upsertContainerSyncRow(ContainerSyncEntity(uuid, remote.id, state.name, state.color, state.deleted, spaceUuid = state.spaceUuid))
                        return
                    }
                }
                deferredCrossAccountCollision = true
            }
            return
        }
        dao.insertContainer(
            ContainerEntity(
                name = state.name,
                color = containerColorOf(state.color),
                uuid = uuid,
                deletedAt = if (state.deleted) remote.modifiedTime else null,
                updatedInstant = remote.modifiedTime,
                creationInstant = remote.createdTime,
                position = dao.nextContainerPosition(spaceId),
                spaceId = spaceId,
            )
        )
        dao.upsertContainerSyncRow(ContainerSyncEntity(uuid, remote.id, state.name, state.color, state.deleted, spaceUuid = state.spaceUuid))
    }

    private suspend fun mergeContainer(
        local: ContainerEntity,
        base: ContainerSyncEntity?,
        remote: DriveFile,
        rootId: String,
        spaceContext: DriveSpaceContext,
    ) {
        val localSpaceUuid = spaceContext.localSpaceUuidOf(local.spaceId)
        val driveSpaceUuid = spaceContext.remoteSpaceUuidOf(remote)
        val localState = local.state(localSpaceUuid)
        val driveState = remote.containerState(driveSpaceUuid)
        // No sync row, from a sync cut before it was saved: this device's
        val merged = mergeContainerStates(base?.state(spaceContext.defaultSpaceUuid) ?: driveState, localState, driveState)
        if (merged != localState) {
            val deletedAt = if (merged.deleted) now() else null
            val written = if (spaceContext.active) {
                val targetSpaceId = spaceContext.localSpaceIdForRemoteUuid(merged.spaceUuid)
                if (accountKey.isNotEmpty() && targetSpaceId == null) return
                dao.updateContainerIfUnchangedInSpace(
                    local.id, merged.name, containerColorOf(merged.color), deletedAt, targetSpaceId, now(),
                    local.name, local.color, local.deletedAt?.toEpochMilliseconds(), local.spaceId,
                )
            } else {
                dao.updateContainerIfUnchanged(
                    local.id, merged.name, containerColorOf(merged.color), deletedAt, now(),
                    local.name, local.color, local.deletedAt?.toEpochMilliseconds(),
                )
            }
            if (written == 0) return
        }
        if (merged != driveState) {
            val moved = spaceContext.active && merged.spaceUuid != driveState.spaceUuid
            val moveTo = if (moved) spaceContext.spaceFolderIds[merged.spaceUuid] else null
            val moveFrom = if (moved) remote.parents.firstOrNull { it in spaceContext.spaceUuidOfFolderId || it == rootId } else null
            if (moved && (moveTo == null || moveFrom == null)) return
            touched += remote.id
            cacheRemote(
                drive.update(
                    remote.id,
                    name = merged.name,
                    trashed = if (remote.trashed && !merged.deleted) false else null,
                    moveFrom = moveFrom,
                    moveTo = moveTo,
                    appProperties = mapOf(FOLDER_DELETED to if (merged.deleted) "1" else null, CONTAINER_COLOR to merged.color),
                )
            )
        }
        val row = ContainerSyncEntity(local.uuid, remote.id, merged.name, merged.color, merged.deleted, spaceUuid = merged.spaceUuid)
        if (row != base) dao.upsertContainerSyncRow(row)
    }

    // Containers deleted for good on one side, once their folders and notes are settled: as for
    // the folders, never one that still holds something somewhere
    private suspend fun finishContainers(tree: DriveTree, created: Set<String>, deletedOnDrive: Set<String>, goneFolders: Set<String>): Set<String> {
        val gone = mutableSetOf<String>()
        val locals = dao.allContainers().associateBy { it.uuid }
        for (base in dao.containerSyncRows().filter { it.uuid !in created && it.uuid !in sealedHere.containers }) {
            val local = locals[base.uuid]
            val remote = tree.containers[base.uuid]
            when {
                local == null && remote == null -> dao.deleteContainerSyncRow(base.uuid)
                local == null -> {
                    val holds = tree.notes.values.any { remote!!.id in it.parents && it.uuid !in deletedOnDrive } ||
                        tree.folders.any { (uuid, folder) -> remote!!.id in folder.parents && uuid !in goneFolders }
                    if (!holds) {
                        touched += remote!!.id
                        cacheRemote(drive.update(remote.id, trashed = true, appProperties = mapOf(FOLDER_GONE to "1")))
                        gone += base.uuid
                    }
                    dao.deleteContainerSyncRow(base.uuid)
                }
                remote == null -> {
                    if (dao.deleteContainerIfEmpty(local.id) > 0) {
                        dao.deleteContainerSyncRow(base.uuid)
                    } else if (!dao.hasLiveFoldersInContainer(local.id) && !dao.hasLiveDirectNotesInContainer(local.id)) {
                        val ts = now()
                        dao.softDeleteContainer(local.id, ts, ts)
                        dao.upsertContainerSyncRow(
                            base.copy(fileId = "", name = local.name, color = local.color.name, deleted = true)
                        )
                    } else {
                        dao.deleteContainerSyncRow(base.uuid)
                    }
                }
            }
        }
        return gone
    }

    // ---- FOLDERS ----

    // The file ids of the folders it made. containerFileIds: the containers on Drive now, by uuid
    private suspend fun syncFolders(
        rootId: String,
        tree: DriveTree,
        containerFileIds: Map<String, String>,
        spaceContext: DriveSpaceContext,
    ): Map<String, String> {
        val created = mutableMapOf<String, String>()
        val levels = Levels(rootId, dao.allContainers(), containerFileIds, spaceContext)
        val locals = dao.allFolders().associateBy { it.uuid }
        val bases = dao.folderSyncRows().associateBy { it.uuid }
        for (uuid in locals.keys + bases.keys + tree.folders.keys - sealedHere.folders) {
            val local = locals[uuid]
            // A row that keeps only the folder's file (moved into an encrypted container and out
            // again before any sync) is no base: this device's side wins, as after a sync cut
            val base = bases[uuid]?.takeIf { it.name != FOLDER_SYNC_UNKNOWN_BASE }
            val remote = tree.folders[uuid]
            when {
                // Deleted for good on one side: settled once the notes are, in finishFolders
                local == null -> if (base == null && remote != null) importFolder(uuid, remote, tree, levels, spaceContext)
                remote == null -> {
                    val recreateTombstone = base != null && base.fileId.isEmpty() && (
                        local.deletedAt == null || local.name != base.name
                        )
                    if (base == null || recreateTombstone) {
                        if (base != null) dao.deleteFolderSyncRow(uuid)
                        createFolder(local, levels, spaceContext)?.let { created[uuid] = it }
                    }
                }
                else -> mergeFolder(local, base, remote, tree, levels, spaceContext)
            }
        }
        return created
    }

    // The containers both ways: by local id, by uuid, and the Drive folder each level is
    private class Levels(
        val rootId: String,
        containers: List<ContainerEntity>,
        private val containerFileIds: Map<String, String>,
        private val spaceContext: DriveSpaceContext,
    ) {
        private val uuids = containers.associate { it.id to it.uuid }
        private val ids = containers.associate { it.uuid to it.id }
        fun uuidOf(containerId: Long?): String? = containerId?.let { uuids[it] }
        fun idOf(containerUuid: String): Long? = ids[containerUuid]
        // null for a container or Space not on Drive yet
        fun fileIdOf(containerUuid: String?, spaceUuid: String? = spaceContext.defaultSpaceUuid): String? =
            if (containerUuid != null) containerFileIds[containerUuid]
            else if (!spaceContext.active) rootId
            else spaceUuid?.let { spaceContext.spaceFolderIds[it] } ?: spaceContext.defaultSpaceUuid?.let { spaceContext.spaceFolderIds[it] }
    }

    // null when its container or Space is not on Drive yet: it goes at the next sync
    private suspend fun createFolder(local: FolderEntity, levels: Levels, spaceContext: DriveSpaceContext): String? {
        val deleted = local.deletedAt != null
        val containerUuid = if (local.containerId != null) (levels.uuidOf(local.containerId) ?: return null) else null
        val spaceUuid = if (containerUuid == null) spaceContext.localSpaceUuidOf(local.spaceId) else null
        val parent = levels.fileIdOf(containerUuid, spaceUuid) ?: return null
        val properties = mapOf(DRIVE_KIND to DRIVE_KIND_FOLDER, DRIVE_UUID to local.uuid) + (if (deleted) mapOf(FOLDER_DELETED to "1") else emptyMap())
        val file = cacheRemote(drive.createFolder(local.name, parent, properties))
        made += file.id
        dao.upsertFolderSyncRow(FolderSyncEntity(local.uuid, file.id, local.name, deleted, containerUuid, spaceUuid))
        return file.id
    }

    // One whose container is not here waits for it
    private suspend fun importFolder(uuid: String, remote: DriveFile, tree: DriveTree, levels: Levels, spaceContext: DriveSpaceContext) {
        val state = tree.folderState(remote)
        // A plain folder never lands in an encrypted container
        if (state.containerUuid in sealedHere.containers) return
        val containerId = state.containerUuid?.let { levels.idOf(it) ?: return }
        val spaceId = if (containerId == null) spaceContext.localSpaceIdForRemoteUuid(state.spaceUuid) else null
        if (containerId == null && accountKey.isNotEmpty() && spaceId == null) return
        val existing = rawDao.folder(uuid)
        if (existing != null) {
            val owner = rawDao.folderAccountKey(uuid)
            if (owner != null && owner != accountKey) {
                if (existing.deletedAt != null && existing.sealedHead == null) {
                    val relocated = rawDao.relocateFolderByUuid(
                        uuid = uuid,
                        name = state.name,
                        deletedAt = if (state.deleted) remote.modifiedTime.toEpochMilliseconds() else null,
                        containerId = containerId,
                        spaceId = spaceId,
                        updatedAt = remote.modifiedTime.toEpochMilliseconds(),
                        position = dao.nextFolderPosition(containerId, spaceId),
                    )
                    if (relocated == 1) {
                        rawDao.deleteFolderSyncRowInOtherAccounts(uuid, accountKey)
                        dao.upsertFolderSyncRow(FolderSyncEntity(uuid, remote.id, state.name, state.deleted, state.containerUuid, state.spaceUuid))
                        return
                    }
                }
                deferredCrossAccountCollision = true
            }
            return
        }
        dao.insertFolder(
            FolderEntity(
                name = state.name,
                uuid = uuid,
                deletedAt = if (state.deleted) remote.modifiedTime else null,
                updatedInstant = remote.modifiedTime,
                creationInstant = remote.createdTime,
                position = dao.nextFolderPosition(containerId, spaceId),
                containerId = containerId,
                spaceId = spaceId,
            )
        )
        dao.upsertFolderSyncRow(FolderSyncEntity(uuid, remote.id, state.name, state.deleted, state.containerUuid, state.spaceUuid))
    }

    // A move into a container, out of it or to another one is the folder's own change, one update
    // on Drive: its notes stay in it and are not written
    private suspend fun mergeFolder(
        local: FolderEntity,
        base: FolderSyncEntity?,
        remote: DriveFile,
        tree: DriveTree,
        levels: Levels,
        spaceContext: DriveSpaceContext,
    ) {
        val localContainerUuid = levels.uuidOf(local.containerId)
        val localSpaceUuid = if (localContainerUuid == null) spaceContext.localSpaceUuidOf(local.spaceId) else null
        val localState = FolderState(local.name, local.deletedAt != null, localContainerUuid, localSpaceUuid)
        val driveState = tree.folderState(remote)
        val baseState = base?.let {
            val baseSpaceUuid = if (it.containerUuid == null && spaceContext.active) it.spaceUuid ?: spaceContext.defaultSpaceUuid else null
            FolderState(it.name, it.deleted, it.containerUuid, baseSpaceUuid)
        } ?: driveState
        // No sync row, from a sync cut before it was saved: this device's
        val merged = mergeFolderStates(baseState, localState, driveState)
        // Moved into an encrypted container on another device: it waits, a plain folder never goes in
        if (merged.containerUuid in sealedHere.containers) return
        if (merged != localState) {
            val containerId = merged.containerUuid?.let { levels.idOf(it) ?: return }
            val deletedAt = if (merged.deleted) now() else null
            val written = if (spaceContext.active) {
                val spaceId = if (containerId == null) spaceContext.localSpaceIdForRemoteUuid(merged.spaceUuid) else null
                if (containerId == null && accountKey.isNotEmpty() && spaceId == null) return
                dao.updateFolderIfUnchangedInSpace(
                    local.id, merged.name, deletedAt, containerId, spaceId, now(),
                    local.name, local.deletedAt?.toEpochMilliseconds(), local.containerId, local.spaceId,
                )
            } else {
                dao.updateFolderIfUnchanged(
                    local.id, merged.name, deletedAt, containerId, now(),
                    local.name, local.deletedAt?.toEpochMilliseconds(), local.containerId,
                )
            }
            if (written == 0) return
        }
        if (merged != driveState) {
            val moved = merged.containerUuid != driveState.containerUuid ||
                (merged.containerUuid == null && spaceContext.active && merged.spaceUuid != driveState.spaceUuid)
            val moveTo = levels.fileIdOf(merged.containerUuid, merged.spaceUuid)
            val moveFrom = if (moved) {
                remote.parents.firstOrNull {
                    it in spaceContext.spaceUuidOfFolderId || it == levels.rootId || it == tree.containers[driveState.containerUuid]?.id
                } ?: levels.fileIdOf(driveState.containerUuid, driveState.spaceUuid)
            } else null
            if (moved && (moveTo == null || moveFrom == null)) return // its new container or Space goes to Drive first
            touched += remote.id
            cacheRemote(
                drive.update(
                    remote.id,
                    name = merged.name,
                    trashed = if (remote.trashed && !merged.deleted) false else null,
                    moveFrom = moveFrom,
                    moveTo = moveTo,
                    appProperties = mapOf(FOLDER_DELETED to if (merged.deleted) "1" else null),
                )
            )
        }
        val row = FolderSyncEntity(local.uuid, remote.id, merged.name, merged.deleted, merged.containerUuid, merged.spaceUuid)
        if (row != base) dao.upsertFolderSyncRow(row)
    }

    // Folders deleted for good on one side, once their notes are settled. Never a folder that still
    // holds a note somewhere: it comes back instead, with its notes. One made in this sync is not in
    // the listing, read before it was. The uuids of those it marked gone on Drive
    private suspend fun finishFolders(tree: DriveTree, created: Set<String>, deletedOnDrive: Set<String>): Set<String> {
        val gone = mutableSetOf<String>()
        val locals = dao.allFolders().associateBy { it.uuid }
        for (base in dao.folderSyncRows().filter { it.uuid !in created && it.uuid !in sealedHere.folders }) {
            val local = locals[base.uuid]
            val remote = tree.folders[base.uuid]
            when {
                local == null && remote == null -> dao.deleteFolderSyncRow(base.uuid)
                local == null -> {
                    val holdsNotes = tree.notes.values.any { remote!!.id in it.parents && it.uuid !in deletedOnDrive }
                    if (!holdsNotes) {
                        touched += remote!!.id
                        cacheRemote(drive.update(remote.id, trashed = true, appProperties = mapOf(FOLDER_GONE to "1")))
                        gone += base.uuid
                    }
                    dao.deleteFolderSyncRow(base.uuid)
                }
                remote == null -> {
                    if (dao.deleteFolderIfEmpty(local.id) > 0) {
                        dao.deleteFolderSyncRow(base.uuid)
                    } else if (!dao.hasLiveNotesInFolder(local.id)) {
                        val ts = now()
                        dao.softDeleteFolder(local.id, ts, ts)
                        dao.upsertFolderSyncRow(base.copy(fileId = "", name = local.name, deleted = true))
                    } else {
                        dao.deleteFolderSyncRow(base.uuid)
                    }
                }
            }
        }
        return gone
    }

    // ---- NOTES ----

    // folderFileIds: the folders and the containers on Drive now, by uuid. A note whose folder or
    // container is not there waits for it. places: the folders and containers here, by uuid
    private class Pass(val tree: DriveTree, val folderFileIds: Map<String, String>, val places: Map<String, NotePlace>) {
        val deletedOnDrive = mutableSetOf<String>()
    }

    // Never a place of an encrypted container: a plain note never lands in one
    private suspend fun places(): Map<String, NotePlace> =
        (dao.allFolders().associate { it.uuid to NotePlace.Folder(it.id) } + dao.allContainers().associate { it.uuid to NotePlace.Container(it.id) }) -
            sealedHere.places

    private suspend fun syncNotes(tree: DriveTree, folderFileIds: Map<String, String>): Set<String> {
        if (versionHistory != null) {
            for (sealedUuid in sealedHere.notes) {
                if (versionHistory.hasSnapshots(sealedUuid)) {
                    versionHistory.deleteForNote(sealedUuid)
                }
                versionHistory.clearExternalConflict(accountKey, sealedUuid)
            }
        }
        val pass = Pass(tree, folderFileIds, places())
        val locals = dao.allNotes().associateBy { it.uuid }
        val bases = dao.noteSyncRows().associateBy { it.uuid }
        val conflicts = dao.conflicts().associateBy { it.noteUuid }
        for (uuid in locals.keys + bases.keys + tree.notes.keys - sealedHere.notes) {
            if (uuid in tree.elsewhere) continue
            val local = locals[uuid]
            if (uuid in conflicts) {
                val conflict = conflicts.getValue(uuid)
                val mergedByHand = conflict.mergingByHand && local != null && !hasConflictMarkers(local.content)
                if (!mergedByHand) continue
                // Its sync row is Drive's side already: the merged text goes as an edit made here
                dao.deleteConflict(uuid)
                versionHistory?.clearExternalConflict(accountKey, uuid)
            }
            // A row that keeps only the note's file (moved into an encrypted container and out again
            // before any sync) is no base: both sides are compared, as after a sync cut
            val base = bases[uuid]?.takeIf { it.revision != NOTE_SYNC_UNKNOWN_BASE }
            if (base == null && local == null && tree.notes[uuid] == null) dao.deleteNoteSyncRow(uuid)
            pass.syncNote(uuid, local, base, tree.notes[uuid])
        }
        return pass.deletedOnDrive
    }

    private suspend fun Pass.syncNote(uuid: String, local: SyncedNoteRow?, base: NoteSyncEntity?, remote: DriveFile?) {
        when {
            base == null -> when {
                local != null && remote == null -> createNote(local)
                local == null && remote != null -> importNote(uuid, remote)
                // A uuid on both sides with no sync row: a sync cut before the row was saved
                local != null && remote != null -> {
                    val localState = local.state()
                    val driveState = driveState(remote, drive.download(remote.id))
                    when {
                        driveState == localState -> saveRow(uuid, remote, driveState)
                        isUntouchedFirstLaunchDemo(local) -> if (pull(local, driveState, remote.editedAt)) saveRow(uuid, remote, driveState)
                        driveState.content == localState.content -> push(uuid, localState, remote, driveState, local.updatedInstant)
                        else -> setAside(uuid, local, remote, driveState)
                    }
                }
            }
            local == null && remote == null -> dao.deleteNoteSyncRow(uuid)
            // Deleted for good here
            local == null -> {
                if (remote!!.revision == base.revision && driveState(remote, base.content) == base.state()) {
                    // Another device's edit since the listing: the note comes back at the next sync
                    if (drive.changedSinceTheListing(remote)) return
                    touched += remote.id
                    drive.delete(remote.id)
                    deleteCachedRemote(listOf(remote.id))
                    dao.deleteNoteSyncRow(uuid)
                    deletedOnDrive += uuid
                } else {
                    // Changed on Drive since: it comes back rather than that change being lost
                    dao.deleteNoteSyncRow(uuid)
                    importNote(uuid, remote)
                }
            }
            // Deleted for good on Drive
            remote == null -> when {
                // In the Corbeille since Drive deleted it: it goes to Drive again only once restored or edited
                base.fileId.isEmpty() -> if (local.state() != base.state()) {
                    dao.deleteNoteSyncRow(uuid)
                    createNote(local)
                }
                else -> {
                    val liveRemote = drive.fileMetadata(base.fileId)?.takeIf {
                        it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE && it.uuid == uuid
                    }
                    if (liveRemote != null) {
                        cacheRemote(liveRemote)
                        if (tree.hasParent(liveRemote)) {
                            syncNote(uuid, local, base, liveRemote)
                        }
                        return
                    }
                    if (local.state() == base.state()) dropLocal(local) else setAsideGone(uuid, local, base)
                }
            }
            else -> {
                val baseState = base.state()
                val localState = local.state()
                val contentChangedOnDrive = remote.revision != base.revision
                val localChanged = localState != baseState
                if (!localChanged && !contentChangedOnDrive && driveState(remote, base.content) == baseState) return
                val driveState = driveState(remote, if (contentChangedOnDrive) drive.download(remote.id) else base.content)
                fun NoteState.withBaseMetadata() = copy(
                    mediaStorage = baseState.mediaStorage,
                    icon = baseState.icon,
                    iconColor = baseState.iconColor,
                )
                val localContentChanged = localState.withBaseMetadata() != baseState
                val driveContentChanged = driveState.withBaseMetadata() != baseState
                val sameContent = localState.withBaseMetadata() == driveState.withBaseMetadata()
                val contentChangedExternally = contentChangedOnDrive &&
                    driveState.content != localState.content &&
                    isExternalContentEdit(remote, driveState.content)
                // The owner's rule: content/title/folder/deleted changed on both sides is a conflict,
                // while mediaStorage merges independently without creating a text conflict.
                if (localContentChanged && driveContentChanged && !sameContent) {
                    setAside(uuid, local, remote, driveState, isExternalEdit = contentChangedExternally)
                    return
                }
                // Guard against stale/unexpected external Drive overwrites (e.g. an AI agent writing
                // over a freshly synced local note without updating Noteelus's private appProperties).
                if (!localContentChanged &&
                    driveContentChanged &&
                    !sameContent &&
                    contentChangedExternally &&
                    (isRecentlyEditedForExternalGuard(local.updatedInstant, remote.modifiedTime.toEpochMilliseconds(), now()) ||
                        externalEditLosesContent(local.content, driveState.content))
                ) {
                    setAside(uuid, local, remote, driveState, isExternalEdit = true)
                    return
                }
                val contentMerged = when {
                    !driveContentChanged -> localState
                    !localContentChanged || sameContent -> driveState
                    else -> localState
                }
                val merged = contentMerged.copy(
                    mediaStorage = keptPart(baseState.mediaStorage, localState.mediaStorage, driveState.mediaStorage),
                    icon = keptPart(baseState.icon, localState.icon, driveState.icon),
                    iconColor = keptPart(baseState.iconColor, localState.iconColor, driveState.iconColor),
                )
                val editedAt = when {
                    !driveContentChanged -> local.updatedInstant
                    !localContentChanged -> remote.editedAt
                    else -> maxOf(local.updatedInstant, remote.editedAt)
                }
                if (merged != localState) {
                    if (!pull(local, merged, editedAt)) return
                    if (merged.mediaStorage != localState.mediaStorage) {
                        onRemoteMediaStorageChanged(attachmentNamesOf(merged.content), noteMediaStorageOf(merged.mediaStorage))
                    }
                }
                if (merged != driveState) push(uuid, merged, remote, driveState, editedAt) else saveRow(uuid, remote, merged)
            }
        }
    }

    private fun Pass.driveState(remote: DriveFile, content: String) =
        NoteState(noteTitleOf(remote.name), content, tree.folderUuidOf(remote), remote.trashed, remote.mediaStorage, remote.noteIcon, remote.noteIconColor)

    private suspend fun saveRow(uuid: String, file: DriveFile, state: NoteState) {
        dao.upsertNoteSyncRow(
            NoteSyncEntity(
                uuid = uuid,
                fileId = file.id,
                revision = file.revision,
                title = state.title,
                content = state.content,
                folderUuid = state.folderUuid,
                deleted = state.deleted,
                version = file.version,
                mediaStorage = state.mediaStorage,
                icon = state.icon,
                iconColor = state.iconColor,
            )
        )
    }

    private suspend fun Pass.createNote(local: SyncedNoteRow) {
        val state = local.state()
        val parent = folderFileIds[state.folderUuid] ?: return // its folder is not on Drive yet
        val properties = buildMap {
            put(DRIVE_KIND, DRIVE_KIND_NOTE)
            put(DRIVE_UUID, local.uuid)
            put(NOTE_EDITED_AT, local.updatedInstant.toString())
            put(NOTE_CONTENT_MD5, md5Hex(state.content))
            put(NOTE_SYNC_ID, "1")
            if (state.mediaStorage != MEDIA_STORAGE_LOCAL) put(NOTE_MEDIA_STORAGE, state.mediaStorage)
            state.icon?.let { put(NOTE_ICON, it) }
            state.iconColor?.let { put(NOTE_ICON_COLOR, it) }
        }
        val file = cacheRemote(drive.createFile(noteFileName(state.title), parent, properties, state.content))
        made += file.id
        val created = state.copy(deleted = false)
        saveRow(local.uuid, file, created)
        if (state.deleted) push(local.uuid, state, file, created, local.updatedInstant)
    }

    private suspend fun Pass.importNote(uuid: String, remote: DriveFile) {
        val place = places[tree.folderUuidOf(remote)] ?: return
        val existing = rawDao.rawNoteByUuid(uuid)
        if (existing != null) {
            val owner = rawDao.noteAccountKey(uuid)
            if (owner != null && owner != accountKey) {
                if (existing.deletedAt != null && existing.sealedHead == null) {
                    val state = driveState(remote, drive.download(remote.id))
                    val relocated = rawDao.relocateNoteByUuid(
                        uuid = uuid,
                        folderId = place.folderId,
                        containerId = place.containerId,
                        title = state.title,
                        content = state.content,
                        deletedAt = if (state.deleted) remote.modifiedTime.toEpochMilliseconds() else null,
                        updatedAt = remote.editedAt,
                        position = dao.nextNotePosition(place),
                        mediaStorage = state.mediaStorage,
                        icon = state.icon,
                        iconColor = state.iconColor,
                    )
                    if (relocated == 1) {
                        rawDao.deleteNoteSyncRowInOtherAccounts(uuid, accountKey)
                        saveRow(uuid, remote, state)
                        if (state.mediaStorage != MEDIA_STORAGE_LOCAL) {
                            onRemoteMediaStorageChanged(attachmentNamesOf(state.content), noteMediaStorageOf(state.mediaStorage))
                        }
                        return
                    }
                }
                deferredCrossAccountCollision = true
            }
            return
        }
        val state = driveState(remote, drive.download(remote.id))
        dao.insertNote(
            NoteEntity(
                folderId = place.folderId,
                containerId = place.containerId,
                title = state.title,
                content = state.content,
                uuid = uuid,
                creationInstant = remote.createdTime,
                updatedInstant = Instant.fromEpochMilliseconds(remote.editedAt),
                deletedAt = if (state.deleted) remote.modifiedTime else null,
                position = dao.nextNotePosition(place),
                mediaStorage = state.mediaStorage,
                icon = state.icon,
                iconColor = state.iconColor,
            )
        )
        saveRow(uuid, remote, state)
        if (state.mediaStorage != MEDIA_STORAGE_LOCAL) {
            onRemoteMediaStorageChanged(attachmentNamesOf(state.content), noteMediaStorageOf(state.mediaStorage))
        }
    }

    private suspend fun Pass.push(uuid: String, target: NoteState, remote: DriveFile, driveState: NoteState, editedAt: Long) {
        val parent = folderFileIds[target.folderUuid] ?: return
        if (target.content != driveState.content && drive.changedSinceTheListing(remote)) return
        val moved = target.folderUuid != driveState.folderUuid
        val updatedContent = target.content.takeIf { it != driveState.content }
        val needsBackfill = updatedContent == null && remote.appProperties[NOTE_CONTENT_MD5] == null
        val storageChanged = target.mediaStorage != driveState.mediaStorage
        val iconChanged = target.icon != driveState.icon
        val iconColorChanged = target.iconColor != driveState.iconColor
        touched += remote.id
        val file = cacheRemote(
            drive.update(
                remote.id,
                name = noteFileName(target.title).takeIf { target.title != driveState.title },
                trashed = target.deleted.takeIf { it != driveState.deleted },
                moveFrom = folderFileIds[driveState.folderUuid].takeIf { moved },
                moveTo = parent.takeIf { moved },
                content = updatedContent,
                appProperties = buildMap {
                    put(NOTE_EDITED_AT, editedAt.toString())
                    if (updatedContent != null) {
                        put(NOTE_CONTENT_MD5, md5Hex(updatedContent))
                        put(NOTE_SYNC_ID, nextNoteSyncId(remote))
                    } else if (needsBackfill) {
                        put(NOTE_CONTENT_MD5, md5Hex(target.content))
                        put(NOTE_SYNC_ID, nextNoteSyncId(remote))
                    }
                    if (storageChanged) {
                        put(NOTE_MEDIA_STORAGE, if (target.mediaStorage != MEDIA_STORAGE_LOCAL) target.mediaStorage else null)
                    }
                    if (iconChanged) {
                        put(NOTE_ICON, target.icon)
                    }
                    if (iconColorChanged) {
                        put(NOTE_ICON_COLOR, target.iconColor)
                    }
                },
            )
        )
        val savedFile = if (updatedContent == null && file.revision != remote.revision) {
            file.copy(revision = remote.revision)
        } else {
            file
        }
        saveRow(uuid, savedFile, target)
    }

    // Drive's side into the note, only over what sync read: an edit made since, even keys not saved
    // yet, writes nothing, and the next sync sees both changes
    private suspend fun Pass.pull(read: SyncedNoteRow, target: NoteState, editedAt: Long): Boolean {
        val place = places[target.folderUuid] ?: return false
        val written = session.holdForDrive { writeNote(read, target, place, editedAt) }
        if (written && (target.title != read.title || target.content != read.content)) {
            versionHistory?.recordSnapshot(
                noteUuid = read.uuid,
                title = read.title,
                content = read.content,
                noteUpdatedMillis = read.updatedInstant,
                savedAtMillis = now(),
                reason = NoteSnapshotReason.DRIVE_PULL,
            )
        }
        return written
    }

    // Inside holdForDrive
    private suspend fun writeNote(read: SyncedNoteRow, target: NoteState, place: NotePlace, editedAt: Long): Boolean {
        var content = read.content
        if (session.openNoteId == read.id) {
            if (target.deleted && read.deletedAt == null) {
                if (!session.leaveOpenNote(read.id, read.content)) return false
            } else if (target.content != read.content) {
                if (!session.replaceOpenText(read.id, read.content, target.content)) return false
                content = target.content // saved by the session
            }
        }
        val deletedAt = if (target.deleted) read.deletedAt ?: now() else null
        val written = dao.updateNoteWithStorageIfUnchanged(
            read.id, target.title, target.content, place.folderId, place.containerId, deletedAt, editedAt, target.mediaStorage,
            read.title, content, read.folderId, read.containerId, read.deletedAt, read.mediaStorage,
            target.icon, target.iconColor, read.icon, read.iconColor,
        ) == 1
        if (written && place != read.place) session.noteMoved(read.id, place)
        return written
    }

    // Deleted for good on Drive, unchanged here: a note of the Corbeille goes for good too, a live
    // one only to the Corbeille, where the owner can still take it back. Its sync row then has no
    // file, so that it is not sent to Drive again while it stays there
    private suspend fun dropLocal(local: SyncedNoteRow) {
        if (local.deletedAt != null) {
            val deleted = session.holdForDrive { dao.deleteTrashedNoteIfUnchanged(local.id, local.title, local.content) == 1 }
            if (deleted) dao.deleteNoteSyncRow(local.uuid)
            return
        }
        val now = now()
        val trashed = session.holdForDrive {
            if (session.openNoteId == local.id && !session.leaveOpenNote(local.id, local.content)) return@holdForDrive false
            dao.updateNoteWithStorageIfUnchanged(
                local.id, local.title, local.content, local.folderId, local.containerId, now, now, local.mediaStorage,
                local.title, local.content, local.folderId, local.containerId, null, local.mediaStorage,
                local.icon, local.iconColor, local.icon, local.iconColor,
            ) == 1
        }
        if (trashed) {
            dao.upsertNoteSyncRow(
                NoteSyncEntity(
                    local.uuid, "", "", local.title, local.content, local.folderUuid,
                    deleted = true, mediaStorage = local.mediaStorage, icon = local.icon, iconColor = local.iconColor,
                )
            )
        }
    }

    private suspend fun setAside(
        uuid: String,
        local: SyncedNoteRow,
        remote: DriveFile,
        driveState: NoteState,
        isExternalEdit: Boolean = false,
    ) {
        if (isExternalEdit) {
            versionHistory?.markExternalConflict(accountKey, uuid)
        } else {
            versionHistory?.clearExternalConflict(accountKey, uuid)
        }
        dao.upsertConflict(
            DriveConflictEntity(
                noteUuid = uuid,
                localTitle = local.title,
                localText = local.content,
                localDeleted = local.deletedAt != null,
                localMillis = local.updatedInstant,
                driveFileId = remote.id,
                driveRevision = remote.revision,
                driveTitle = driveState.title,
                driveText = driveState.content,
                driveFolderUuid = driveState.folderUuid,
                driveDeleted = driveState.deleted,
                driveMillis = remote.editedAt,
            )
        )
    }

    // Edited here, deleted for good on Drive: Drive's side is the note as it was at its last sync
    private suspend fun setAsideGone(uuid: String, local: SyncedNoteRow, base: NoteSyncEntity) {
        dao.upsertConflict(
            DriveConflictEntity(
                noteUuid = uuid,
                localTitle = local.title,
                localText = local.content,
                localDeleted = local.deletedAt != null,
                localMillis = local.updatedInstant,
                driveFileId = null,
                driveRevision = base.revision,
                driveTitle = base.title,
                driveText = base.content,
                driveFolderUuid = base.folderUuid,
                driveDeleted = true,
                driveMillis = null,
            )
        )
    }

    private suspend fun pruneUntouchedFirstLaunchDemo(tree: DriveTree) {
        val noteBases = dao.noteSyncRows().associateBy { it.uuid }
        for (local in dao.allNotes()) {
            if (isUntouchedFirstLaunchDemo(local) &&
                local.uuid !in sealedHere.notes &&
                local.uuid !in tree.elsewhere &&
                noteBases[local.uuid] == null &&
                tree.notes[local.uuid] == null
            ) {
                session.holdForDrive {
                    if (session.openNoteId == local.id && !session.leaveOpenNote(local.id, local.content)) {
                        return@holdForDrive
                    }
                    dao.deleteUntouchedNoteIfUnchanged(local.id, local.title, local.content, local.updatedInstant)
                }
            }
        }
        val folderBases = dao.folderSyncRows().associateBy { it.uuid }
        for (folder in dao.allFolders()) {
            if (folder.uuid in DEMO_PLACE_UUID_SET &&
                folder.uuid !in sealedHere.folders &&
                folderBases[folder.uuid] == null &&
                tree.folders[folder.uuid] == null
            ) {
                dao.deleteFolderIfEmpty(folder.id)
            }
        }
        val containerBases = dao.containerSyncRows().associateBy { it.uuid }
        for (container in dao.allContainers()) {
            if (container.uuid in DEMO_PLACE_UUID_SET &&
                container.uuid !in sealedHere.containers &&
                containerBases[container.uuid] == null &&
                tree.containers[container.uuid] == null
            ) {
                dao.deleteContainerIfEmpty(container.id)
            }
        }
    }

    // ---- CONFLICTS ----

    // Each choice only rewrites the sync row and drops the conflict: the next sync then sends or
    // brings the side kept, as for any change made on one side only
    suspend fun resolve(uuid: String, choice: ConflictChoice) {
        sealedHere = currentSealedHere()
        val conflict = dao.conflict(uuid) ?: return
        val local = dao.note(uuid)
        when (choice) {
            ConflictChoice.ThisDevice -> keepThisDevice(conflict)
            ConflictChoice.Drive -> keepDrive(conflict, local)
            ConflictChoice.MostRecent -> {
                val localMillis = local?.updatedInstant ?: conflict.localMillis
                if ((conflict.driveMillis ?: Long.MIN_VALUE) > localMillis) keepDrive(conflict, local) else keepThisDevice(conflict)
            }
            ConflictChoice.MergeByHand -> if (local == null) keepDrive(conflict, null) else mergeByHand(conflict, local)
        }
    }

    // The sync row becomes Drive's side, so this device's note is the only change
    private suspend fun setRowToDriveSide(conflict: DriveConflictEntity) {
        val fileId = conflict.driveFileId
        if (fileId == null) {
            dao.deleteNoteSyncRow(conflict.noteUuid) // Drive has no file left: the note goes as a new one
        } else {
            val existingNote = dao.note(conflict.noteUuid)
            val cachedRemote = dao.remoteFile(fileId)?.toDriveFile()
            dao.upsertNoteSyncRow(
                NoteSyncEntity(
                    uuid = conflict.noteUuid,
                    fileId = fileId,
                    revision = conflict.driveRevision,
                    title = conflict.driveTitle,
                    content = conflict.driveText,
                    folderUuid = conflict.driveFolderUuid,
                    deleted = conflict.driveDeleted,
                    version = cachedRemote?.version.orEmpty(),
                    mediaStorage = cachedRemote?.mediaStorage ?: existingNote?.mediaStorage ?: MEDIA_STORAGE_LOCAL,
                    icon = cachedRemote?.noteIcon ?: existingNote?.icon,
                    iconColor = cachedRemote?.noteIconColor ?: existingNote?.iconColor,
                )
            )
        }
    }

    private suspend fun keepThisDevice(conflict: DriveConflictEntity) {
        val externalMeta = versionHistory?.externalConflictMeta(accountKey, conflict.noteUuid)
        if (externalMeta?.driveNotPushed != true) {
            setRowToDriveSide(conflict)
        }
        dao.deleteConflict(conflict.noteUuid)
        versionHistory?.clearExternalConflict(accountKey, conflict.noteUuid)
    }

    // The sync row becomes this device's note, with no revision Drive can have, so Drive's side is
    // the only change
    private suspend fun keepDrive(conflict: DriveConflictEntity, local: SyncedNoteRow?) {
        val externalMeta = versionHistory?.externalConflictMeta(accountKey, conflict.noteUuid)
        if (externalMeta?.driveNotPushed == true) {
            if (local == null) {
                dao.deleteNoteSyncRow(conflict.noteUuid)
            } else {
                // Drive still holds the newer user version while conflict.driveText holds the stale
                // INBOX.md proposal: apply it locally and leave noteSync unchanged so the next sync pushes it.
                if (!writeDriveSide(conflict)) return
            }
            dao.deleteConflict(conflict.noteUuid)
            versionHistory?.clearExternalConflict(accountKey, conflict.noteUuid)
            return
        }
        if (local == null) {
            dao.deleteNoteSyncRow(conflict.noteUuid) // gone here: Drive's comes back as a new note
        } else if (conflict.driveFileId == null && conflict.driveMillis == null) {
            dropLocal(local) // Drive's side is a deletion for good
        } else if (conflict.driveFileId == null) {
            // Its file went with an old « Noteelus » folder: Drive's text is only in the conflict
            if (!writeDriveSide(conflict)) return
            dao.deleteNoteSyncRow(conflict.noteUuid)
        } else {
            // Not null: the two branches above took the conflicts without a Drive file
            val driveFileId = checkNotNull(conflict.driveFileId)
            val targetPlace = places()[conflict.driveFolderUuid]
            val cachedRemote = dao.remoteFile(driveFileId)?.toDriveFile()
            val mediaStorage = cachedRemote?.mediaStorage ?: local.mediaStorage
            val icon = cachedRemote?.noteIcon ?: local.icon
            val iconColor = cachedRemote?.noteIconColor ?: local.iconColor
            if (writeDriveSide(conflict)) {
                dao.upsertNoteSyncRow(
                    NoteSyncEntity(
                        uuid = conflict.noteUuid,
                        fileId = driveFileId,
                        revision = if (targetPlace != null) conflict.driveRevision else "",
                        title = conflict.driveTitle,
                        content = conflict.driveText,
                        folderUuid = if (targetPlace != null) conflict.driveFolderUuid else local.folderUuid,
                        deleted = conflict.driveDeleted,
                        version = cachedRemote?.version.orEmpty(),
                        mediaStorage = mediaStorage,
                        icon = icon,
                        iconColor = iconColor,
                    )
                )
                if (externalMeta?.externalEdit == true && targetPlace != null) {
                    tryAcknowledgeExternalRevision(conflict)
                }
            } else {
                dao.upsertNoteSyncRow(
                    NoteSyncEntity(
                        uuid = conflict.noteUuid,
                        fileId = driveFileId,
                        revision = "",
                        title = local.title,
                        content = local.content,
                        folderUuid = local.folderUuid,
                        deleted = local.deletedAt != null,
                        mediaStorage = local.mediaStorage,
                        icon = local.icon,
                        iconColor = local.iconColor,
                    )
                )
            }
        }
        dao.deleteConflict(conflict.noteUuid)
        versionHistory?.clearExternalConflict(accountKey, conflict.noteUuid)
    }

    private suspend fun tryAcknowledgeExternalRevision(conflict: DriveConflictEntity) {
        val fileId = conflict.driveFileId ?: return
        if (conflict.driveRevision.isBlank()) return
        try {
            val remote = drive.fileMetadata(fileId) ?: return
            if (remote.revision != conflict.driveRevision) return
            val expectedMd5 = md5Hex(conflict.driveText)
            if (remote.appProperties[NOTE_CONTENT_MD5]?.equals(expectedMd5, ignoreCase = true) == true) return
            val updated = drive.update(
                fileId = fileId,
                appProperties = mapOf(
                    NOTE_CONTENT_MD5 to expectedMd5,
                    NOTE_EDITED_AT to (conflict.driveMillis ?: now()).toString(),
                    NOTE_SYNC_ID to nextNoteSyncId(remote),
                ),
            )
            cacheMutex.withLock {
                if (dao.remoteFile(fileId) != null) {
                    dao.upsertRemoteFiles(listOf(updated.toRemoteEntity(accountKey)))
                }
            }
            val currentNote = dao.note(conflict.noteUuid)
            dao.upsertNoteSyncRow(
                NoteSyncEntity(
                    uuid = conflict.noteUuid,
                    fileId = updated.id,
                    revision = updated.revision,
                    title = conflict.driveTitle,
                    content = conflict.driveText,
                    folderUuid = conflict.driveFolderUuid,
                    deleted = conflict.driveDeleted,
                    version = updated.version,
                    mediaStorage = currentNote?.mediaStorage ?: MEDIA_STORAGE_LOCAL,
                    icon = currentNote?.icon,
                    iconColor = currentNote?.iconColor,
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: DriveException) {
            // Best effort only: local note and sync row already reflect the accepted Drive version.
        }
    }

    // Drive's side of the conflict into the note, as a download is. false when keys typed since win
    private suspend fun writeDriveSide(conflict: DriveConflictEntity): Boolean {
        val places = places()
        val read = dao.note(conflict.noteUuid)
        val cachedRemote = conflict.driveFileId?.let { dao.remoteFile(it)?.toDriveFile() }
        val target = NoteState(
            title = conflict.driveTitle,
            content = conflict.driveText,
            folderUuid = conflict.driveFolderUuid,
            deleted = conflict.driveDeleted,
            mediaStorage = cachedRemote?.mediaStorage ?: read?.mediaStorage ?: MEDIA_STORAGE_LOCAL,
            icon = cachedRemote?.noteIcon ?: read?.icon,
            iconColor = cachedRemote?.noteIconColor ?: read?.iconColor,
        )
        var before: SyncedNoteRow? = null
        val written = session.holdForDrive {
            val current = dao.note(conflict.noteUuid) ?: return@holdForDrive false
            before = current
            writeNote(current, target, places[target.folderUuid] ?: current.place, conflict.driveMillis ?: now())
        }
        if (written) {
            dao.restoreFoldersOfLiveNotes(now())
            val prev = before
            if (prev != null && (prev.title != target.title || prev.content != target.content)) {
                versionHistory?.recordSnapshot(
                    noteUuid = prev.uuid,
                    title = prev.title,
                    content = prev.content,
                    noteUpdatedMillis = prev.updatedInstant,
                    savedAtMillis = now(),
                    reason = NoteSnapshotReason.CONFLICT_DRIVE,
                )
            }
        }
        return written
    }

    // Both texts in the note, out of the Corbeille, as one step that Annuler takes back. The
    // conflict stays, and sync leaves the note alone while a marker line is left
    private suspend fun mergeByHand(conflict: DriveConflictEntity, local: SyncedNoteRow) {
        if (isStandaloneWhiteboardNote(local.content) || isStandaloneWhiteboardNote(conflict.driveText)) {
            keepBothWhiteboards(conflict, local)
            return
        }
        var beforeTitle = local.title
        var beforeContent = local.content
        var beforeUpdated = local.updatedInstant
        var mergedText = local.content
        val written = session.holdForDrive {
            val read = dao.note(local.uuid) ?: return@holdForDrive false
            beforeTitle = read.title
            beforeContent = read.content
            beforeUpdated = read.updatedInstant
            // From the text as it is now, saved keys included: none is lost to the merge
            val text = mergeWithMarkers(read.content, conflict.driveText)
            mergedText = text
            var content = read.content
            if (session.openNoteId == read.id && text != read.content) {
                if (!session.replaceOpenText(read.id, read.content, text)) return@holdForDrive false
                content = text
            }
            dao.updateNoteIfUnchanged(
                read.id, read.title, text, read.folderId, read.containerId, null, now(),
                read.title, content, read.folderId, read.containerId, read.deletedAt,
            ) == 1
        }
        if (!written) return
        if (beforeContent != mergedText) {
            versionHistory?.recordSnapshot(
                noteUuid = local.uuid,
                title = beforeTitle,
                content = beforeContent,
                noteUpdatedMillis = beforeUpdated,
                savedAtMillis = now(),
                reason = NoteSnapshotReason.CONFLICT_MERGE,
            )
        }
        dao.restoreFoldersOfLiveNotes(now())
        val externalMeta = versionHistory?.externalConflictMeta(accountKey, conflict.noteUuid)
        if (externalMeta?.driveNotPushed != true) {
            setRowToDriveSide(conflict)
        }
        dao.upsertConflict(conflict.copy(mergingByHand = true))
    }

    private suspend fun keepBothWhiteboards(conflict: DriveConflictEntity, local: SyncedNoteRow) {
        val current = dao.note(local.uuid) ?: local
        val baseTitle = conflict.driveTitle.ifBlank { current.title }.ifBlank { "Whiteboard" }
        val dupTitle = "$baseTitle (conflit)"
        val cachedRemote = conflict.driveFileId?.let { dao.remoteFile(it)?.toDriveFile() }
        val place = current.place
        val ts = now()
        dao.insertNote(
            NoteEntity(
                folderId = place.folderId,
                containerId = place.containerId,
                title = dupTitle,
                content = conflict.driveText,
                uuid = randomUUID,
                creationInstant = Instant.fromEpochMilliseconds(ts),
                updatedInstant = Instant.fromEpochMilliseconds(ts),
                position = dao.nextNotePosition(place),
                mediaStorage = cachedRemote?.mediaStorage ?: current.mediaStorage,
                icon = cachedRemote?.noteIcon ?: current.icon ?: NoteIcon.Whiteboard.wireValue,
                iconColor = cachedRemote?.noteIconColor ?: current.iconColor,
            )
        )
        dao.restoreFoldersOfLiveNotes(ts)
        keepThisDevice(conflict)
    }
}
