package com.melanoxy.noteelus.data.drive

import androidx.room3.withWriteTransaction
import com.melanoxy.noteelus.core.crypto.CONTAINER_KEY_EXTENSION
import com.melanoxy.noteelus.core.crypto.KeyFileFacts
import com.melanoxy.noteelus.core.crypto.SEALED_FOLDER_EXTENSION
import com.melanoxy.noteelus.core.crypto.SEALED_NOTE_EXTENSION
import com.melanoxy.noteelus.core.crypto.SealedNoteBytes
import com.melanoxy.noteelus.core.crypto.sealedFolderFile
import com.melanoxy.noteelus.core.crypto.sealedFolderOf
import com.melanoxy.noteelus.core.crypto.sealedNoteFile
import com.melanoxy.noteelus.core.crypto.sealedNoteOf
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.sealed.ContainerKeyEntity
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_CROSSED
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_PLAIN_FOLDER
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_PLAIN_NOTE
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_SEALED
import com.melanoxy.noteelus.core.database.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_FOLDER
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_KEY
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_NOTE
import com.melanoxy.noteelus.core.database.entities.sealed.SealedConflictEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedSyncEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.containerColorOf
import com.melanoxy.noteelus.core.database.model.containerId
import com.melanoxy.noteelus.core.database.model.folderId
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_POSTER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SPACE
import com.melanoxy.noteelus.core.drive.DRIVE_MEDIA_KINDS
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_NOTE_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_TRACKED_KINDS
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.NOTE_ICON
import com.melanoxy.noteelus.core.drive.NOTE_ICON_COLOR
import com.melanoxy.noteelus.core.drive.SEALED_MIME_TYPE
import com.melanoxy.noteelus.core.drive.changedSinceTheListing
import com.melanoxy.noteelus.core.drive.itemUuid
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.core.drive.toDriveFile
import com.melanoxy.noteelus.core.drive.toRemoteEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.OpenContainer
import com.melanoxy.noteelus.data.notes.vault.OpenedFolder
import com.melanoxy.noteelus.data.notes.vault.OpenedNote
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.core.common.randomUUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.melanoxy.noteelus.core.platform.platformFileSystem
import okio.HashingSink
import okio.blackholeSink
import okio.buffer
import okio.use
import kotlin.time.Clock
import kotlin.time.Instant

// Set on a sealed container's folder while the device that removed its encryption fills it with
// plain items, before it turns plain: no other device takes those for edits made in clear
internal const val UNSEALING = "unsealing"

internal val EPOCH = Instant.fromEpochMilliseconds(0)

internal val DriveFile.isMarkedDeleted: Boolean get() = appProperties[FOLDER_DELETED] == "1"
internal val DriveFile.isUnsealing: Boolean get() = appProperties[UNSEALING] == "1"
internal val DriveFile.noteFolder: String? get() = appProperties[DRIVE_SEALED_NOTE_FOLDER]?.takeIf { it.isNotEmpty() }
internal val DriveFile.editedMillis: Long get() = appProperties[NOTE_EDITED_AT]?.toLongOrNull() ?: modifiedTime.toEpochMilliseconds()

internal fun NoteEntity.sha(): String = sha256Hex(sealedNoteFile(checkNotNull(sealedHead), checkNotNull(sealedBody)))
internal fun SealedNoteBytes.sha(): String = sha256Hex(sealedNoteFile(head, body))
internal fun folderSha(head: ByteArray): String = sha256Hex(sealedFolderFile(head))

private val NoteEntity.place: NotePlace get() = folderId?.let { NotePlace.Folder(it) } ?: NotePlace.Container(checkNotNull(containerId))

// What the listing holds of the encrypted containers: their folders of « Noteelus », and in each
// its key file, folders and notes by uuid. Two files of one uuid (a create whose answer was lost,
// made again): the one sync knows, otherwise the oldest, as the plain pass does
internal class SealedTree(
    rootId: String,
    files: List<DriveFile>,
    knownFolders: Map<String, String?>,
    validRoots: Set<String> = setOf(rootId),
) {
    val byId: Map<String, DriveFile> = files.associateBy { it.id }
    private val children: Map<String, List<DriveFile>> = files.flatMap { file -> file.parents.map { it to file } }.groupBy({ it.first }, { it.second })

    val sealedContainers: Map<String, DriveFile> =
        pick(files.filter { it.kind == DRIVE_KIND_SEALED_CONTAINER && it.parents.any { p -> p in validRoots } }, knownFolders)

    // Plain containers by uuid, all of them: an old app's re-creation beside the sealed one
    val plainContainers: Map<String, List<DriveFile>> = files
        .filter { it.kind == DRIVE_KIND_CONTAINER && it.parents.any { p -> p in validRoots } && it.appProperties[FOLDER_GONE] != "1" && it.itemUuid != null }
        .groupBy { it.itemUuid!! }

    fun childrenOf(folderId: String): List<DriveFile> = children[folderId].orEmpty()

    fun keyOf(folderId: String, knownId: String?): DriveFile? =
        childrenOf(folderId).filter { it.kind == DRIVE_KIND_CONTAINER_KEY }.let { keys -> keys.firstOrNull { it.id == knownId } ?: keys.minByOrNull { it.createdTime } }

    fun sealedOf(folderId: String, kind: String, known: Map<String, String?>): Map<String, DriveFile> =
        pick(childrenOf(folderId).filter { it.kind == kind }, known)

    // Every plain folder and note under a folder, at any depth, those in Drive's trash too
    fun plainUnder(folderId: String): List<DriveFile> {
        val found = mutableListOf<DriveFile>()
        val toSee = ArrayDeque(listOf(folderId))
        val seen = mutableSetOf(folderId)
        while (toSee.isNotEmpty()) {
            for (child in childrenOf(toSee.removeFirst())) {
                if (child.kind == DRIVE_KIND_NOTE) found += child
                if (child.kind == DRIVE_KIND_FOLDER && seen.add(child.id)) {
                    found += child
                    toSee += child.id
                }
            }
        }
        return found
    }

    private fun pick(files: List<DriveFile>, known: Map<String, String?>): Map<String, DriveFile> =
        files.filter { it.itemUuid != null }.groupBy { it.itemUuid!! }.mapValues { (uuid, same) ->
            same.firstOrNull { it.id == known[uuid] } ?: same.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })
        }
}

