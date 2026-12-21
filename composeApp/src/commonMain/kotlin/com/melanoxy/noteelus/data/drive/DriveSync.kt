package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlin.time.Instant

// What the screens show of Google Drive sync
sealed interface DriveSyncState {
    // Not signed in, or Drive is not set up in this build
    data object Off : DriveSyncState

    data object Syncing : DriveSyncState

    data class Synced(val at: Instant) : DriveSyncState

    // No network: the next sync tries again by itself. Not an error
    data object Offline : DriveSyncState

    data class Error(val error: DriveSyncError) : DriveSyncState
}

enum class DriveSyncError {
    MustReconnect, // Google refused the sign-in: signIn again
    RateLimited, // Drive asked to slow down, past every pause: the next sync tries again
    Drive, // Drive refused a call
    Unexpected,
}

// A note's side in a conflict, as it was when the conflict was found
data class ConflictSide(
    val title: String,
    val text: String,
    val inCorbeille: Boolean,
    val changedAt: Instant?, // null on Drive's side when Drive deleted the note for good
)

// A note changed on this device and on Drive since its last sync. Nothing was written on either
// side, and sync leaves the note alone until resolve
data class DriveConflict(
    val noteUuid: String,
    val noteId: Long?, // null when the note was deleted for good here since
    val thisDevice: ConflictSide,
    val drive: ConflictSide,
    val driveDeletedForGood: Boolean,
    // Merge by hand was chosen: the note holds both texts between marker lines, and syncs again
    // once no marker line is left
    val mergingByHand: Boolean,
    // True when the conflict was raised by an external Drive modification (e.g. an AI agent or
    // third-party editor) rather than another Noteelus device.
    val isExternalEdit: Boolean = false,
)

// The owner's answers to a conflict
enum class ConflictChoice {
    MostRecent, // the side changed last, whole
    ThisDevice, // this device's note, whole, goes to Drive
    Drive, // Drive's note, whole, replaces this device's
    MergeByHand, // one text, the parts that differ between marker lines, as git writes them
}

// What Drive says of the account's storage, and what Noteelus holds of it, in bytes
data class DriveQuota(
    val usageBytes: Long,
    val limitBytes: Long?, // null on an account with no limit
    val noteelusBytes: Long,
)

enum class DriveSyncStage { Notes, Files, SharedLinks, Lan }

data class DriveSyncProgress(
    val stage: DriveSyncStage,
    val completedFiles: Int = 0,
    val totalFiles: Int = 0,
)

// What the screens talk to
interface DriveSync {
    val state: StateFlow<DriveSyncState>

    val syncProgress: StateFlow<DriveSyncProgress?> get() = noSyncProgress

    // What the account uses on Drive, its limit when it has one, and what Noteelus holds of it, as
    // the last sync read them; null before the first sync or once signed out
    val quota: StateFlow<DriveQuota?> get() = noQuota

    // Newest first, those being merged by hand too
    val conflicts: Flow<List<DriveConflict>>

    // The names of the encrypted containers this device keeps out of Drive: another device
    // encrypted the same container first, with its own key, and Drive holds that one. The one
    // encrypted here stays whole on this device, under its own password, and nothing of it is sent
    // (docs/design/encrypted-containers.md, « What the review of the crossing on Drive changed »)
    val keptOutOfDrive: StateFlow<List<String>> get() = nothingKeptOut

    // The encrypted containers open here of which another device took notes out, or removed the
    // encryption: they stay encrypted here and wait for the container's password typed here (the
    // owner's decision of 14 November, docs/design/encrypted-containers.md). Nothing of a locked
    // container is said: as its conflicts, it shows once open
    val takenOutElsewhere: StateFlow<List<TakenOutElsewhere>> get() = nothingTakenOut

    // The password typed here for what waits of this container (its pass, spent here): followed at
    // the sync this starts, as the question showed it (taken: the line the owner clicked; what
    // changed on Drive since asks again). false when the pass is not good, and nothing is followed
    suspend fun followOut(taken: TakenOutElsewhere, pass: com.melanoxy.noteelus.data.vault.ExitPass): Boolean = false

