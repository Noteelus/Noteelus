package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.common.mimeTypeOf
import com.melanoxy.noteelus.core.crypto.SEALED_FILE_EXTENSION
import com.melanoxy.noteelus.core.crypto.SEALED_POSTER_EXTENSION
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity
import com.melanoxy.noteelus.core.database.dao.SealedDao
import com.melanoxy.noteelus.core.database.dao.SyncedNoteRow
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_KEY
import com.melanoxy.noteelus.core.database.model.LARGE_ATTACHMENT_THRESHOLD_BYTES
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.isAttachmentOnlineOnly
import com.melanoxy.noteelus.core.database.model.noteMediaStorageOf
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENTS
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_POSTER
import com.melanoxy.noteelus.core.drive.DRIVE_MEDIA_KINDS
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_KEY_FP
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.SEALED_MIME_TYPE
import com.melanoxy.noteelus.core.drive.applyDriveChanges
import com.melanoxy.noteelus.core.drive.asThreadSafeSource
import com.melanoxy.noteelus.core.drive.openDriveRangeSource
import com.melanoxy.noteelus.core.drive.toDriveFile
import com.melanoxy.noteelus.core.drive.toRemoteEntity
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.openWebPlainDriveStream
import com.melanoxy.noteelus.core.platform.openWebSealedDriveStream
import com.melanoxy.noteelus.core.platform.platformLogMediaDiagnostic
import com.melanoxy.noteelus.core.platform.WrongSizeException
import com.melanoxy.noteelus.core.platform.evictLocalFiles
import com.melanoxy.noteelus.core.platform.evictedLocalFiles
import com.melanoxy.noteelus.data.notes.services.forgetFilesGone
import com.melanoxy.noteelus.data.notes.services.goneFileNames
import com.melanoxy.noteelus.core.platform.pinLocalFiles
import com.melanoxy.noteelus.core.platform.pinnedLocalFiles
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.common.platformIsWeb
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.toByteArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.uuid.Uuid

// The folder of « Noteelus » that holds the files of the notes, by their stored names
const val DRIVE_ATTACHMENTS_NAME = "Attachments"

// So many files go across at once: a large video never holds back the others for long
private const val FILES_AT_ONCE = 3

// Where a file a note uses and this device lacks stands with Drive. A file in no state is not
// looked for on Drive, as without an account: the pane says it is not on this device
enum class AttachmentTransfer {
    Coming, // on Drive, on its way here
    Failed, // on Drive, its download failed: the next pass or Réessayer tries again
    NotOnDrive, // not on Drive yet, as a large video still going up from another device
}