// Google Drive's pass of the encrypted containers (docs/design/encrypted-containers.md, §6): their
// sealed bytes both ways, locked or not, compared by their SHA-256 here and their revision on
// Drive, never by their text; nothing is opened but what the owner's open container lets open (a
// conflict, a text that came in clear). Every change is saved in the sync rows as soon as Drive
// took it, so a sync cut anywhere is finished by the next. Around the plain pass of DriveSyncEngine:
// beforePlainPass first (a container another device encrypted or opened back), pass after it
internal class SealedDrivePass(
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val session: NoteEditorSession,
    private val vault: ContainerVault,
    private val clock: Clock = Clock.System,
    accountDriveDao: DriveDao = database.driveDao(),
    private val accountKey: String = "",
    private val cacheMutex: Mutex = Mutex(),
) {
    private val rawSealedDao = database.sealedDao()
    private val driveDao = accountDriveDao
    private val rawDriveDao = (accountDriveDao as? AccountDriveDao)?.raw ?: accountDriveDao
    private val dao = if (accountKey.isEmpty() && accountDriveDao !is AccountDriveDao) {
        rawSealedDao
    } else {
        AccountSealedDao(
            rawSealedDao,
            accountDriveDao as? AccountDriveDao ?: AccountDriveDao(database.driveDao(), accountKey),
            accountKey,
        )
    }

    private fun now(): Long = clock.now().toEpochMilliseconds()

    private suspend fun cacheRemote(file: DriveFile): DriveFile {
        if (file.kind in DRIVE_TRACKED_KINDS) {
            cacheMutex.withLock { driveDao.upsertRemoteFiles(listOf(file.toRemoteEntity(accountKey))) }
        }
        return file
    }

    private suspend fun uncacheRemote(fileId: String) {
        cacheMutex.withLock { driveDao.deleteRemoteFiles(listOf(fileId)) }
    }

    // A crossing of the border made on another device, and the old sealed files of this device's own
    val crossings = DriveCrossings(drive, database, session, vault, accountDriveDao, accountKey) { now() }

    // ---- BEFORE THE PLAIN PASS ----

    // The containers whose encryption this device removed and whose Drive folder is still sealed, by
    // uuid: the plain pass fills that very folder, its kind left sealed until all of it is up
    suspend fun beforePlainPass(
        rootId: String,
        files: List<DriveFile>,
        spaceContext: DriveSpaceContext = DriveSpaceContext.Legacy,
    ): Map<String, DriveFile> {
        crossings.startPass()
        val rows = dao.sealedSyncRowsOfKind(SEALED_CONTAINER).associateBy { it.uuid }
        val validRoots = if (!spaceContext.active) setOf(rootId) else spaceContext.spaceUuidOfFolderId.keys + rootId
        val tree = SealedTree(rootId, files, rows.mapValues { it.value.fileId }, validRoots)
        val containers = driveDao.allContainers()
        val unsealing = mutableMapOf<String, DriveFile>()
        for (container in containers) {
            val row = rows[container.uuid]
            when {
                // Its encryption removed here, the mirror on Drive to finish
                !container.isEncrypted && row != null -> {
                    val folder = row.fileId?.let { tree.byId[it] }
                    if (folder == null || folder.kind != DRIVE_KIND_SEALED_CONTAINER) {
                        // Plain already, or gone: what was sealed in it goes, after the plain pass
                        dao.deleteSealedSyncRow(SEALED_CONTAINER, container.uuid)
                    } else {
                        unsealing[container.uuid] = if (folder.isUnsealing) folder else cacheRemote(drive.update(folder.id, appProperties = mapOf(UNSEALING to "1")))
                    }
                }
                // Encrypted on another device: turned into an encrypted one here (§6)
                !container.isEncrypted -> {
                    val folder = tree.sealedContainers[container.uuid] ?: continue
                    val key = tree.keyOf(folder.id, null) ?: continue
                    handOff(container, folder, key, tree)
                }
                // Its encryption removed on another device: its known folder turned plain
                row != null && !row.isOldPlainFile -> {
                    val folder = row.fileId?.let { tree.byId[it] } ?: continue
                    if (folder.kind == DRIVE_KIND_CONTAINER) openedElsewhere(container, folder, tree)
                }
            }
        }
        // What crossed the border on another device: out of both passes until the sealed pass takes it
        crossings.find(rootId, files, tree, unsealing.values, validRoots, spaceContext)
        return unsealing
    }

    private class Twin(val file: DriveFile, val bytes: SealedNoteBytes)

    // A container this device holds in clear, which another device encrypted (§6): it takes the key
    // file and is locked here. Each folder and note unchanged since its last sync is replaced by its
    // sealed twin; one changed here or new is kept aside in clear (waitsForSeal), hidden, and sealed
    // at the first unlock here, then sent as an edit, or set aside as a conflict when its twin
    // changed too. Every plain sync row and conflict of it goes: they hold text
    private suspend fun handOff(container: ContainerEntity, folder: DriveFile, keyFile: DriveFile, tree: SealedTree) {
        val keyText = drive.download(keyFile.id)
        val folderTwins = tree.sealedOf(folder.id, DRIVE_KIND_SEALED_FOLDER, emptyMap())
        val noteTwins = tree.sealedOf(folder.id, DRIVE_KIND_SEALED_NOTE, emptyMap())
        // Drive's bytes of the twins of what is here, read before anything is written
        val folderBytes = dao.foldersOfContainer(container.id).mapNotNull { local ->
            folderTwins[local.uuid]?.let { twin -> sealedFolderOf(drive.download(twin.id))?.let { local.uuid to (twin to it) } }
        }.toMap()
        val noteBytes = dao.notesOfContainer(container.id).mapNotNull { local ->
            noteTwins[local.uuid]?.let { twin -> sealedNoteOf(drive.download(twin.id))?.let { local.uuid to Twin(twin, it) } }
        }.toMap()
        val folderIds = dao.foldersOfContainer(container.id).map { it.id }.toSet()
        val noteIds = dao.notesOfContainer(container.id).map { it.id }.toSet()
        // Its notes are sealed twins from now on: the plain files they name wait for its unlock
        vault.sealedNotesCome(container.uuid)
        // In the session's order: its open note saved and left first, so that nothing of it is
        // written in clear after this
        session.leaveContainer(
            isInIt = { place -> place.containerId == container.id || place.folderId in folderIds },
            isItsNote = { it in noteIds },
            wipe = { database.withWriteTransaction { handOffRows(container, folder, keyFile, keyText, folderBytes, noteBytes, tree.byId.keys) } },
        )
        vault.compact()
    }

    private suspend fun handOffRows(
        container: ContainerEntity,
        folder: DriveFile,
        keyFile: DriveFile,
        keyText: String,
        folderBytes: Map<String, Pair<DriveFile, ByteArray>>,
        noteBytes: Map<String, Twin>,
        listed: Set<String>,
    ) {
        val now = dao.container(container.id)?.takeIf { !it.isEncrypted } ?: return
        val folders = dao.foldersOfContainer(now.id)
        val notes = dao.notesOfContainer(now.id)
        val folderSync = dao.folderSyncRowsOf(folders.map { it.uuid }).associateBy { it.uuid }
        val noteSync = dao.noteSyncRowsOf(notes.map { it.uuid }).associateBy { it.uuid }
        val uuidOfFolder = folders.associate { it.id to it.uuid }
        // The container first: the database refuses a sealed row in a plain one
        dao.setEncrypted(now.id, true)
        dao.upsertKey(ContainerKeyEntity(now.uuid, keyText))
        dao.upsertSealedSync(
            SealedSyncEntity(
                now.uuid, SEALED_CONTAINER, now.uuid, fileId = folder.id, deleted = folder.isMarkedDeleted,
                name = folder.name, color = folder.appProperties[CONTAINER_COLOR] ?: ContainerColor.Grey.name,
            )
        )
        dao.upsertSealedSync(SealedSyncEntity(now.uuid, SEALED_KEY, now.uuid, fileId = keyFile.id, revision = keyFile.revision, bytesSha256 = sha256Hex(keyText)))
        for (local in folders) {
            val base = folderSync[local.uuid]
            val twin = folderBytes[local.uuid]
            if (base != null && twin != null && local.name == base.name) {
                dao.putSealedFolderTwin(local.id, twin.second, local.deletedAt?.toEpochMilliseconds())
                dao.upsertSealedSync(
                    SealedSyncEntity(local.uuid, SEALED_FOLDER, now.uuid, fileId = twin.first.id, revision = twin.first.revision, bytesSha256 = folderSha(twin.second), deleted = base.deleted)
                )
            } else {
                dao.setFolderWaiting(local.id)
            }
            // Its plain file, should Drive still hold one: it goes once the folder is sealed there
            base?.let { dao.upsertDeleteForGood(DriveDeleteForGoodEntity(it.fileId, now.uuid, local.uuid, DELETE_PLAIN_FOLDER)) }
        }
        for (local in notes) {
            val base = noteSync[local.uuid]
            val folderUuid = local.folderId?.let { uuidOfFolder[it] } ?: now.uuid
            val parent = local.folderId?.let { uuidOfFolder[it] }
            val isUnchanged = base != null && base.title == local.title && base.content == local.content && base.folderUuid == folderUuid &&
                base.deleted == (local.deletedAt != null)
            val twin = noteBytes[local.uuid]
            var keepsPlainBase = false
            when {
                // Its plain file still on Drive: the encrypting device has not taken it in yet (it was
                // made or edited in clear meanwhile) or not deleted it yet. Kept aside as it is, a twin
                // or not: the twin was sealed from that device's text, which may not hold this one,
                // and this device's own step 3 would then delete the one copy (the review of K5)
                isUnchanged && base!!.fileId in listed -> dao.setNoteWaiting(local.id)
                isUnchanged && twin != null -> {
                    dao.putSealedTwin(local.id, twin.bytes.head, twin.bytes.body, local.deletedAt?.toEpochMilliseconds())
                    dao.upsertSealedSync(
                        SealedSyncEntity(local.uuid, SEALED_NOTE, now.uuid, parent, twin.file.id, twin.file.revision, twin.bytes.sha(), deleted = base!!.deleted)
                    )
                }
                // Deleted on Drive, unchanged here: to the Corbeille, with a tombstone so unlocking it
                // does not immediately recreate it on Drive
                isUnchanged -> {
                    dao.setNoteWaiting(local.id)
                    if (local.deletedAt == null) dao.trashWaitingNote(local.id, now())
                    dao.upsertSealedSync(
                        SealedSyncEntity(local.uuid, SEALED_NOTE, now.uuid, parent, fileId = null, bytesSha256 = null, deleted = true)
                    )
                }
                else -> {
                    dao.setNoteWaiting(local.id)
                    if (twin != null) {
                        val sha = twin.bytes.sha()
                        val driveParent = twin.file.noteFolder
                        dao.upsertSealedSync(SealedSyncEntity(local.uuid, SEALED_NOTE, now.uuid, driveParent, twin.file.id, twin.file.revision, sha, twin.file.trashed))
                        dao.upsertSealedConflict(
                            SealedConflictEntity(
                                local.uuid, now.uuid, twin.file.id, twin.file.revision, sha, driveParent, twin.file.trashed,
                                twin.bytes.head, twin.bytes.body, driveParent, twin.file.trashed, plainBase = true,
                            )
                        )
                        keepsPlainBase = base != null
                    }
                }
            }
            if (!keepsPlainBase) dao.deleteNoteSyncRows(listOf(local.uuid))
            base?.fileId?.takeIf { it.isNotEmpty() }?.let {
                dao.upsertDeleteForGood(DriveDeleteForGoodEntity(it, now.uuid, local.uuid, DELETE_PLAIN_NOTE, base.revision, plainVersion = base.version.ifEmpty { null }))
            }
        }
        dao.deleteFolderSyncRows(folders.map { it.uuid })
        dao.deleteConflicts(notes.map { it.uuid })
        dao.deleteContainerSyncRow(now.uuid)
    }

    // A container encrypted here whose known Drive folder another device turned plain: it removed
    // the encryption. Locked here with nothing of it changed since its last sync, and none of this
    // device's sealed edits left on Drive unseen by that device, its rows go and the plain pass
    // brings its notes back as plain ones. Open here, it is opened in place with the key in hand,
    // and the plain pass matches each note by uuid: an edit made here becomes an edit or a conflict.
    // Locked with something changed: it waits for the unlock
    private suspend fun openedElsewhere(container: ContainerEntity, folder: DriveFile, tree: SealedTree) {
        // Its notes leave the encryption here too: only once its password was typed here for it (the
        // owner's decision of 14 November). Until then it stays encrypted here, out of both passes
        // (its folder is plain on Drive and its row is not an old plain file: the sealed pass leaves
        // it), so that a folder's kind changed on Drive by someone who can write the account never
        // opens it here, nor sends its notes in clear
        if (!crossings.isApprovedWhole(container, folder)) {
            crossings.awaitThePasswordForAll(container, dao.notesOfContainer(container.id).filter { !it.waitsForSeal }.map { it.uuid }, folder)
            return
        }
        val rows = dao.sealedSyncRows(container.uuid).associateBy { it.kind to it.uuid }
        val leftOnDrive = tree.childrenOf(folder.id).filter { it.kind == DRIVE_KIND_SEALED_NOTE }
        val mineLeft = leftOnDrive.filter { file -> file.itemUuid?.let { rows[SEALED_NOTE to it] }?.revision == file.revision }
        if (vault.isOpen(container.uuid)) {
            if (vault.openInPlaceForDrive(container.id) != com.melanoxy.noteelus.data.notes.vault.VaultAnswer.Done) return
            crossings.followed(container.uuid)
            // What this device had sent is in its rows, opened now
            mineLeft.forEach {
                drive.delete(it.id)
                uncacheRemote(it.id)
            }
            return
        }
        if (mineLeft.isNotEmpty() || hasChangesHere(container, rows)) return
        // A file sealed here and never up (its upload cut), nor plain in « Pièces jointes »:
        // the only copy anywhere (the sealed copy in the unsealing folder is still encrypted under
        // the deleted key and cannot be decrypted once the key is gone!). It waits for the unlock,
        // which opens it into a plain file the files' pass sends (C1 + K5)
        val filesHere = vault.sealedFiles?.sealedFileUuids(container.uuid).orEmpty()
        if (filesHere.isNotEmpty()) {
            val plainThere = drive.listAttachments()
                .mapNotNull { it.appProperties[DRIVE_STORED_NAME]?.substringBefore('.')?.lowercase() }
                .toSet()
            if ((filesHere - plainThere).isNotEmpty()) return
        }
        database.withWriteTransaction {
            val now = dao.container(container.id)?.takeIf { it.isEncrypted } ?: return@withWriteTransaction
            dao.deleteContainerRows(now.id)
            dao.deleteKey(now.uuid)
            dao.deleteSealedSyncRows(now.uuid)
            dao.deleteSealedConflictsOf(now.uuid)
            dao.setEncrypted(now.id, false)
        }
        crossings.followed(container.uuid)
        vault.forgetSealedFiles(container.uuid)
    }

    // Whether a row of the container differs from what its last sync saw, or waits
    private suspend fun hasChangesHere(container: ContainerEntity, rows: Map<Pair<String, String>, SealedSyncEntity>): Boolean {
        if (dao.sealedConflicts().any { it.containerUuid == container.uuid }) return true
        val folders = dao.foldersOfContainer(container.id)
        val uuidOfFolder = folders.associate { it.id to it.uuid }
        return folders.any { folder ->
            val row = rows[SEALED_FOLDER to folder.uuid]
            folder.waitsForSeal || row == null || row.isOldPlainFile || folderSha(checkNotNull(folder.sealedHead)) != row.bytesSha256 ||
                (folder.deletedAt != null) != row.deleted
        } || dao.notesOfContainer(container.id).any { note ->
            val row = rows[SEALED_NOTE to note.uuid]
            note.waitsForSeal || row == null || row.isOldPlainFile || note.sha() != row.bytesSha256 ||
                note.folderId?.let { uuidOfFolder[it] } != row.parentUuid || (note.deletedAt != null) != row.deleted
        }
    }

    // Whether any encrypted container here has a local change to send to Drive
    suspend fun hasChangesToPush(): Boolean {
        if (dao.deleteForGoodRows().isNotEmpty()) return true
        val keptOut = keptOutOfDrive.value
        val containers = driveDao.allContainers().associateBy { it.uuid }
        val containerRows = dao.sealedSyncRowsOfKind(SEALED_CONTAINER).associateBy { it.uuid }
        if (containerRows.values.any { !it.isOldPlainFile && containers[it.uuid]?.isEncrypted != true }) return true
        val allSpacesForAcc = if (rawDriveDao.allSpaces().isNotEmpty()) rawDriveDao.allSpacesForAccount(accountKey) else emptyList()
        val spacesMode = rawDriveDao.allSpaces().isNotEmpty()
        val spaceUuidById = allSpacesForAcc.associate { it.id to it.uuid }
        val defaultSpaceUuid = (allSpacesForAcc.firstOrNull { it.deletedAt == null } ?: allSpacesForAcc.firstOrNull())?.uuid
        for (container in containers.values) {
            if (!container.isEncrypted || container.uuid in keptOut) continue
            val row = containerRows[container.uuid]?.takeIf { !it.isOldPlainFile } ?: return true
            val localSpaceUuid = if (spacesMode) container.spaceId?.let { spaceUuidById[it] } ?: defaultSpaceUuid else null
            val rowSpaceUuid = if (spacesMode) row.parentUuid ?: defaultSpaceUuid else null
            if (container.name != row.name || container.color.name != row.color || (container.deletedAt != null) != row.deleted || localSpaceUuid != rowSpaceUuid) return true
            val rows = dao.sealedSyncRows(container.uuid).associateBy { it.kind to it.uuid }
            if (rows.values.any { !it.isOldPlainFile && it.fileId == null }) return true
            val keyText = dao.key(container.uuid)?.keyFile
            if (keyText != null) {
                val keyBase = rows[SEALED_KEY to container.uuid]
                if (keyBase == null || keyBase.isOldPlainFile || sha256Hex(keyText) != keyBase.bytesSha256) return true
            }
            val folders = dao.foldersOfContainer(container.id)
            val folderUuids = folders.map { it.uuid }.toSet()
            if (rows.values.any { !it.isOldPlainFile && it.kind == SEALED_FOLDER && it.uuid !in folderUuids }) return true
            val uuidOfFolder = folders.associate { it.id to it.uuid }
            if (folders.any { folder ->
                    val base = rows[SEALED_FOLDER to folder.uuid]
                    !folder.waitsForSeal && (base == null || base.isOldPlainFile || folderSha(checkNotNull(folder.sealedHead)) != base.bytesSha256 ||
                        (folder.deletedAt != null) != base.deleted)
                }) return true
            val notes = dao.notesOfContainer(container.id)
            val noteUuids = notes.map { it.uuid }.toSet()
            if (rows.values.any { !it.isOldPlainFile && it.kind == SEALED_NOTE && it.uuid !in noteUuids }) return true
            val conflicts = dao.sealedConflicts().filter { it.containerUuid == container.uuid }.associateBy { it.noteUuid }
            if (notes.any { note ->
                    if (note.waitsForSeal || note.uuid in conflicts) false
                    else {
                        val base = rows[SEALED_NOTE to note.uuid]
                        base == null || base.isOldPlainFile || note.sha() != base.bytesSha256 ||
                            note.folderId?.let { uuidOfFolder[it] } != base.parentUuid || (note.deletedAt != null) != base.deleted
                    }
                }) return true
        }
        return false
    }

    // ---- AFTER THE PLAIN PASS ----

    // The files made in this sync, by the plain pass and by this one: on Drive, not in the listing
    private val made = mutableSetOf<String>()

    // The containers encrypted here that Drive holds under another device's key, by uuid, as the
    // last whole pass found them: kept out of Drive, and said to the owner
    val keptOutOfDrive = MutableStateFlow<Set<String>>(emptySet())
    private val keptOut = mutableSetOf<String>()

    private fun isOnDrive(fileId: String?, tree: SealedTree) = fileId != null && (fileId in tree.byId || fileId in made)

    suspend fun pass(
        rootId: String,
        files: List<DriveFile>,
        unsealing: Map<String, DriveFile>,
        madeByThePlainPass: Set<String> = emptySet(),
        spaceContext: DriveSpaceContext = DriveSpaceContext.Legacy,
    ): Set<String> {
        made.clear()
        made += madeByThePlainPass
        keptOut.clear()
        val deletedFolders = mutableSetOf<String>()
        val validRoots = if (!spaceContext.active) setOf(rootId) else spaceContext.spaceUuidOfFolderId.keys + rootId
        var containerRows = dao.sealedSyncRowsOfKind(SEALED_CONTAINER)
        var tree = SealedTree(rootId, files, containerRows.associate { it.uuid to it.fileId }, validRoots)
        val containers = driveDao.allContainers().associateBy { it.uuid }
        for ((uuid, folder) in unsealing) containers[uuid]?.let { finishUnsealing(it, folder, tree) }
        // The sealed items of a removed encryption whose folder never turned, or whose container is
        // gone: nothing waits for them. Before anything else, so that a container encrypted again
        // never takes them, sealed under its old key, for its own
        // Each only as this device left it: one another device sealed an edit into since is that
        // device's to take in, never deleted from here
        val stillUnsealing = dao.sealedSyncRowsOfKind(SEALED_CONTAINER).filter { containers[it.uuid]?.isEncrypted == false }.map { it.uuid }.toSet()
        val deleted = dao.deleteForGoodRows().filter { it.kind == DELETE_SEALED && it.containerUuid !in stillUnsealing }.onEach { deletion ->
            val file = tree.byId[deletion.fileId]
            if (file != null && deletion.revision != null && file.revision != deletion.revision) dao.deleteDeleteForGood(deletion.fileId)
            else deleteForGood(deletion)
        }
        if (deleted.isNotEmpty()) {
            val gone = deleted.map { it.fileId }.toSet()
            containerRows = dao.sealedSyncRowsOfKind(SEALED_CONTAINER)
            tree = SealedTree(rootId, files.filter { it.id !in gone }, containerRows.associate { it.uuid to it.fileId }, validRoots)
        }
        for (row in containerRows) if (row.uuid !in containers) containerDeletedHere(row, tree, deletedFolders)
        for ((uuid, folder) in tree.sealedContainers) {
            if (uuid !in containers && containerRows.none { it.uuid == uuid }) importContainer(uuid, folder, tree, spaceContext)
        }
        // The crossings made on another device, now that the places they go to are here
        crossings.take(tree)
        for (container in driveDao.allContainers().filter { it.isEncrypted }) syncContainer(container, tree, rootId, spaceContext)
        // This device's own: the sealed files they left, once their new side is up
        crossings.finishMine(tree) { isOnDrive(it, tree) }
        keptOutOfDrive.value = keptOut.toSet()
        return deletedFolders
    }

    // A container that came sealed from Drive, with its key file: locked here, its folders and notes
    // follow in the same pass
    private suspend fun importContainer(uuid: String, folder: DriveFile, tree: SealedTree, spaceContext: DriveSpaceContext) {
        if (uuid.isBlank() || uuid == "." || uuid == ".." || '/' in uuid || '\\' in uuid || ':' in uuid || uuid.any { it.code < 0x20 }) return
        if (dao.containerByUuid(uuid) != null) return
        val key = tree.keyOf(folder.id, null) ?: return
        val keyText = drive.download(key.id)
        val color = folder.appProperties[CONTAINER_COLOR] ?: ContainerColor.Grey.name
        val isKeychain = folder.appProperties[CONTAINER_KEYCHAIN] == "1"
        val spaceUuid = spaceContext.remoteSpaceUuidOf(folder)
        val spaceId = spaceContext.localSpaceIdForRemoteUuid(spaceUuid)
        if (accountKey.isNotEmpty() && spaceId == null) return
        database.withWriteTransaction {
            if (dao.containerByUuid(uuid) != null) return@withWriteTransaction
            driveDao.insertContainer(
                ContainerEntity(
                    name = folder.name, color = containerColorOf(color), uuid = uuid,
                    deletedAt = if (folder.isMarkedDeleted) folder.modifiedTime else null,
                    updatedInstant = folder.modifiedTime, creationInstant = folder.createdTime,
                    position = driveDao.nextContainerPosition(spaceId), spaceId = spaceId, isEncrypted = true,
                    isKeychain = isKeychain,
                )
            )
            dao.upsertKey(ContainerKeyEntity(uuid, keyText))
            dao.upsertSealedSync(
                SealedSyncEntity(
                    uuid, SEALED_CONTAINER, uuid, parentUuid = spaceUuid, fileId = folder.id,
                    deleted = folder.isMarkedDeleted, name = folder.name, color = color,
                )
            )
            dao.upsertSealedSync(SealedSyncEntity(uuid, SEALED_KEY, uuid, fileId = key.id, revision = key.revision, bytesSha256 = sha256Hex(keyText)))
        }
    }

    // An encrypted container deleted for good here (the Corbeille emptied): its whole folder goes
    // for good, its revisions with it, unless something in it changed on Drive since: then it comes
    // back, locked, as on a device that never had it. A folder never turned sealed held this
    // device's notes in clear: it goes whatever another device did there
    private suspend fun containerDeletedHere(row: SealedSyncEntity, tree: SealedTree, deletedFolders: MutableSet<String>) {
        val folder = row.fileId?.let { tree.byId[it] }
        if (folder != null) {
            val rows = dao.sealedSyncRows(row.uuid).associateBy { it.kind to it.uuid }
            val sealedChangedThere = folder.isMarkedDeleted != row.deleted || tree.childrenOf(folder.id).any { file ->
                val kind = when (file.kind) {
                    DRIVE_KIND_SEALED_NOTE -> SEALED_NOTE
                    DRIVE_KIND_SEALED_FOLDER -> SEALED_FOLDER
                    else -> return@any false
                }
                val known = file.itemUuid?.let { rows[kind to it] }
                known == null ||
                    known.fileId != file.id ||
                    known.revision != file.revision ||
                    (kind == SEALED_NOTE && (file.trashed != known.deleted || file.noteFolder != known.parentUuid)) ||
                    (kind == SEALED_FOLDER && file.isMarkedDeleted != known.deleted)
            }
            val plainChangedThere = if (row.isOldPlainFile) {
                val folderRows = driveDao.folderSyncRows().associateBy { it.uuid }
                val noteRows = driveDao.noteSyncRows().associateBy { it.uuid }
                val deletionsByFileId = dao.deleteForGoodRows().filter { it.containerUuid == row.uuid }.associateBy { it.fileId }
                tree.plainUnder(folder.id).any { file ->
                    val uuid = file.itemUuid ?: return@any true
                    when (file.kind) {
                        DRIVE_KIND_FOLDER -> {
                            val knownSealed = rows[SEALED_FOLDER to uuid]?.takeIf { it.isOldPlainFile && it.fileId == file.id }
                            val knownDel = deletionsByFileId[file.id]?.takeIf { it.kind == DELETE_PLAIN_FOLDER }
                            val knownPlain = folderRows[uuid]?.takeIf { it.fileId == file.id }
                            when {
                                knownSealed != null || knownDel != null -> false
                                knownPlain != null -> file.isMarkedDeleted != knownPlain.deleted
                                else -> true
                            }
                        }
                        DRIVE_KIND_NOTE -> {
                            val knownSealed = rows[SEALED_NOTE to uuid]?.takeIf { it.isOldPlainFile && it.fileId == file.id }
                            val knownDel = deletionsByFileId[file.id]?.takeIf { it.kind == DELETE_PLAIN_NOTE }
                            val knownPlain = noteRows[uuid]?.takeIf { it.fileId == file.id }
                            when {
                                knownSealed != null -> knownSealed.revision != file.revision
                                knownDel != null -> knownDel.revision != null && knownDel.revision != file.revision
                                knownPlain != null -> knownPlain.revision != file.revision || file.trashed != knownPlain.deleted
                                else -> true
                            }
                        }
                        else -> false
                    }
                }
            } else {
                false
            }
            val changedThere = sealedChangedThere || plainChangedThere
            if (!changedThere) {
                if (drive.changedSinceTheListing(folder)) return
                drive.delete(folder.id)
                val cachedMediaChildren = driveDao.remoteFilesByKinds(DRIVE_MEDIA_KINDS)
                    .filter { folder.id in it.toDriveFile().parents }
                    .map { it.fileId }
                cacheMutex.withLock {
                    driveDao.deleteRemoteFiles(
                        (listOf(folder.id) + tree.childrenOf(folder.id).map { it.id } + cachedMediaChildren).distinct()
                    )
                }
                deletedFolders += folder.id
            }
        }
        // Everything remembered of it: its old plain files (gone with the folder or not) included. Not
        // the sealed file a note left when it moved out of it: that one waits for its new side
        dao.deleteForGoodRows().filter { it.containerUuid == row.uuid && it.kind != DELETE_CROSSED }.forEach { deleteForGood(it) }
        dao.deleteSealedSyncRows(row.uuid)
        dao.deleteSealedConflictsOf(row.uuid)
    }

    // ---- ONE ENCRYPTED CONTAINER ----

    private suspend fun syncContainer(container: ContainerEntity, tree: SealedTree, rootId: String, spaceContext: DriveSpaceContext) {
        var row = dao.sealedSyncRow(SEALED_CONTAINER, container.uuid)
        val rowFileId = row?.fileId
        var folder = rowFileId?.let { tree.byId[it] }
        if (folder == null && row != null && rowFileId != null && !row.isOldPlainFile) {
            val liveFolder = drive.fileMetadata(rowFileId)?.takeIf {
                !it.trashed &&
                    it.appProperties[FOLDER_GONE] != "1" &&
                    (it.kind == DRIVE_KIND_SEALED_CONTAINER || it.kind == DRIVE_KIND_CONTAINER) &&
                    it.itemUuid == container.uuid
            }
            if (liveFolder != null) {
                folder = cacheRemote(liveFolder)
            } else {
                // Its folder deleted for good on another device
                if (goneFromDrive(container)) return
                row = null
            }
        }
        if (folder == null || row == null) {
            folder = folder ?: tree.sealedContainers[container.uuid]
            val state = folder?.let {
                ContainerState(
                    it.name,
                    it.appProperties[CONTAINER_COLOR] ?: ContainerColor.Grey.name,
                    it.isMarkedDeleted,
                    spaceContext.remoteSpaceUuidOf(it),
                )
            }
            val localSpaceUuid = spaceContext.localSpaceUuidOf(container.spaceId)
            if (folder == null) {
                // Made sealed at once: it holds nothing in clear to keep for other devices, and none
                // takes it before its key file is in it
                val parent = if (spaceContext.active) {
                    localSpaceUuid?.let { spaceContext.spaceFolderIds[it] } ?: return
                } else {
                    rootId
                }
                val deleted = container.deletedAt != null
                folder = cacheRemote(
                    drive.createFolder(
                        container.name, parent,
                        mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_CONTAINER, DRIVE_UUID to container.uuid, CONTAINER_COLOR to container.color.name) +
                            (if (container.isKeychain) mapOf(CONTAINER_KEYCHAIN to "1") else emptyMap()) +
                            (if (deleted) mapOf(FOLDER_DELETED to "1") else emptyMap()),
                    )
                )
            }
            row = SealedSyncEntity(
                container.uuid, SEALED_CONTAINER, container.uuid,
                parentUuid = state?.spaceUuid ?: localSpaceUuid,
                fileId = folder.id,
                deleted = state?.deleted ?: (container.deletedAt != null),
                isOldPlainFile = folder.kind == DRIVE_KIND_CONTAINER,
                name = state?.name ?: container.name,
                color = state?.color ?: container.color.name,
            )
            dao.upsertSealedSync(row)
        }
        when (folder.kind) {
            DRIVE_KIND_SEALED_CONTAINER -> if (row.isOldPlainFile) row = row.copy(isOldPlainFile = false).also { dao.upsertSealedSync(it) }
            // Not turned yet: this device's encryption still going up
            DRIVE_KIND_CONTAINER -> if (!row.isOldPlainFile) return
            else -> return
        }
        row = mergeContainer(container, row, folder, rootId, spaceContext)
        val open = vault.openContainer(container.uuid)
        if (open != null) {
            // Kept aside by a crossing taken while it is open: sealed as the unlock does
            crossings.sealWaiting(container, open)
            settle(container, open)
        }
        // Two devices encrypted it each with its own key (§6): the one whose key file Drive got
        // first wins; this one, the second, stops before it sends anything over the first's
        if (isASecondEncryption(container, folder, tree)) {
            secondEncryption(container, folder, tree)
            keptOut += container.uuid
            return
        }
        // (§6, step 1) its key file, then every item, up into its folder
        if (!syncKey(container, folder, tree)) return
        val (goneHere, missingOnDriveFolders) = syncFolders(container, folder, tree)
        syncNotes(container, folder, tree)
        finishFolders(container, folder, tree, goneHere, missingOnDriveFolders)
        if (row.isOldPlainFile) {
            if (!isAllUp(container)) return
            // Step 2, the turn: one change of its kind, from which every device sees it sealed
            cacheRemote(drive.update(folder.id, appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_CONTAINER)))
            dao.upsertSealedSync(row.copy(isOldPlainFile = false))
        }
        // Step 3, what it held in clear. Never while another device removes the encryption: the
        // plain items going up into the folder are that device's, not edits made in clear. This
        // device's sealed edits still go up meanwhile, for that device to leave them to it
        if (!folder.isUnsealing) cleanUp(container, folder, tree, vault.openContainer(container.uuid))
    }

    // Its folder deleted for good on Drive by another device. Unchanged here, or in the Corbeille
    // here, it goes here too; otherwise it goes up again whole, in a new folder. true when it went
    private suspend fun goneFromDrive(container: ContainerEntity): Boolean {
        if (!vault.lock(container.id)) return false
        val rows = dao.sealedSyncRows(container.uuid).associateBy { it.kind to it.uuid }
        if (!hasChangesHere(container, rows)) {
            database.withWriteTransaction {
                dao.container(container.id)?.let { dao.deleteContainerForGood(it.id) }
                dao.deleteSealedSyncRows(container.uuid)
                dao.deleteSealedConflictsOf(container.uuid)
            }
            vault.disableSystemUnlock(container.uuid)
            vault.forgetSealedFiles(container.uuid)
            return true
        }
        dao.deleteSealedSyncRows(container.uuid)
        return false
    }

    // Its name, colour and place in the Corbeille: in clear on both sides, merged as a plain
    // container's are
    private suspend fun mergeContainer(
        container: ContainerEntity,
        row: SealedSyncEntity,
        folder: DriveFile,
        rootId: String,
        spaceContext: DriveSpaceContext,
    ): SealedSyncEntity {
        val localSpaceUuid = spaceContext.localSpaceUuidOf(container.spaceId)
        val driveSpaceUuid = spaceContext.remoteSpaceUuidOf(folder)
        val local = ContainerState(container.name, container.color.name, container.deletedAt != null, localSpaceUuid)
        val onDrive = ContainerState(folder.name, folder.appProperties[CONTAINER_COLOR] ?: ContainerColor.Grey.name, folder.isMarkedDeleted, driveSpaceUuid)
        val base = row.name?.let {
            val baseSpaceUuid = if (spaceContext.active) row.parentUuid ?: spaceContext.defaultSpaceUuid else null
            ContainerState(it, row.color ?: ContainerColor.Grey.name, row.deleted, baseSpaceUuid)
        } ?: onDrive
        val merged = mergeContainerStates(base, local, onDrive)
        if (merged != local) {
            val deletedAt = if (merged.deleted) container.deletedAt?.toEpochMilliseconds() ?: now() else null
            val written = if (spaceContext.active) {
                val targetSpaceId = spaceContext.localSpaceIdForRemoteUuid(merged.spaceUuid)
                if (accountKey.isNotEmpty() && targetSpaceId == null) return row
                driveDao.updateContainerIfUnchangedInSpace(
                    container.id, merged.name, containerColorOf(merged.color), deletedAt, targetSpaceId, now(),
                    container.name, container.color, container.deletedAt?.toEpochMilliseconds(), container.spaceId,
                )
            } else {
                driveDao.updateContainerIfUnchanged(
                    container.id, merged.name, containerColorOf(merged.color), deletedAt, now(),
                    container.name, container.color, container.deletedAt?.toEpochMilliseconds(),
                )
            }
            if (written == 0) return row
        }
        if (merged != onDrive || (container.isKeychain && folder.appProperties[CONTAINER_KEYCHAIN] != "1")) {
            val moved = spaceContext.active && merged.spaceUuid != onDrive.spaceUuid
            val moveTo = if (moved) spaceContext.spaceFolderIds[merged.spaceUuid] else null
            val moveFrom = if (moved) folder.parents.firstOrNull { it in spaceContext.spaceUuidOfFolderId || it == rootId } else null
            if (moved && (moveTo == null || moveFrom == null)) return row
            cacheRemote(
                drive.update(
                    folder.id,
                    name = merged.name,
                    moveFrom = moveFrom,
                    moveTo = moveTo,
                    appProperties = mapOf(
                        FOLDER_DELETED to if (merged.deleted) "1" else null,
                        CONTAINER_COLOR to merged.color,
                    ) + if (container.isKeychain) mapOf(CONTAINER_KEYCHAIN to "1") else emptyMap(),
                )
            )
        }
        val next = row.copy(parentUuid = merged.spaceUuid, name = merged.name, color = merged.color, deleted = merged.deleted)
        if (next != row) dao.upsertSealedSync(next)
        return next
    }

    // ---- TWO ENCRYPTIONS OF ONE CONTAINER ----

    // The oldest key file in its folder is not this device's and wraps another key: two devices
    // encrypted the container within one sync of each other (§6 says it cannot happen once the
    // sync-first rule holds; a network cut between the sync and the encryption is enough). A key file
    // this device sent or took is known by its row and costs no download
    private suspend fun isASecondEncryption(container: ContainerEntity, folder: DriveFile, tree: SealedTree): Boolean {
        val first = firstKeyFile(folder, tree) ?: return false
        if (dao.sealedSyncRow(SEALED_KEY, container.uuid)?.fileId == first.id) return false
        val local = dao.key(container.uuid)?.keyFile ?: return false
        return vault.wrapTheSameKey(local, drive.download(first.id)) == false
    }

    // The first device's key file of a container encrypted twice, as Drive holds it now: what the
    // merge adopts (ContainerVault.mergeInto). null when Drive holds none
    suspend fun firstKeyFileOf(containerUuid: String): com.melanoxy.noteelus.data.notes.vault.FirstKeyFile? {
        val root = drive.findRoot() ?: return null
        val files = drive.listItems()
        val validRoots = setOf(root.id) + files.filter {
            it.kind == DRIVE_KIND_SPACE && root.id in it.parents && it.appProperties[FOLDER_GONE] != "1"
        }.map { it.id }
        val tree = SealedTree(root.id, files, dao.sealedSyncRowsOfKind(SEALED_CONTAINER).associate { it.uuid to it.fileId }, validRoots)
        val folder = tree.sealedContainers[containerUuid] ?: return null
        val first = firstKeyFile(folder, tree) ?: return null
        return com.melanoxy.noteelus.data.notes.vault.FirstKeyFile(drive.download(first.id), first.id, first.revision)
    }

    private fun firstKeyFile(folder: DriveFile, tree: SealedTree): DriveFile? =
        tree.childrenOf(folder.id).filter { it.kind == DRIVE_KIND_CONTAINER_KEY }.minWithOrNull(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })

    // The second encryption: nothing of it goes into that folder, and what it sent there goes (its
    // key file and its sealed items, by its rows), so that no device takes them for the first's. Its
    // container stays here as it is, sealed under its own key, opened by its own password, out of
    // Drive until the owner chooses what becomes of it (docs/design/encrypted-containers.md,
    // « Decided while building the crossing on Drive »). Drive's key file is never taken for it:
    // under the first's key it would hide every note sealed here
    private suspend fun secondEncryption(container: ContainerEntity, folder: DriveFile, tree: SealedTree) {
        val first = firstKeyFile(folder, tree)
        for (row in dao.sealedSyncRows(container.uuid)) {
            if (row.kind == SEALED_CONTAINER || row.isOldPlainFile) continue
            val fileId = row.fileId ?: continue
            if (fileId == first?.id) continue
            if (tree.byId[fileId]?.parents?.contains(folder.id) == true) {
                drive.delete(fileId)
                uncacheRemote(fileId)
            }
            dao.deleteSealedSyncRow(row.kind, row.uuid)
        }
        val sf = vault.sealedFiles
        if (sf != null) {
            val localFileMd5ByUuid = sf.sealedFileUuids(container.uuid).mapNotNull { uuid ->
                fileMd5Hex(sf.sealedFileOf(container.uuid, uuid))?.let { uuid.lowercase() to it }
            }.toMap()
            val localPosterMd5ByUuid = sf.sealedPosterUuids(container.uuid).mapNotNull { uuid ->
                fileMd5Hex(sf.sealedPosterOf(container.uuid, uuid))?.let { uuid.lowercase() to it }
            }.toMap()
            val allSealedRemote = if (localFileMd5ByUuid.isNotEmpty() || localPosterMd5ByUuid.isNotEmpty()) {
                drive.listSealedFilesAndPosters().filter { folder.id in it.parents }
            } else emptyList()
            if (localFileMd5ByUuid.isNotEmpty()) {
                allSealedRemote
                    .filter { it.kind == DRIVE_KIND_SEALED_FILE }
                    .filter { remote ->
                        val storedUuid = remote.appProperties[DRIVE_STORED_NAME]?.substringBefore('.')?.lowercase()
                        val md5 = storedUuid?.let { localFileMd5ByUuid[it] }
                        md5 != null && remote.md5Checksum.isNotEmpty() && remote.md5Checksum.equals(md5, ignoreCase = true)
                    }
                    .forEach { wrongKeyFile ->
                        drive.delete(wrongKeyFile.id)
                        uncacheRemote(wrongKeyFile.id)
                    }
            }
            if (localPosterMd5ByUuid.isNotEmpty()) {
                allSealedRemote
                    .filter { it.kind == DRIVE_KIND_SEALED_POSTER }
                    .filter { remote ->
                        val storedUuid = remote.appProperties[DRIVE_STORED_NAME]?.substringBefore('.')?.lowercase()
                        val md5 = storedUuid?.let { localPosterMd5ByUuid[it] }
                        md5 != null && remote.md5Checksum.isNotEmpty() && remote.md5Checksum.equals(md5, ignoreCase = true)
                    }
                    .forEach { wrongKeyPoster ->
                        drive.delete(wrongKeyPoster.id)
                        uncacheRemote(wrongKeyPoster.id)
                    }
            }
        }
        dao.key(container.uuid)?.takeIf { it.driveKeyFile != null }?.let { dao.setDriveKeyFile(container.uuid, null) }
    }

    private fun fileMd5Hex(path: okio.Path): String? = runCatching {
        if (!platformFileSystem.exists(path)) return null
        val hashing = HashingSink.md5(blackholeSink())
        platformFileSystem.source(path).buffer().use { src -> src.readAll(hashing) }
        hashing.hash.hex()
    }.getOrNull()

    // ---- THE KEY FILE ----

    // Its key file both ways. Two different ones (the password changed on two devices): the later
    // wins on both (§6); one from Drive replaces this device's only once it opens here, and waits
    // beside it meanwhile (the rule of the review of K1). A damaged one is never sent, and one
    // damaged on Drive is replaced by this device's; one of a newer Noteelus is never written over.
    // false when the container's items must wait: its key file is not on Drive yet
    private suspend fun syncKey(container: ContainerEntity, folder: DriveFile, tree: SealedTree): Boolean {
        val key = dao.key(container.uuid) ?: return false
        val row = dao.sealedSyncRow(SEALED_KEY, container.uuid)
        val onDrive = tree.keyOf(folder.id, row?.fileId)
        val local = key.keyFile
        val localSha = sha256Hex(local)
        fun saved(file: DriveFile, sha: String) = SealedSyncEntity(container.uuid, SEALED_KEY, container.uuid, fileId = file.id, revision = file.revision, bytesSha256 = sha)
        if (onDrive == null) {
            if (!vault.isWholeKeyFile(local)) return false
            val file = cacheRemote(
                drive.createFile(
                    "${container.uuid}$CONTAINER_KEY_EXTENSION", folder.id,
                    mapOf(DRIVE_KIND to DRIVE_KIND_CONTAINER_KEY, DRIVE_UUID to container.uuid), local, SEALED_MIME_TYPE,
                )
            )
            dao.upsertSealedSync(saved(file, localSha))
            return true
        }
        val isKnown = row != null && row.fileId == onDrive.id
        val localChanged = !isKnown || localSha != row!!.bytesSha256
        val driveChanged = !isKnown || onDrive.revision != row!!.revision
        if (!localChanged && !driveChanged) return true
        val localFacts = vault.keyFileFacts(local)
        if (!driveChanged) {
            // Changed here (a new password): sent, unless the one Drive brought, still waiting to
            // open here, is the later
            val pendingFacts = key.driveKeyFile?.let { vault.keyFileFacts(it) }
            val pendingIsLater = pendingFacts is KeyFileFacts.NewerFormat || (pendingFacts is KeyFileFacts.Whole &&
                (localFacts !is KeyFileFacts.Whole || pendingFacts.changedMillis > localFacts.changedMillis))
            if (localFacts is KeyFileFacts.Whole && !pendingIsLater) {
                if (drive.changedSinceTheListing(onDrive)) return true
                dao.upsertSealedSync(saved(cacheRemote(drive.update(onDrive.id, content = local, mimeType = SEALED_MIME_TYPE)), localSha))
                dao.setDriveKeyFile(container.uuid, null)
            }
            return true
        }
        val text = drive.download(onDrive.id)
        if (text == local) {
            dao.upsertSealedSync(saved(onDrive, localSha))
            if (key.driveKeyFile != null) dao.setDriveKeyFile(container.uuid, null)
            return true
        }
        val driveFacts = vault.keyFileFacts(text)
        val driveWins = when {
            driveFacts is KeyFileFacts.NewerFormat -> true
            driveFacts !is KeyFileFacts.Whole -> false
            localFacts !is KeyFileFacts.Whole -> true
            else -> driveFacts.changedMillis > localFacts.changedMillis
        }
        if (driveWins) {
            // Kept beside this device's until it opens here; nothing to send meanwhile
            dao.setDriveKeyFile(container.uuid, text)
            dao.upsertSealedSync(saved(onDrive, localSha))
        } else if (localFacts is KeyFileFacts.Whole) {
            if (drive.changedSinceTheListing(onDrive)) return true
            dao.upsertSealedSync(saved(cacheRemote(drive.update(onDrive.id, content = local, mimeType = SEALED_MIME_TYPE)), localSha))
            dao.setDriveKeyFile(container.uuid, null)
        }
        return true
    }

    // ---- FOLDERS ----

    // Each folder of the container both ways, by its sealed head and its place in the Corbeille. The
    // uuids of those deleted for good here, settled once the notes are
    private suspend fun syncFolders(
        container: ContainerEntity,
        folder: DriveFile,
        tree: SealedTree,
    ): Pair<Set<String>, List<Pair<String, SealedSyncEntity>>> {
        val rows = dao.sealedSyncRows(container.uuid).filter { it.kind == SEALED_FOLDER }.associateBy { it.uuid }
        val onDrive = tree.sealedOf(folder.id, DRIVE_KIND_SEALED_FOLDER, rows.mapValues { it.value.fileId })
        val locals = dao.foldersOfContainer(container.id).associateBy { it.uuid }
        val goneHere = mutableSetOf<String>()
        val missingOnDrive = mutableListOf<Pair<String, SealedSyncEntity>>()
        for (uuid in locals.keys + rows.keys + onDrive.keys) {
            val local = locals[uuid]
            if (local?.waitsForSeal == true || uuid in crossings.waitingFolders) continue
            val row = rows[uuid]
            val remote = onDrive[uuid]
            if (row != null && !row.isOldPlainFile && row.fileId == null) {
                if (local == null) {
                    dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
                } else {
                    val localSha = folderSha(checkNotNull(local.sealedHead))
                    val editedOrRestored = local.deletedAt == null || (row.bytesSha256 != null && localSha != row.bytesSha256)
                    if (editedOrRestored) {
                        dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
                        if (remote == null) createFolder(container, folder, local)
                        else mergeFolder(container, local, row, remote, null)
                    } else if (row.bytesSha256 == null) {
                        saveRow(row.copy(bytesSha256 = localSha))
                    }
                }
                continue
            }
            val base = row?.takeIf { !it.isOldPlainFile && it.fileId != null }
            when {
                base == null -> when {
                    local != null && remote == null -> createFolder(container, folder, local)
                    local != null && remote != null -> {
                        val bytes = sealedFolderOf(drive.download(remote.id)) ?: continue
                        val drives = SealedSyncEntity(uuid, SEALED_FOLDER, container.uuid, fileId = remote.id, revision = remote.revision, bytesSha256 = folderSha(bytes), deleted = remote.isMarkedDeleted)
                        // A cut after Drive took it finds the same: only the row to save. Otherwise
                        // this device's goes
                        if (drives.bytesSha256 == folderSha(checkNotNull(local.sealedHead)) && drives.deleted == (local.deletedAt != null)) saveRow(drives)
                        else mergeFolder(container, local, drives, remote, bytes)
                    }
                    local == null && remote != null && row?.isOldPlainFile == true -> {
                        // Deleted for good here before it went up sealed
                        drive.delete(remote.id)
                        uncacheRemote(remote.id)
                        retire(row, DELETE_PLAIN_FOLDER)
                    }
                    local == null && remote != null -> importFolder(container, uuid, remote)
                    row != null -> retire(row, DELETE_PLAIN_FOLDER)
                }
                local == null && remote == null -> dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
                local == null -> goneHere += uuid
                remote == null -> {
                    val liveRemote = base.fileId?.let { drive.fileMetadata(it) }?.takeIf {
                        it.kind == DRIVE_KIND_SEALED_FOLDER && it.itemUuid == uuid && folder.id in it.parents
                    }
                    if (liveRemote != null) {
                        cacheRemote(liveRemote)
                        mergeFolder(container, local, base, liveRemote, null)
                    } else {
                        // Defer deletion/tombstone until after syncNotes so a folder holding only trashed
                        // notes isn't stripped of its sync row and resurrected as live on the next sync.
                        missingOnDrive += uuid to base
                    }
                }
                else -> mergeFolder(container, local, base, remote, null)
            }
        }
        return goneHere to missingOnDrive
    }

    private fun folderProperties(uuid: String, deleted: Boolean) =
        mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_FOLDER, DRIVE_UUID to uuid) + (if (deleted) mapOf(FOLDER_DELETED to "1") else emptyMap())

    private suspend fun createFolder(container: ContainerEntity, folder: DriveFile, local: FolderEntity) {
        val head = checkNotNull(local.sealedHead)
        val deleted = local.deletedAt != null
        val file = cacheRemote(drive.createFile("${local.uuid}$SEALED_FOLDER_EXTENSION", folder.id, folderProperties(local.uuid, deleted), sealedFolderFile(head), SEALED_MIME_TYPE))
        made += file.id
        saveRow(SealedSyncEntity(local.uuid, SEALED_FOLDER, container.uuid, fileId = file.id, revision = file.revision, bytesSha256 = folderSha(head), deleted = deleted))
    }

    private suspend fun importFolder(container: ContainerEntity, uuid: String, remote: DriveFile) {
        // Elsewhere here: a border crossing, lot K4's
        if (dao.folderByUuid(uuid) != null) return
        val head = sealedFolderOf(drive.download(remote.id)) ?: return
        dao.insertFolder(
            FolderEntity(
                name = "", uuid = uuid, deletedAt = if (remote.isMarkedDeleted) remote.modifiedTime else null,
                updatedInstant = EPOCH, creationInstant = EPOCH, position = driveDao.nextFolderPosition(container.id),
                containerId = container.id, sealedHead = head,
            )
        )
        saveRow(SealedSyncEntity(uuid, SEALED_FOLDER, container.uuid, fileId = remote.id, revision = remote.revision, bytesSha256 = folderSha(head), deleted = remote.isMarkedDeleted))
    }

    // Each part from the side that changed it, this device's when both did: a folder holds no text.
    // driveBytes: its head on Drive, already read
    private suspend fun mergeFolder(container: ContainerEntity, local: FolderEntity, base: SealedSyncEntity, remote: DriveFile, driveBytes: ByteArray?) {
        val localHead = checkNotNull(local.sealedHead)
        val localSha = folderSha(localHead)
        val localDeleted = local.deletedAt != null
        val headHere = localSha != base.bytesSha256
        val headThere = remote.revision != base.revision
        if (!headHere && !headThere && localDeleted == base.deleted && remote.isMarkedDeleted == base.deleted) return
        val bytesThere = driveBytes ?: if (headThere) sealedFolderOf(drive.download(remote.id)) ?: return else null
        val driveSha = bytesThere?.let(::folderSha) ?: base.bytesSha256
        val head = if (headHere || bytesThere == null) localHead else bytesThere
        val deleted = when {
            localDeleted != base.deleted -> localDeleted
            remote.isMarkedDeleted != base.deleted -> remote.isMarkedDeleted
            else -> localDeleted
        }
        if (!head.contentEquals(localHead) || deleted != localDeleted) {
            val deletedAt = if (deleted) local.deletedAt?.toEpochMilliseconds() ?: now() else null
            if (dao.writeSealedFolderIfUnchanged(local.id, head, deletedAt, localHead, local.deletedAt?.toEpochMilliseconds()) == 0) return
        }
        val sha = folderSha(head)
        val revisionToSave = if (sha != driveSha) {
            if (drive.changedSinceTheListing(remote)) return
            val updated = cacheRemote(
                drive.update(
                    remote.id,
                    content = sealedFolderFile(head), mimeType = SEALED_MIME_TYPE,
                    appProperties = mapOf(FOLDER_DELETED to if (deleted) "1" else null),
                )
            )
            updated.revision
        } else if (deleted != remote.isMarkedDeleted) {
            cacheRemote(
                drive.update(
                    remote.id,
                    content = null, mimeType = SEALED_MIME_TYPE,
                    appProperties = mapOf(FOLDER_DELETED to if (deleted) "1" else null),
                )
            )
            // Preserve the remote content revision so a concurrent head edit on Drive isn't masked
            remote.revision
        } else {
            remote.revision
        }
        saveRow(SealedSyncEntity(local.uuid, SEALED_FOLDER, container.uuid, fileId = remote.id, revision = revisionToSave, bytesSha256 = sha, deleted = deleted))
    }

    // Folders deleted for good here or on Drive, once the notes are settled: never one a live note on Drive
    // still names, nor one changed there since: it comes back instead
    private suspend fun finishFolders(
        container: ContainerEntity,
        folder: DriveFile,
        tree: SealedTree,
        goneHere: Set<String>,
        missingOnDrive: List<Pair<String, SealedSyncEntity>>,
    ) {
        if (goneHere.isNotEmpty()) {
            val rows = dao.sealedSyncRows(container.uuid).filter { it.kind == SEALED_FOLDER }.associateBy { it.uuid }
            val onDrive = tree.sealedOf(folder.id, DRIVE_KIND_SEALED_FOLDER, rows.mapValues { it.value.fileId })
            val noteRows = dao.sealedSyncRows(container.uuid).filter { it.kind == SEALED_NOTE }.associateBy { it.uuid }
            val namedOnDrive = tree.sealedOf(folder.id, DRIVE_KIND_SEALED_NOTE, noteRows.mapValues { it.value.fileId }).values
                .filter { file -> file.itemUuid?.let { noteRows[it] } != null || dao.noteByUuid(file.itemUuid!!) == null }
                .mapNotNull { it.noteFolder }.toSet()
            for (uuid in goneHere) {
                val row = rows[uuid] ?: continue
                val remote = onDrive[uuid] ?: continue
                if (remote.revision == row.revision && uuid !in namedOnDrive) {
                    drive.delete(remote.id)
                    uncacheRemote(remote.id)
                    dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
                } else {
                    dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
                    importFolder(container, uuid, remote)
                }
            }
        }
        for ((uuid, base) in missingOnDrive) {
            val local = dao.folderByUuid(uuid) ?: continue
            val localHead = local.sealedHead ?: continue
            val unchanged = folderSha(localHead) == base.bytesSha256 && (local.deletedAt != null) == base.deleted
            if (!unchanged) {
                dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
                createFolder(container, folder, local)
                continue
            }
            if (driveDao.deleteFolderIfEmpty(local.id) > 0) {
                dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
            } else if (!driveDao.hasLiveNotesInFolder(local.id)) {
                val ts = local.deletedAt?.toEpochMilliseconds() ?: now()
                if (local.deletedAt == null) {
                    dao.writeSealedFolderIfUnchanged(local.id, localHead, ts, localHead, null)
                }
                saveRow(base.copy(fileId = null, bytesSha256 = folderSha(localHead), deleted = true))
            } else {
                dao.deleteSealedSyncRow(SEALED_FOLDER, uuid)
                createFolder(container, folder, local)
            }
        }
    }

    // ---- NOTES ----

    private suspend fun syncNotes(container: ContainerEntity, folder: DriveFile, tree: SealedTree) {
        val rows = dao.sealedSyncRows(container.uuid).filter { it.kind == SEALED_NOTE }.associateBy { it.uuid }
        val onDrive = tree.sealedOf(folder.id, DRIVE_KIND_SEALED_NOTE, rows.mapValues { it.value.fileId })
        val locals = dao.notesOfContainer(container.id).associateBy { it.uuid }
        val uuidOfFolder = dao.foldersOfContainer(container.id).associate { it.id to it.uuid }
        val conflicts = dao.sealedConflicts().map { it.noteUuid }.toSet()
        for (uuid in locals.keys + rows.keys + onDrive.keys) {
            // Left alone until the owner chose, the container open; a crossing made elsewhere that waits too
            if (uuid in conflicts || uuid in crossings.waitingNotes) continue
            val local = locals[uuid]
            if (local?.waitsForSeal == true) continue
            syncNote(container, folder, uuid, local, local?.folderId?.let { uuidOfFolder[it] }, rows[uuid], onDrive[uuid])
        }
    }

    private suspend fun syncNote(container: ContainerEntity, folder: DriveFile, uuid: String, local: NoteEntity?, parent: String?, row: SealedSyncEntity?, remote: DriveFile?) {
        // In the Corbeille since Drive deleted it for good: it goes to Drive again only once restored or edited
        if (row != null && !row.isOldPlainFile && row.fileId == null) {
            if (local == null) dao.deleteSealedSyncRow(SEALED_NOTE, uuid)
            else if (local.deletedAt == null || parent != row.parentUuid || (row.bytesSha256 != null && local.sha() != row.bytesSha256)) {
                dao.deleteSealedSyncRow(SEALED_NOTE, uuid)
                if (remote == null) createNote(container, folder, local, parent)
                else syncNote(container, folder, uuid, local, parent, null, remote)
            } else if (row.bytesSha256 == null) {
                saveRow(row.copy(bytesSha256 = local.sha()))
            }
            return
        }
        val base = row?.takeIf { !it.isOldPlainFile }
        when {
            base == null -> when {
                local != null && remote == null -> createNote(container, folder, local, parent)
                local != null && remote != null -> {
                    val bytes = sealedNoteOf(drive.download(remote.id)) ?: return
                    val drives = SealedSyncEntity(uuid, SEALED_NOTE, container.uuid, remote.noteFolder, remote.id, remote.revision, bytes.sha(), remote.trashed)
                    if (bytes.sha() == local.sha()) {
                        // A sync cut after Drive took it: only its place and trash to agree on, this device's
                        push(container, local, parent, drives, remote, bytes.sha())
                    } else {
                        setAside(container, local, drives, bytes, remote.noteFolder, remote.trashed)
                    }
                }
                local == null && remote != null && row?.isOldPlainFile == true -> {
                    drive.delete(remote.id)
                    uncacheRemote(remote.id)
                    retire(row, DELETE_PLAIN_NOTE)
                }
                local == null && remote != null -> importNote(container, uuid, remote)
                row != null -> retire(row, DELETE_PLAIN_NOTE)
            }
            local == null && remote == null -> dao.deleteSealedSyncRow(SEALED_NOTE, uuid)
            // Deleted for good here
            local == null -> {
                if (remote!!.revision == base.revision && remote.noteFolder == base.parentUuid && remote.trashed == base.deleted) {
                    // Another device's edit since the listing: the note comes back at the next sync
                    if (drive.changedSinceTheListing(remote)) return
                    drive.delete(remote.id)
                    uncacheRemote(remote.id)
                    dao.deleteSealedSyncRow(SEALED_NOTE, uuid)
                } else {
                    // Changed on Drive since: it comes back rather than that change being lost
                    dao.deleteSealedSyncRow(SEALED_NOTE, uuid)
                    importNote(container, uuid, remote)
                }
            }
            // Deleted for good on Drive
            remote == null -> {
                val liveRemote = base.fileId?.let { drive.fileMetadata(it) }?.takeIf {
                    it.kind == DRIVE_KIND_SEALED_NOTE && it.itemUuid == uuid && folder.id in it.parents
                }
                if (liveRemote != null) {
                    cacheRemote(liveRemote)
                    syncNote(container, folder, uuid, local, parent, row, liveRemote)
                    return
                }
                val unchanged = local.sha() == base.bytesSha256 && parent == base.parentUuid && (local.deletedAt != null) == base.deleted
                if (unchanged) dropLocal(container, local, base) else {
                    // Changed here: it goes up again, nothing is lost
                    dao.deleteSealedSyncRow(SEALED_NOTE, uuid)
                    createNote(container, folder, local, parent)
                }
            }
            else -> {
                val localSha = local.sha()
                val localChanged = localSha != base.bytesSha256 || parent != base.parentUuid || (local.deletedAt != null) != base.deleted
                val bytesThere = remote.revision != base.revision
                val driveChanged = bytesThere || remote.noteFolder != base.parentUuid || remote.trashed != base.deleted
                if (!localChanged && !driveChanged) return
                if (!driveChanged) {
                    push(container, local, parent, base, remote, base.bytesSha256)
                    return
                }
                val driveBytes = if (bytesThere || localChanged) sealedNoteOf(drive.download(remote.id)) ?: return else null
                val driveSha = if (bytesThere) driveBytes!!.sha() else base.bytesSha256
                val drives = SealedSyncEntity(uuid, SEALED_NOTE, container.uuid, remote.noteFolder, remote.id, remote.revision, driveSha, remote.trashed)
                when {
                    !localChanged -> pull(container, local, drives, driveBytes)
                    // The owner's rule: changed on both sides is a conflict, whatever changed, unless
                    // both sides ended up the same
                    localSha == driveSha && parent == remote.noteFolder && (local.deletedAt != null) == remote.trashed -> saveRow(drives)
                    else -> setAside(container, local, drives, driveBytes!!, remote.noteFolder, remote.trashed)
                }
            }
        }
    }

    private suspend fun createNote(container: ContainerEntity, folder: DriveFile, local: NoteEntity, parent: String?) {
        val deleted = local.deletedAt != null
        var file = cacheRemote(
            drive.createFile(
                "${local.uuid}$SEALED_NOTE_EXTENSION", folder.id,
                mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_NOTE, DRIVE_UUID to local.uuid, DRIVE_SEALED_NOTE_FOLDER to parent.orEmpty()),
                sealedNoteFile(checkNotNull(local.sealedHead), checkNotNull(local.sealedBody)), SEALED_MIME_TYPE,
            )
        )
        made += file.id
        val sha = local.sha()
        saveRow(SealedSyncEntity(local.uuid, SEALED_NOTE, container.uuid, parent, file.id, file.revision, sha, deleted = false))
        if (deleted) {
            file = cacheRemote(drive.update(file.id, trashed = true))
            saveRow(SealedSyncEntity(local.uuid, SEALED_NOTE, container.uuid, parent, file.id, file.revision, sha, deleted = true))
        }
    }

    // A note that came sealed from Drive. One whose folder is not here yet waits for it
    private suspend fun importNote(container: ContainerEntity, uuid: String, remote: DriveFile) {
        // Elsewhere here: a border crossing, this device's (its old file goes) or another's (taken
        // once its own side's file is gone), or moved to another Drive account.
        if (dao.noteByUuid(uuid) != null) return
        // In a folder that moved out of this container here meanwhile: at its root
        val place = placeIn(container, remote.noteFolder)
            ?: remote.noteFolder?.takeIf { dao.folderByUuid(it) != null && it !in crossings.waitingFolders }?.let { NotePlace.Container(container.id) }
            ?: return
        val bytes = sealedNoteOf(drive.download(remote.id)) ?: return
        vault.sealedNotesCome(container.uuid)
        dao.insertNote(
            NoteEntity(
                folderId = place.folderId, containerId = place.containerId, title = "", content = "", uuid = uuid,
                creationInstant = EPOCH, updatedInstant = EPOCH, deletedAt = if (remote.trashed) remote.modifiedTime else null,
                position = driveDao.nextNotePosition(place), sealedHead = bytes.head, sealedBody = bytes.body,
            )
        )
        saveRow(SealedSyncEntity(uuid, SEALED_NOTE, container.uuid, remote.noteFolder, remote.id, remote.revision, bytes.sha(), remote.trashed))
    }

    // A folder of the container by its uuid, the container itself for none; null while it is not here
    private suspend fun placeIn(container: ContainerEntity, folderUuid: String?): NotePlace? {
        if (folderUuid == null) return NotePlace.Container(container.id)
        val folder = dao.folderByUuid(folderUuid)?.takeIf { it.containerId == container.id } ?: return null
        return NotePlace.Folder(folder.id)
    }

    // This device's side to Drive: its bytes, its folder, its trash
    private suspend fun push(container: ContainerEntity, local: NoteEntity, parent: String?, base: SealedSyncEntity, remote: DriveFile, driveSha: String?) {
        val sha = local.sha()
        val deleted = local.deletedAt != null
        val bytesChanged = sha != driveSha
        val row = base.copy(containerUuid = container.uuid, parentUuid = parent, bytesSha256 = sha, deleted = deleted, isOldPlainFile = false)
        // Both sides the same already (a cut after Drive took it): only the row
        if (!bytesChanged && deleted == remote.trashed && parent == remote.noteFolder) {
            saveRow(row.copy(fileId = remote.id, revision = remote.revision))
            return
        }
        if (bytesChanged && drive.changedSinceTheListing(remote)) return
        val file = cacheRemote(
            drive.update(
                remote.id,
                trashed = deleted.takeIf { it != remote.trashed },
                appProperties = if (parent != remote.noteFolder) mapOf(DRIVE_SEALED_NOTE_FOLDER to parent.orEmpty()) else null,
                content = if (bytesChanged) sealedNoteFile(checkNotNull(local.sealedHead), checkNotNull(local.sealedBody)) else null,
                mimeType = SEALED_MIME_TYPE,
            )
        )
        val revisionToSave = if (!bytesChanged && file.revision != remote.revision) remote.revision else file.revision
        saveRow(base.copy(containerUuid = container.uuid, parentUuid = parent, fileId = file.id, revision = revisionToSave, bytesSha256 = sha, deleted = deleted, isOldPlainFile = false))
    }

    // Drive's side into the note: its bytes as they are, its folder, its trash
    private suspend fun pull(container: ContainerEntity, local: NoteEntity, drives: SealedSyncEntity, driveBytes: SealedNoteBytes?) {
        val place = placeIn(container, drives.parentUuid) ?: return
        val deletedAt = if (drives.deleted) local.deletedAt?.toEpochMilliseconds() ?: now() else null
        val head = driveBytes?.head ?: checkNotNull(local.sealedHead)
        val body = driveBytes?.body ?: checkNotNull(local.sealedBody)
        if (writeNote(container, local, head, body, place, deletedAt)) saveRow(drives)
    }

    // Bytes into a sealed note, only over what sync read: an edit sealed since writes nothing, and
    // the next sync sees both changes. The open note takes the text they open to, as one step that
    // Annuler takes back, and is not saved again: these very bytes are its text
    private suspend fun writeNote(container: ContainerEntity, read: NoteEntity, head: ByteArray, body: ByteArray, place: NotePlace, deletedAt: Long?): Boolean {
        return session.holdForDrive {
            val now = dao.note(read.id) ?: return@holdForDrive false
            if (!now.sealedHead.contentEquals(read.sealedHead) || !now.sealedBody.contentEquals(read.sealedBody) || now.deletedAt != read.deletedAt) {
                return@holdForDrive false
            }
            val bytesChange = !head.contentEquals(now.sealedHead) || !body.contentEquals(now.sealedBody)
            if (session.openNoteId == now.id) {
                val open = vault.openContainer(container.uuid) ?: return@holdForDrive false
                val shown = open.openNote(now.uuid, checkNotNull(now.sealedHead), checkNotNull(now.sealedBody)) ?: return@holdForDrive false
                if (deletedAt != null && now.deletedAt == null) {
                    if (!session.leaveOpenNote(now.id, shown.text)) return@holdForDrive false
                } else if (bytesChange) {
                    val next = open.openNote(now.uuid, head, body) ?: return@holdForDrive false
                    if (next.text != shown.text && !session.replaceOpenTextAsSaved(now.id, shown.text, next.text)) return@holdForDrive false
                }
            }
            if (bytesChange) vault.sealedNotesCome(container.uuid)
            val written = dao.writeSealedNoteIfUnchanged(
                now.id, head, body, place.folderId, place.containerId, deletedAt,
                checkNotNull(now.sealedHead), checkNotNull(now.sealedBody), now.folderId, now.containerId, now.deletedAt?.toEpochMilliseconds(),
            ) == 1
            if (written && place != now.place) session.noteMoved(now.id, place)
            written
        }
    }

    // Deleted for good on Drive, unchanged here: a note of the Corbeille goes for good too, a live
    // one only to the Corbeille, where the owner can still take it back. Its sync row then has no
    // file, so that it is not sent again while it stays there
    private suspend fun dropLocal(container: ContainerEntity, local: NoteEntity, base: SealedSyncEntity) {
        if (local.deletedAt != null) {
            val deleted = session.holdForDrive {
                if (session.openNoteId == local.id) return@holdForDrive false
                dao.deleteSealedNoteIfUnchanged(local.id, checkNotNull(local.sealedHead), checkNotNull(local.sealedBody)) == 1
            }
            if (deleted) dao.deleteSealedSyncRow(SEALED_NOTE, local.uuid)
            return
        }
        if (writeNote(container, local, checkNotNull(local.sealedHead), checkNotNull(local.sealedBody), local.place, now())) {
            saveRow(base.copy(fileId = null, revision = null, deleted = true))
        }
    }

    // Changed on both sides: Drive's file and revision, and its sealed bytes, so that the choice
    // needs no network; no text. Nothing is written on either side. When the container is already
    // open here and both sides open to the same title and text (e.g. re-sealed under the first key
    // during a merge), settle inline without ever inserting a transient SealedConflictEntity.
    private suspend fun setAside(container: ContainerEntity, local: NoteEntity, drives: SealedSyncEntity, bytes: SealedNoteBytes, parent: String?, deleted: Boolean) {
        val open = vault.openContainer(container.uuid)
        val localHead = local.sealedHead
        val localBody = local.sealedBody
        if (open != null && localHead != null && localBody != null) {
            val sameText = try {
                val mine = open.openNote(local.uuid, localHead, localBody)
                val theirs = open.openNote(local.uuid, bytes.head, bytes.body)
                mine != null && theirs != null && mine.title == theirs.title && mine.text == theirs.text
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (sameText) {
                if (bytes.sha() == drives.bytesSha256) {
                    val deletedAt = local.deletedAt?.toEpochMilliseconds()
                    if (writeNote(container, local, bytes.head, bytes.body, local.place, deletedAt)) {
                        if (deletedAt == null) driveDao.restoreFoldersOfLiveNotes(now())
                        saveRow(drives)
                    }
                } else {
                    saveRow(drives)
                }
                return
            }
        }
        dao.upsertSealedConflict(
            SealedConflictEntity(
                local.uuid, container.uuid, drives.fileId, drives.revision, drives.bytesSha256, drives.parentUuid, drives.deleted,
                bytes.head, bytes.body, parent, deleted,
            )
        )
    }

    // A sync row saved; an old plain file it replaces goes to the files to delete for good, in the
    // same transaction, so that no cut forgets it
    private suspend fun saveRow(row: SealedSyncEntity) {
        database.withWriteTransaction {
            dao.sealedSyncRow(row.kind, row.uuid)?.takeIf { it.isOldPlainFile }?.let { old ->
                old.fileId?.let { fileId ->
                    dao.upsertDeleteForGood(
                        DriveDeleteForGoodEntity(
                            fileId, old.containerUuid, old.uuid, if (old.kind == SEALED_NOTE) DELETE_PLAIN_NOTE else DELETE_PLAIN_FOLDER, old.revision, old.bytesSha256, old.plainVersion,
                        )
                    )
                }
            }
            dao.upsertSealedSync(row)
        }
    }

    // The old plain file of an item gone here before it went up sealed: it goes for good too
    private suspend fun retire(row: SealedSyncEntity, kind: String) {
        database.withWriteTransaction {
            row.fileId?.let { dao.upsertDeleteForGood(DriveDeleteForGoodEntity(it, row.containerUuid, row.uuid, kind, row.revision, row.bytesSha256, row.plainVersion)) }
            dao.deleteSealedSyncRow(row.kind, row.uuid)
        }
    }

    // Every folder and note of it up as sealed items, and its key file: the turn may come
    private suspend fun isAllUp(container: ContainerEntity): Boolean {
        val rows = dao.sealedSyncRows(container.uuid).filter { !it.isOldPlainFile }.map { it.kind to it.uuid }.toSet()
        if ((SEALED_KEY to container.uuid) !in rows) return false
        return dao.foldersOfContainer(container.id).all { it.waitsForSeal || (SEALED_FOLDER to it.uuid) in rows } &&
            dao.notesOfContainer(container.id).all { it.waitsForSeal || (SEALED_NOTE to it.uuid) in rows }
    }

    // ---- AFTER THE TURN: WHAT DRIVE STILL HOLDS IN CLEAR ----

    // Step 3 of the encryption on Drive (§6): every plain file of its notes and folders is deleted
    // for good (never the trash: its revisions go with it), those in Drive's trash and those of an
    // old app's re-creation of the container in clear too. A plain note changed on Drive since this
    // device last synced it (another device edited it in clear before it learned of the
    // encryption) is taken in first, the container open: an edit when the sealed note is still the
    // text it was, a conflict otherwise; one of a new uuid becomes a new sealed note. Locked, those
    // wait; the others go at once.
    // The same for what was moved into it here (the border, §6 « A border crossing »): the old plain
    // file of a note, wherever it is on Drive, and the old plain folder of a folder with all it holds
    // (a note another device made in it in clear meanwhile becomes a sealed note). Such a folder goes
    // whole or waits whole: another device sees it go with all its notes at once, never by halves
    private suspend fun cleanUp(container: ContainerEntity, folder: DriveFile, tree: SealedTree, open: OpenContainer?) {
        val deletions = dao.deleteForGoodRows().filter { it.containerUuid == container.uuid && it.kind != DELETE_SEALED && it.kind != DELETE_CROSSED }
        val recreated = tree.plainContainers[container.uuid].orEmpty().filter { it.id != folder.id }
        val roots = listOf(folder) + recreated
        val items = roots.flatMap { tree.plainUnder(it.id) }
        val ownIds = items.map { it.id }.toSet() + roots.map { it.id }
        // Moved in here: the old plain folders, elsewhere on Drive, and what they hold
        val crossedFolders = deletions.filter { it.kind == DELETE_PLAIN_FOLDER }.mapNotNull { tree.byId[it.fileId] }
            .filter { it.kind == DRIVE_KIND_FOLDER && it.id !in ownIds }.distinctBy { it.id }
        val crossedItems = crossedFolders.flatMap { tree.plainUnder(it.id) }.filter { it.kind == DRIVE_KIND_NOTE }.distinctBy { it.id }
        val crossedIds = crossedItems.map { it.id }.toSet() + crossedFolders.map { it.id }
        // and the old plain files of single notes. One moved out again since is the plain pass's: it
        // meets that file by its uuid
        val crossedNotes = mutableListOf<DriveFile>()
        for (deletion in deletions.filter { it.kind == DELETE_PLAIN_NOTE }) {
            val file = tree.byId[deletion.fileId]?.takeIf { it.kind == DRIVE_KIND_NOTE && it.id !in ownIds && it.id !in crossedIds } ?: continue
            val local = deletion.uuid?.let { dao.noteByUuid(it) }
            if (local != null && local.sealedHead == null && !local.waitsForSeal) dao.deleteDeleteForGood(deletion.fileId) else crossedNotes += file
        }
        val byFile = dao.deleteForGoodRows().filter { it.containerUuid == container.uuid && it.kind != DELETE_SEALED && it.kind != DELETE_CROSSED }.associateBy { it.fileId }
        val plainFolders = items.filter { it.kind == DRIVE_KIND_FOLDER }
        val plainNotes = items.filter { it.kind == DRIVE_KIND_NOTE } + crossedItems + crossedNotes
        // Their folders first, so that the notes taken in have their place
        if (open != null) plainFolders.forEach { takeInFolder(container, it, open) }
        // A plain file never goes while its note is only here: kept aside, or not up sealed yet. It
        // may be the one copy of that note anywhere but this device
        val keptAside = dao.notesOfContainer(container.id).filter { it.waitsForSeal }.map { it.uuid }.toSet()
        // Its sealed file on Drive now (in the listing, or made in this sync), read again after a take-in
        suspend fun isUp(uuid: String) = dao.sealedSyncRow(SEALED_NOTE, uuid)?.let { it.containerUuid == container.uuid && !it.isOldPlainFile && isOnDrive(it.fileId, tree) } == true
        suspend fun mayGo(uuid: String?) = uuid == null || (uuid !in keptAside && (isUp(uuid) || dao.noteByUuid(uuid) == null))
        val waiting = mutableSetOf<String>() // Drive folders that still hold a note to take in
        val done = mutableListOf<DriveFile>()
        for (note in plainNotes) {
            val deletion = byFile[note.id]
            val asLastSynced = deletion != null && isAsLastSynced(deletion, note) && mayGo(deletion.uuid)
            val takenIn = !asLastSynced && open != null && takeInNote(container, folder, note, deletion, tree, open) && mayGo(note.itemUuid)
            if (asLastSynced || takenIn) done += note
            else waiting += note.parents
        }
        // A folder in which nothing waits goes whole: Drive deletes what it holds with it, its notes
        // and their revisions, in one call. The notes directly in the container's folder one by one
        fun holdsWaiting(id: String): Boolean = id in waiting || plainFolders.any { id in it.parents && holdsWaiting(it.id) }
        val wholes = plainFolders + recreated + crossedFolders
        val whole = wholes.filter { !holdsWaiting(it.id) }.map { it.id }.toSet()
        fun goesAlong(file: DriveFile) = file.parents.any { it in whole }
        val gone = mutableSetOf<String>()
        for (plain in wholes) {
            if (plain.id !in whole) continue
            if (!goesAlong(plain)) {
                drive.delete(plain.id)
                driveDao.deleteRemoteFiles(listOf(plain.id))
            }
            gone += plain.id
        }
        for (note in done) {
            // One by one out of a folder that waits, one moved in too: a note of it that waits (a
            // clear edit to take in while locked, a conflict the owner has not chosen) no longer
            // keeps the folder's other notes in clear on Drive. Another device then holds such a note
            // out of both passes until the folder itself goes (DriveCrossings: its place is not there)
            if (!goesAlong(note)) drive.delete(note.id)
            gone += note.id
        }
        if (gone.isNotEmpty()) driveDao.deleteRemoteFiles(gone.toList())
        gone.forEach { id -> byFile[id]?.let { dao.deleteDeleteForGood(it.fileId) } }
        val seenHere = plainNotes.map { it.id }.toSet() + crossedIds
        // What else it remembers: files no longer under its folder, or gone already
        for (deletion in byFile.values) {
            if (deletion.fileId in gone) continue
            val file = tree.byId[deletion.fileId]
            when {
                file == null -> dao.deleteDeleteForGood(deletion.fileId)
                // Waiting above, or with its folder moved in
                file.id in seenHere -> {}
                deletion.kind == DELETE_PLAIN_NOTE && !isAsLastSynced(deletion, file) -> {}
                deletion.kind == DELETE_PLAIN_NOTE && !mayGo(deletion.uuid) -> {}
                // A folder that still holds a note to take in, or what is in one, waits with it
                holdsWaiting(file.id) || file.parents.any { holdsWaiting(it) } -> {}
                else -> deleteForGood(deletion)
            }
        }
    }

    // A plain note's file exactly as this device last synced it: its content revision and its Drive
    // `version`, which a new title, place or trash changes too (a title is the file's name and leaves
    // the revision as it was). Not known: it is taken in, never deleted unopened
    private fun isAsLastSynced(deletion: DriveDeleteForGoodEntity, file: DriveFile): Boolean =
        deletion.revision != null && deletion.revision == file.revision && deletion.plainVersion != null && deletion.plainVersion == file.version

    private suspend fun deleteForGood(deletion: DriveDeleteForGoodEntity) {
        drive.delete(deletion.fileId)
        driveDao.deleteRemoteFiles(listOf(deletion.fileId))
        dao.deleteDeleteForGood(deletion.fileId)
    }

    // A plain folder of the container's: sealed here when its uuid is not, so that its notes have
    // their place
    private suspend fun takeInFolder(container: ContainerEntity, plain: DriveFile, open: OpenContainer) {
        val uuid = plain.itemUuid ?: return
        if (plain.appProperties[FOLDER_GONE] == "1" || dao.folderByUuid(uuid) != null) return
        val head = open.sealFolder(uuid, OpenedFolder(plain.name, plain.createdTime.toEpochMilliseconds(), plain.modifiedTime.toEpochMilliseconds()))
        dao.insertFolder(
            FolderEntity(
                name = "", uuid = uuid, deletedAt = if (plain.isMarkedDeleted) plain.modifiedTime else null,
                updatedInstant = EPOCH, creationInstant = EPOCH, position = driveDao.nextFolderPosition(container.id),
                containerId = container.id, sealedHead = head,
            )
        )
    }

    // A plain note found in the container's folder on Drive, taken in: true once its text is here
    // and the file can go
    private suspend fun takeInNote(container: ContainerEntity, sealedFolder: DriveFile, plain: DriveFile, deletion: DriveDeleteForGoodEntity?, tree: SealedTree, open: OpenContainer): Boolean {
        val uuid = plain.itemUuid ?: return true
        val text = drive.download(plain.id)
        // A plain text sealed here: the plain files it names wait for the files' job
        vault.sealedNotesCome(container.uuid)
        val title = noteTitleOf(plain.name)
        val folderUuid = plain.parents.firstNotNullOfOrNull { parent -> tree.byId[parent]?.takeIf { it.kind == DRIVE_KIND_FOLDER }?.itemUuid }
        val edited = plain.editedMillis
        val local = dao.noteByUuid(uuid)
        val plainIcon = plain.appProperties[NOTE_ICON]?.takeIf { it.isNotBlank() }
        val plainIconColor = plain.appProperties[NOTE_ICON_COLOR]?.takeIf { it.isNotBlank() }
        if (local == null) {
            val place = placeIn(container, folderUuid) ?: NotePlace.Container(container.id)
            val sealed = open.sealNote(uuid, OpenedNote(title, text, plain.createdTime.toEpochMilliseconds(), edited, icon = plainIcon, iconColor = plainIconColor))
            val id = dao.insertNote(
                NoteEntity(
                    folderId = place.folderId, containerId = place.containerId, title = "", content = "", uuid = uuid,
                    creationInstant = EPOCH, updatedInstant = EPOCH, deletedAt = if (plain.trashed) plain.modifiedTime else null,
                    position = driveDao.nextNotePosition(place), sealedHead = sealed.head, sealedBody = sealed.body,
                )
            )
            // Sealed on Drive in the same pass: no device takes the container without it
            dao.note(id)?.let { createNote(container, sealedFolder, it, place.folderId?.let { folderId -> dao.folder(folderId)?.uuid }) }
            return true
        }
        // A plain note here that another device put, on Drive, into a folder this device moved into
        // the container: it follows the folder when it did not change here since its last sync
        if (local.sealedHead == null && !local.waitsForSeal && dao.encryptedContainerOfNote(local.id) == null) {
            return folderUuid != null && followsItsFolder(container, sealedFolder, local, plain, folderUuid, title, text, edited, open)
        }
        // In another place here: a border crossing. Kept aside here: it waits
        if (local.waitsForSeal || local.sealedHead == null || dao.encryptedContainerOfNote(local.id)?.uuid != container.uuid) return false
        val mine = open.openNote(uuid, checkNotNull(local.sealedHead), checkNotNull(local.sealedBody)) ?: return false
        if (mine.title == title && mine.text == text) return true
        // Still the very text that plain file had when it was last synced: the clear edit is an edit,
        // sent at once, so that a device turning the container sealed now takes the edited twin
        if (deletion?.bytesSha256 != null && deletion.bytesSha256 == local.sha()) {
            val sealed = open.sealNote(uuid, mine.copy(title = title, text = text, edited = maxOf(edited, mine.edited)))
            if (!writeNote(container, local, sealed.head, sealed.body, local.place, local.deletedAt?.toEpochMilliseconds())) return false
            val row = dao.sealedSyncRow(SEALED_NOTE, uuid)
            val rowFileId = row?.fileId
            val written = dao.note(local.id)
            if (row != null && rowFileId != null && !row.isOldPlainFile && written != null && drive.revision(rowFileId) == row.revision) {
                val file = cacheRemote(drive.update(rowFileId, content = sealedNoteFile(checkNotNull(written.sealedHead), checkNotNull(written.sealedBody)), mimeType = SEALED_MIME_TYPE))
                saveRow(row.copy(revision = file.revision, bytesSha256 = written.sha()))
            }
            return true
        }
        if (dao.sealedConflict(uuid) != null) return false
        val theirs = open.sealNote(uuid, OpenedNote(title, text, plain.createdTime.toEpochMilliseconds(), edited, icon = plainIcon, iconColor = plainIconColor))
        val row = dao.sealedSyncRow(SEALED_NOTE, uuid)
        dao.upsertSealedConflict(
            SealedConflictEntity(
                uuid, container.uuid, row?.fileId, row?.revision, row?.bytesSha256, row?.parentUuid, row?.deleted ?: false,
                theirs.head, theirs.body, folderUuid, plain.trashed,
            )
        )
        return true
    }

    private suspend fun followsItsFolder(
        container: ContainerEntity, sealedFolder: DriveFile, local: NoteEntity, plain: DriveFile, folderUuid: String, title: String, text: String, edited: Long, open: OpenContainer,
    ): Boolean {
        val place = placeIn(container, folderUuid)?.takeIf { it is NotePlace.Folder } ?: return false
        val base = driveDao.noteSyncRow(local.uuid) ?: return false
        val hereUuid = local.folderId?.let { dao.folder(it)?.uuid } ?: local.containerId?.let { dao.container(it)?.uuid }
        if (base.title != local.title || base.content != local.content || base.folderUuid != hereUuid || base.deleted != (local.deletedAt != null)) return false
        val plainIcon = plain.appProperties[NOTE_ICON]?.takeIf { it.isNotBlank() }
        val plainIconColor = plain.appProperties[NOTE_ICON_COLOR]?.takeIf { it.isNotBlank() }
        val sealed = open.sealNote(local.uuid, OpenedNote(title, text, plain.createdTime.toEpochMilliseconds(), edited, icon = plainIcon, iconColor = plainIconColor))
        val moved = session.leaveForDrive({ noteId, _ -> noteId == local.id }, { it == local.id }) {
            database.withWriteTransaction {
                val now = dao.note(local.id)
                if (now == null || now.sealedHead != null || now.title != local.title || now.content != local.content || now.folderId != local.folderId ||
                    now.containerId != local.containerId || now.deletedAt != local.deletedAt) {
                    false
                } else {
                    val deletedAt = if (plain.trashed) now.deletedAt?.toEpochMilliseconds() ?: now() else null
                    database.borderDao().placeSealedNoteAt(now.id, place.folderId, place.containerId, driveDao.nextNotePosition(place), sealed.head, sealed.body, deletedAt)
                    dao.deleteNoteSyncRows(listOf(now.uuid))
                    dao.deleteConflicts(listOf(now.uuid))
                    true
                }
            }
        }
        if (!moved) return false
        vault.compact()
        dao.note(local.id)?.let { createNote(container, sealedFolder, it, folderUuid) }
        return true
    }

    // ---- REMOVED HERE: THE MIRROR ON DRIVE ----

    // After the plain pass filled its folder: once every folder and note of it is up in clear, the
    // folder turns plain, then the sealed items go for good. One changed on Drive since this device
    // removed the encryption (another device sealed an edit meanwhile) stays: that device takes it
    // in at its next unlock
    private suspend fun finishUnsealing(container: ContainerEntity, folder: DriveFile, tree: SealedTree) {
        if (container.isEncrypted) return
        val noteRows = driveDao.noteSyncRows().map { it.uuid }.toSet()
        val folderRows = driveDao.folderSyncRows().map { it.uuid }.toSet()
        val folders = dao.foldersOfContainer(container.id)
        val notes = dao.notesOfContainer(container.id)
        if (folders.any { it.uuid !in folderRows } || notes.any { it.uuid !in noteRows }) return
        cacheRemote(drive.update(folder.id, appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_CONTAINER, UNSEALING to null)))
        dao.deleteSealedSyncRow(SEALED_CONTAINER, container.uuid)
        for (deletion in dao.deleteForGoodRows().filter { it.containerUuid == container.uuid && it.kind == DELETE_SEALED }) {
            val file = tree.byId[deletion.fileId]
            if (file == null || deletion.revision == null || (file.revision == deletion.revision && !drive.changedSinceTheListing(file))) {
                drive.delete(deletion.fileId)
                uncacheRemote(deletion.fileId)
            }
            dao.deleteDeleteForGood(deletion.fileId)
        }
    }

    // ---- CONFLICTS, THE CONTAINER OPEN ----

    // What waited for the key: a twin kept against the plain base it had here is settled against
    // it; equal texts are settled without asking; a merge by hand with no marker line left goes as
    // an edit. The rest is shown, opened in memory only.
    // Returns true if any conflict or plain base was settled/updated.
    suspend fun settle(container: ContainerEntity, open: OpenContainer): Boolean {
        var basesGone = false
        var settled = false
        for (conflict in dao.sealedConflicts().filter { it.containerUuid == container.uuid }) {
            val local = dao.noteByUuid(conflict.noteUuid)
            if (local == null) {
                // Gone here: Drive's comes back as a new note
                dao.deleteSealedConflict(conflict.noteUuid)
                dao.deleteSealedSyncRow(SEALED_NOTE, conflict.noteUuid)
                settled = true
                continue
            }
            val localHead = local.sealedHead
            val localBody = local.sealedBody
            if (local.waitsForSeal || localHead == null || localBody == null) continue
            val mine = open.openNote(local.uuid, localHead, localBody) ?: continue
            val theirs = open.openNote(local.uuid, conflict.theirHead, conflict.theirBody) ?: continue
            val sameText = mine.title == theirs.title && mine.text == theirs.text
            when {
                conflict.mergingByHand -> if (!hasConflictMarkers(mine.text)) {
                    dao.deleteSealedConflict(conflict.noteUuid)
                    settled = true
                }
                conflict.plainBase -> {
                    val base = driveDao.noteSyncRow(local.uuid)
                    when {
                        // Drive's twin is the text this device last synced: what is here is an edit
                        base != null && base.title == theirs.title && base.content == theirs.text -> {
                            dao.deleteSealedConflict(conflict.noteUuid)
                            settled = true
                        }
                        sameText -> {
                            keepTheirs(container, conflict, local, keepPlace = true)
                            settled = true
                        }
                        else -> dao.upsertSealedConflict(conflict.copy(plainBase = false))
                    }
                    dao.deleteNoteSyncRows(listOf(local.uuid))
                    basesGone = true
                }
                sameText -> {
                    // Drive's very bytes when they are its sealed file, so that both sides hold the same
                    if (SealedNoteBytes(conflict.theirHead, conflict.theirBody).sha() == conflict.driveSha256) keepTheirs(container, conflict, local, keepPlace = true)
                    else {
                        setRowToDriveSide(conflict)
                        dao.deleteSealedConflict(conflict.noteUuid)
                    }
                    settled = true
                }
            }
        }
        if (basesGone) vault.compact()
        return settled || basesGone
    }

    // The open conflicts of the open containers, opened in memory for the dialog: never on the disk
    suspend fun openConflicts(conflicts: List<SealedConflictEntity>, open: Set<String>): List<DriveConflict> = conflicts
        .filter { !it.plainBase && it.containerUuid in open }
        .mapNotNull { conflict ->
            val container = vault.openContainer(conflict.containerUuid) ?: return@mapNotNull null
            val local = dao.noteByUuid(conflict.noteUuid)?.takeIf { it.sealedHead != null && it.sealedBody != null } ?: return@mapNotNull null
            val mine = container.openNote(local.uuid, local.sealedHead!!, local.sealedBody!!) ?: return@mapNotNull null
            val theirs = container.openNote(local.uuid, conflict.theirHead, conflict.theirBody) ?: return@mapNotNull null
            DriveConflict(
                noteUuid = local.uuid,
                noteId = local.id,
                thisDevice = ConflictSide(mine.title, mine.text, local.deletedAt != null, Instant.fromEpochMilliseconds(mine.edited)),
                drive = ConflictSide(theirs.title, theirs.text, conflict.theirDeleted, Instant.fromEpochMilliseconds(theirs.edited)),
                driveDeletedForGood = false,
                mergingByHand = conflict.mergingByHand,
            )
        }

    // The owner's choice for a sealed note's conflict, its container open. Each one only writes the
    // side kept here, sealed, and sets the sync row to Drive's side: the next sync sends or keeps
    // it as any change made on one side. false when it is not a sealed note's conflict
    suspend fun resolve(uuid: String, choice: ConflictChoice): Boolean {
        val conflict = dao.sealedConflict(uuid) ?: return false
        val container = dao.containerByUuid(conflict.containerUuid)
        if (container == null) {
            dao.deleteSealedConflict(uuid)
            return true
        }
        val open = vault.openContainer(container.uuid) ?: return true
        val local = dao.noteByUuid(uuid)
        val localHead = local?.sealedHead
        val localBody = local?.sealedBody
        if (local == null || localHead == null || localBody == null) {
            dao.deleteSealedConflict(uuid)
            dao.deleteSealedSyncRow(SEALED_NOTE, uuid)
            return true
        }
        val mine = open.openNote(uuid, localHead, localBody) ?: return true
        val theirs = open.openNote(uuid, conflict.theirHead, conflict.theirBody) ?: return true
        when (choice) {
            ConflictChoice.ThisDevice -> keepMine(conflict)
            ConflictChoice.Drive -> keepTheirs(container, conflict, local, keepPlace = false)
            ConflictChoice.MostRecent -> if (theirs.edited > mine.edited) keepTheirs(container, conflict, local, keepPlace = false) else keepMine(conflict)
            ConflictChoice.MergeByHand -> {
                if (isStandaloneWhiteboardNote(mine.text) || isStandaloneWhiteboardNote(theirs.text)) {
                    val dupUuid = randomUUID
                    val baseTitle = theirs.title.ifBlank { mine.title }.ifBlank { "Whiteboard" }
                    val dupNote = theirs.copy(
                        title = "$baseTitle (conflit)",
                        edited = now(),
                        icon = theirs.icon ?: mine.icon ?: NoteIcon.Whiteboard.wireValue,
                    )
                    val sealedDup = open.sealNote(dupUuid, dupNote)
                    dao.insertNote(
                        NoteEntity(
                            folderId = local.place.folderId,
                            containerId = local.place.containerId,
                            title = "",
                            content = "",
                            uuid = dupUuid,
                            creationInstant = EPOCH,
                            updatedInstant = EPOCH,
                            position = driveDao.nextNotePosition(local.place),
                            sealedHead = sealedDup.head,
                            sealedBody = sealedDup.body,
                        )
                    )
                    driveDao.restoreFoldersOfLiveNotes(now())
                    keepMine(conflict)
                } else {
                    val merged = open.sealNote(uuid, mine.copy(text = mergeWithMarkers(mine.text, theirs.text), edited = now()))
                    if (!writeNote(container, local, merged.head, merged.body, local.place, null)) return true
                    driveDao.restoreFoldersOfLiveNotes(now())
                    setRowToDriveSide(conflict)
                    dao.upsertSealedConflict(conflict.copy(mergingByHand = true))
                }
            }
        }
        return true
    }

    private suspend fun keepMine(conflict: SealedConflictEntity) {
        setRowToDriveSide(conflict)
        dao.deleteSealedConflict(conflict.noteUuid)
    }

    // The other side into the note, sealed bytes as they are; its folder and trash too unless
    // keepPlace (equal texts settled alone)
    private suspend fun keepTheirs(container: ContainerEntity, conflict: SealedConflictEntity, local: NoteEntity, keepPlace: Boolean) {
        val place = if (keepPlace) local.place else placeIn(container, conflict.theirParentUuid) ?: local.place
        val deletedAt = when {
            keepPlace -> local.deletedAt?.toEpochMilliseconds()
            conflict.theirDeleted -> local.deletedAt?.toEpochMilliseconds() ?: now()
            else -> null
        }
        if (!writeNote(container, local, conflict.theirHead, conflict.theirBody, place, deletedAt)) return
        if (deletedAt == null) driveDao.restoreFoldersOfLiveNotes(now())
        setRowToDriveSide(conflict)
        dao.deleteSealedConflict(conflict.noteUuid)
    }

    // The sync row becomes Drive's side, so that this device's note is the only change left
    private suspend fun setRowToDriveSide(conflict: SealedConflictEntity) {
        val fileId = conflict.driveFileId
        if (fileId == null) {
            dao.deleteSealedSyncRow(SEALED_NOTE, conflict.noteUuid)
        } else {
            saveRow(
                SealedSyncEntity(
                    conflict.noteUuid, SEALED_NOTE, conflict.containerUuid, conflict.driveParentUuid, fileId,
                    conflict.driveRevision, conflict.driveSha256, conflict.driveDeleted,
                )
            )
        }
    }

    // Another « Noteelus » folder: every sealed item is matched again by uuid, as on a first sync.
    // What remembers old plain files stays: they are this device's to delete
    suspend fun startOver() {
        dao.deleteSealedRowsButOldPlainFiles()
    }
}