    // « Fusionner… » of a container kept out of Drive (keptOutOfDrive): this device's notes of it
    // sealed again under the key of the first device's key file, which Drive holds, then synced
    // (the owner's answer of 14 November). thisPassword: this device's, while the container is locked
    // here; otherPassword or otherRecovery: the first device's (null both: thisPassword is tried)
    suspend fun merge(
        containerUuid: String,
        thisPassword: CharArray?,
        otherPassword: CharArray?,
        otherRecovery: com.melanoxy.noteelus.data.cipher.RecoveryKey?,
    ): com.melanoxy.noteelus.data.vault.MergeAnswer = com.melanoxy.noteelus.data.vault.MergeAnswer.Refused(com.melanoxy.noteelus.data.vault.VaultAnswer.Unavailable)

    // The id of the « Noteelus » folder on Drive, once it exists
    val folderId: Flow<String?> get() = flowOf(null)

    // The automatic syncs: now, a few seconds after an edit, every few minutes and whenever the
    // account signs in. Once, at launch
    fun start()

    // One sync, off the main thread, returning once it is over. One runs at a time: a second call
    // waits for the first, then syncs again. Does nothing while state is Off
    suspend fun syncNow()

    // Lightweight sync on returning to the app: skips redundant full passes when a clean sync
    // succeeded just moments ago and nothing changed locally
    suspend fun syncOnResume() = syncNow()

    // Saves the open note and, if anything changed here since the last sync, syncs now without
    // waiting for the debounce
    suspend fun flush() {}

    // Exit-scoped flush: pushes local edits and pending local attachment uploads without waiting
    // for remote downloads, repairs, evictions, or quota reads
    suspend fun flushForExit() = flush()

    // Whether any local change, active sync/file transfer, or retryable failure waits for Drive.
    suspend fun hasPendingWork(): Boolean = false

    // Runs a full flush from a background worker (including pending attachment uploads on cold
    // start) and reports whether the worker should finish or retry later.
    suspend fun flushForBackground(includeFiles: Boolean = true): BackgroundSyncOutcome = BackgroundSyncOutcome.Done