// The files of the notes, after the notes: each one a note uses goes to Drive once, by its stored
// name, which is unique; each one a live note here lacks comes from Drive. Nothing is kept of it
// in the database: each pass compares the notes, this device's folder and Drive's listing, so a pass
// cut anywhere is finished by the next. Sync never deletes a file a note may still want: one this
// device deleted itself, named by no note any more, goes to Drive's own Corbeille (deleteWhatWentHere)
internal class DriveAttachments(
    private val drive: DriveClient,
    private val dao: DriveDao,
    private val storage: FileStorageManager,
    private val transfers: MutableStateFlow<Map<String, AttachmentTransfer>>,
    // The encrypted containers' files (lot K5)
    private val vault: ContainerVault? = null,
    private val sealedDao: SealedDao? = null,
    // A crossing of the border made elsewhere waits here (a key, a place): a note this device still
    // holds sealed may be plain on another device, which names the plain copy
    private val crossingsWait: () -> Boolean = { false },
    private val onForgetGone: suspend (Set<String>) -> Unit = { storage.forgetFilesGone(it) },
    private val remoteAttachmentsFlow: MutableStateFlow<Map<String, DriveAttachmentInfo>> = MutableStateFlow(emptyMap()),
    private val tempTransfersFlow: MutableStateFlow<Map<String, AttachmentTransfer>> = MutableStateFlow(emptyMap()),
    private val localMediaVersionFlow: MutableStateFlow<Long> = MutableStateFlow(0L),
    private val allLocalNotes: suspend () -> List<SyncedNoteRow> = { dao.allNotes() },
    private val captureVideoPoster: (suspend (filePath: String, storedName: String) -> Unit)? = null,
    private val captureAudioWaveform: (suspend (filePath: String, storedName: String) -> Unit)? = null,
    private val syncProgressFlow: MutableStateFlow<DriveSyncProgress?>? = null,
    private val isFileActivelyPlaying: (String) -> Boolean = { false },
    private val cacheMutex: Mutex = Mutex(),
    private val forceOnlineOnlyMedia: Boolean = false,
) {
    internal data class FilesSyncOutcome(
        val mutatedDrive: Boolean,
        val anyUploadFailed: Boolean,
    )

    private val accountKey: String = (dao as? AccountDriveDao)?.accountKey.orEmpty()
    private val rawDao: DriveDao = (dao as? AccountDriveDao)?.raw ?: dao

    private suspend fun upsertRemoteCached(file: DriveFile) {
        cacheMutex.withLock { dao.upsertRemoteFiles(listOf(file.toRemoteEntity(accountKey))) }
    }

    private suspend fun upsertRemoteCached(files: List<com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity>) {
        if (files.isEmpty()) return
        cacheMutex.withLock { dao.upsertRemoteFiles(files) }
    }

    private suspend fun deleteRemoteCached(fileIds: List<String>) {
        if (fileIds.isEmpty()) return
        cacheMutex.withLock { dao.deleteRemoteFiles(fileIds) }
    }
    private val posterTurns = Semaphore(4)
    private val posterKeyGuard = Mutex()
    private val posterKeyLocks = mutableMapOf<Pair<String, String>, Mutex>()
    private val recentUploadedPosters = mutableMapOf<Pair<String, String>, DriveFile>()
    private val tempSealedLock = Mutex()
    private val remoteLock = Mutex()
    private var plainRemoteAttachments: Map<String, DriveAttachmentInfo> = emptyMap()
    private var sealedRemoteAttachments: Map<String, DriveAttachmentInfo> = emptyMap()
    // Sealed files temporarily downloaded for ONLINE_ONLY preview/playback: (containerUuid, fileUuid)
    private val tempSealedFiles = mutableSetOf<Pair<String, String>>()

    private class MediaSnapshot(
        val plain: MutableList<DriveFile>,
        val sealedFiles: MutableList<DriveFile>,
        val sealedPosters: MutableList<DriveFile>,
    )

    // In-memory snapshot of what Drive already holds, updated after listings/uploads so exit flushes
    // can skip zero-upload passes without hitting Drive or waiting behind background downloads.
    @kotlin.concurrent.Volatile
    private var knownRemotePlainNames: Set<String>? = null
    @kotlin.concurrent.Volatile
    private var knownRemoteSealedFiles: Map<String, Set<String>>? = null
    @kotlin.concurrent.Volatile
    private var knownRemoteSealedPosters: Map<String, Set<String>>? = null
    @kotlin.concurrent.Volatile
    private var lockedDeferredLargeByContainer: Map<String, Set<String>> = emptyMap()
    @kotlin.concurrent.Volatile
    private var liveReferencedPlainNames: Set<String>? = null

    private class UploadNoLongerReferencedException : Exception("attachment no longer referenced")

    private sealed interface PlainUploadResult {
        data class Uploaded(val file: DriveFile) : PlainUploadResult
        data object AbortedUnreferenced : PlainUploadResult
        data object Failed : PlainUploadResult
    }

    suspend fun refreshReferencedPlainNames() {
        val used = mutableSetOf<String>()
        for (note in dao.allNotes()) {
            used += attachmentNamesOf(note.content)
        }
        liveReferencedPlainNames = used
    }

    fun hasLockedDeferredDownloads(containerUuid: String): Boolean =
        lockedDeferredLargeByContainer[containerUuid]?.isNotEmpty() == true

    private suspend fun <T> withPosterKeyLock(containerUuid: String, uuid: String, block: suspend () -> T): T {
        val lock = posterKeyGuard.withLock { posterKeyLocks.getOrPut(containerUuid to uuid) { Mutex() } }
        return lock.withLock { block() }
    }

    // Fast, zero-network local check of whether any local attachment/poster/reseal/deletion still
    // needs to be pushed to Drive. Returns true whenever remote listings are not known yet so an
    // exit right after cold start never skips a real local upload.
    suspend fun hasPendingLocalUploads(): Boolean {
        if (dao.rootFolderId() == null) return false
        if (notesJustSynced.value && storage.goneFileNames().isNotEmpty() && !crossingsWait()) {
            return true
        }
        val notes = dao.allNotes()
        val used = mutableSetOf<String>()
        for (note in notes) {
            used += attachmentNamesOf(note.content)
        }
        if (used.isNotEmpty()) {
            val here = used.filterTo(mutableSetOf()) { isHere(it) }
            if (here.isNotEmpty()) {
                val knownPlain = knownRemotePlainNames ?: return true
                if (here.any { it !in knownPlain }) return true
            }
        }
        val sf = vault?.sealedFiles
        val sDao = sealedDao
        if (sf != null && sDao != null) {
            val encrypted = sDao.encryptedContainers().map { it.uuid }.toSet()
            val rows = sDao.sealedSyncRowsOfKind(SEALED_CONTAINER)
                .filter { it.uuid in encrypted && it.fileId != null }
                .filter { sDao.sealedSyncRow(SEALED_KEY, it.uuid)?.fileId != null }
                .filter { sf.mergeMarkOf(it.uuid) == null }
            if (rows.isNotEmpty()) {
                val knownSealed = knownRemoteSealedFiles
                val knownPosters = knownRemoteSealedPosters
                for (row in rows) {
                    if (hasStaleRemoteSealedCopies(row.uuid, includeUntaggedLegacy = false)) return true
                    if (sf.dirtyPosterUuidsOf(row.uuid).isNotEmpty()) return true
                    if (sf.filesAreLeft(row.uuid)) return true
                    if (sf.pendingMigrationUuidsOf(row.uuid).isNotEmpty() && vault?.isOpen(row.uuid) == true) return true
                    if (sf.goneNotToldOf(row.uuid).isNotEmpty() && vault?.isOpen(row.uuid) == true) return true
                    val hereFiles = sf.sealedFileUuids(row.uuid)
                    if (hereFiles.isNotEmpty()) {
                        val remoteFiles = knownSealed?.get(row.uuid) ?: return true
                        if (hereFiles.any { it !in remoteFiles }) return true
                    }
                    val herePosters = sf.sealedPosterUuids(row.uuid)
                    if (herePosters.isNotEmpty()) {
                        val remotePosters = knownPosters?.get(row.uuid) ?: return true
                        if (herePosters.any { it !in remotePosters }) return true
                    }
                }
            }
        }
        return false
    }

    internal suspend fun hasStaleRemoteSealedCopies(
        containerUuid: String,
        includeUntaggedLegacy: Boolean,
    ): Boolean {
        val currentVault = vault ?: return false
        val sf = currentVault.sealedFiles ?: return false
        val sDao = sealedDao ?: return false
        val currentKeyFp = currentVault.keyFingerprintOf(containerUuid) ?: return false
        val folderId = sDao.sealedSyncRow(SEALED_CONTAINER, containerUuid)?.fileId ?: return false
        val hereFiles = sf.sealedFileUuids(containerUuid)
        val herePosters = sf.sealedPosterUuids(containerUuid)
        if (hereFiles.isEmpty() && herePosters.isEmpty()) return false
        val cached = dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE, DRIVE_KIND_SEALED_POSTER))
            .asSequence()
            .filter { !it.trashed }
            .map { it.toDriveFile() }
            .filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] != null }
            .toList()
        val cmp = sealedCopyComparator(currentKeyFp)
        val fileGroups = cached
            .filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_FILE }
            .groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
        for (uuid in hereFiles) {
            val winner = fileGroups[uuid]?.maxWithOrNull(cmp) ?: continue
            val remoteFp = winner.appProperties[DRIVE_SEALED_KEY_FP]
            if (!remoteFp.isNullOrBlank() && remoteFp != currentKeyFp) return true
            if (includeUntaggedLegacy && !forceOnlineOnlyMedia && remoteFp.isNullOrBlank()) return true
        }
        val posterGroups = cached
            .filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_POSTER }
            .groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
        for (uuid in herePosters) {
            val winner = posterGroups[uuid]?.maxWithOrNull(cmp) ?: continue
            val remoteFp = winner.appProperties[DRIVE_SEALED_KEY_FP]
            if (!remoteFp.isNullOrBlank() && remoteFp != currentKeyFp) return true
            if (includeUntaggedLegacy && !forceOnlineOnlyMedia && remoteFp.isNullOrBlank()) return true
        }
        return false
    }

    private suspend fun updatePlainRemoteAttachments(
        transform: (Map<String, DriveAttachmentInfo>) -> Map<String, DriveAttachmentInfo>,
    ) {
        remoteLock.withLock {
            plainRemoteAttachments = transform(plainRemoteAttachments)
            remoteAttachmentsFlow.value = plainRemoteAttachments + sealedRemoteAttachments
        }
    }

    private suspend fun updateSealedRemoteAttachments(
        transform: (Map<String, DriveAttachmentInfo>) -> Map<String, DriveAttachmentInfo>,
    ) {
        remoteLock.withLock {
            sealedRemoteAttachments = transform(sealedRemoteAttachments)
            remoteAttachmentsFlow.value = plainRemoteAttachments + sealedRemoteAttachments
        }
    }

    /**
     * Hydrates [remoteAttachmentsFlow] from the local Room `driveRemoteFile` cache so evicted
     * `ONLINE_ONLY` / `ONLINE_ONLY_LARGE` attachments know their Drive byte sizes right at startup
     * or container unlock without waiting for a full network file pass.
     */
    suspend fun seedRemoteAttachmentsFromCache() {
        val cachedPlain = oldestCopies(
            dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT))
                .asSequence()
                .filter { !it.trashed }
                .map { it.toDriveFile() }
                .toList(),
        ).mapValues { (name, f) -> DriveAttachmentInfo(name, f.size, f.thumbnailLink) }

        val currentVault = vault
        val currentSealedDao = sealedDao
        val cachedSealed = if (currentVault != null && currentSealedDao != null) {
            val openContainers = currentVault.state.value.open
            if (openContainers.isEmpty()) {
                emptyMap()
            } else {
                val allSealedRemote = dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE))
                    .asSequence()
                    .filter { !it.trashed }
                    .map { it.toDriveFile() }
                    .toList()
                buildMap {
                    for (containerUuid in openContainers) {
                        val folderId = currentSealedDao.sealedSyncRow(SEALED_CONTAINER, containerUuid)?.fileId ?: continue
                        val mediaEntries = currentVault.sealedMediaStorageEntries(containerUuid) ?: continue
                        val keyFp = currentVault.keyFingerprintOf(containerUuid)
                        val cmp = sealedCopyComparator(keyFp)
                        val byUuid = allSealedRemote
                            .filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] != null }
                            .groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
                            .mapValues { (_, same) -> same.maxWith(cmp) }
                        for (entry in mediaEntries) {
                            for (name in entry.names) {
                                val uuid = uuidPartOf(name) ?: continue
                                val remote = byUuid[uuid] ?: continue
                                put(name, DriveAttachmentInfo(name, remote.size))
                            }
                        }
                    }
                }
            }
        } else {
            emptyMap()
        }

        remoteLock.withLock {
            if (cachedPlain.isNotEmpty()) {
                plainRemoteAttachments = cachedPlain + plainRemoteAttachments
            }
            if (cachedSealed.isNotEmpty()) {
                sealedRemoteAttachments = cachedSealed + sealedRemoteAttachments
            }
            remoteAttachmentsFlow.value = plainRemoteAttachments + sealedRemoteAttachments
        }
    }

    // Those of the note open on the screen, which go first. The pane asks for each missing file of
    // the note on its own: the names add up, and each pass keeps those still missing
    private val first = MutableStateFlow<Set<String>>(emptySet())

    // Set by each sync of the notes, taken by the pass of the files that follows it: only that one,
    // which has every note Drive held, takes a file out of « Attachments » or looks for one in
    // Drive's Corbeille. A pass the pane asks for, or one that looks again for a file, does neither
    private val notesJustSynced = MutableStateFlow(false)

    fun notesSynced() {
        notesJustSynced.value = true
    }

    suspend fun syncOnce(
        uploadsOnly: Boolean = false,
        freshDeltaFromNotes: Boolean = false,
        afterTheNotes: Boolean = false,
    ): FilesSyncOutcome {
        try {
            val rootId = dao.rootFolderId() ?: return FilesSyncOutcome(mutatedDrive = false, anyUploadFailed = false)
            val effectiveAfterTheNotes = afterTheNotes || notesJustSynced.value
            var cachedSnapshot: MediaSnapshot? = null
            suspend fun snapshot(): MediaSnapshot {
                cachedSnapshot?.let { return it }
                return loadMediaSnapshot(freshDeltaFromNotes = freshDeltaFromNotes).also { cachedSnapshot = it }
            }
            val plainOutcome = syncPlainFiles(
                rootId,
                uploadsOnly = uploadsOnly,
                afterTheNotes = effectiveAfterTheNotes,
                getSnapshot = ::snapshot,
            )
            val sealedOutcome = syncSealedFiles(
                uploadsOnly = uploadsOnly,
                afterTheNotes = effectiveAfterTheNotes,
                getSnapshot = ::snapshot,
            )
            if (!uploadsOnly) {
                notesJustSynced.value = false
            }
            return FilesSyncOutcome(
                mutatedDrive = plainOutcome.mutatedDrive || sealedOutcome.mutatedDrive,
                anyUploadFailed = plainOutcome.anyUploadFailed || sealedOutcome.anyUploadFailed,
            )
        } finally {
            syncProgressFlow?.value = null
        }
    }

    private suspend fun loadMediaSnapshot(freshDeltaFromNotes: Boolean): MediaSnapshot {
        val accountRoot = dao.accountRoot()
        val mediaFiles: List<DriveFile> = if (accountRoot != null && !accountRoot.changePageToken.isNullOrBlank()) {
            if (!accountRoot.attachmentsCacheSeeded) {
                val all = drive.listAllMediaFiles()
                cacheMutex.withLock {
                    dao.replaceRemoteFilesByKinds(DRIVE_MEDIA_KINDS, all.map { it.toRemoteEntity(accountKey) })
                    dao.markAttachmentsCacheSeeded(true)
                }
                all
            } else if (!freshDeltaFromNotes) {
                val delta = applyDriveChanges(drive, dao, accountRoot, accountKey, cacheMutex)
                if (delta.requiresFullSync) {
                    val all = drive.listAllMediaFiles()
                    cacheMutex.withLock {
                        dao.replaceRemoteFilesByKinds(DRIVE_MEDIA_KINDS, all.map { it.toRemoteEntity(accountKey) })
                    }
                    all
                } else {
                    dao.remoteFilesByKinds(DRIVE_MEDIA_KINDS).filter { !it.trashed }.map { it.toDriveFile() }
                }
            } else {
                dao.remoteFilesByKinds(DRIVE_MEDIA_KINDS).filter { !it.trashed }.map { it.toDriveFile() }
            }
        } else {
            drive.listAllMediaFiles()
        }
        val plain = mutableListOf<DriveFile>()
        val sealedFiles = mutableListOf<DriveFile>()
        val sealedPosters = mutableListOf<DriveFile>()
        for (file in mediaFiles) {
            if (file.trashed) continue
            when (file.appProperties[DRIVE_KIND]) {
                DRIVE_KIND_ATTACHMENT -> plain += file
                DRIVE_KIND_SEALED_FILE -> sealedFiles += file
                DRIVE_KIND_SEALED_POSTER -> sealedPosters += file
            }
        }
        return MediaSnapshot(plain = plain, sealedFiles = sealedFiles, sealedPosters = sealedPosters)
    }

    // The sealed files of the encrypted containers, by listing (§6): a sealed file cannot be found
    // by reading notes while locked. Each one here and not in its container's folder on Drive goes
    // up, each one there and not here comes down, locked or not, as bytes no key opens; one goes on
    // Drive only with its container's folder, deleted for good. The plain copy in « Attachments »
    // of a file sealed on Drive now, that no plain note here names, is deleted for good: the one
    // exception to « sync never deletes a file »
    private suspend fun syncSealedFiles(
        uploadsOnly: Boolean = false,
        afterTheNotes: Boolean = false,
        getSnapshot: suspend () -> MediaSnapshot,
    ): FilesSyncOutcome {
        val files = vault?.sealedFiles ?: return FilesSyncOutcome(mutatedDrive = false, anyUploadFailed = false)
        val sealedDao = sealedDao ?: return FilesSyncOutcome(mutatedDrive = false, anyUploadFailed = false)
        val encrypted = sealedDao.encryptedContainers().map { it.uuid }.toSet()
        // A merge whose files the disk refused after its commit ends here if the disk now takes them
        if (!uploadsOnly) vault?.finishMergesLeft()
        // Only where this device's key file is the one on Drive (sent or taken, its row says so). A
        // container another device encrypted first is kept out of Drive here (two encryptions of
        // one container): its sealed files would go into the other's folder, and the other's come
        // here, under a key that opens neither
        val rows = sealedDao.sealedSyncRowsOfKind(SEALED_CONTAINER).filter { it.uuid in encrypted && it.fileId != null }
            .filter { sealedDao.sealedSyncRow(SEALED_KEY, it.uuid)?.fileId != null }
            // A merge of two encryptions on its way, or cut and finished at the next launch: its files
            // are not all under one key yet
            .filter { files.mergeMarkOf(it.uuid) == null }
        if (rows.isEmpty()) {
            knownRemoteSealedFiles = emptyMap()
            knownRemoteSealedPosters = emptyMap()
            if (!uploadsOnly) {
                lockedDeferredLargeByContainer = emptyMap()
                updateSealedRemoteAttachments { emptyMap() }
            }
            return FilesSyncOutcome(mutatedDrive = false, anyUploadFailed = false)
        }
        if (uploadsOnly) {
            val knownFiles = knownRemoteSealedFiles
            val knownPosters = knownRemoteSealedPosters
            val needsNetwork = rows.any { row ->
                hasStaleRemoteSealedCopies(row.uuid, includeUntaggedLegacy = false) ||
                    files.dirtyPosterUuidsOf(row.uuid).isNotEmpty() ||
                    (afterTheNotes && files.goneNotToldOf(row.uuid).isNotEmpty() && vault?.isOpen(row.uuid) == true) ||
                    files.sealedFileUuids(row.uuid).let { local ->
                        local.isNotEmpty() && (knownFiles == null || local.any { it !in knownFiles[row.uuid].orEmpty() })
                    } ||
                    files.sealedPosterUuids(row.uuid).let { local ->
                        local.isNotEmpty() && (knownPosters == null || local.any { it !in knownPosters[row.uuid].orEmpty() })
                    }
            }
            if (!needsNetwork) return FilesSyncOutcome(mutatedDrive = false, anyUploadFailed = false)
        }
        var mutatedDrive = false
        var anyUploadFailed = false
        val snapshot = getSnapshot()
        val onDrive = snapshot.sealedFiles
        val postersOnDrive = snapshot.sealedPosters
        val plainByName = oldestCopies(snapshot.plain)
        val plainByUuid = plainByName.entries.mapNotNull { (stored, f) -> uuidPartOf(stored)?.let { it to f } }.toMap()
        // Only once its folder turned sealed: until then a device may still read the plain copy
        val sealedOnDrive = mutableSetOf<String>()
        val newlySealedOnDrive = mutableSetOf<String>()
        val nextSealedRemote = mutableMapOf<String, DriveAttachmentInfo>()
        val nextKnownFiles = (knownRemoteSealedFiles ?: emptyMap()).toMutableMap()
        val nextKnownPosters = (knownRemoteSealedPosters ?: emptyMap()).toMutableMap()
        val nextDeferredLarge = lockedDeferredLargeByContainer.toMutableMap()
        val atOnce = Semaphore(FILES_AT_ONCE)
        for (row in rows) {
            val folderId = checkNotNull(row.fileId)
            val currentVault = vault
            val isOpen = currentVault?.isOpen(row.uuid) == true
            val currentKeyFp = currentVault?.keyFingerprintOf(row.uuid)
            val copyComparator = sealedCopyComparator(currentKeyFp)
            val fileGroups = onDrive.filter { file ->
                val remoteUuid = file.appProperties[DRIVE_STORED_NAME] ?: return@filter false
                folderId in file.parents && uuidPartOf(remoteUuid) == remoteUuid
            }.groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
            val there = fileGroups
                .mapValues { (_, same) -> same.maxWith(copyComparator) }
                .toMutableMap()
            if (!uploadsOnly && currentKeyFp != null) {
                if (trashMismatchedFileDuplicates(fileGroups, there, onDrive, currentKeyFp)) {
                    mutatedDrive = true
                }
            }
            val posterGroups = postersOnDrive.filter { file ->
                val remoteUuid = file.appProperties[DRIVE_STORED_NAME] ?: return@filter false
                folderId in file.parents && uuidPartOf(remoteUuid) == remoteUuid
            }.groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
            val postersThere = posterGroups
                .mapValues { (_, same) -> same.maxWith(copyComparator) }
                .toMutableMap()
            if (!uploadsOnly) {
                val trashedDupIds = mutableSetOf<String>()
                for ((uuid, same) in posterGroups) {
                    if (same.size <= 1) continue
                    val winner = postersThere.getValue(uuid)
                    for (dup in same) {
                        if (dup.id == winner.id) continue
                        runCatching {
                            val trashed = drive.trash(dup.id)
                            upsertRemoteCached(trashed)
                            trashedDupIds += dup.id
                            mutatedDrive = true
                        }
                    }
                }
                if (trashedDupIds.isNotEmpty()) {
                    postersOnDrive.removeAll { it.id in trashedDupIds }
                }
            }
            val here = files.sealedFileUuids(row.uuid)
            // Those the container's clean-up deleted here at its unlock, no note of it naming them
            // (docs/design/note-files.md). They leave Drive only while the container is open here
            // and once more named by none of its texts: a note come from Drive since may name one,
            // and locked only the key can tell. Into Drive's own Corbeille, never for good, and
            // once: a device whose copy is locked cannot judge and sends its own up again, which
            // is then neither taken down here nor taken out of Drive again (that device's own
            // unlock does it). One a note names again comes down as any file there and not here
            val gone = files.goneUuidsOf(row.uuid)
            var notToTake = gone
            var trashedNow: Set<String> = emptySet()
            // Only trash goneNotTold AFTER notesJustSynced so freshly restored or cross-device notes
            // aren't raced with an older trash mark before their references arrive from Drive.
            if (afterTheNotes && (gone.any { it in there.keys || it in postersThere.keys } || files.goneNotToldOf(row.uuid).isNotEmpty())) {
                val named = vault?.fileUuidsNamedNowIn(row.uuid)
                if (named != null) {
                    files.forgetGone(row.uuid, gone intersect (named + here))
                    notToTake = gone - named - here
                    val toTell = files.goneNotToldOf(row.uuid)
                    onDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] in toTell }.forEach {
                        val trashed = drive.trash(it.id)
                        upsertRemoteCached(trashed)
                        mutatedDrive = true
                    }
                    postersOnDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] in toTell }.forEach {
                        val trashed = drive.trash(it.id)
                        upsertRemoteCached(trashed)
                        mutatedDrive = true
                    }
                    files.goneTold(row.uuid, toTell)
                    trashedNow = toTell
                }
            }
            val mediaEntries = if (uploadsOnly) null else currentVault?.sealedMediaStorageEntries(row.uuid)
            if (afterTheNotes && !uploadsOnly && mediaEntries != null && !row.isOldPlainFile && currentVault != null) {
                val missingReferenced = mediaEntries.asSequence()
                    .filter { !it.deleted }
                    .flatMap { it.names.asSequence() }
                    .mapNotNull(::uuidPartOf)
                    .filter { uuid ->
                        uuid !in here &&
                            uuid !in there &&
                            uuid !in notToTake &&
                            uuid !in plainByUuid &&
                            mediaEntries.none { entry -> entry.names.any { n -> uuidPartOf(n) == uuid && n in plainByName } }
                    }
                    .toSet()
                if (missingReferenced.isNotEmpty()) {
                    val trashedCopies = drive.listTrashedSealedFiles(folderId)
                        .sortedWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })
                    for (copy in trashedCopies) {
                        val storedUuid = copy.appProperties[DRIVE_STORED_NAME] ?: continue
                        if (storedUuid !in missingReferenced || storedUuid in there) continue
                        val restored = drive.trash(copy.id, trashed = false)
                        upsertRemoteCached(restored)
                        there[storedUuid] = restored
                        mutatedDrive = true
                    }
                }
            }
            val pinnedUuids = if (uploadsOnly) emptySet() else storage.pinnedLocalFiles().mapNotNull(::uuidPartOf).toSet()
            val evictedUuids = if (uploadsOnly) emptySet() else storage.evictedLocalFiles().mapNotNull(::uuidPartOf).toSet()
            val tempUuids = if (uploadsOnly) emptySet() else tempSealedLock.withLock {
                tempSealedFiles.filter { it.first == row.uuid }.mapTo(mutableSetOf()) { it.second }
            }
            val storedNameByUuid = mutableMapOf<String, String>()
            val toDownload = (if (uploadsOnly) {
                emptySet()
            } else if (mediaEntries == null) {
                if (forceOnlineOnlyMedia) {
                    // Web (RAM-only): never prefetch locked container media into RAM upfront.
                    nextDeferredLarge.remove(row.uuid)
                    (there.keys - here - notToTake) intersect pinnedUuids
                } else {
                    val knownOnlineOnly = files.onlineOnlyUuidsOf(row.uuid)
                    val lockedSkip = (evictedUuids + knownOnlineOnly) - pinnedUuids
                    val candidates = there.keys - here - notToTake - lockedSkip
                    // Defer multi-MB files while locked: their note's ONLINE_ONLY_LARGE policy cannot
                    // be read until unlocked, so downloading them locked would waste gigabytes only to
                    // evict them immediately on unlock.
                    val (deferredLarge, smallOrPinned) = candidates.partition { uuid ->
                        uuid !in pinnedUuids && (there[uuid]?.size ?: 0L) >= LARGE_ATTACHMENT_THRESHOLD_BYTES
                    }
                    if (deferredLarge.isEmpty()) nextDeferredLarge.remove(row.uuid)
                    else nextDeferredLarge[row.uuid] = deferredLarge.toSet()
                    smallOrPinned.toSet()
                }
            } else {
                nextDeferredLarge.remove(row.uuid)
                val liveLocalUuids = mutableSetOf<String>()
                for (entry in mediaEntries) {
                    for (name in entry.names) {
                        val uuid = uuidPartOf(name) ?: continue
                        if (uuid !in storedNameByUuid) storedNameByUuid[uuid] = name
                        if (entry.deleted) continue
                        val size = files.size(files.sealedFileOf(row.uuid, uuid)) ?: there[uuid]?.size
                        val effectiveMode = if (forceOnlineOnlyMedia) NoteMediaStorage.ONLINE_ONLY else entry.mode
                        if (!effectiveMode.isAttachmentOnlineOnly(name, size)) liveLocalUuids += uuid
                    }
                }
                val wantedSealed = (liveLocalUuids - evictedUuids) + pinnedUuids
                (there.keys - here - notToTake) intersect wantedSealed
            }).filterNotTo(mutableSetOf()) { uuid -> there[uuid]?.hasMismatchedKeyFp(currentKeyFp) == true }
            // Automatically detect and replace stale Drive copies whose keyFp differs from the
            // container's current key, and verify+stamp legacy untagged Drive copies once via Range.
            val (replaceFileTargets, stampedOrTrashedLegacyFiles) = findReplaceFileTargetsAndStampLegacy(
                containerUuid = row.uuid,
                files = files,
                currentVault = currentVault,
                isOpen = isOpen,
                currentKeyFp = currentKeyFp,
                uploadsOnly = uploadsOnly,
                here = here,
                fileGroups = fileGroups,
                there = there,
                onDrive = onDrive,
                copyComparator = copyComparator,
            )
            if (stampedOrTrashedLegacyFiles) mutatedDrive = true
            val damagedLocal = if (!uploadsOnly && isOpen) {
                currentVault!!.damagedFiles.value[row.uuid].orEmpty().mapNotNull(::uuidPartOf).toSet() - replaceFileTargets
            } else {
                emptySet()
            }
            val repairCandidates = if (uploadsOnly) emptySet() else (damagedLocal intersect here intersect there.keys)
            val newFileUploads = (here - there.keys - replaceFileTargets)
            val toMigrateFromPlain = linkedMapOf<String, DriveFile>()
            if (!uploadsOnly && mediaEntries != null && !row.isOldPlainFile && currentVault != null) {
                for (entry in mediaEntries) {
                    for (name in entry.names) {
                        val uuid = uuidPartOf(name) ?: continue
                        if (uuid !in here && uuid !in there && uuid !in notToTake && uuid !in toMigrateFromPlain) {
                            val plainRemote = plainByName[name] ?: plainByUuid[uuid]
                            if (plainRemote != null) toMigrateFromPlain[uuid] = plainRemote
                        }
                    }
                }
            }
            val postersBeforeEvict = files.sealedPosterUuids(row.uuid)
            val preDirtyPosters = files.dirtyPosterUuidsOf(row.uuid)
            val preMismatchedPosters = (postersBeforeEvict intersect postersThere.keys).filterTo(mutableSetOf()) { uuid ->
                postersThere.getValue(uuid).hasMismatchedKeyFp(currentKeyFp)
            }
            val preReplacePosterTargets = ((preDirtyPosters + preMismatchedPosters) intersect postersBeforeEvict)
            val preNewPosterUploads = (postersBeforeEvict - postersThere.keys - preReplacePosterTargets)
            var uploadTotal = replaceFileTargets.size + newFileUploads.size + toMigrateFromPlain.size + preReplacePosterTargets.size + preNewPosterUploads.size
            var uploadCompleted = 0
            fun stepUploadProgress() {
                if (uploadTotal > 0) {
                    syncProgressFlow?.value = DriveSyncProgress(DriveSyncStage.Files, uploadCompleted.coerceAtMost(uploadTotal), uploadTotal)
                }
            }
            stepUploadProgress()
            val sealedStateLock = Mutex()
            var sealedChanged = false
            if (toDownload.isNotEmpty()) {
                coroutineScope {
                    for (uuid in toDownload) launch {
                        atOnce.withPermit {
                            val remote = there.getValue(uuid)
                            if (downloadSealed(files, row.uuid, uuid, remote)) {
                                sealedStateLock.withLock { sealedChanged = true }
                                if (isOpen && currentKeyFp != null &&
                                    remote.appProperties[DRIVE_SEALED_KEY_FP].isNullOrBlank() &&
                                    currentVault!!.canOpenSealedFile(row.uuid, uuid, files.sealedFileOf(row.uuid, uuid))
                                ) {
                                    val stamped = runCatching {
                                        drive.update(remote.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                                    }.getOrNull()
                                    if (stamped != null) {
                                        upsertRemoteCached(stamped)
                                        sealedStateLock.withLock {
                                            there[uuid] = stamped
                                            mutatedDrive = true
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val uploaded = mutableMapOf<String, DriveFile>()
            val uploadedPosters = mutableMapOf<String, DriveFile>()
            for (uuid in repairCandidates) {
                val copies = onDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] == uuid }
                    .filterNot { it.hasMismatchedKeyFp(currentKeyFp) }
                    .sortedWith(copyComparator.reversed())
                val staged = files.mergedFileOf(row.uuid, uuid)
                for (candidate in copies) {
                    val repaired = try {
                        if (downloadSealedTo(files, staged, candidate) && currentVault!!.canOpenSealedFile(row.uuid, uuid, staged)) {
                            files.putMergedInPlace(row.uuid, staged)
                            currentVault.clearDamagedFile(row.uuid, uuid)
                            if (currentKeyFp != null && candidate.appProperties[DRIVE_SEALED_KEY_FP].isNullOrBlank()) {
                                runCatching {
                                    val stamped = drive.update(candidate.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                                    upsertRemoteCached(stamped)
                                    there[uuid] = stamped
                                    mutatedDrive = true
                                }
                            }
                            sealedChanged = true
                            true
                        } else {
                            false
                        }
                    } finally {
                        runCatching { files.delete(staged) }
                    }
                    if (repaired) break
                }
            }
            for (uuid in replaceFileTargets) {
                try {
                    val fresh = uploadSealed(files, row.uuid, uuid, folderId, keyFp = currentKeyFp)
                    if (fresh == null) {
                        anyUploadFailed = true
                        continue
                    }
                    mutatedDrive = true
                    val trashedIds = mutableSetOf<String>()
                    onDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] == uuid && it.id != fresh.id }
                        .forEach { oldCopy ->
                            runCatching {
                                val trashed = drive.trash(oldCopy.id)
                                upsertRemoteCached(trashed)
                                trashedIds += oldCopy.id
                            }
                        }
                    if (trashedIds.isNotEmpty()) {
                        onDrive.removeAll { it.id in trashedIds }
                    }
                    uploaded[uuid] = fresh
                    there[uuid] = fresh
                    currentVault?.clearDamagedFile(row.uuid, uuid)
                } finally {
                    uploadCompleted++
                    stepUploadProgress()
                }
            }
            for (uuid in newFileUploads) {
                try {
                    val fresh = uploadSealed(files, row.uuid, uuid, folderId, keyFp = currentKeyFp)
                    if (fresh != null) {
                        uploaded[uuid] = fresh
                        there[uuid] = fresh
                        mutatedDrive = true
                    } else {
                        anyUploadFailed = true
                    }
                } finally {
                    uploadCompleted++
                    stepUploadProgress()
                }
            }
            val migratedHere = mutableSetOf<String>()
            for ((uuid, plainRemote) in toMigrateFromPlain) {
                try {
                    val sealedOk = currentVault!!.sealPlainStreamToSealedFile(row.uuid, uuid, plainRemote.size) { onChannel ->
                        drive.downloadTo(plainRemote.id, onChannel)
                    }
                    if (sealedOk) {
                        migratedHere += uuid
                        val fresh = uploadSealed(files, row.uuid, uuid, folderId, keyFp = currentKeyFp)
                        if (fresh != null) {
                            uploaded[uuid] = fresh
                            there[uuid] = fresh
                            mutatedDrive = true
                            sealedChanged = true
                        } else {
                            anyUploadFailed = true
                        }
                    } else {
                        anyUploadFailed = true
                    }
                } finally {
                    uploadCompleted++
                    stepUploadProgress()
                }
            }
            val failedReplacements = replaceFileTargets - uploaded.keys
            if (!uploadsOnly && mediaEntries != null) {
                val pendingMig = files.pendingMigrationUuidsOf(row.uuid)
                if (pendingMig.isNotEmpty()) {
                    val referencedUuids = mediaEntries.flatMap { it.names }.mapNotNull(::uuidPartOf).toSet()
                    val resolved = pendingMig.filter { u ->
                        u in there.keys || u in uploaded.keys || u !in referencedUuids || u !in plainByUuid
                    }
                    if (resolved.isNotEmpty()) files.forgetPendingMigration(row.uuid, resolved)
                }
                val allLocalUuids = mutableSetOf<String>()
                val allReferencedUuids = mutableSetOf<String>()
                for (entry in mediaEntries) {
                    for (name in entry.names) {
                        val uuid = uuidPartOf(name) ?: continue
                        if (!entry.deleted) allReferencedUuids += uuid
                        val driveFile = there[uuid] ?: uploaded[uuid]
                        if (driveFile != null) {
                            nextSealedRemote[name] = DriveAttachmentInfo(name, driveFile.size)
                        }
                        val size = files.size(files.sealedFileOf(row.uuid, uuid)) ?: driveFile?.size
                        val effectiveMode = if (forceOnlineOnlyMedia) NoteMediaStorage.ONLINE_ONLY else entry.mode
                        if (!effectiveMode.isAttachmentOnlineOnly(name, size)) allLocalUuids += uuid
                    }
                }
                val wantLocally = (allLocalUuids - evictedUuids) + pinnedUuids
                // Re-read tempSealedFiles fresh right before eviction so an on-demand fetchTemp()
                // that completed while this pass was running is never evicted mid-render.
                val freshTempUuids = tempSealedLock.withLock {
                    tempSealedFiles.filter { it.first == row.uuid }.mapTo(mutableSetOf()) { it.second }
                }
                val keepSealed = wantLocally + tempUuids + freshTempUuids
                // Only consider a file safely backed up for eviction when Drive holds a copy
                // matching the container's current keyFp (never evict over a stale/unverified copy).
                val confirmedOnDrive = buildSet {
                    addAll(uploaded.keys)
                    for ((uuid, remote) in there) {
                        if (uuid in failedReplacements) continue
                        val remoteFp = remote.appProperties[DRIVE_SEALED_KEY_FP]
                        if (currentKeyFp == null || remoteFp == currentKeyFp) {
                            add(uuid)
                        }
                    }
                }
                val nextOnlineOnly = (allReferencedUuids - wantLocally) intersect confirmedOnDrive
                files.setOnlineOnlyUuids(row.uuid, nextOnlineOnly)
                val toEvict = ((here + migratedHere) intersect confirmedOnDrive) - keepSealed - failedReplacements
                val capture = captureVideoPoster
                var evictedAny = false
                for (uuid in toEvict) {
                    val storedName = storedNameByUuid[uuid]
                    // Never delete a sealed video while the user is actively watching it.
                    if (isFileActivelyPlaying(storedName ?: uuid)) continue
                    if (storedName != null &&
                        capture != null &&
                        FileType.fromExtension(storedName.substringAfterLast('.', "")) in setOf(FileType.VIDEO, FileType.COMIC) &&
                        !files.exists(files.sealedPosterOf(row.uuid, uuid))
                    ) {
                        vault?.shownPathOf(row.uuid, storedName)?.let { shown ->
                            runCatching { capture(shown, storedName) }
                        }
                    }
                    files.delete(files.sealedFileOf(row.uuid, uuid))
                    evictedAny = true
                    sealedChanged = true
                }
                if (evictedAny || sealedChanged) {
                    localMediaVersionFlow.update { it + 1 }
                    sealedChanged = false
                }
            }
            // Re-scan local posters AFTER eviction so posters just captured during eviction upload
            // in this very pass instead of waiting for a later sync.
            val postersHere = files.sealedPosterUuids(row.uuid)
            val dirtyPosters = files.dirtyPosterUuidsOf(row.uuid)
            val syncedPosterIds = files.syncedPosterDriveIdsOf(row.uuid)
            val (autoReplacePosters, stampedLegacyPosters) = findAutoReplacePostersAndStampLegacy(
                containerUuid = row.uuid,
                files = files,
                currentVault = currentVault,
                isOpen = isOpen,
                currentKeyFp = currentKeyFp,
                uploadsOnly = uploadsOnly,
                postersHere = postersHere,
                dirtyPosters = dirtyPosters,
                postersThere = postersThere,
            )
            if (stampedLegacyPosters) mutatedDrive = true
            val replacePosterTargets = ((dirtyPosters + autoReplacePosters) intersect postersHere)
            val posterDownloads = if (uploadsOnly) emptySet() else postersThere.entries.mapNotNull { (uuid, remote) ->
                if (uuid in notToTake || uuid in replacePosterTargets) return@mapNotNull null
                if (remote.hasMismatchedKeyFp(currentKeyFp)) return@mapNotNull null
                val missingLocally = uuid !in postersHere
                val remoteReplaced = syncedPosterIds[uuid] != remote.id
                if (missingLocally || remoteReplaced) uuid else null
            }.toSet()
            val newPosterUploads = (postersHere - postersThere.keys - replacePosterTargets)
            val updatedUploadTotal = replaceFileTargets.size + newFileUploads.size + toMigrateFromPlain.size + replacePosterTargets.size + newPosterUploads.size
            if (updatedUploadTotal > uploadTotal) {
                uploadTotal = updatedUploadTotal
                stepUploadProgress()
            }
            for (uuid in replacePosterTargets) {
                try {
                    withPosterKeyLock(row.uuid, uuid) {
                        val freshPoster = uploadSealedPosterFile(files, row.uuid, uuid, folderId, keyFp = currentKeyFp)
                        if (freshPoster == null) {
                            anyUploadFailed = true
                            return@withPosterKeyLock
                        }
                        mutatedDrive = true
                        recentUploadedPosters[row.uuid to uuid] = freshPoster
                        postersOnDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] == uuid && it.id != freshPoster.id }
                            .forEach { oldCopy ->
                                runCatching {
                                    val trashed = drive.trash(oldCopy.id)
                                    upsertRemoteCached(trashed)
                                }
                            }
                        uploadedPosters[uuid] = freshPoster
                        postersThere[uuid] = freshPoster
                        files.rememberSyncedPosterDriveId(row.uuid, uuid, freshPoster.id)
                    }
                } finally {
                    uploadCompleted++
                    stepUploadProgress()
                }
            }
            val doneDirtyPosters = dirtyPosters.filter { uuid -> uuid !in postersHere || uuid in uploadedPosters }
            if (doneDirtyPosters.isNotEmpty()) {
                files.forgetDirtyPosters(row.uuid, doneDirtyPosters)
            }
            if (posterDownloads.isNotEmpty()) {
                val downloadedPosters = mutableListOf<Pair<String, String>>()
                coroutineScope {
                    for (uuid in posterDownloads) launch {
                        atOnce.withPermit {
                            val remote = postersThere.getValue(uuid)
                            val posterPath = files.sealedPosterOf(row.uuid, uuid)
                            if (downloadSealedTo(files, posterPath, remote)) {
                                sealedStateLock.withLock {
                                    sealedChanged = true
                                    downloadedPosters += uuid to remote.id
                                }
                                if (isOpen && currentKeyFp != null &&
                                    remote.appProperties[DRIVE_SEALED_KEY_FP].isNullOrBlank() &&
                                    currentVault!!.canOpenSealedPoster(row.uuid, uuid, posterPath)
                                ) {
                                    val stamped = runCatching {
                                        drive.update(remote.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                                    }.getOrNull()
                                    if (stamped != null) {
                                        upsertRemoteCached(stamped)
                                        sealedStateLock.withLock {
                                            postersThere[uuid] = stamped
                                            mutatedDrive = true
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                for ((uuid, driveId) in downloadedPosters) {
                    files.rememberSyncedPosterDriveId(row.uuid, uuid, driveId)
                }
                if (downloadedPosters.isNotEmpty()) {
                    // Drop any cached poster timestamp so the newly downloaded sealed poster's
                    // encrypted JPEG marker is read fresh when the container is unlocked.
                    files.forgetPosterMillis(row.uuid, downloadedPosters.map { it.first })
                }
            }
            for (uuid in newPosterUploads) {
                try {
                    withPosterKeyLock(row.uuid, uuid) {
                        val already = recentUploadedPosters.remove(row.uuid to uuid)
                        if (already != null) {
                            uploadedPosters[uuid] = already
                            postersThere[uuid] = already
                            files.rememberSyncedPosterDriveId(row.uuid, uuid, already.id)
                            return@withPosterKeyLock
                        }
                        val fresh = uploadSealedPosterFile(files, row.uuid, uuid, folderId, keyFp = currentKeyFp)
                        if (fresh != null) {
                            uploadedPosters[uuid] = fresh
                            postersThere[uuid] = fresh
                            mutatedDrive = true
                            files.rememberSyncedPosterDriveId(row.uuid, uuid, fresh.id)
                        } else {
                            anyUploadFailed = true
                        }
                    }
                } finally {
                    uploadCompleted++
                    stepUploadProgress()
                }
            }
            nextKnownFiles[row.uuid] = (there.keys + uploaded.keys) - trashedNow
            nextKnownPosters[row.uuid] = (postersThere.keys + uploadedPosters.keys) - trashedNow
            if (sealedChanged) localMediaVersionFlow.update { it + 1 }
            if (!row.isOldPlainFile) {
                sealedOnDrive += there.keys + uploaded.keys
                newlySealedOnDrive += uploaded.keys
            }
        }
        knownRemoteSealedFiles = nextKnownFiles
        knownRemoteSealedPosters = nextKnownPosters
        if (!uploadsOnly) {
            lockedDeferredLargeByContainer = nextDeferredLarge
            if (rows.any { vault?.isOpen(it.uuid) == true }) {
                updateSealedRemoteAttachments { nextSealedRemote }
            }
        }
        // The plain twins of files sealed on Drive. Not while a crossing waits here: a note moved
        // out on another device may name one, and that copy is the only one a third device can read
        if (crossingsWait()) return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = anyUploadFailed)
        val twinsToCheck = if (uploadsOnly) newlySealedOnDrive else sealedOnDrive
        if (twinsToCheck.isEmpty()) return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = anyUploadFailed)
        val conflictTexts = sealedDao.conflictTexts()
        val deletedIds = mutableListOf<String>()
        val deletedNames = mutableSetOf<String>()
        for (plain in snapshot.plain) {
            val stored = plain.appProperties[DRIVE_STORED_NAME] ?: plain.name
            val storedUuid = stored.substringBefore('.').lowercase()
            if (storedUuid !in twinsToCheck) continue
            if (sealedDao.aPlainNoteNames(stored)) continue
            if (conflictTexts.any { it.contains(storedUuid, ignoreCase = true) }) continue
            drive.delete(plain.id)
            deletedIds += plain.id
            deletedNames += stored
            runCatching { sealedDao.deleteDocumentFileRows(stored) }
            mutatedDrive = true
        }
        if (deletedIds.isNotEmpty()) {
            deleteRemoteCached(deletedIds)
            snapshot.plain.removeAll { it.id in deletedIds }
            knownRemotePlainNames = knownRemotePlainNames?.let { it - deletedNames }
            updatePlainRemoteAttachments { it - deletedNames }
        }
        return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = anyUploadFailed)
    }

    private suspend fun trashMismatchedFileDuplicates(
        fileGroups: Map<String, List<DriveFile>>,
        there: Map<String, DriveFile>,
        onDrive: MutableList<DriveFile>,
        currentKeyFp: String,
    ): Boolean {
        val trashedWrongKeyIds = mutableSetOf<String>()
        for ((uuid, same) in fileGroups) {
            if (same.size <= 1) continue
            val winner = there.getValue(uuid)
            if (winner.appProperties[DRIVE_SEALED_KEY_FP] != currentKeyFp) continue
            for (dup in same) {
                if (dup.id == winner.id || !dup.hasMismatchedKeyFp(currentKeyFp)) continue
                runCatching {
                    val trashed = drive.trash(dup.id)
                    upsertRemoteCached(trashed)
                    trashedWrongKeyIds += dup.id
                }
            }
        }
        if (trashedWrongKeyIds.isNotEmpty()) {
            onDrive.removeAll { it.id in trashedWrongKeyIds }
            return true
        }
        return false
    }

    private suspend fun findReplaceFileTargetsAndStampLegacy(
        containerUuid: String,
        files: SealedFiles,
        currentVault: ContainerVault?,
        isOpen: Boolean,
        currentKeyFp: String?,
        uploadsOnly: Boolean,
        here: Set<String>,
        fileGroups: Map<String, List<DriveFile>>,
        there: MutableMap<String, DriveFile>,
        onDrive: MutableList<DriveFile>,
        copyComparator: Comparator<DriveFile>,
    ): Pair<Set<String>, Boolean> {
        val targets = mutableSetOf<String>()
        var mutated = false
        for (uuid in (here intersect there.keys)) {
            val winner = there.getValue(uuid)
            val winnerFp = winner.appProperties[DRIVE_SEALED_KEY_FP]
            if (currentKeyFp != null && winnerFp == currentKeyFp) continue
            if (winner.hasMismatchedKeyFp(currentKeyFp)) {
                val localOk = !isOpen || currentVault!!.canOpenSealedFile(containerUuid, uuid, files.sealedFileOf(containerUuid, uuid))
                if (localOk) targets += uuid
            } else if (winnerFp.isNullOrBlank() && !uploadsOnly && !forceOnlineOnlyMedia && isOpen && currentKeyFp != null) {
                val candidates = fileGroups[uuid].orEmpty().sortedWith(copyComparator.reversed())
                var validCopy: DriveFile? = null
                val failedCopies = mutableListOf<DriveFile>()
                var anyInconclusive = false
                for (candidate in candidates) {
                    if (candidate.hasMismatchedKeyFp(currentKeyFp)) {
                        failedCopies += candidate
                        continue
                    }
                    val candidateSize = candidate.size
                    if (candidateSize == null) {
                        anyInconclusive = true
                        continue
                    }
                    val raw = openDriveRangeSource(drive, candidate.id, candidateSize)
                    if (raw == null) {
                        anyInconclusive = true
                        continue
                    }
                    when (currentVault!!.probeSealedSource(containerUuid, uuid, raw)) {
                        true -> {
                            validCopy = candidate
                            break
                        }
                        false -> failedCopies += candidate
                        null -> anyInconclusive = true
                    }
                }
                if (validCopy != null) {
                    val stamped = runCatching {
                        drive.update(validCopy.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                    }.getOrNull()
                    if (stamped != null) {
                        upsertRemoteCached(stamped)
                        there[uuid] = stamped
                        mutated = true
                    }
                    for (bad in failedCopies) {
                        if (bad.id == validCopy.id) continue
                        runCatching {
                            val trashed = drive.trash(bad.id)
                            upsertRemoteCached(trashed)
                            onDrive.removeAll { it.id == bad.id }
                            mutated = true
                        }
                    }
                } else if (!anyInconclusive &&
                    currentVault!!.canOpenSealedFile(containerUuid, uuid, files.sealedFileOf(containerUuid, uuid))
                ) {
                    targets += uuid
                }
            }
        }
        return targets to mutated
    }

    private suspend fun findAutoReplacePostersAndStampLegacy(
        containerUuid: String,
        files: SealedFiles,
        currentVault: ContainerVault?,
        isOpen: Boolean,
        currentKeyFp: String?,
        uploadsOnly: Boolean,
        postersHere: Set<String>,
        dirtyPosters: Set<String>,
        postersThere: MutableMap<String, DriveFile>,
    ): Pair<Set<String>, Boolean> {
        val targets = mutableSetOf<String>()
        var mutated = false
        for (uuid in (postersHere intersect postersThere.keys)) {
            if (uuid in dirtyPosters) continue
            val winner = postersThere.getValue(uuid)
            val winnerFp = winner.appProperties[DRIVE_SEALED_KEY_FP]
            if (currentKeyFp != null && winnerFp == currentKeyFp) continue
            if (winner.hasMismatchedKeyFp(currentKeyFp)) {
                val localOk = !isOpen || currentVault!!.canOpenSealedPoster(containerUuid, uuid, files.sealedPosterOf(containerUuid, uuid))
                if (localOk) targets += uuid
            } else if (winnerFp.isNullOrBlank() && !uploadsOnly && !forceOnlineOnlyMedia && isOpen && currentKeyFp != null) {
                val remoteBytes = try {
                    var result: ByteArray? = null
                    drive.downloadTo(winner.id) { channel -> result = channel.toByteArray() }
                    result
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: DriveException.Offline) {
                    throw e
                } catch (e: DriveException.Unauthorized) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (remoteBytes != null) {
                    if (currentVault!!.canOpenSealedPosterBytes(containerUuid, uuid, remoteBytes)) {
                        val stamped = runCatching {
                            drive.update(winner.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                        }.getOrNull()
                        if (stamped != null) {
                            upsertRemoteCached(stamped)
                            postersThere[uuid] = stamped
                            mutated = true
                        }
                    } else if (currentVault.canOpenSealedPoster(containerUuid, uuid, files.sealedPosterOf(containerUuid, uuid))) {
                        targets += uuid
                    }
                }
            }
        }
        return targets to mutated
    }

    private suspend fun downloadSealed(files: SealedFiles, containerUuid: String, uuid: String, file: DriveFile): Boolean =
        downloadSealedTo(files, files.sealedFileOf(containerUuid, uuid), file)

    private suspend fun downloadSealedTo(files: SealedFiles, target: okio.Path, file: DriveFile): Boolean {
        val sink = files.openedSink(target)
        return try {
            drive.downloadTo(file.id) { channel ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = channel.readAvailable(buffer, 0, buffer.size)
                    if (count < 0) break
                    if (count > 0) sink.write(buffer, 0, count)
                }
            }
            // A download cut short is never taken for the file: the next pass tries again
            val written = if (file.size != null) sink.written() else null
            if (file.size != null && written != file.size) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "download_sealed_size_mismatch",
                    details = "expected=${file.size} actual=$written",
                )
                sink.discard()
                false
            } else {
                sink.putInPlace()
                true
            }
        } catch (cancelled: CancellationException) {
            sink.discard()
            throw cancelled
        } catch (failed: Exception) {
            sink.discard()
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
            AppDiagnostics.recordError(
                tag = "drive",
                event = "download_sealed_failed",
                details = "size=${file.size}",
                throwable = failed,
            )
            false
        }
    }

    private suspend fun uploadSealed(
        files: SealedFiles,
        containerUuid: String,
        uuid: String,
        folderId: String,
        keyFp: String? = null,
    ): DriveFile? {
        var size: Long? = null
        return try {
            val path = files.sealedFileOf(containerUuid, uuid)
            size = files.size(path) ?: return null
            val currentVault = vault
            val verifiedOpen = currentVault != null && currentVault.isOpen(containerUuid)
            if (verifiedOpen && !currentVault.canOpenSealedFile(containerUuid, uuid, path)) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "upload_sealed_refused_corrupt",
                    details = "size=$size",
                )
                return null
            }
            val effectiveKeyFp = keyFp ?: currentVault?.keyFingerprintOf(containerUuid)
            val props = buildMap {
                put(DRIVE_KIND, DRIVE_KIND_SEALED_FILE)
                put(DRIVE_STORED_NAME, uuid)
                if (!effectiveKeyFp.isNullOrBlank()) put(DRIVE_SEALED_KEY_FP, effectiveKeyFp)
            }
            val uploaded = drive.uploadFile(
                "$uuid$SEALED_FILE_EXTENSION", folderId,
                props,
                size, SEALED_MIME_TYPE,
            ) { offset, length -> files.readPiece(path, offset, length) }
            upsertRemoteCached(uploaded)
            uploaded
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
            AppDiagnostics.recordError(
                tag = "drive",
                event = "upload_sealed_failed",
                details = "size=$size",
                throwable = failed,
            )
            null
        }
    }

    private suspend fun uploadSealedPosterFile(
        files: SealedFiles,
        containerUuid: String,
        uuid: String,
        folderId: String,
        keyFp: String? = null,
    ): DriveFile? {
        return try {
            val path = files.sealedPosterOf(containerUuid, uuid)
            val size = files.size(path) ?: return null
            val currentVault = vault
            val verifiedOpen = currentVault != null && currentVault.isOpen(containerUuid)
            if (verifiedOpen && !currentVault.canOpenSealedPoster(containerUuid, uuid, path)) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "upload_sealed_poster_refused_corrupt",
                    details = "size=$size",
                )
                return null
            }
            val effectiveKeyFp = keyFp ?: currentVault?.keyFingerprintOf(containerUuid)
            val props = buildMap {
                put(DRIVE_KIND, DRIVE_KIND_SEALED_POSTER)
                put(DRIVE_STORED_NAME, uuid)
                if (!effectiveKeyFp.isNullOrBlank()) put(DRIVE_SEALED_KEY_FP, effectiveKeyFp)
            }
            val uploaded = drive.uploadFile(
                "$uuid$SEALED_POSTER_EXTENSION", folderId,
                props,
                size, SEALED_MIME_TYPE,
            ) { offset, length -> files.readPiece(path, offset, length) }
            upsertRemoteCached(uploaded)
            uploaded
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
            null
        }
    }

    private suspend fun syncPlainFiles(
        rootId: String,
        uploadsOnly: Boolean = false,
        afterTheNotes: Boolean = false,
        getSnapshot: suspend () -> MediaSnapshot,
    ): FilesSyncOutcome {
        val notes = dao.allNotes()
        val used = mutableSetOf<String>() // by every note, the Corbeille's too, to have on Drive
        for (note in notes) {
            used += attachmentNamesOf(note.content)
        }
        liveReferencedPlainNames = used
        var mutatedDrive = false
        var anyUploadFailed = false
        if (afterTheNotes) {
            if (deleteWhatWentHere(used, getSnapshot)) mutatedDrive = true
        }
        // Nothing to ask Drive: no note has a file
        if (used.isEmpty()) {
            if (!uploadsOnly) {
                transfers.value = emptyMap()
                updatePlainRemoteAttachments { emptyMap() }
            }
            knownRemotePlainNames = emptySet()
            return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = false)
        }
        val here = used.filterTo(mutableSetOf()) { isHere(it) }
        if (uploadsOnly) {
            if (here.isEmpty()) return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = false)
            val knownPlain = knownRemotePlainNames
            if (knownPlain != null && here.all { it in knownPlain }) return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = false)
            val live = oldestCopies(getSnapshot().plain)
            val orderedUploads = orderBySizeAscending(here - live.keys)
            val uploadedConfirmed = mutableMapOf<String, DriveFile>()
            if (orderedUploads.isNotEmpty()) {
                val folderId = attachmentsFolder(rootId)
                val totalUploads = orderedUploads.size
                var completedUploads = 0
                syncProgressFlow?.value = DriveSyncProgress(DriveSyncStage.Files, 0, totalUploads)
                for (name in orderedUploads) {
                    try {
                        when (val result = upload(name, folderId)) {
                            is PlainUploadResult.Uploaded -> {
                                uploadedConfirmed[name] = result.file
                                mutatedDrive = true
                            }
                            PlainUploadResult.AbortedUnreferenced -> Unit
                            PlainUploadResult.Failed -> anyUploadFailed = true
                        }
                    } finally {
                        completedUploads++
                        syncProgressFlow?.value = DriveSyncProgress(DriveSyncStage.Files, completedUploads, totalUploads)
                    }
                }
            }
            knownRemotePlainNames = live.keys + uploadedConfirmed.keys
            if (uploadedConfirmed.isNotEmpty()) {
                updatePlainRemoteAttachments { current ->
                    current + uploadedConfirmed.mapValues { (name, f) ->
                        DriveAttachmentInfo(name, f.size, f.thumbnailLink ?: current[name]?.thumbnailLink)
                    }
                }
            }
            return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = anyUploadFailed)
        }
        val pinned = storage.pinnedLocalFiles()
        val evicted = storage.evictedLocalFiles()
        val live = oldestCopies(getSnapshot().plain)
        // One a note names, that is neither here nor on Drive, may be in Drive's Corbeille: a device
        // that knew of no note naming it deleted it (docs/design/note-files.md). Taken back
        val lost = used - here - live.keys
        val restored = if (lost.isEmpty() || !afterTheNotes) emptyMap() else takenBackFromDrivesCorbeille(lost)
        if (restored.isNotEmpty()) mutatedDrive = true
        val onDrive = live + restored
        updatePlainRemoteAttachments { onDrive.mapValues { (name, f) -> DriveAttachmentInfo(name, f.size, f.thumbnailLink) } }
        val liveLocalWanted = mutableSetOf<String>() // by live LOCAL notes (and small/image items of ONLINE_ONLY_LARGE), to have here
        for (note in notes) {
            if (note.deletedAt != null) continue
            val mode = if (forceOnlineOnlyMedia) NoteMediaStorage.ONLINE_ONLY else noteMediaStorageOf(note.mediaStorage)
            for (name in attachmentNamesOf(note.content)) {
                val size = storage.fileSize(pathOf(name)) ?: onDrive[name]?.size
                if (!mode.isAttachmentOnlineOnly(name, size)) {
                    liveLocalWanted += name
                }
            }
        }
        val wanted = (liveLocalWanted - evicted) + (used intersect pinned)
        val missing = wanted - here
        first.update { asked -> asked intersect missing }
        val downloads = missing.filter { it in onDrive }
        val uploads = (used intersect here) - onDrive.keys
        transfers.value = (missing - onDrive.keys).associateWith { AttachmentTransfer.NotOnDrive } +
            downloads.associateWith { AttachmentTransfer.Coming }
        val atOnce = Semaphore(FILES_AT_ONCE)
        // Those of the open note before any other
        val firstNames = first.value
        val (firstOnes, others) = downloads.partition { it in firstNames }
        var downloadedAny = false
        val transferLock = Mutex()
        val totalPlainUploads = uploads.size
        var completedPlainUploads = 0
        if (totalPlainUploads > 0) {
            syncProgressFlow?.value = DriveSyncProgress(DriveSyncStage.Files, 0, totalPlainUploads)
        }
        suspend fun recordPlainUploadStep() {
            if (totalPlainUploads <= 0) return
            transferLock.withLock {
                completedPlainUploads++
                syncProgressFlow?.value = DriveSyncProgress(DriveSyncStage.Files, completedPlainUploads, totalPlainUploads)
            }
        }
        coroutineScope {
            for (name in firstOnes) launch {
                atOnce.withPermit {
                    if (download(name, onDrive.getValue(name))) transferLock.withLock { downloadedAny = true }
                }
            }
        }
        val folderId = if (uploads.isEmpty()) null else attachmentsFolder(rootId)
        val orderedUploads = if (uploads.isEmpty()) emptyList() else orderBySizeAscending(uploads)
        val uploadedConfirmed = mutableMapOf<String, DriveFile>()
        coroutineScope {
            for (name in others) launch {
                atOnce.withPermit {
                    if (download(name, onDrive.getValue(name))) transferLock.withLock { downloadedAny = true }
                }
            }
            // One upload at a time, strictly in ascending size order: each holds a piece of its
            // file in memory, and small files must never wait behind huge ones
            if (folderId != null) {
                launch {
                    for (name in orderedUploads) {
                        atOnce.withPermit {
                            try {
                                when (val result = upload(name, folderId)) {
                                    is PlainUploadResult.Uploaded -> transferLock.withLock { uploadedConfirmed[name] = result.file }
                                    PlainUploadResult.AbortedUnreferenced -> Unit
                                    PlainUploadResult.Failed -> transferLock.withLock { anyUploadFailed = true }
                                }
                            } finally {
                                recordPlainUploadStep()
                            }
                        }
                    }
                }
            }
        }
        knownRemotePlainNames = onDrive.keys + uploadedConfirmed.keys
        if (uploadedConfirmed.isNotEmpty()) {
            mutatedDrive = true
            updatePlainRemoteAttachments { current ->
                current + uploadedConfirmed.mapValues { (name, f) ->
                    DriveAttachmentInfo(name, f.size, f.thumbnailLink ?: current[name]?.thumbnailLink)
                }
            }
        }

        // Safely evict local copies of ONLINE_ONLY notes or individually evicted files once confirmed on Drive.
        // Check ALL accounts (plus LAN/other local notes) so a shared local file stays local while needed elsewhere.
        val allNotesEverywhere = allLocalNotes()
        val keepLocally = mutableSetOf<String>()
        for (note in allNotesEverywhere) {
            val mode = if (forceOnlineOnlyMedia) NoteMediaStorage.ONLINE_ONLY else noteMediaStorageOf(note.mediaStorage)
            for (name in attachmentNamesOf(note.content)) {
                val size = storage.fileSize(pathOf(name)) ?: uploadedConfirmed[name]?.size ?: onDrive[name]?.size
                if (!mode.isAttachmentOnlineOnly(name, size) && name !in evicted) {
                    keepLocally += name
                }
            }
        }
        keepLocally += pinned
        for (conflict in rawDao.allConflicts()) {
            keepLocally += attachmentNamesOf(conflict.localText)
            keepLocally += attachmentNamesOf(conflict.driveText)
        }
        keepLocally += vault?.plainFilesTheBorderKeeps(here).orEmpty()

        var evictedAny = false
        for (name in (here intersect used) - keepLocally) {
            // Never delete a plain video/audio file while the user is actively playing it.
            if (isFileActivelyPlaying(name)) continue
            val driveFile = uploadedConfirmed[name] ?: onDrive[name] ?: continue
            val localSize = storage.fileSize(pathOf(name)) ?: continue
            if (driveFile.size != null && localSize != driveFile.size) continue
            captureVideoPoster?.let { capture ->
                if (FileType.fromExtension(name.substringAfterLast('.', "")) in setOf(FileType.VIDEO, FileType.COMIC) &&
                    !runCatching { storage.posterFileExists(name) }.getOrDefault(false)
                ) {
                    runCatching { capture(pathOf(name), name) }
                }
            }
            captureAudioWaveform?.let { capture ->
                if (FileType.fromExtension(name.substringAfterLast('.', "")) == FileType.AUDIO &&
                    runCatching { storage.readWaveformFile(name) }.getOrNull() == null
                ) {
                    runCatching { capture(pathOf(name), name) }
                }
            }
            if (runCatching { storage.deleteFile(pathOf(name)) }.getOrDefault(false)) {
                evictedAny = true
            }
        }
        if (downloadedAny || evictedAny) {
            localMediaVersionFlow.update { it + 1 }
        }
        return FilesSyncOutcome(mutatedDrive = mutatedDrive, anyUploadFailed = anyUploadFailed)
    }

    // The plain files the launch deleted here because no note named them (docs/design/note-files.md)
    // go from Drive too, every copy of each, into Drive's own Corbeille (which Drive empties after
    // 30 days), never for good: a device whose note names one it never downloaded takes it back
    // from there (takenBackFromDrivesCorbeille). Only those this device deleted itself, never
    // « what no note here names »: a device that misses a note would delete a file others need.
    // One a note names again since (another device's, come with this sync) or that is here again
    // stays; a device that names it and holds it sends it up again, as any file a note uses and
    // Drive lacks. Not while a crossing of the border made elsewhere waits here: a note this device
    // still holds sealed may be plain on another, which names the plain copy (the names wait)
    private suspend fun deleteWhatWentHere(
        used: Set<String>,
        getSnapshot: suspend () -> MediaSnapshot,
    ): Boolean {
        val gone = storage.goneFileNames()
        if (gone.isEmpty() || crossingsWait()) return false
        val usedLower = used.mapTo(mutableSetOf()) { it.lowercase() }
        // A conflict across any account keeps the files of both its sides
        for (conflict in rawDao.allConflicts()) {
            (attachmentNamesOf(conflict.localText) + attachmentNamesOf(conflict.driveText)).forEach { usedLower += it.lowercase() }
        }
        val toDelete = gone.filter { it.lowercase() !in usedLower && !isHere(it) }.mapTo(mutableSetOf()) { it.lowercase() }
        var trashedAny = false
        if (toDelete.isNotEmpty()) {
            val snapshot = getSnapshot()
            val trashedIds = mutableSetOf<String>()
            val trashedEntities = mutableListOf<com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity>()
            for (copy in snapshot.plain) {
                val stored = copy.appProperties[DRIVE_STORED_NAME] ?: continue
                if (stored.lowercase() in toDelete) {
                    val trashed = drive.trash(copy.id)
                    trashedIds += copy.id
                    trashedEntities += trashed.toRemoteEntity(accountKey)
                    trashedAny = true
                }
            }
            if (trashedIds.isNotEmpty()) {
                snapshot.plain.removeAll { it.id in trashedIds }
                upsertRemoteCached(trashedEntities)
            }
        }
        onForgetGone(gone)
        return trashedAny
    }

    // The copies of these names in Drive's Corbeille, taken out of it: the oldest of each
    private suspend fun takenBackFromDrivesCorbeille(names: Set<String>): Map<String, DriveFile> {
        val back = mutableMapOf<String, DriveFile>()
        val restoredEntities = mutableListOf<com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity>()
        for (copy in drive.listTrashedAttachments().sortedWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })) {
            val stored = copy.appProperties[DRIVE_STORED_NAME] ?: continue
            if (stored !in names || stored in back) continue
            val restored = drive.trash(copy.id, trashed = false)
            back[stored] = restored
            restoredEntities += restored.toRemoteEntity(accountKey)
        }
        if (restoredEntities.isNotEmpty()) upsertRemoteCached(restoredEntities)
        return back
    }

    // The files of a note just opened go before the others at the next pass
    fun wantFirst(names: Set<String>) {
        first.update { it + names }
    }

    // Those the pane asked for and still missing at the last pass: the files of a note on the screen
    val asked: Set<String> get() = first.value

    private fun pathOf(name: String) = "${storage.getStoragePath()}/$name"

    private suspend fun isHere(name: String): Boolean = try {
        storage.fileExists(pathOf(name))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    private suspend fun attachmentsFolder(rootId: String): String {
        val cached = dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENTS))
            .map { it.toDriveFile() }
            .firstOrNull { !it.trashed && rootId in it.parents }
        if (cached != null) return cached.id
        val folder = drive.findAttachmentsFolder(rootId)
            ?: drive.createFolder(DRIVE_ATTACHMENTS_NAME, rootId, mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENTS))
        upsertRemoteCached(folder)
        return folder.id
    }

    // A download that fails says so in the pane and is tried again at the next pass. One cut by the
    // network stops the pass: the files left wait for the next one. One that came at another size
    // than Drive's is thrown away and tried once more at once
    private suspend fun download(name: String, file: DriveFile): Boolean {
        return try {
            try {
                drive.downloadTo(file.id) { storage.saveFileNamed(name, it, file.size) }
            } catch (_: WrongSizeException) {
                drive.downloadTo(file.id) { storage.saveFileNamed(name, it, file.size) }
            }
            transfers.update { it - name }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            transfers.update { it + (name to AttachmentTransfer.Failed) }
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
            false
        }
    }

    private suspend fun orderBySizeAscending(names: Set<String>): List<String> =
        names.map { name -> name to (storage.fileSize(pathOf(name)) ?: Long.MAX_VALUE) }
            .sortedBy { it.second }
            .map { it.first }

    // A file that cannot be read here, or that Drive refused, waits for the next pass; one removed
    // from every note mid-upload aborts immediately without holding back smaller files.
    private suspend fun upload(name: String, folderId: String): PlainUploadResult {
        var size: Long? = null
        return try {
            val path = pathOf(name)
            if (liveReferencedPlainNames?.let { name !in it } == true || !storage.fileExists(path)) {
                return PlainUploadResult.AbortedUnreferenced
            }
            size = storage.fileSize(path) ?: return PlainUploadResult.Failed
            val uploaded = drive.uploadFile(
                name, folderId,
                mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to name),
                size, mimeTypeOf(name),
            ) { offset, length ->
                if (liveReferencedPlainNames?.let { name !in it } == true || !storage.fileExists(path)) {
                    throw UploadNoLongerReferencedException()
                }
                storage.readPiece(path, offset, length) ?: throw UploadNoLongerReferencedException()
            }
            upsertRemoteCached(uploaded)
            PlainUploadResult.Uploaded(uploaded)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: UploadNoLongerReferencedException) {
            PlainUploadResult.AbortedUnreferenced
        } catch (failed: Exception) {
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
            AppDiagnostics.recordError(
                tag = "drive",
                event = "upload_plain_failed",
                details = "size=$size",
                throwable = failed,
            )
            PlainUploadResult.Failed
        }
    }

    // ---- ON-DEMAND / INDIVIDUAL MEDIA ----

    suspend fun fetchTemp(names: Set<String>, sealedContainerUuid: String? = null) {
        if (names.isEmpty()) return
        if (sealedContainerUuid != null) {
            val currentVault = vault ?: return
            val files = currentVault.sealedFiles ?: return
            val pending = names.filterNot { name ->
                val shown = currentVault.shownPathOf(sealedContainerUuid, name) ?: return@filterNot false
                val fileUuid = uuidPartOf(name) ?: return@filterNot true
                val sealedPath = files.sealedFileOf(sealedContainerUuid, fileUuid)
                currentVault.canOpenSealedFile(sealedContainerUuid, fileUuid, sealedPath)
            }.toSet()
            if (pending.isEmpty()) {
                val hadTransfer = names.any { it in tempTransfersFlow.value }
                if (hadTransfer) {
                    tempTransfersFlow.update { it - names }
                    localMediaVersionFlow.update { it + 1 }
                }
                return
            }
            tempTransfersFlow.update { current -> current + pending.associateWith { AttachmentTransfer.Coming } }
            val currentKeyFp = currentVault.keyFingerprintOf(sealedContainerUuid)
            val copyOrder = sealedCopyComparator(currentKeyFp).reversed()
            val folderId = sealedDao?.sealedSyncRow(SEALED_CONTAINER, sealedContainerUuid, accountKey)?.fileId
                ?: sealedDao?.allSealedSyncRowsOfKind(SEALED_CONTAINER)
                    ?.firstOrNull { it.uuid == sealedContainerUuid && it.fileId != null }
                    ?.fileId
            val allCachedSealed = try {
                dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE))
                    .filter { !it.trashed }
                    .map { it.toDriveFile() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                tempTransfersFlow.update { current -> current + pending.associateWith { AttachmentTransfer.Failed } }
                return
            }

            for (name in pending) {
                val fileUuid = uuidPartOf(name)
                if (fileUuid == null) {
                    tempTransfersFlow.update { it + (name to AttachmentTransfer.NotOnDrive) }
                    continue
                }
                val triedIds = mutableSetOf<String>()
                var sawAnySealed = false
                var openedCleanly = false
                val staged = files.mergedFileOf(sealedContainerUuid, fileUuid)

                suspend fun trySealedCopy(candidate: DriveFile): Boolean {
                    if (!triedIds.add(candidate.id)) return false
                    sawAnySealed = true
                    if (candidate.hasMismatchedKeyFp(currentKeyFp)) return false
                    return try {
                        val downloaded = downloadSealedTo(files, staged, candidate)
                        if (downloaded && currentVault.canOpenSealedFile(sealedContainerUuid, fileUuid, staged)) {
                            files.putMergedInPlace(sealedContainerUuid, staged)
                            currentVault.clearDamagedFile(sealedContainerUuid, name)
                            if (!forceOnlineOnlyMedia && currentKeyFp != null &&
                                candidate.appProperties[DRIVE_SEALED_KEY_FP].isNullOrBlank()
                            ) {
                                runCatching {
                                    upsertRemoteCached(
                                        drive.update(candidate.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                                    )
                                }
                            }
                            true
                        } else {
                            false
                        }
                    } finally {
                        runCatching { files.delete(staged) }
                    }
                }

                try {
                    if (folderId != null) {
                        val cachedCopies = allCachedSealed
                            .filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] == fileUuid }
                            .sortedWith(copyOrder)
                        for (candidate in cachedCopies) {
                            if (trySealedCopy(candidate)) {
                                openedCleanly = true
                                break
                            }
                        }
                        if (!openedCleanly) {
                            val liveCopies = runCatching { drive.listSealedFileCopies(folderId, fileUuid) }
                                .getOrDefault(emptyList())
                                .sortedWith(copyOrder)
                            if (liveCopies.isNotEmpty()) {
                                upsertRemoteCached(liveCopies.map { it.toRemoteEntity(accountKey) })
                            }
                            for (candidate in liveCopies) {
                                if (trySealedCopy(candidate)) {
                                    openedCleanly = true
                                    break
                                }
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Fall through to plain fallback / failure handling below
                }

                if (openedCleanly) {
                    tempSealedLock.withLock { tempSealedFiles += (sealedContainerUuid to fileUuid) }
                    tempTransfersFlow.update { it - name }
                    localMediaVersionFlow.update { it + 1 }
                    continue
                }

                // If no valid sealed copy in this container opened (missing, wrong key, or damaged),
                // check whether an unencrypted Drive copy exists and seal it on the fly.
                val plainFallback = runCatching { findPlainAttachmentCachedOrTargeted(name) }.getOrNull()
                if (plainFallback != null) {
                    val ok = try {
                        val target = files.sealedFileOf(sealedContainerUuid, fileUuid)
                        if (files.exists(target) && !currentVault.canOpenSealedFile(sealedContainerUuid, fileUuid, target)) {
                            files.delete(target)
                        }
                        currentVault.sealPlainStreamToSealedFile(sealedContainerUuid, fileUuid, plainFallback.size) { onChannel ->
                            drive.downloadTo(plainFallback.id, onChannel)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    }
                    if (ok) {
                        if (forceOnlineOnlyMedia) {
                            tempSealedLock.withLock { tempSealedFiles += (sealedContainerUuid to fileUuid) }
                        }
                        tempTransfersFlow.update { it - name }
                        localMediaVersionFlow.update { it + 1 }
                        continue
                    }
                }

                if (sawAnySealed) {
                    currentVault.reportDamagedFile(sealedContainerUuid, name)
                    platformLogMediaDiagnostic("fetchTemp sealed failed: name=$name folderId=${folderId?.take(8)} copies=${triedIds.size}")
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "fetch_temp_sealed_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(name)} copies=${triedIds.size}",
                    )
                    tempTransfersFlow.update { it + (name to AttachmentTransfer.Failed) }
                } else {
                    platformLogMediaDiagnostic("fetchTemp sealed not on Drive: name=$name folderId=${folderId?.take(8)}")
                    tempTransfersFlow.update { it + (name to AttachmentTransfer.NotOnDrive) }
                }
            }
            return
        }
        val pending = names.filterNot { name ->
            isHere(name) || runCatching { storage.tempFileExists(name) }.getOrDefault(false) || isSealedLocally(name)
        }.toSet()
        if (pending.isEmpty()) return
        tempTransfersFlow.update { current -> current + pending.associateWith { AttachmentTransfer.Coming } }
        val resolvedPlain = mutableMapOf<String, DriveFile>()
        val resolvedSealed = mutableMapOf<String, Pair<String, DriveFile>>()
        try {
            val cachedPlain = oldestCopies(
                dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT))
                    .filter { !it.trashed }
                    .map { it.toDriveFile() }
            )
            val missingAfterPlainCache = mutableListOf<String>()
            for (name in pending) {
                val hit = cachedPlain[name]
                if (hit != null) resolvedPlain[name] = hit else missingAfterPlainCache += name
            }
            if (missingAfterPlainCache.isNotEmpty() && vault != null && sealedDao != null) {
                val cachedSealed = findCachedSealedOnDrive(missingAfterPlainCache.toSet())
                resolvedSealed += cachedSealed
                val stillMissing = missingAfterPlainCache.filter { it !in cachedSealed }
                for (name in stillMissing) {
                    val checkSealedFirst = !sealedDao.aPlainNoteNames(name)
                    if (checkSealedFirst) {
                        val sealedFound = findSealedOnDriveTargeted(setOf(name))[name]
                        if (sealedFound != null) {
                            resolvedSealed[name] = sealedFound
                            continue
                        }
                    }
                    val plainHit = drive.findAttachment(name)
                    if (plainHit != null) {
                        upsertRemoteCached(plainHit)
                        resolvedPlain[name] = plainHit
                    } else if (!checkSealedFirst) {
                        findSealedOnDriveTargeted(setOf(name))[name]?.let { found ->
                            resolvedSealed[name] = found
                        }
                    }
                }
            } else {
                for (name in missingAfterPlainCache) {
                    val plainHit = drive.findAttachment(name)
                    if (plainHit != null) {
                        upsertRemoteCached(plainHit)
                        resolvedPlain[name] = plainHit
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            tempTransfersFlow.update { current -> current + pending.associateWith { AttachmentTransfer.Failed } }
            return
        }
        if (resolvedPlain.isNotEmpty()) {
            updatePlainRemoteAttachments { current ->
                current + resolvedPlain.mapValues { (n, f) -> DriveAttachmentInfo(n, f.size, f.thumbnailLink ?: current[n]?.thumbnailLink) }
            }
        }

        for (name in pending) {
            val plainFile = resolvedPlain[name]
            if (plainFile != null) {
                try {
                    try {
                        drive.downloadTo(plainFile.id) { storage.saveTempFile(name, it, plainFile.size) }
                    } catch (_: WrongSizeException) {
                        drive.downloadTo(plainFile.id) { storage.saveTempFile(name, it, plainFile.size) }
                    }
                    tempTransfersFlow.update { it - name }
                    localMediaVersionFlow.update { it + 1 }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "fetch_temp_plain_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${plainFile.size}",
                        throwable = e,
                    )
                    tempTransfersFlow.update { it + (name to AttachmentTransfer.Failed) }
                }
            } else {
                val sealedTarget = resolvedSealed[name]
                val files = vault?.sealedFiles
                if (sealedTarget != null && files != null) {
                    val (containerUuid, driveFile) = sealedTarget
                    val fileUuid = uuidPartOf(name)
                    if (fileUuid != null && downloadSealed(files, containerUuid, fileUuid, driveFile)) {
                        tempSealedLock.withLock { tempSealedFiles += (containerUuid to fileUuid) }
                        tempTransfersFlow.update { it - name }
                        localMediaVersionFlow.update { it + 1 }
                    } else {
                        AppDiagnostics.recordError(
                            tag = "drive",
                            event = "fetch_temp_sealed_failed",
                            details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${driveFile.size}",
                        )
                        tempTransfersFlow.update { it + (name to AttachmentTransfer.Failed) }
                    }
                } else {
                    tempTransfersFlow.update { it + (name to AttachmentTransfer.NotOnDrive) }
                }
            }
        }
    }

    suspend fun clearTemp(keepNames: Set<String> = emptySet()) {
        val keepUuids = keepNames.mapNotNull(::uuidPartOf).toSet()
        tempTransfersFlow.update { current ->
            if (keepNames.isEmpty()) emptyMap() else current.filterKeys { it in keepNames }
        }
        val files = vault?.sealedFiles
        val pinnedUuids = storage.pinnedLocalFiles().mapNotNull(::uuidPartOf).toSet()
        val toDelete = tempSealedLock.withLock {
            val victims = tempSealedFiles.filter { (_, fileUuid) -> fileUuid !in keepUuids }
            tempSealedFiles.removeAll(victims.toSet())
            victims
        }
        if (files != null && toDelete.isNotEmpty()) {
            for ((containerUuid, fileUuid) in toDelete) {
                if (fileUuid !in pinnedUuids) {
                    files.delete(files.sealedFileOf(containerUuid, fileUuid))
                    vault.deleteOpenedCopy(containerUuid, fileUuid)
                }
            }
        }
        if (keepNames.isEmpty()) storage.clearTempFiles() else storage.clearTempFilesExcept(keepNames)
        if (toDelete.isNotEmpty() || keepNames.isEmpty()) {
            localMediaVersionFlow.update { it + 1 }
        }
    }

    suspend fun downloadLocally(name: String, sealedContainerUuid: String? = null): Boolean {
        storage.pinLocalFiles(listOf(name))
        val files = vault?.sealedFiles
        val fileUuid = uuidPartOf(name)
        if (sealedContainerUuid != null) {
            val currentVault = vault ?: return false
            if (currentVault.shownPathOf(sealedContainerUuid, name) != null) {
                if (files != null && fileUuid != null) {
                    files.forgetOnlineOnly(sealedContainerUuid, listOf(fileUuid))
                }
                tempSealedLock.withLock {
                    fileUuid?.let { u -> tempSealedFiles.removeAll { it.second == u } }
                }
                localMediaVersionFlow.update { it + 1 }
                return true
            }
            if (files == null || fileUuid == null) return false
            return try {
                val sealedMatch = findCachedOrTargetedSealedOnDrive(name, preferredContainerUuid = sealedContainerUuid)
                if (sealedMatch != null) {
                    updateSealedRemoteAttachments { it + (name to DriveAttachmentInfo(name, sealedMatch.second.size)) }
                    val ok = downloadSealed(files, sealedMatch.first, fileUuid, sealedMatch.second)
                    if (ok) {
                        files.forgetOnlineOnly(sealedMatch.first, listOf(fileUuid))
                        localMediaVersionFlow.update { it + 1 }
                    }
                    ok
                } else {
                    val plainFile = findPlainAttachmentCachedOrTargeted(name) ?: return false
                    val ok = currentVault.sealPlainStreamToSealedFile(sealedContainerUuid, fileUuid, plainFile.size) { onChannel ->
                        drive.downloadTo(plainFile.id, onChannel)
                    }
                    if (ok) {
                        files.forgetOnlineOnly(sealedContainerUuid, listOf(fileUuid))
                        localMediaVersionFlow.update { it + 1 }
                    }
                    ok
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }
        if (isHere(name) || isSealedLocally(name)) {
            if (files != null && fileUuid != null && vault != null) {
                for (containerUuid in vault.state.value.open) {
                    if (vault.shownPathOf(containerUuid, name) != null) {
                        files.forgetOnlineOnly(containerUuid, listOf(fileUuid))
                    }
                }
            }
            tempSealedLock.withLock {
                fileUuid?.let { u -> tempSealedFiles.removeAll { it.second == u } }
            }
            localMediaVersionFlow.update { it + 1 }
            return true
        }
        // Promote from temp-media/ instantaneously if already downloaded temporarily.
        if (runCatching { storage.tempFileExists(name) }.getOrDefault(false)) {
            if (storage.promoteTempFile(name) != null) {
                tempTransfersFlow.update { it - name }
                localMediaVersionFlow.update { it + 1 }
                return true
            }
        }
        return try {
            val plainFile = findPlainAttachmentCachedOrTargeted(name)
            if (plainFile != null) {
                updatePlainRemoteAttachments {
                    it + (name to DriveAttachmentInfo(name, plainFile.size, plainFile.thumbnailLink ?: it[name]?.thumbnailLink))
                }
                val ok = download(name, plainFile)
                if (ok) localMediaVersionFlow.update { it + 1 }
                ok
            } else {
                val sealedMatch = findCachedOrTargetedSealedOnDrive(name)
                if (sealedMatch != null && files != null && fileUuid != null) {
                    updateSealedRemoteAttachments { it + (name to DriveAttachmentInfo(name, sealedMatch.second.size)) }
                    val ok = downloadSealed(files, sealedMatch.first, fileUuid, sealedMatch.second)
                    if (ok) {
                        files.forgetOnlineOnly(sealedMatch.first, listOf(fileUuid))
                        localMediaVersionFlow.update { it + 1 }
                    }
                    ok
                } else {
                    false
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    suspend fun evictLocally(name: String, sealedContainerUuid: String? = null): Boolean {
        // Check plain local file first when not scoped to a sealed container — always verify ownership
        // and cross-account/LAN references before deleting last local copy.
        if (sealedContainerUuid == null && isHere(name)) {
            if (isFileActivelyPlaying(name)) return false
            val accountNotes = dao.allNotes()
            val accountNoteIds = accountNotes.mapTo(HashSet()) { it.id }
            if (accountNotes.none { name in attachmentNamesOf(it.content) }) return false
            if (vault?.plainFilesTheBorderKeeps(setOf(name))?.isNotEmpty() == true) return false
            if (rawDao.allConflicts().any { name in attachmentNamesOf(it.localText) || name in attachmentNamesOf(it.driveText) }) {
                return false
            }
            if (allLocalNotes().any { it.id !in accountNoteIds && name in attachmentNamesOf(it.content) }) {
                return false
            }
            val confirmedOnDrive = try {
                val existing = drive.findAttachment(name)?.also {
                    upsertRemoteCached(it)
                }
                if (existing != null) {
                    val localSize = storage.fileSize(pathOf(name))
                    existing.size == null || localSize == existing.size
                } else {
                    val rootId = dao.rootFolderId() ?: return false
                    val folderId = attachmentsFolder(rootId)
                    val uploaded = (upload(name, folderId) as? PlainUploadResult.Uploaded)?.file ?: return false
                    knownRemotePlainNames = knownRemotePlainNames?.let { it + name }
                    updatePlainRemoteAttachments {
                        it + (name to DriveAttachmentInfo(name, uploaded.size, uploaded.thumbnailLink ?: it[name]?.thumbnailLink))
                    }
                    true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!confirmedOnDrive) return false
            val capture = captureVideoPoster
            if (capture != null &&
                FileType.fromExtension(name.substringAfterLast('.', "")) in setOf(FileType.VIDEO, FileType.COMIC) &&
                !runCatching { storage.posterFileExists(name) }.getOrDefault(false)
            ) {
                runCatching { capture(pathOf(name), name) }
            }
            captureAudioWaveform?.let { audioCapture ->
                if (FileType.fromExtension(name.substringAfterLast('.', "")) == FileType.AUDIO &&
                    runCatching { storage.readWaveformFile(name) }.getOrNull() == null
                ) {
                    runCatching { audioCapture(pathOf(name), name) }
                }
            }
            storage.evictLocalFiles(listOf(name))
            val deleted = runCatching { storage.deleteFile(pathOf(name)) }.getOrDefault(false)
            runCatching { storage.deleteTempFile(name) }
            if (deleted) localMediaVersionFlow.update { it + 1 }
            return deleted
        }
        // Check open encrypted container sealed file
        val files = vault?.sealedFiles
        val fileUuid = uuidPartOf(name)
        if (files != null && fileUuid != null && sealedDao != null) {
            if (isFileActivelyPlaying(name)) return false
            val openUuids = vault.state.value.open
            val rows = sealedDao.sealedSyncRowsOfKind(SEALED_CONTAINER).filter {
                it.uuid in openUuids && it.fileId != null && (sealedContainerUuid == null || it.uuid == sealedContainerUuid)
            }
            for (row in rows) {
                val sealedPath = files.sealedFileOf(row.uuid, fileUuid)
                if (!files.exists(sealedPath)) continue
                val localSize = files.size(sealedPath) ?: continue
                val folderId = row.fileId ?: continue
                val currentKeyFp = vault.keyFingerprintOf(row.uuid)
                val cmp = sealedCopyComparator(currentKeyFp)
                val confirmedFile = try {
                    val existingCopies = drive.listSealedFileCopies(folderId, fileUuid)
                    if (existingCopies.isNotEmpty()) {
                        upsertRemoteCached(existingCopies.map { it.toRemoteEntity(accountKey) })
                    }
                    val existing = existingCopies.maxWithOrNull(cmp)
                    suspend fun replaceStaleWithLocal(): DriveFile? {
                        if (!vault.canOpenSealedFile(row.uuid, fileUuid, sealedPath)) return null
                        val fresh = uploadSealed(files, row.uuid, fileUuid, folderId, keyFp = currentKeyFp) ?: return null
                        existingCopies.filter { it.id != fresh.id }.forEach { oldCopy ->
                            runCatching { upsertRemoteCached(drive.trash(oldCopy.id)) }
                        }
                        return fresh
                    }
                    when {
                        existing == null -> uploadSealed(files, row.uuid, fileUuid, folderId, keyFp = currentKeyFp)
                        currentKeyFp != null && existing.appProperties[DRIVE_SEALED_KEY_FP] == currentKeyFp ->
                            if (existing.size != null && existing.size != localSize) null else existing
                        existing.hasMismatchedKeyFp(currentKeyFp) -> replaceStaleWithLocal()
                        currentKeyFp != null && existing.appProperties[DRIVE_SEALED_KEY_FP].isNullOrBlank() -> {
                            val probeResult = existing.size?.let { sz ->
                                openDriveRangeSource(drive, existing.id, sz)?.let { raw ->
                                    vault.probeSealedSource(row.uuid, fileUuid, raw)
                                }
                            }
                            when (probeResult) {
                                true -> {
                                    if (existing.size != null && existing.size != localSize) {
                                        null
                                    } else {
                                        runCatching {
                                            drive.update(existing.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                                                .also { upsertRemoteCached(it) }
                                        }.getOrElse { existing }
                                    }
                                }
                                false -> replaceStaleWithLocal()
                                null -> null
                            }
                        }
                        else -> if (existing.size != null && existing.size != localSize) null else existing
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                } ?: return false
                knownRemoteSealedFiles = knownRemoteSealedFiles?.let { cur ->
                    cur + (row.uuid to (cur[row.uuid].orEmpty() + fileUuid))
                }
                updateSealedRemoteAttachments { it + (name to DriveAttachmentInfo(name, confirmedFile.size)) }
                val capture = captureVideoPoster
                if (capture != null &&
                    FileType.fromExtension(name.substringAfterLast('.', "")) in setOf(FileType.VIDEO, FileType.COMIC) &&
                    !files.exists(files.sealedPosterOf(row.uuid, fileUuid))
                ) {
                    vault.shownPathOf(row.uuid, name)?.let { shown ->
                        runCatching { capture(shown, name) }
                    }
                    if (files.exists(files.sealedPosterOf(row.uuid, fileUuid))) {
                        uploadSealedPoster(row.uuid, name)
                    }
                }
                storage.evictLocalFiles(listOf(name))
                files.markOnlineOnly(row.uuid, listOf(fileUuid))
                files.delete(sealedPath)
                tempSealedLock.withLock { tempSealedFiles.remove(row.uuid to fileUuid) }
                localMediaVersionFlow.update { it + 1 }
                return true
            }
        }
        return false
    }

    suspend fun readBytesForExport(name: String, sealedContainerUuid: String? = null): ByteArray? {
        val vault = vault
        if (sealedContainerUuid != null && vault != null) {
            vault.shownPathOf(sealedContainerUuid, name)?.let { shown ->
                vault.openPicture(shown)?.let { return it }
            }
            for (containerUuid in vault.state.value.open) {
                val shown = vault.shownPathOf(containerUuid, name) ?: continue
                vault.openPicture(shown)?.let { return it }
            }
            return try {
                val sealedMatch = findCachedOrTargetedSealedOnDrive(name, preferredContainerUuid = sealedContainerUuid)
                if (sealedMatch != null) {
                    val (containerUuid, driveFile) = sealedMatch
                    val files = vault.sealedFiles ?: return null
                    val tempPath = files.tempMediaFile("export-${Uuid.random()}.nfile")
                    try {
                        if (!downloadSealedTo(files, tempPath, driveFile)) return null
                        vault.openSealedBytesFromPath(containerUuid, tempPath, name)
                    } finally {
                        runCatching { files.delete(tempPath) }
                    }
                } else {
                    val plainFile = findPlainAttachmentCachedOrTargeted(name) ?: return null
                    var bytes: ByteArray? = null
                    drive.downloadTo(plainFile.id) { channel -> bytes = channel.toByteArray() }
                    bytes
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        if (isHere(name)) return storage.readFile(pathOf(name))
        if (runCatching { storage.tempFileExists(name) }.getOrDefault(false)) {
            return storage.readFile("${storage.getTempStoragePath()}/$name")
        }
        if (vault != null) {
            for (containerUuid in vault.state.value.open) {
                val shown = vault.shownPathOf(containerUuid, name) ?: continue
                vault.openPicture(shown)?.let { return it }
            }
        }
        return try {
            val plainFile = findPlainAttachmentCachedOrTargeted(name)
            if (plainFile != null) {
                var bytes: ByteArray? = null
                drive.downloadTo(plainFile.id) { channel -> bytes = channel.toByteArray() }
                bytes
            } else {
                val sealedMatch = findCachedOrTargetedSealedOnDrive(name) ?: return null
                val (containerUuid, driveFile) = sealedMatch
                val files = vault?.sealedFiles ?: return null
                val tempPath = files.tempMediaFile("export-${Uuid.random()}.nfile")
                try {
                    if (!downloadSealedTo(files, tempPath, driveFile)) return null
                    vault.openSealedBytesFromPath(containerUuid, tempPath, name)
                } finally {
                    runCatching { files.delete(tempPath) }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchPoster(storedName: String): String? {
        if (runCatching { storage.posterFileExists(storedName) }.getOrDefault(false)) {
            return storage.posterPathOf(storedName)
        }
        return posterTurns.withPermit {
            if (runCatching { storage.posterFileExists(storedName) }.getOrDefault(false)) {
                return@withPermit storage.posterPathOf(storedName)
            }
            val cachedLink = remoteAttachmentsFlow.value[storedName]?.thumbnailLink
                ?: oldestCopies(
                    dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT))
                        .filter { !it.trashed }
                        .map { it.toDriveFile() }
                )[storedName]?.thumbnailLink
            var bytes = cachedLink?.let { drive.downloadThumbnail(it) }?.takeIf { it.isNotEmpty() }
            if (bytes == null) {
                val freshFile = runCatching { drive.findAttachment(storedName) }.getOrNull()
                if (freshFile != null) {
                    upsertRemoteCached(freshFile)
                    updatePlainRemoteAttachments {
                        it + (storedName to DriveAttachmentInfo(storedName, freshFile.size, freshFile.thumbnailLink ?: it[storedName]?.thumbnailLink))
                    }
                    val freshLink = freshFile.thumbnailLink
                    if (freshLink != null && freshLink != cachedLink) {
                        bytes = drive.downloadThumbnail(freshLink)?.takeIf { it.isNotEmpty() }
                    }
                }
            }
            if (bytes == null) return@withPermit null
            runCatching { storage.savePosterFile(storedName, bytes) }.getOrNull()
        }
    }

    suspend fun fetchSealedPoster(containerUuid: String, storedName: String): String? {
        val vault = vault ?: return null
        val files = vault.sealedFiles ?: return null
        vault.shownPosterPathOf(containerUuid, storedName)?.let { return it }
        val fileUuid = uuidPartOf(storedName) ?: return null
        return posterTurns.withPermit {
            try {
                vault.shownPosterPathOf(containerUuid, storedName)?.let { return@withPermit it }
                val folderId = sealedDao?.sealedSyncRow(SEALED_CONTAINER, containerUuid)?.fileId ?: return@withPermit null
                val currentKeyFp = vault.keyFingerprintOf(containerUuid)
                val cmp = sealedCopyComparator(currentKeyFp)
                val cachedPoster = dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_POSTER))
                    .map { it.toDriveFile() }
                    .filter { !it.trashed && folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] == fileUuid && !it.hasMismatchedKeyFp(currentKeyFp) }
                    .maxWithOrNull(cmp)
                var remotePoster = cachedPoster ?: runCatching {
                    drive.listSealedPosterCopies(folderId, fileUuid)
                        .filterNot { it.hasMismatchedKeyFp(currentKeyFp) }
                        .maxWithOrNull(cmp)
                }.getOrNull()?.also {
                    upsertRemoteCached(it)
                } ?: return@withPermit null
                var downloaded = runCatching {
                    downloadSealedTo(files, files.sealedPosterOf(containerUuid, fileUuid), remotePoster)
                }.getOrDefault(false)
                if (!downloaded && cachedPoster != null) {
                    val refreshed = runCatching {
                        drive.listSealedPosterCopies(folderId, fileUuid)
                            .filterNot { it.hasMismatchedKeyFp(currentKeyFp) }
                            .maxWithOrNull(cmp)
                    }.getOrNull()
                    if (refreshed != null && refreshed.id != remotePoster.id) {
                        upsertRemoteCached(refreshed)
                        remotePoster = refreshed
                        downloaded = runCatching {
                            downloadSealedTo(files, files.sealedPosterOf(containerUuid, fileUuid), refreshed)
                        }.getOrDefault(false)
                    }
                }
                if (downloaded) {
                    files.rememberSyncedPosterDriveId(containerUuid, fileUuid, remotePoster.id)
                    files.forgetPosterMillis(containerUuid, listOf(fileUuid))
                    knownRemoteSealedPosters = knownRemoteSealedPosters?.let { cur ->
                        cur + (containerUuid to (cur[containerUuid].orEmpty() + fileUuid))
                    }
                    vault.shownPosterPathOf(containerUuid, storedName)
                } else null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: Exception) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "fetch_sealed_poster_failed",
                    details = failed::class.simpleName ?: "error",
                )
                null
            }
        }
    }

    suspend fun uploadSealedPoster(containerUuid: String, storedName: String, replace: Boolean = false) {
        val files = vault?.sealedFiles ?: return
        val fileUuid = uuidPartOf(storedName) ?: return
        val posterPath = files.sealedPosterOf(containerUuid, fileUuid)
        if (!files.exists(posterPath)) return
        val folderId = sealedDao?.sealedSyncRow(SEALED_CONTAINER, containerUuid)?.fileId ?: return
        posterTurns.withPermit {
            withPosterKeyLock(containerUuid, fileUuid) {
                try {
                    if (!files.exists(posterPath)) return@withPosterKeyLock
                    val currentKeyFp = vault?.keyFingerprintOf(containerUuid)
                    val existingCopies = runCatching { drive.listSealedPosterCopies(folderId, fileUuid) }.getOrDefault(emptyList())
                    val newestExisting = existingCopies.maxWithOrNull(sealedCopyComparator(currentKeyFp))
                    val mustReplaceStale = newestExisting?.hasMismatchedKeyFp(currentKeyFp) == true
                    if (!replace && !mustReplaceStale && newestExisting != null) {
                        recentUploadedPosters[containerUuid to fileUuid] = newestExisting
                        files.rememberSyncedPosterDriveId(containerUuid, fileUuid, newestExisting.id)
                        files.forgetDirtyPosters(containerUuid, listOf(fileUuid))
                        knownRemoteSealedPosters = knownRemoteSealedPosters?.let { cur ->
                            cur + (containerUuid to (cur[containerUuid].orEmpty() + fileUuid))
                        }
                        return@withPosterKeyLock
                    }
                    val fresh = uploadSealedPosterFile(files, containerUuid, fileUuid, folderId, keyFp = currentKeyFp) ?: return@withPosterKeyLock
                    recentUploadedPosters[containerUuid to fileUuid] = fresh
                    files.rememberSyncedPosterDriveId(containerUuid, fileUuid, fresh.id)
                    files.forgetDirtyPosters(containerUuid, listOf(fileUuid))
                    knownRemoteSealedPosters = knownRemoteSealedPosters?.let { cur ->
                        cur + (containerUuid to (cur[containerUuid].orEmpty() + fileUuid))
                    }
                    if (replace || mustReplaceStale) {
                        existingCopies.filter { it.id != fresh.id }.forEach { oldCopy ->
                            runCatching {
                                val trashed = drive.trash(oldCopy.id)
                                upsertRemoteCached(trashed)
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failed: Exception) {
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "upload_sealed_poster_failed",
                        details = failed::class.simpleName ?: "error",
                    )
                }
            }
        }
    }

    suspend fun openVideoStream(
        storedName: String,
        sealedContainerUuid: String? = null,
        logUnavailable: Boolean = true,
    ): com.melanoxy.noteelus.core.crypto.RandomAccessByteSource? {
        val ext = AppDiagnostics.safeExtensionOf(storedName)
        if (sealedContainerUuid != null) {
            val vault = vault ?: run {
                if (logUnavailable) {
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "open_video_stream_unavailable",
                        details = "ext=$ext sealed=true reason=no_vault",
                    )
                }
                return null
            }
            val fileUuid = uuidPartOf(storedName) ?: run {
                if (logUnavailable) {
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "open_video_stream_unavailable",
                        details = "ext=$ext sealed=true reason=bad_uuid",
                    )
                }
                return null
            }
            val folderId = sealedDao?.sealedSyncRow(SEALED_CONTAINER, sealedContainerUuid, accountKey)?.fileId
                ?: sealedDao?.allSealedSyncRowsOfKind(SEALED_CONTAINER)
                    ?.firstOrNull { it.uuid == sealedContainerUuid && it.fileId != null }
                    ?.fileId
            val currentKeyFp = vault.keyFingerprintOf(sealedContainerUuid)
            val copyOrder = sealedCopyComparator(currentKeyFp).reversed()
            val triedSizedIds = mutableSetOf<String>()
            var sawSizedCopy = false
            suspend fun tryCopy(
                ownerContainerUuid: String,
                remote: DriveFile,
            ): com.melanoxy.noteelus.core.crypto.RandomAccessByteSource? {
                val sealedSize = remote.size ?: return null
                val ownerKeyFp = if (ownerContainerUuid == sealedContainerUuid) currentKeyFp else vault.keyFingerprintOf(ownerContainerUuid)
                if (remote.hasMismatchedKeyFp(ownerKeyFp)) return null
                triedSizedIds += remote.id
                sawSizedCopy = true
                updateSealedRemoteAttachments { it + (storedName to DriveAttachmentInfo(storedName, sealedSize)) }
                if (platformIsWeb()) {
                    val webStream = openWebSealedDriveStream(
                        fileId = remote.id,
                        storedName = storedName,
                        sealedSize = sealedSize,
                        containerUuid = ownerContainerUuid,
                        fileUuid = fileUuid,
                        keyBytesProvider = { vault.copyContainerKeyBytes(ownerContainerUuid) },
                        tokenProvider = { forceRefresh -> drive.accessToken(forceRefresh) },
                    )
                    if (webStream != null) {
                        vault.clearDamagedFile(ownerContainerUuid, storedName)
                        return webStream
                    }
                    return null
                }
                val raw = openDriveRangeSource(drive, remote.id, sealedSize) ?: return null
                val reader = vault.openSealedFileReader(ownerContainerUuid, storedName, raw)
                if (reader != null) {
                    vault.clearDamagedFile(ownerContainerUuid, storedName)
                    return reader.asThreadSafeSource()
                }
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "open_video_stream_reader_null",
                    details = "ext=$ext sealedSize=$sealedSize",
                )
                runCatching { raw.close() }
                return null
            }
            var liveCopies: List<DriveFile>? = null
            if (folderId != null) {
                val cachedCopies = dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE))
                    .map { it.toDriveFile() }
                    .filter { !it.trashed && folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] == fileUuid }
                    .sortedWith(copyOrder)
                for (remote in cachedCopies) {
                    tryCopy(sealedContainerUuid, remote)?.let { return it }
                }
                liveCopies = try {
                    drive.listSealedFileCopies(folderId, fileUuid)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (t: Throwable) {
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "open_video_stream_list_failed",
                        details = "ext=$ext sealed=true",
                        throwable = t,
                    )
                    null
                }
                if (liveCopies != null) {
                    if (liveCopies.isNotEmpty()) {
                        upsertRemoteCached(liveCopies.map { it.toRemoteEntity(accountKey) })
                    }
                    val staleCachedIds = cachedCopies.map { it.id }.filter { id -> liveCopies.none { it.id == id } }
                    if (staleCachedIds.isNotEmpty()) {
                        deleteRemoteCached(staleCachedIds)
                    }
                    val freshCopies = liveCopies.filter { it.id !in triedSizedIds }.sortedWith(copyOrder)
                    for (remote in freshCopies) {
                        tryCopy(sealedContainerUuid, remote)?.let { return it }
                    }
                }
            }
            val openUuids = vault.state.value.open
            val folderToOpenContainer = sealedDao?.sealedSyncRowsOfKind(SEALED_CONTAINER)
                ?.mapNotNull { row -> row.fileId?.takeIf { row.uuid in openUuids }?.let { it to row.uuid } }
                ?.toMap()
                .orEmpty()
            fun ownerContainerOf(remote: DriveFile): String? =
                remote.parents.firstNotNullOfOrNull { folderToOpenContainer[it] }
                    ?: sealedContainerUuid.takeIf { it in openUuids }
            val otherCachedCopies = dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE))
                .map { it.toDriveFile() }
                .filter { !it.trashed && it.appProperties[DRIVE_STORED_NAME] == fileUuid && it.id !in triedSizedIds }
                .sortedWith(copyOrder)
            for (remote in otherCachedCopies) {
                val owner = ownerContainerOf(remote) ?: continue
                tryCopy(owner, remote)?.let { return it }
            }
            val allCopies = try {
                drive.listSealedFileCopiesByUuid(fileUuid)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "open_video_stream_list_failed",
                    details = "ext=$ext sealed=true",
                    throwable = t,
                )
                emptyList()
            }
            if (allCopies.isNotEmpty()) {
                upsertRemoteCached(allCopies.map { it.toRemoteEntity(accountKey) })
            }
            val unseenAllCopies = allCopies.filter { it.id !in triedSizedIds }.sortedWith(copyOrder)
            for (remote in unseenAllCopies) {
                val owner = ownerContainerOf(remote) ?: continue
                tryCopy(owner, remote)?.let { return it }
            }
            if (!sawSizedCopy) {
                var plainRemote = findPlainAttachmentCachedOrTargeted(storedName)
                if (plainRemote != null && plainRemote.size == null) {
                    val refreshed = try {
                        drive.findAttachment(storedName)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (refreshed != null) {
                        upsertRemoteCached(refreshed)
                        plainRemote = refreshed
                    }
                }
                val plainSize = plainRemote?.size
                if (plainRemote != null && plainSize != null) {
                    updatePlainRemoteAttachments {
                        it + (storedName to DriveAttachmentInfo(storedName, plainSize, plainRemote.thumbnailLink ?: it[storedName]?.thumbnailLink))
                    }
                    if (platformIsWeb()) {
                        return openWebPlainDriveStream(
                            fileId = plainRemote.id,
                            storedName = storedName,
                            size = plainSize,
                            tokenProvider = { forceRefresh -> drive.accessToken(forceRefresh) },
                        )
                    }
                    return openDriveRangeSource(drive, plainRemote.id, plainSize)
                }
            }
            val sawAnyCopy = (liveCopies?.isNotEmpty() == true) || allCopies.isNotEmpty()
            val reason = when {
                sawSizedCopy -> "all_failed"
                sawAnyCopy -> "no_size"
                folderId == null -> "no_folder"
                else -> "not_on_drive"
            }
            if (logUnavailable) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "open_video_stream_unavailable",
                    details = "ext=$ext sealed=true reason=$reason",
                )
            }
            return null
        }
        var remote = oldestCopies(
            dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT))
                .filter { !it.trashed }
                .map { it.toDriveFile() }
        )[storedName]
        var listFailed = false
        if (remote == null || remote.size == null) {
            val refreshed = try {
                drive.findAttachment(storedName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                listFailed = true
                if (logUnavailable) {
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "open_video_stream_list_failed",
                        details = "ext=$ext sealed=false",
                        throwable = t,
                    )
                }
                null
            }
            if (refreshed != null) {
                upsertRemoteCached(refreshed)
                remote = refreshed
            }
        }
        val size = remote?.size
        if (remote == null) {
            val currentVault = vault
            if (currentVault != null && currentVault.state.value.open.isNotEmpty()) {
                val sealedMatch = findCachedOrTargetedSealedOnDrive(storedName)
                val sealedSize = sealedMatch?.second?.size
                if (sealedMatch != null && sealedSize != null) {
                    val (ownerContainerUuid, sealedRemote) = sealedMatch
                    val fileUuid = uuidPartOf(storedName)
                    if (fileUuid != null) {
                        updateSealedRemoteAttachments { it + (storedName to DriveAttachmentInfo(storedName, sealedSize)) }
                        if (platformIsWeb()) {
                            val webStream = openWebSealedDriveStream(
                                fileId = sealedRemote.id,
                                storedName = storedName,
                                sealedSize = sealedSize,
                                containerUuid = ownerContainerUuid,
                                fileUuid = fileUuid,
                                keyBytesProvider = { currentVault.copyContainerKeyBytes(ownerContainerUuid) },
                                tokenProvider = { forceRefresh -> drive.accessToken(forceRefresh) },
                            )
                            if (webStream != null) {
                                currentVault.clearDamagedFile(ownerContainerUuid, storedName)
                                return webStream
                            }
                        } else {
                            val raw = openDriveRangeSource(drive, sealedRemote.id, sealedSize)
                            if (raw != null) {
                                val reader = currentVault.openSealedFileReader(ownerContainerUuid, storedName, raw)
                                if (reader != null) {
                                    currentVault.clearDamagedFile(ownerContainerUuid, storedName)
                                    return reader.asThreadSafeSource()
                                }
                                AppDiagnostics.recordError(
                                    tag = "drive",
                                    event = "open_video_stream_reader_null",
                                    details = "ext=$ext sealedSize=$sealedSize",
                                )
                                runCatching { raw.close() }
                            }
                        }
                    }
                }
            }
        }
        if (remote == null || size == null) {
            if (logUnavailable) {
                val reason = when {
                    listFailed -> "list_failed"
                    remote != null -> "no_size"
                    else -> "not_on_drive"
                }
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "open_video_stream_unavailable",
                    details = "ext=$ext sealed=false reason=$reason",
                )
            }
            return null
        }
        updatePlainRemoteAttachments {
            it + (storedName to DriveAttachmentInfo(storedName, size, remote.thumbnailLink ?: it[storedName]?.thumbnailLink))
        }
        if (platformIsWeb()) {
            return openWebPlainDriveStream(
                fileId = remote.id,
                storedName = storedName,
                size = size,
                tokenProvider = { forceRefresh -> drive.accessToken(forceRefresh) },
            )
        }
        return openDriveRangeSource(drive, remote.id, size)
    }

    suspend fun downloadSealedContainerFiles(
        containerUuid: String,
        storedNames: Set<String> = emptySet(),
    ): Boolean {
        val vault = vault ?: return false
        val files = vault.sealedFiles ?: return false
        val folderId = sealedDao?.sealedSyncRow(SEALED_CONTAINER, containerUuid)?.fileId ?: return false
        val targetUuids = (
            storedNames.mapNotNull { uuidPartOf(it) } +
                vault.missingSealedFileUuids(containerUuid) +
                files.onlineOnlyUuidsOf(containerUuid)
            ).distinct()
        if (targetUuids.isEmpty()) return true
        val currentKeyFp = vault.keyFingerprintOf(containerUuid)
        val cmp = sealedCopyComparator(currentKeyFp)
        for (fileUuid in targetUuids) {
            if (!files.exists(files.sealedFileOf(containerUuid, fileUuid))) {
                val copy = runCatching { drive.listSealedFileCopies(folderId, fileUuid) }
                    .getOrDefault(emptyList())
                    .filterNot { it.hasMismatchedKeyFp(currentKeyFp) }
                    .maxWithOrNull(cmp)
                if (copy != null) {
                    downloadSealed(files, containerUuid, fileUuid, copy)
                }
            }
            if (files.exists(files.sealedFileOf(containerUuid, fileUuid))) {
                files.forgetOnlineOnly(containerUuid, listOf(fileUuid))
            }
        }
        return targetUuids.all { files.exists(files.sealedFileOf(containerUuid, it)) }
    }

    private fun isSealedLocally(name: String): Boolean {
        val vault = vault ?: return false
        return vault.state.value.open.any { containerUuid -> vault.shownPathOf(containerUuid, name) != null }
    }

    private suspend fun findPlainAttachmentCachedOrTargeted(name: String): DriveFile? {
        val cached = oldestCopies(
            dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT))
                .filter { !it.trashed }
                .map { it.toDriveFile() }
        )[name]
        if (cached != null) return cached
        return try {
            drive.findAttachment(name)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }?.also { found ->
            upsertRemoteCached(found)
        }
    }

    private suspend fun findCachedOrTargetedSealedOnDrive(
        name: String,
        preferredContainerUuid: String? = null,
    ): Pair<String, DriveFile>? {
        val cached = findCachedSealedOnDrive(setOf(name), preferredContainerUuid = preferredContainerUuid)[name]
        if (cached != null) return cached
        return findSealedOnDriveTargeted(setOf(name), preferredContainerUuid = preferredContainerUuid)[name]
    }

    private suspend fun findCachedSealedOnDrive(
        names: Set<String>,
        preferredContainerUuid: String? = null,
    ): Map<String, Pair<String, DriveFile>> {
        val vault = vault ?: return emptyMap()
        val sealedDao = sealedDao ?: return emptyMap()
        val openUuids = vault.state.value.open
        if (openUuids.isEmpty()) return emptyMap()
        val rows = sealedDao.sealedSyncRowsOfKind(SEALED_CONTAINER)
            .filter { it.uuid in openUuids && it.fileId != null }
            .sortedByDescending { it.uuid == preferredContainerUuid }
        if (rows.isEmpty()) return emptyMap()
        val byUuid = names.mapNotNull { name -> uuidPartOf(name)?.let { it to name } }.toMap()
        if (byUuid.isEmpty()) return emptyMap()
        val onDrive = dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE))
            .filter { !it.trashed }
            .map { it.toDriveFile() }
        val result = mutableMapOf<String, Pair<String, DriveFile>>()
        for (row in rows) {
            val folderId = row.fileId ?: continue
            val currentKeyFp = vault.keyFingerprintOf(row.uuid)
            val cmp = sealedCopyComparator(currentKeyFp)
            val matches = onDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] in byUuid.keys && !it.hasMismatchedKeyFp(currentKeyFp) }
                .groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
                .mapValues { (_, same) -> same.maxWith(cmp) }
            for ((fileUuid, file) in matches) {
                val name = byUuid[fileUuid] ?: continue
                if (name !in result) result[name] = row.uuid to file
            }
        }
        return result
    }

    private suspend fun findSealedOnDriveTargeted(
        names: Set<String>,
        preferredContainerUuid: String? = null,
    ): Map<String, Pair<String, DriveFile>> {
        val vault = vault ?: return emptyMap()
        val sealedDao = sealedDao ?: return emptyMap()
        val openUuids = vault.state.value.open
        if (openUuids.isEmpty()) return emptyMap()
        val rows = sealedDao.sealedSyncRowsOfKind(SEALED_CONTAINER)
            .filter { it.uuid in openUuids && it.fileId != null }
            .sortedByDescending { it.uuid == preferredContainerUuid }
        if (rows.isEmpty()) return emptyMap()
        val byUuid = names.mapNotNull { name -> uuidPartOf(name)?.let { it to name } }.toMap()
        if (byUuid.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, Pair<String, DriveFile>>()
        for ((fileUuid, name) in byUuid) {
            for (row in rows) {
                val folderId = row.fileId ?: continue
                val found = try {
                    drive.findSealedFile(folderId, fileUuid)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (found != null) {
                    upsertRemoteCached(found)
                    if (name !in result) result[name] = row.uuid to found
                    break
                }
            }
        }
        return result
    }

    /**
     * Moves specific Drive file IDs to Google Drive's Trash (recoverable in Drive Trash) and
     * updates the local `driveRemoteFile` cache so « Fichiers » refreshes immediately.
     */
    suspend fun trashRemoteFileIds(fileIds: Collection<String>): Int {
        if (fileIds.isEmpty()) return 0
        var trashedCount = 0
        val trashedEntities = mutableListOf<DriveRemoteFileEntity>()
        for (fileId in fileIds.distinct()) {
            try {
                val trashed = drive.trash(fileId)
                trashedEntities += trashed.toRemoteEntity(accountKey)
                trashedCount++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort per file; leave untouched if already gone or offline.
            }
        }
        if (trashedEntities.isNotEmpty()) {
            upsertRemoteCached(trashedEntities)
            localMediaVersionFlow.update { it + 1 }
        }
        return trashedCount
    }

    /**
     * Cleans duplicate Drive copies (and residual unencrypted copies beside a sealed file).
     * For sealed files, tests candidate copies newest-first with `canOpenSealedFile`, keeps the
     * first copy that opens cleanly (repairing any corrupted local copy), and trashes extras.
     */
    suspend fun cleanAttachmentDuplicates(
        storedName: String,
        sealedContainerUuid: String?,
    ): DriveDuplicateCleanupResult {
        var trashedCount = 0
        var repairedLocal = false
        val trashedEntities = mutableListOf<DriveRemoteFileEntity>()

        if (sealedContainerUuid != null) {
            val currentVault = vault ?: return DriveDuplicateCleanupResult()
            val files = currentVault.sealedFiles ?: return DriveDuplicateCleanupResult()
            val sDao = sealedDao ?: return DriveDuplicateCleanupResult()
            if (!currentVault.isOpen(sealedContainerUuid)) return DriveDuplicateCleanupResult()
            val fileUuid = uuidPartOf(storedName) ?: return DriveDuplicateCleanupResult()
            val folderId = sDao.sealedSyncRow(SEALED_CONTAINER, sealedContainerUuid, accountKey)?.fileId
                ?: sDao.allSealedSyncRowsOfKind(SEALED_CONTAINER)
                    .firstOrNull { it.uuid == sealedContainerUuid && it.fileId != null }
                    ?.fileId

            var hasValidOrAnySealedOnDrive = false
            if (folderId != null) {
                val currentKeyFp = currentVault.keyFingerprintOf(sealedContainerUuid)
                val copyOrder = sealedCopyComparator(currentKeyFp).reversed()
                val liveCopies = runCatching { drive.listSealedFileCopies(folderId, fileUuid) }
                    .getOrNull()
                    ?.filter { !it.trashed }
                    ?.sortedWith(copyOrder)
                val copies = if (!liveCopies.isNullOrEmpty()) {
                    upsertRemoteCached(liveCopies.map { it.toRemoteEntity(accountKey) })
                    liveCopies
                } else {
                    dao.remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE))
                        .filter { !it.trashed }
                        .map { it.toDriveFile() }
                        .filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] == fileUuid }
                        .sortedWith(copyOrder)
                }
                hasValidOrAnySealedOnDrive = copies.isNotEmpty()
                if (copies.size > 1) {
                    val localPath = files.sealedFileOf(sealedContainerUuid, fileUuid)
                    val localWasBad = !files.exists(localPath) || !currentVault.isSealedFileHealthy(sealedContainerUuid, fileUuid)
                    val staged = files.mergedFileOf(sealedContainerUuid, fileUuid)
                    var keeper: DriveFile? = null
                    for (candidate in copies) {
                        if (candidate.hasMismatchedKeyFp(currentKeyFp)) continue
                        val valid = try {
                            if (downloadSealedTo(files, staged, candidate) &&
                                currentVault.canOpenSealedFile(sealedContainerUuid, fileUuid, staged)
                            ) {
                                if (localWasBad && files.exists(localPath)) {
                                    files.putMergedInPlace(sealedContainerUuid, staged)
                                    repairedLocal = true
                                }
                                currentVault.clearDamagedFile(sealedContainerUuid, storedName)
                                if (currentKeyFp != null && candidate.appProperties[DRIVE_SEALED_KEY_FP].isNullOrBlank()) {
                                    runCatching {
                                        upsertRemoteCached(
                                            drive.update(candidate.id, appProperties = mapOf(DRIVE_SEALED_KEY_FP to currentKeyFp))
                                        )
                                    }
                                }
                                true
                            } else {
                                false
                            }
                        } finally {
                            runCatching { files.delete(staged) }
                        }
                        if (valid) {
                            keeper = candidate
                            break
                        }
                    }
                    // If no copy opened (e.g. needs recovery key), still keep the newest copy so nothing is lost.
                    val preserved = keeper ?: copies.first()
                    for (copy in copies) {
                        if (copy.id == preserved.id) continue
                        try {
                            val trashed = drive.trash(copy.id)
                            trashedEntities += trashed.toRemoteEntity(accountKey)
                            trashedCount++
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            // Clean residual unencrypted Drive copies in Attachments/ if no plain note or conflict uses them
            // and a sealed copy exists locally or on Drive.
            val hasSealedCopy = hasValidOrAnySealedOnDrive || files.exists(files.sealedFileOf(sealedContainerUuid, fileUuid))
            if (hasSealedCopy) {
                val conflictTexts = sDao.conflictTexts()
                val residualPlain = dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT))
                    .filter { !it.trashed }
                    .map { it.toDriveFile() }
                    .filter { f ->
                        val pName = f.appProperties[DRIVE_STORED_NAME] ?: f.name
                        uuidPartOf(pName) == fileUuid &&
                            !sDao.aPlainNoteNames(pName) &&
                            conflictTexts.none { it.contains(fileUuid, ignoreCase = true) }
                    }
                for (plain in residualPlain) {
                    try {
                        val trashed = drive.trash(plain.id)
                        trashedEntities += trashed.toRemoteEntity(accountKey)
                        trashedCount++
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                    }
                }
            }
        } else {
            val copies = dao.remoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT))
                .filter { !it.trashed }
                .map { it.toDriveFile() }
                .filter { (it.appProperties[DRIVE_STORED_NAME] ?: it.name).equals(storedName, ignoreCase = true) }
            if (copies.size > 1) {
                val nonEmpty = copies.filter { (it.size ?: 1L) > 0L }
                val pool = nonEmpty.ifEmpty { copies }
                val keeper = pool.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })
                for (copy in copies) {
                    if (copy.id == keeper.id) continue
                    try {
                        val trashed = drive.trash(copy.id)
                        trashedEntities += trashed.toRemoteEntity(accountKey)
                        trashedCount++
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                    }
                }
            }
        }

        if (trashedEntities.isNotEmpty()) {
            upsertRemoteCached(trashedEntities)
        }
        if (trashedCount > 0 || repairedLocal) {
            localMediaVersionFlow.update { it + 1 }
        }
        return DriveDuplicateCleanupResult(trashedCount = trashedCount, repairedLocal = repairedLocal)
    }
}

// Prefers Drive copies matching the container's current keyFp, then newest createdTime / id.
private fun sealedCopyComparator(currentKeyFp: String?): Comparator<DriveFile> =
    compareBy<DriveFile> { currentKeyFp != null && it.appProperties[DRIVE_SEALED_KEY_FP] == currentKeyFp }
        .thenBy { it.createdTime }
        .thenBy { it.id }

private fun DriveFile.hasMismatchedKeyFp(currentKeyFp: String?): Boolean {
    val remoteFp = appProperties[DRIVE_SEALED_KEY_FP]
    return !remoteFp.isNullOrBlank() && currentKeyFp != null && remoteFp != currentKeyFp
}

// Two devices that sent one file at the same moment leave two copies of it, with the same bytes:
// every device takes the oldest, and the same one when two were made in the same millisecond. The
// other copy is left where it is, as sync never deletes on Drive: a device that took it before
// the first copy showed in Drive's listing may still be reading it
internal fun oldestCopies(files: List<DriveFile>): Map<String, DriveFile> = files
    .filter { it.appProperties[DRIVE_STORED_NAME] != null }
    .groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
    .mapValues { (_, same) -> same.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id }) }