    // Settles a conflict by the owner's choice, then syncs. MergeByHand writes the merged text in
    // the note, as one step that Annuler takes back
    suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice)

    // Settles several conflicts by one choice in one pass, then syncs once
    suspend fun resolveAll(conflicts: List<DriveConflict>, choice: ConflictChoice) {
        conflicts.forEach { resolve(it, choice) }
    }

    // The files the notes use that are on Drive and not here yet, by stored name: coming, or
    // failed. A file arrived leaves the map
    val attachments: StateFlow<Map<String, AttachmentTransfer>> get() = noTransfers

    // The files of a note just opened, missing here: they come first, now, and those that failed
    // are tried again. Once per file between two syncs of the notes: a block of the pane composed
    // again, as when it scrolls back in, asks for its file again. Does nothing while Drive is off
    fun fetchAttachments(names: Set<String>) {}

    // Réessayer of a file that failed to come: tried again now, however often it was asked
    fun retryAttachments(names: Set<String>) = fetchAttachments(names)

    // Known attachment metadata on Google Drive, by stored name (e.g. file size for online-only cards & Details).
    val remoteAttachments: StateFlow<Map<String, DriveAttachmentInfo>> get() = noRemoteAttachments

    // Temporary on-demand transfers for ONLINE_ONLY notes (into temp-media/, cleaned on note exit).
    val tempTransfers: StateFlow<Map<String, AttachmentTransfer>> get() = noTransfers

    // Increments whenever local/temp/override attachment state changes so the pane and Details dialog refresh.
    val localMediaVersion: StateFlow<Long> get() = zeroVersion

    // Requests temporary on-demand download of attachments (into temp-media/) for an ONLINE_ONLY note.
    fun fetchTempAttachments(names: Set<String>) {}

    // Clears temporary on-demand media cache (when leaving a note or locking).
    // When clearAll is false, attachments referenced by the newly opened note are preserved so
    // note-switch cleanup never races with or deletes the incoming note's on-demand fetches.
    fun clearTempAttachments(clearAll: Boolean = false) {}

    // Downloads and pins a specific attachment into permanent local storage for this device.
    suspend fun downloadAttachmentLocally(name: String, noteId: Long? = null): Boolean = false

    // Deletes the local copy of an attachment while keeping it safely on Google Drive.
    suspend fun evictAttachmentLocally(name: String, noteId: Long? = null): Boolean = false

    // Updates a note's mediaStorage policy, adjusts local overrides for its attachments, and syncs/evicts now.
    suspend fun applyNoteMediaStorage(noteId: Long, mode: NoteMediaStorage) {}

    // Reads raw bytes of an attachment (local, temp, sealed, or directly from Drive) for exporting a copy.
    suspend fun readAttachmentBytesForExport(name: String, noteId: Long? = null): ByteArray? = null

    // Fetches and caches a video's thumbnail poster in video-posters/<storedName>.jpg; returns local path or null.
    suspend fun fetchVideoPoster(storedName: String): String? = null

    // Fetches and caches an encrypted video's sealed thumbnail poster (.nposter); returns shown path or null.
    suspend fun fetchSealedVideoPoster(containerUuid: String, storedName: String): String? = null

    // Uploads a newly captured sealed video poster (.nposter) to Google Drive for the given container.
    suspend fun uploadSealedVideoPoster(containerUuid: String, storedName: String, replace: Boolean = false) {}

    // Opens a progressive random-access stream backed by Drive HTTP Range requests (decrypted on the fly when sealed).
    suspend fun openVideoStream(
        storedName: String,
        sealedContainerUuid: String? = null,
    ): com.melanoxy.noteelus.data.cipher.RandomAccessByteSource? = null

    // Fetches current and historical/trashed .nkey JSONs from Drive for recovering files sealed under an old key.
    suspend fun fetchCandidateKeyFiles(containerUuid: String): List<String> = emptyList()

    // Downloads online-only or missing sealed files for a container so it can be unsealed or crossed safely.
    suspend fun downloadSealedContainerFiles(
        containerUuid: String,
        storedNames: Set<String> = emptySet(),
    ): Boolean = false

    // Downloads online-only damaged sealed files into local sealed/ storage so they can be inspected and re-sealed.
    suspend fun downloadSealedFilesForRecovery(
        containerUuid: String,
        storedNames: Set<String>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Int = 0

    // Probes remote sealed files via Range reads to detect damaged copies (and auto-repairs stale
    // Drive copies whenever this device holds a healthy local copy under the current key).
    suspend fun probeRemoteDamagedSealedFiles(
        containerUuid: String,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        onRemoteRepaired: (Int) -> Unit = {},
    ): Set<String> = emptySet()

    // Moves specific Drive file IDs (e.g. unreferenced 0-note remnants) to Google Drive's Trash
    // and updates the local remote metadata cache. Returns how many files were trashed.
    suspend fun trashRemoteFiles(accountKey: String, fileIds: Collection<String>): Int = 0

    // Cleans duplicate Drive copies (and residual unencrypted Drive copies beside a sealed file),
    // verifying sealed copies with canOpenSealedFile so the valid copy is preserved and local
    // damaged copies are repaired when possible.
    suspend fun cleanAttachmentDuplicates(
        storedName: String,
        sealedContainerUuid: String? = null,
        accountKey: String = "",
    ): DriveDuplicateCleanupResult = DriveDuplicateCleanupResult()
}

data class DriveDuplicateCleanupResult(
    val trashedCount: Int = 0,
    val repairedLocal: Boolean = false,
)

data class DriveAttachmentInfo(
    val storedName: String,
    val sizeBytes: Long?,
    val thumbnailLink: String? = null,
)

private val noTransfers: StateFlow<Map<String, AttachmentTransfer>> = MutableStateFlow(emptyMap())

private val noRemoteAttachments: StateFlow<Map<String, DriveAttachmentInfo>> = MutableStateFlow(emptyMap())

private val zeroVersion: StateFlow<Long> = MutableStateFlow(0L)

private val noQuota: StateFlow<DriveQuota?> = MutableStateFlow(null)

private val noSyncProgress: StateFlow<DriveSyncProgress?> = MutableStateFlow(null)

private val nothingKeptOut: StateFlow<List<String>> = MutableStateFlow(emptyList())

private val nothingTakenOut: StateFlow<List<TakenOutElsewhere>> = MutableStateFlow(emptyList())

// An encrypted container of which notes were taken out on another device: how many notes wait here,
// and whether its whole encryption was removed there
data class TakenOutElsewhere(
    val container: com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity,
    val notes: Int,
    val isWhole: Boolean,
    // What the question shows, by uuid: each Drive file as it was seen (DriveCrossings.stampOf). The
    // yes is bound to it
    val shown: Map<String, String> = emptyMap(),
)
