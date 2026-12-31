package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.drive.DRIVE_FOLDER_KINDS
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.flow.combine
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.evictedLocalFiles
import com.melanoxy.noteelus.data.notes.services.forgetFilesGone
import com.melanoxy.noteelus.data.notes.services.goneFileNames
import com.melanoxy.noteelus.core.platform.pinnedLocalFiles
import com.melanoxy.noteelus.core.platform.unevictLocalFiles
import com.melanoxy.noteelus.core.platform.unpinLocalFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// Google Drive sync as the screens see it. Every sync and every choice runs off the main thread,
// one at a time
class DriveSyncService(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val dao: DriveDao,
    private val session: NoteEditorSession,
    private val scope: CoroutineScope, // as long as the app lives
    private val context: CoroutineContext = Dispatchers.Default,
    private val clock: Clock = Clock.System,
    private val afterAnEdit: Duration = 2.seconds, // shorter only in tests
    private val every: Duration = 5.minutes,
    // True while no account may sync, as the lock's wait for the account that resets its password:
    // another one that signs in there must not get the notes in the moment before it is signed out
    private val isHeld: () -> Boolean = { false },
    // Where the notes' files are on this device; without it they are not synced
    private val storage: FileStorageManager? = null,
    // Whether a sync of the notes starts a pass of their files by itself. Off only in tests, which
    // run each pass themselves
    private val filesAfterNotes: Boolean = true,
    // The first wait before Drive is looked at again for a file on the screen that is not there yet
    private val lookAgainFirst: Duration = 15.seconds,
    // The encrypted containers (lot K5): without them, sync leaves them out on both sides
    private val vault: ContainerVault? = null,
    database: NoteeDatabase? = null,
    // Whether an unlock settles what waited for the key and syncs by itself. Off only in tests,
    // which do each step themselves
    settlesAtUnlock: Boolean = true,
    // Whether each sync reads the account's storage quota. Off in the tests that count the requests
    // of a pass of the notes alone
    private val readsQuota: Boolean = filesAfterNotes,
    private val accountKey: String = "",
    private val onForgetGone: (suspend (Set<String>) -> Unit)? = null,
    private val captureVideoPoster: (suspend (filePath: String, storedName: String) -> Unit)? = null,
    private val captureAudioWaveform: (suspend (filePath: String, storedName: String) -> Unit)? = null,
    private val isFileActivelyPlaying: (String) -> Boolean = { false },
    private val versionHistory: NoteVersionHistoryStore? = storage?.let { NoteVersionHistoryStore(it) },
    private val forceOnlineOnlyMedia: Boolean = false,
    private val onAutoSyncComplete: (suspend () -> Unit)? = null,
) : DriveSync {

    private enum class UnlockFilesWork { None, Background, Urgent }

    private data class ChangeStamp(val plain: Long, val sealed: Long)

    private val cacheMutex = Mutex()
    private val accountDao: AccountDriveDao = dao as? AccountDriveDao ?: AccountDriveDao(dao, accountKey)
    private val sealed = if (vault != null && database != null) {
        SealedDrivePass(drive, database, session, vault, clock, accountDao, accountKey, cacheMutex)
    } else null
    private val rawSealedDao = database?.sealedDao()
    private val accountSealedDao = rawSealedDao?.let { AccountSealedDao(it, accountDao, accountKey) }
    private val sealedDao = accountSealedDao
    private val remoteAttachmentsFlow = MutableStateFlow<Map<String, DriveAttachmentInfo>>(emptyMap())
    override val remoteAttachments: StateFlow<Map<String, DriveAttachmentInfo>> = remoteAttachmentsFlow.asStateFlow()
    private val tempTransfersFlow = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
    override val tempTransfers: StateFlow<Map<String, AttachmentTransfer>> = tempTransfersFlow.asStateFlow()
    private val localMediaVersionFlow = MutableStateFlow(0L)
    override val localMediaVersion: StateFlow<Long> = localMediaVersionFlow.asStateFlow()
    private val dbRef = database
    private val engine = DriveSyncEngine(
        drive = drive,
        dao = accountDao,
        session = session,
        clock = clock,
        sealed = sealed,
        onRemoteMediaStorageChanged = { names, newMode ->
            val mgr = storage
            if (mgr != null && names.isNotEmpty()) {
                when (newMode) {
                    NoteMediaStorage.LOCAL -> mgr.unevictLocalFiles(names)
                    NoteMediaStorage.ONLINE_ONLY -> mgr.unpinLocalFiles(names)
                    NoteMediaStorage.ONLINE_ONLY_LARGE -> {
                        mgr.unpinLocalFiles(names)
                        mgr.unevictLocalFiles(names)
                    }
                }
                localMediaVersionFlow.update { it + 1 }
            }
        },
        versionHistory = versionHistory,
        cacheMutex = cacheMutex,
    )
    private val oneAtATime = Mutex()
    private var started = false
    @kotlin.concurrent.Volatile
    private var syncedStamp: ChangeStamp? = null
    @kotlin.concurrent.Volatile
    private var inFlightSyncStamp: ChangeStamp? = null
    @kotlin.concurrent.Volatile
    private var lastQuotaReadAt: Instant? = null
    @kotlin.concurrent.Volatile
    private var lastMediaSignature: Int? = null
    @kotlin.concurrent.Volatile
    private var freshDeltaAvailableForFiles = false

    private suspend fun currentStamp(): ChangeStamp =
        ChangeStamp(accountDao.changes().first(), vault?.sealedChanges?.value ?: 0L)

    private suspend fun hasUnsyncedChanges(): Boolean {
        val synced = syncedStamp
        val nowStamp = currentStamp()
        if (synced != null && nowStamp == synced) return false
        val hasChanges = engine.hasChangesToPush()
        if (!hasChanges && synced != null) {
            syncedStamp = nowStamp
        }
        return hasChanges
    }

    // Two encryptions of one container: the names of those this device keeps to itself
    private val keptOut = MutableStateFlow<List<String>>(emptyList())
    override val keptOutOfDrive: StateFlow<List<String>> = keptOut.asStateFlow()

    // What waits for a password here, every container's as the last sync found it, and those of
    // them open now
    private var takenOutAll: List<TakenOutElsewhere> = emptyList()
    private val takenOutOpen = MutableStateFlow<List<TakenOutElsewhere>>(emptyList())
    override val takenOutElsewhere: StateFlow<List<TakenOutElsewhere>> = takenOutOpen.asStateFlow()

    private suspend fun readTakenOut() {
        val found = sealed?.crossings?.takenOut?.value.orEmpty()
        takenOutAll = if (found.isEmpty()) emptyList() else accountDao.allContainers().filter { it.uuid in found }.sortedBy { it.position }.map { container ->
            val waiting = found.getValue(container.uuid)
            TakenOutElsewhere(container, waiting.notes.size, waiting.isWhole, waiting.files)
        }
        showTakenOut()
    }

    // Every container's, locked ones too: for the tests' devices, which answer as their owner would
    val takenOutEverywhere: List<TakenOutElsewhere> get() = takenOutAll

    private fun showTakenOut() {
        val open = vault?.state?.value?.open.orEmpty()
        takenOutOpen.value = takenOutAll.filter { it.container.uuid in open }
    }

    override suspend fun followOut(taken: TakenOutElsewhere, pass: com.melanoxy.noteelus.data.notes.vault.ExitPass): Boolean {
        val vault = vault ?: return false
        val crossings = sealed?.crossings ?: return false
        val containerUuid = taken.container.uuid
        if (containerUuid !in vault.spend(listOf(pass))) return false
        withContext(context) { oneAtATime.withLock { crossings.approve(containerUuid, taken.shown) } }
        syncNow()
        return true
    }

    override suspend fun merge(
        containerUuid: String,
        thisPassword: CharArray?,
        otherPassword: CharArray?,
        otherRecovery: com.melanoxy.noteelus.core.crypto.RecoveryKey?,
    ): com.melanoxy.noteelus.data.notes.vault.MergeAnswer {
        val refused = { answer: com.melanoxy.noteelus.data.notes.vault.VaultAnswer -> com.melanoxy.noteelus.data.notes.vault.MergeAnswer.Refused(answer) }
        val vault = vault ?: return refused(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.Unavailable)
        val sealed = sealed ?: return refused(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.Unavailable)
        val container = accountDao.allContainers().firstOrNull { it.uuid == containerUuid && it.isEncrypted } ?: return refused(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.NotThere)
        // Drive's key file read as Drive holds it now, and the merge made, in the sync's turn: no pass
        // reads the container while it changes key (the order of the sync: its turn, then the vault's)
        val answer = withContext(context) {
            oneAtATime.withLock {
                val first = try {
                    sealed.firstKeyFileOf(containerUuid)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                } ?: return@withLock refused(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.KeyFileDamaged)
                vault.mergeInto(container.id, first, thisPassword, otherPassword, otherRecovery)
            }
        }
        if (answer == com.melanoxy.noteelus.data.notes.vault.MergeAnswer.Done) syncNow()
        return answer
    }

    private suspend fun readKeptOut() {
        val uuids = sealed?.keptOutOfDrive?.value.orEmpty()
        keptOut.value = if (uuids.isEmpty()) emptyList() else accountDao.allContainers().filter { it.uuid in uuids }.sortedBy { it.position }.map { it.name }
    }

    private val transfers = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
    override val attachments: StateFlow<Map<String, AttachmentTransfer>> = transfers.asStateFlow()
    private val syncProgressFlow = MutableStateFlow<DriveSyncProgress?>(null)
    override val syncProgress: StateFlow<DriveSyncProgress?> = syncProgressFlow.asStateFlow()
    private val files = storage?.let {
        DriveAttachments(
            drive = drive,
            dao = accountDao,
            storage = it,
            transfers = transfers,
            vault = vault,
            sealedDao = accountSealedDao,
            crossingsWait = { sealed?.crossings?.let { c -> c.waitingNotes.isNotEmpty() || c.waitingFolders.isNotEmpty() || c.takenOut.value.isNotEmpty() } == true },
            onForgetGone = onForgetGone ?: { gone -> it.forgetFilesGone(gone) },
            remoteAttachmentsFlow = remoteAttachmentsFlow,
            tempTransfersFlow = tempTransfersFlow,
            localMediaVersionFlow = localMediaVersionFlow,
            allLocalNotes = { accountDao.raw.allNotes() },
            captureVideoPoster = captureVideoPoster,
            captureAudioWaveform = captureAudioWaveform,
            syncProgressFlow = syncProgressFlow,
            isFileActivelyPlaying = isFileActivelyPlaying,
            cacheMutex = cacheMutex,
            forceOnlineOnlyMedia = forceOnlineOnlyMedia,
        )
    }
    private val tempMutex = Mutex()
    private var tempJob: Job? = null
    private var tempJobBufferId: Long? = null

    init {
        // A container that opens or locks shows or hides what of it waits for its password
        vault?.let { vault -> scope.launch { vault.state.collect { showTakenOut() } } }
        // What waited for a container's key, settled as it opens, with no network: only sync/run files if needed
        if (settlesAtUnlock) {
            val stopUnlock = vault?.onUnlock { container ->
                val activeSealedDao = sealedDao
                if (activeSealedDao != null && activeSealedDao.encryptedContainers().none { it.uuid == container.uuid }) {
                    return@onUnlock
                }
                files?.seedRemoteAttachmentsFromCache()
                val settled = settleNow(container.uuid)
                val crossingsPending = sealed?.crossings?.let {
                    it.waitingNotes.isNotEmpty() || it.waitingFolders.isNotEmpty()
                } == true
                val hasPendingSealedDeletions = vault.sealedFiles?.goneNotToldOf(container.uuid)?.isNotEmpty() == true
                val needsNotesSync = settled || hasUnsyncedChanges() || crossingsPending || hasPendingSealedDeletions
                if (needsNotesSync) {
                    syncNow()
                } else if (filesAfterNotes) {
                    when (unlockFilesWork(container.uuid)) {
                        UnlockFilesWork.Urgent -> startFiles(urgentForExit = true)
                        UnlockFilesWork.Background -> startFiles(urgentForExit = false)
                        UnlockFilesWork.None -> Unit
                    }
                }
            }
            if (stopUnlock != null) {
                scope.coroutineContext[Job]?.invokeOnCompletion { stopUnlock() }
            }
        }
    }

    private suspend fun unlockFilesWork(containerUuid: String): UnlockFilesWork {
        if (isHeld() || auth.account.value !is DriveAccount.SignedIn || files == null) {
            return UnlockFilesWork.None
        }
        val sf = vault?.sealedFiles
        if ((sf != null && (
                sf.dirtyPosterUuidsOf(containerUuid).isNotEmpty() ||
                    sf.filesAreLeft(containerUuid) ||
                    sf.pendingMigrationUuidsOf(containerUuid).isNotEmpty() ||
                    sf.mergeMarkOf(containerUuid) != null
                )) ||
            files.hasStaleRemoteSealedCopies(containerUuid, includeUntaggedLegacy = false)
        ) {
            return UnlockFilesWork.Urgent
        }
        if ((sf?.goneNotToldOf(containerUuid)?.isNotEmpty() == true) ||
            (vault?.damagedFiles?.value?.get(containerUuid)?.isNotEmpty() == true) ||
            (vault?.hasNonLocalMediaNotes(containerUuid) == true) ||
            files.hasLockedDeferredDownloads(containerUuid) ||
            files.hasStaleRemoteSealedCopies(containerUuid, includeUntaggedLegacy = true)
        ) {
            return UnlockFilesWork.Background
        }
        return UnlockFilesWork.None
    }

    // The conflicts of an open container that settle without asking, and the plain bases kept
    // aside, settled now. For the tests too
    suspend fun settleNow(containerUuid: String): Boolean {
        val sealed = sealed ?: return false
        val vault = vault ?: return false
        return withContext(context) {
            oneAtATime.withLock {
                val activeSealedDao = sealedDao ?: return@withLock false
                val container = activeSealedDao.encryptedContainers().firstOrNull { it.uuid == containerUuid }
                    ?: return@withLock false
                val open = vault.openContainer(containerUuid) ?: return@withLock false
                try {
                    sealed.settle(container, open)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unexpected: Exception) {
                    // A lock that came meanwhile wiped the key: the next unlock settles again
                    lastUnexpected = unexpected
                    false
                }
            }
        }
    }

    private val filesOneAtATime = Mutex()
    @kotlin.concurrent.Volatile
    private var filesAgain = false
    @kotlin.concurrent.Volatile
    private var filesPassFailed = false
    @kotlin.concurrent.Volatile
    private var filesPassClean = false
    @kotlin.concurrent.Volatile
    private var filesUrgentForExit = false
    @kotlin.concurrent.Volatile
    private var exitFlushing = false
    @kotlin.concurrent.Volatile
    private var activeBackgroundFilesJob: Job? = null
    @kotlin.concurrent.Volatile
    private var lastSyncedAt: Instant? = null
    @kotlin.concurrent.Volatile
    private var lastPeriodicAttemptAt: Instant? = null
    // The files the pane asked for since the last sync of the notes: asked again, they start no
    // other pass, and no other listing of Drive
    private val askedSinceSync = MutableStateFlow<Set<String>>(emptySet())
    // While a file on the screen is not on Drive yet, the files are looked at again after this
    // wait, twice as long each time, until it reaches every: then the regular sync goes on alone
    @kotlin.concurrent.Volatile
    private var lookAgainIn: Duration = Duration.ZERO
    private var lookAgainJob: Job? = null

    // The last failure no sync expected, for the tests: the state alone says nothing of it
    var lastUnexpected: Exception? = null

    private val stateFlow = MutableStateFlow<DriveSyncState>(DriveSyncState.Off)
    override val state: StateFlow<DriveSyncState> = stateFlow.asStateFlow()

    private val quotaFlow = MutableStateFlow<DriveQuota?>(null)
    override val quota: StateFlow<DriveQuota?> = quotaFlow.asStateFlow()

    // Those of sealed notes only while their container is open, opened in memory: a conflict of a
    // locked container does not light Drive's warning (§4)
    override val conflicts: Flow<List<DriveConflict>> = run {
        val plain = accountDao.conflictsFlow().map { conflicts ->
            conflicts.map { entity ->
                val isExternal = versionHistory?.externalConflictMeta(accountKey, entity.noteUuid)?.externalEdit == true
                entity.toDriveConflict(accountDao.note(entity.noteUuid)?.id, isExternal)
            }
        }
        val sealed = sealed
        val sealedDao = sealedDao
        val vault = vault
        if (sealed == null || sealedDao == null || vault == null) plain
        else combine(plain, sealedDao.sealedConflictsFlow(), vault.state) { plainOnes, sealedOnes, state ->
            plainOnes + sealed.openConflicts(sealedOnes, state.open)
        }
    }

    override val folderId: Flow<String?> = accountDao.rootFolderIdFlow()

    internal suspend fun runAfterDraining(block: suspend () -> Unit) {
        lookAgainJob?.cancel()
        lookAgainJob = null
        activeBackgroundFilesJob?.cancel()
        activeBackgroundFilesJob = null
        withContext(context) {
            oneAtATime.withLock {
                filesOneAtATime.withLock {
                    syncedStamp = null
                    lastSyncedAt = null
                    lastPeriodicAttemptAt = null
                    lastQuotaReadAt = null
                    lastMediaSignature = null
                    freshDeltaAvailableForFiles = false
                    filesAgain = false
                    filesPassClean = false
                    filesPassFailed = false
                    filesUrgentForExit = false
                    quotaFlow.value = null
                    remoteAttachmentsFlow.value = emptyMap()
                    tempTransfersFlow.value = emptyMap()
                    askedSinceSync.value = emptySet()
                    keptOut.value = emptyList()
                    takenOutAll = emptyList()
                    takenOutOpen.value = emptyList()
                    stateFlow.value = DriveSyncState.Off
                    syncProgressFlow.value = null
                    block()
                }
            }
        }
    }

    @OptIn(FlowPreview::class)
    override fun start() {
        if (started) return // the app's screen can be made again, Android's on a rotation
        started = true
        scope.launch(context) {
            files?.seedRemoteAttachmentsFromCache()
            if (accountKey.isEmpty()) {
                launch {
                    try {
                        auth.reconnectQuietly()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // No network: the account stays as it was, « Se connecter » is there
                    }
                }
            }
            launch {
                auth.account.collect {
                    syncNow()
                    if (stateFlow.value is DriveSyncState.Synced) {
                        runCatching { onAutoSyncComplete?.invoke() }
                    }
                }
            }
            launch { accountDao.changes().drop(1).debounce(afterAnEdit).collect { if (hasUnsyncedChanges()) syncNow() } }
            // A sealed row's dates stay 0: the vault counts what it seals and writes
            vault?.let { vault -> launch { vault.sealedChanges.drop(1).debounce(afterAnEdit).collect { if (hasUnsyncedChanges()) syncNow() } } }
            // Push edited notes immediately when leaving a note or locking an encrypted container
            launch {
                var previousNoteId: Long? = null
                session.editorStateFlow
                    .map { it.noteId }
                    .distinctUntilChanged()
                    .collect { nextNoteId ->
                        if (previousNoteId != null && nextNoteId != previousNoteId) {
                            if (!isHeld() && auth.account.value is DriveAccount.SignedIn) {
                                // Wait for openNote()'s inOrder save of the previous note to finish before checking DB changes
                                session.flush()
                                if (hasUnsyncedChanges()) {
                                    syncNow()
                                }
                            }
                        }
                        previousNoteId = nextNoteId
                    }
            }
            vault?.let { vault ->
                val stopLock = vault.onLock { locked ->
                    val activeSealedDao = sealedDao
                    if (activeSealedDao != null && activeSealedDao.encryptedContainers().none { it.uuid == locked.uuid }) {
                        return@onLock
                    }
                    if (!isHeld() && auth.account.value is DriveAccount.SignedIn && hasUnsyncedChanges()) {
                        syncNow()
                    }
                }
                scope.coroutineContext[Job]?.invokeOnCompletion { stopLock() }
            }
            launch {
                while (true) {
                    val anchor = latestInstant(lastSyncedAt, lastPeriodicAttemptAt)
                    val waitFor = if (anchor == null) {
                        every
                    } else {
                        val elapsed = (clock.now() - anchor).coerceAtLeast(Duration.ZERO)
                        if (elapsed >= every) minOf(every, 1.seconds) else (every - elapsed).coerceAtLeast(minOf(every, 1.seconds))
                    }
                    delay(waitFor)
                    val latest = latestInstant(lastSyncedAt, lastPeriodicAttemptAt)
                    if (latest == null || clock.now() - latest >= every) {
                        syncNow()
                        lastPeriodicAttemptAt = clock.now()
                        if (stateFlow.value is DriveSyncState.Synced) {
                            runCatching { onAutoSyncComplete?.invoke() }
                        }
                    }
                }
            }
        }
    }

    override suspend fun syncNow() {
        scope.async(context) {
            oneAtATime.withLock {
                syncNowLocked(forExit = false)
            }
        }.await()
    }

    override suspend fun syncOnResume() {
        val stamp = currentStamp()
        if (oneAtATime.isLocked && inFlightSyncStamp == stamp) {
            return
        }
        val last = lastSyncedAt
        if (last != null &&
            stateFlow.value is DriveSyncState.Synced &&
            clock.now() - last < RESUME_SYNC_COOLDOWN &&
            !hasUnsyncedChanges()
        ) {
            return
        }
        syncNow()
    }

    override suspend fun hasPendingWork(): Boolean {
        if (isHeld() || auth.account.value !is DriveAccount.SignedIn) return false
        val st = stateFlow.value
        if (st is DriveSyncState.Syncing || st is DriveSyncState.Offline) return true
        if (st is DriveSyncState.Error && st.error != DriveSyncError.MustReconnect) return true
        if (filesAfterNotes && files != null && filesUrgentForExit && (filesAgain || filesOneAtATime.isLocked || filesPassFailed)) return true
        if (filesAfterNotes && files != null && files.hasPendingLocalUploads()) return true
        return hasUnsyncedChanges()
    }

    override suspend fun flush() {
        flushReturningSynced()
    }

    override suspend fun flushForExit() {
        flushForExitReturningSynced()
    }

    internal suspend fun flushReturningSynced(): Boolean = scope.async(start = CoroutineStart.UNDISPATCHED) {
        session.flush()
        withContext(context) {
            if (isHeld() || auth.account.value !is DriveAccount.SignedIn) return@withContext false
            var syncedNotes = false
            if (hasUnsyncedChanges()) {
                oneAtATime.withLock {
                    session.flush()
                    if (hasUnsyncedChanges()) {
                        val pushed = syncNowLocked(forExit = false)
                        syncedNotes = pushed && stateFlow.value is DriveSyncState.Synced
                    }
                }
            }
            val needsUrgentFiles = filesAfterNotes && files != null &&
                (filesUrgentForExit || (syncedNotes && files.hasPendingLocalUploads()))
            if (needsUrgentFiles) {
                finishFilesPasses()
                if (files != null && filesPassFailed && filesUrgentForExit &&
                    stateFlow.value !is DriveSyncState.Offline &&
                    stateFlow.value != DriveSyncState.Error(DriveSyncError.MustReconnect)
                ) {
                    filesOneAtATime.withLock { filesPass(uploadsOnly = false) }
                    finishFilesPasses()
                }
            }
            syncedNotes
        }
    }.await()

    // Runs directly in the caller's coroutine so cancelling on « Quitter sans attendre » stops it at
    // once; pushes only local note edits and pending local file uploads, preempting any in-flight
    // background downloads instead of blocking exit behind them.
    internal suspend fun flushForExitReturningSynced(): Boolean {
        session.flush()
        return withContext(context) {
            if (isHeld() || auth.account.value !is DriveAccount.SignedIn) return@withContext false
            var pushedNotes = false
            if (hasUnsyncedChanges() || oneAtATime.isLocked) {
                oneAtATime.withLock {
                    session.flush()
                    if (hasUnsyncedChanges()) {
                        val pushed = syncNowLocked(forExit = true)
                        pushedNotes = pushed && stateFlow.value is DriveSyncState.Synced
                    }
                }
            }
            val targetFiles = files
            val needsUploads = filesAfterNotes && targetFiles != null &&
                (filesUrgentForExit || targetFiles.hasPendingLocalUploads()) &&
                stateFlow.value !is DriveSyncState.Offline &&
                stateFlow.value != DriveSyncState.Error(DriveSyncError.MustReconnect)
            if (needsUploads) {
                exitFlushing = true
                try {
                    // Abort any non-urgent background download pass immediately so exit uploads do
                    // not queue behind remote downloads; partial downloads use .part files and resume cleanly.
                    filesAgain = false
                    activeBackgroundFilesJob?.cancel()
                    filesOneAtATime.withLock {
                        filesPass(uploadsOnly = true)
                    }
                } finally {
                    exitFlushing = false
                }
            }
            pushedNotes
        }
    }

    override suspend fun flushForBackground(includeFiles: Boolean): BackgroundSyncOutcome =
        flushForBackgroundDetailed(includeFiles).first

    internal suspend fun flushForBackgroundDetailed(includeFiles: Boolean): Pair<BackgroundSyncOutcome, Boolean> =
        scope.async(start = CoroutineStart.UNDISPATCHED) {
            session.flush()
            withContext(context) {
                if (isHeld() || auth.account.value !is DriveAccount.SignedIn) {
                    return@withContext BackgroundSyncOutcome.Done to false
                }
                var syncedNotes = false
                oneAtATime.withLock {
                    session.flush()
                    val st = stateFlow.value
                    val shouldSync = hasUnsyncedChanges() ||
                        st is DriveSyncState.Offline ||
                        (st is DriveSyncState.Error && st.error != DriveSyncError.MustReconnect)
                    if (shouldSync) {
                        syncNowLocked()
                        syncedNotes = stateFlow.value is DriveSyncState.Synced
                    }
                }
                if (auth.account.value !is DriveAccount.SignedIn) {
                    return@withContext BackgroundSyncOutcome.Done to syncedNotes
                }
                when (val st = stateFlow.value) {
                    is DriveSyncState.Offline -> return@withContext BackgroundSyncOutcome.Retry to syncedNotes
                    is DriveSyncState.Error -> return@withContext (
                        if (st.error == DriveSyncError.MustReconnect) BackgroundSyncOutcome.Done
                        else BackgroundSyncOutcome.Retry
                        ) to syncedNotes
                    else -> Unit
                }
                if (filesAfterNotes && files != null) {
                    finishFilesPasses()
                    if (includeFiles && !filesPassClean) {
                        filesOneAtATime.withLock { filesPass() }
                        finishFilesPasses()
                    }
                    when (val st = stateFlow.value) {
                        is DriveSyncState.Offline -> return@withContext BackgroundSyncOutcome.Retry to syncedNotes
                        is DriveSyncState.Error -> return@withContext (
                            if (st.error == DriveSyncError.MustReconnect) BackgroundSyncOutcome.Done
                            else BackgroundSyncOutcome.Retry
                            ) to syncedNotes
                        else -> Unit
                    }
                    if (filesPassFailed) return@withContext BackgroundSyncOutcome.Retry to syncedNotes
                }
                BackgroundSyncOutcome.Done to syncedNotes
            }
        }.await()

    private suspend fun syncNowLocked(forExit: Boolean = false): Boolean {
        if (isHeld()) return false
        val account = auth.account.value
        if (account !is DriveAccount.SignedIn) {
            syncedStamp = null
            lastSyncedAt = null
            lastQuotaReadAt = null
            lastMediaSignature = null
            freshDeltaAvailableForFiles = false
            quotaFlow.value = null
            filesUrgentForExit = false
            stateFlow.value = if (account is DriveAccount.MustReconnect) DriveSyncState.Error(DriveSyncError.MustReconnect) else DriveSyncState.Off
            return false
        }
        stateFlow.value = DriveSyncState.Syncing
        syncProgressFlow.value = DriveSyncProgress(DriveSyncStage.Notes)
        var hadLocalChangesToPush = false
        stateFlow.value = try {
            session.flush()
            hadLocalChangesToPush = engine.hasChangesToPush()
            val before = currentStamp()
            inFlightSyncStamp = before
            val syncResult = engine.syncOnce(signedInEmail = account.email)
            val after = currentStamp()
            syncedStamp = if (after == before && !engine.hasChangesToPush() && !syncResult.hasDeferredCrossAccountCollision) after else null
            readKeptOut()
            readTakenOut()
            // The pass after this sync looks for every file: the pane may ask again
            askedSinceSync.value = emptySet()
            files?.refreshReferencedPlainNames()
            files?.notesSynced()
            if (!forExit) {
                // The notes are synced already: their files go after, out of this lock, so
                // that a large one never holds back the next sync of the notes
                val mediaSig: Int
                val cacheSeeded: Boolean
                val willRunFiles: Boolean
                if (filesAfterNotes && files != null) {
                    mediaSig = computeMediaSignature()
                    cacheSeeded = accountDao.accountRoot()?.attachmentsCacheSeeded == true
                    willRunFiles = syncResult.fullSync ||
                        syncResult.remoteMediaChanged ||
                        !cacheSeeded ||
                        !filesPassClean ||
                        filesPassFailed ||
                        transfers.value.isNotEmpty() ||
                        mediaSig != lastMediaSignature ||
                        files.hasPendingLocalUploads()
                } else {
                    mediaSig = lastMediaSignature ?: 0
                    cacheSeeded = true
                    willRunFiles = false
                }
                if (!willRunFiles || cacheSeeded) {
                    readQuotaIfDue(force = syncResult.remoteMediaChanged)
                }
                if (filesAfterNotes && files != null) {
                    lastMediaSignature = mediaSig
                    if (willRunFiles) {
                        filesPassClean = false
                        freshDeltaAvailableForFiles = true
                        val urgentFiles = hadLocalChangesToPush && files.hasPendingLocalUploads()
                        startFiles(urgentForExit = urgentFiles)
                    } else if (remoteAttachmentsFlow.value.isEmpty()) {
                        files.seedRemoteAttachmentsFromCache()
                    }
                }
            }
            val now = clock.now()
            lastSyncedAt = now
            DriveSyncState.Synced(now)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: DriveException.Offline) {
            DriveSyncState.Offline
        } catch (_: DriveException.Unauthorized) {
            DriveSyncState.Error(DriveSyncError.MustReconnect)
        } catch (refused: DriveException.Http) {
            DriveSyncState.Error(if (refused.isRateLimit) DriveSyncError.RateLimited else DriveSyncError.Drive)
        } catch (unexpected: Exception) {
            // Never shown or logged: its message can hold a note's text. The next sync starts over
            lastUnexpected = unexpected
            AppDiagnostics.recordError(
                tag = "drive",
                event = "notes_sync_unexpected",
                throwable = unexpected,
                reportToTelemetry = true,
            )
            DriveSyncState.Error(DriveSyncError.Unexpected)
        } finally {
            inFlightSyncStamp = null
            if (syncProgressFlow.value?.stage == DriveSyncStage.Notes) {
                syncProgressFlow.value = null
            }
        }
        return hadLocalChangesToPush
    }

    private suspend fun computeMediaSignature(): Int {
        var h = 17
        val notes = accountDao.allNotes().sortedBy { it.uuid }
        for (note in notes) {
            h = 31 * h + note.uuid.hashCode()
            h = 31 * h + attachmentNamesOf(note.content).hashCode()
            h = 31 * h + note.mediaStorage.hashCode()
            h = 31 * h + (note.deletedAt != null).hashCode()
        }
        val encrypted = accountDao.encryptedContainerUuids().sorted()
        h = 31 * h + encrypted.hashCode()
        val v = vault
        if (v != null) {
            for (cUuid in encrypted) {
                val entries = v.sealedMediaStorageEntries(cUuid)
                if (entries != null) {
                    h = 31 * h + cUuid.hashCode()
                    for (entry in entries) {
                        h = 31 * h + entry.names.hashCode()
                        h = 31 * h + entry.mode.hashCode()
                        h = 31 * h + entry.deleted.hashCode()
                    }
                }
            }
        }
        storage?.let { mgr ->
            h = 31 * h + mgr.goneFileNames().hashCode()
            h = 31 * h + mgr.pinnedLocalFiles().hashCode()
            h = 31 * h + mgr.evictedLocalFiles().hashCode()
        }
        return h
    }

    private suspend fun readQuotaIfDue(force: Boolean) {
        if (!readsQuota) return
        val lastRead = lastQuotaReadAt
        val current = quotaFlow.value
        if (!force && current != null && lastRead != null && clock.now() - lastRead < QUOTA_REFRESH_INTERVAL) {
            val updated = noteelusBytes()
            if (updated != current.noteelusBytes) {
                quotaFlow.value = current.copy(noteelusBytes = updated)
            }
            return
        }
        readQuota()
    }

    private suspend fun readQuota() {
        try {
            val (usage, limit) = drive.storageQuota() ?: return
            quotaFlow.value = DriveQuota(
                usageBytes = usage,
                limitBytes = limit,
                noteelusBytes = noteelusBytes(),
            )
            lastQuotaReadAt = clock.now()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A quota read that fails never turns a synced state into an error
        }
    }

    // Total bytes held on Google Drive for this account (all non-folder Noteelus items & media,
    // including sealed files, posters, and Drive-trashed items that still count toward quota).
    // Reading from the synced Drive metadata cache makes the number identical across devices
    // regardless of local storage mode (Local / Large online / Online only) or lock state.
    private suspend fun noteelusBytes(): Long {
        return accountDao.remoteFiles()
            .asSequence()
            .filter { it.kind !in DRIVE_FOLDER_KINDS }
            .sumOf { (it.size ?: 0L).coerceAtLeast(0L) }
    }

    // A pass of the files, unless one runs: that one then makes another once it is over
    private fun startFiles(urgentForExit: Boolean = false) {
        if (files == null) return
        if (urgentForExit) filesUrgentForExit = true
        filesPassClean = false
        filesAgain = true
        if (exitFlushing) return
        scope.launch(context) {
            while (filesAgain && !exitFlushing && filesOneAtATime.tryLock()) {
                val myJob = coroutineContext[Job]
                activeBackgroundFilesJob = myJob
                try {
                    while (filesAgain && !exitFlushing) {
                        filesAgain = false
                        filesPass(uploadsOnly = false)
                    }
                } finally {
                    if (activeBackgroundFilesJob === myJob) activeBackgroundFilesJob = null
                    filesOneAtATime.unlock()
                }
            }
        }
    }

    private suspend fun finishFilesPasses() {
        if (files == null) return
        do {
            filesOneAtATime.withLock {
                while (filesAgain && !exitFlushing) {
                    filesAgain = false
                    filesPass(uploadsOnly = false)
                }
            }
        } while (filesAgain && !exitFlushing)
    }

    // One pass of the files now, once the one running is over. For the tests
    suspend fun syncFilesNow() {
        withContext(context) { filesOneAtATime.withLock { filesPass(uploadsOnly = false) } }
    }

    // Inside filesOneAtATime. A pass that fails leaves every file still coming as failed: the next
    // sync or Réessayer tries again
    private suspend fun filesPass(uploadsOnly: Boolean = false) {
        val files = files ?: return
        if (isHeld()) return
        if (auth.account.value !is DriveAccount.SignedIn) {
            transfers.value = emptyMap()
            filesPassFailed = false
            filesPassClean = false
            filesUrgentForExit = false
            return
        }
        if (!uploadsOnly) filesPassClean = false
        val freshDelta = freshDeltaAvailableForFiles
        freshDeltaAvailableForFiles = false
        try {
            val outcome = files.syncOnce(uploadsOnly = uploadsOnly, freshDeltaFromNotes = freshDelta)
            if (uploadsOnly) {
                if (!outcome.anyUploadFailed) {
                    filesUrgentForExit = false
                    filesPassFailed = false
                } else {
                    filesPassFailed = true
                }
                return
            }
            readQuotaIfDue(force = outcome.mutatedDrive)
            val unfinished = transfers.value.values.any { it == AttachmentTransfer.Failed || it == AttachmentTransfer.Coming } ||
                outcome.anyUploadFailed
            filesPassFailed = unfinished
            if (!unfinished && !filesAgain) {
                filesPassClean = true
                filesUrgentForExit = false
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            filesPassFailed = true
            filesPassClean = false
            stateFlow.value = when (failed) {
                is DriveException.Offline -> DriveSyncState.Offline
                is DriveException.Unauthorized -> DriveSyncState.Error(DriveSyncError.MustReconnect)
                is DriveException.Http -> DriveSyncState.Error(if (failed.isRateLimit) DriveSyncError.RateLimited else DriveSyncError.Drive)
                else -> {
                    lastUnexpected = failed
                    AppDiagnostics.recordError(
                        tag = "drive",
                        event = "files_sync_unexpected",
                        throwable = failed,
                        reportToTelemetry = true,
                    )
                    DriveSyncState.Error(DriveSyncError.Unexpected)
                }
            }
            if (!uploadsOnly) {
                transfers.value = transfers.value.mapValues { (_, transfer) ->
                    if (transfer == AttachmentTransfer.Coming) AttachmentTransfer.Failed else transfer
                }
            }
        } finally {
            syncProgressFlow.value = null
        }
        if (!uploadsOnly) lookAgainSoon(files)
    }

    // Inside filesOneAtATime: a file the pane shows and Drive does not have yet is looked for
    // again sooner than the next sync, each time later, never in a loop
    private fun lookAgainSoon(files: DriveAttachments) {
        val waiting = transfers.value.any { (name, transfer) -> transfer == AttachmentTransfer.NotOnDrive && name in files.asked }
        if (!waiting) {
            lookAgainIn = Duration.ZERO
            return
        }
        val wait = if (lookAgainIn == Duration.ZERO) lookAgainFirst else lookAgainIn * 2
        if (wait >= every) return
        lookAgainIn = wait
        lookAgainJob?.cancel()
        lookAgainJob = scope.launch(context) {
            delay(wait)
            startFiles(urgentForExit = false)
        }
    }

    override fun fetchAttachments(names: Set<String>) {
        if (files == null || names.isEmpty()) return
        var fresh = emptySet<String>()
        askedSinceSync.update { asked ->
            fresh = names - asked
            asked + names
        }
        if (fresh.isEmpty()) return
        files.wantFirst(names)
        lookAgainIn = Duration.ZERO
        startFiles(urgentForExit = false)
    }

    override fun retryAttachments(names: Set<String>) {
        if (files == null || names.isEmpty()) return
        askedSinceSync.update { it + names }
        files.wantFirst(names)
        lookAgainIn = Duration.ZERO
        startFiles(urgentForExit = false)
    }

    override fun fetchTempAttachments(names: Set<String>) {
        val target = files ?: return
        if (names.isEmpty()) return
        if (auth.account.value !is DriveAccount.SignedIn) return
        val callerBufferId = session.editorStateFlow.value.bufferId
        val previous = tempJob
        tempJobBufferId = callerBufferId
        tempJob = scope.launch(context) {
            previous?.join()
            val sealedUuid = session.editorStateFlow.value.noteId?.let { vault?.containerOfNote(it)?.uuid }
            tempMutex.withLock {
                target.fetchTemp(names, sealedUuid)
            }
        }
    }

    override fun clearTempAttachments(clearAll: Boolean) {
        val target = files ?: return
        val openState = session.editorStateFlow.value
        val keepNames = if (clearAll) emptySet() else attachmentNamesOf(openState.textFieldValue.text)
        val shouldCancelPrevious = clearAll || tempJobBufferId != openState.bufferId
        val previous = tempJob
        if (shouldCancelPrevious) {
            previous?.cancel()
        }
        tempJobBufferId = if (clearAll) null else openState.bufferId
        tempJob = scope.launch(context) {
            if (!shouldCancelPrevious) previous?.join()
            tempMutex.withLock {
                target.clearTemp(keepNames = keepNames)
            }
        }
    }

    override suspend fun downloadAttachmentLocally(name: String, noteId: Long?): Boolean {
        val target = files ?: return false
        return withContext(context) {
            val sealedUuid = (noteId ?: session.editorStateFlow.value.noteId)?.let { vault?.containerOfNote(it)?.uuid }
            tempMutex.withLock { target.downloadLocally(name, sealedUuid) }
        }
    }

    override suspend fun evictAttachmentLocally(name: String, noteId: Long?): Boolean {
        val sealedUuid = noteId?.let { vault?.containerOfNote(it)?.uuid }
        return evictAttachmentLocallyInContainer(name, sealedUuid)
    }

    internal suspend fun evictAttachmentLocallyInContainer(name: String, sealedContainerUuid: String?): Boolean {
        val target = files ?: return false
        return withContext(context) {
            tempMutex.withLock { target.evictLocally(name, sealedContainerUuid) }
        }
    }

    override suspend fun applyNoteMediaStorage(noteId: Long, mode: NoteMediaStorage) {
        val noteContent: String? = withContext(context) {
            val isSealed = vault != null && vault.containerOfNote(noteId) != null
            if (isSealed) {
                session.afterSavingTheOpenNote { vault?.setNoteMediaStorage(noteId, mode) }
            } else {
                dbRef?.noteDao()?.setMediaStorage(noteId, mode.wireValue)
            }
            val openState = session.editorStateFlow.value
            if (openState.noteId == noteId) {
                openState.textFieldValue.text
            } else if (isSealed) {
                val row = rawSealedDao?.note(noteId)
                val container = vault?.containerOfNote(noteId)
                val key = container?.let { vault?.keyOf(it.uuid) }
                if (row != null && key != null) vault?.fullCopy(key, row)?.content else null
            } else {
                rawSealedDao?.note(noteId)?.content
            }
        }
        val names = noteContent?.let(::attachmentNamesOf).orEmpty()
        val mgr = storage
        if (mgr != null && names.isNotEmpty()) {
            when (mode) {
                NoteMediaStorage.LOCAL -> mgr.unevictLocalFiles(names)
                NoteMediaStorage.ONLINE_ONLY -> mgr.unpinLocalFiles(names)
                NoteMediaStorage.ONLINE_ONLY_LARGE -> {
                    mgr.unpinLocalFiles(names)
                    mgr.unevictLocalFiles(names)
                }
            }
        }
        localMediaVersionFlow.update { it + 1 }
        if (auth.account.value is DriveAccount.SignedIn) {
            syncNow()
            if (filesAfterNotes) withContext(context) { finishFilesPasses() }
        }
    }

    override suspend fun readAttachmentBytesForExport(name: String, noteId: Long?): ByteArray? {
        val target = files ?: return null
        return withContext(context) {
            val sealedUuid = (noteId ?: session.editorStateFlow.value.noteId)?.let { vault?.containerOfNote(it)?.uuid }
            target.readBytesForExport(name, sealedUuid)
        }
    }

    override suspend fun fetchVideoPoster(storedName: String): String? {
        val target = files ?: return null
        return withContext(context) { target.fetchPoster(storedName) }
    }

    override suspend fun fetchSealedVideoPoster(containerUuid: String, storedName: String): String? {
        val target = files ?: return null
        return withContext(context) { target.fetchSealedPoster(containerUuid, storedName) }
    }

    override suspend fun uploadSealedVideoPoster(containerUuid: String, storedName: String, replace: Boolean) {
        val target = files ?: return
        if (auth.account.value !is DriveAccount.SignedIn) return
        withContext(context) { target.uploadSealedPoster(containerUuid, storedName, replace = replace) }
    }

    internal val isSignedIn: Boolean get() = auth.account.value is DriveAccount.SignedIn

    override suspend fun openVideoStream(
        storedName: String,
        sealedContainerUuid: String?,
    ): com.melanoxy.noteelus.core.crypto.RandomAccessByteSource? =
        openVideoStream(storedName, sealedContainerUuid, logUnavailable = true)

    internal suspend fun openVideoStream(
        storedName: String,
        sealedContainerUuid: String?,
        logUnavailable: Boolean,
    ): com.melanoxy.noteelus.core.crypto.RandomAccessByteSource? {
        val target = files ?: return null
        if (auth.account.value !is DriveAccount.SignedIn) return null
        return withContext(context) { target.openVideoStream(storedName, sealedContainerUuid, logUnavailable = logUnavailable) }
    }

    override suspend fun downloadSealedContainerFiles(
        containerUuid: String,
        storedNames: Set<String>,
    ): Boolean {
        val target = files ?: return false
        if (auth.account.value !is DriveAccount.SignedIn) return false
        return withContext(context) { target.downloadSealedContainerFiles(containerUuid, storedNames) }
    }

    override suspend fun trashRemoteFiles(accountKey: String, fileIds: Collection<String>): Int {
        val target = files ?: return 0
        if (auth.account.value !is DriveAccount.SignedIn) return 0
        return withContext(context) { target.trashRemoteFileIds(fileIds) }
    }

    override suspend fun cleanAttachmentDuplicates(
        storedName: String,
        sealedContainerUuid: String?,
        accountKey: String,
    ): DriveDuplicateCleanupResult {
        val target = files ?: return DriveDuplicateCleanupResult()
        if (auth.account.value !is DriveAccount.SignedIn) return DriveDuplicateCleanupResult()
        return withContext(context) { target.cleanAttachmentDuplicates(storedName, sealedContainerUuid) }
    }

    override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {
        resolveAll(listOf(conflict), choice)
    }

    override suspend fun resolveAll(conflicts: List<DriveConflict>, choice: ConflictChoice) {
        if (conflicts.isEmpty()) return
        // Run on the service's app-long scope so closing/rotating the UI or locking the screen while
        // sync holds `oneAtATime` does not cancel conflict resolution mid-way.
        scope.async(context) {
            oneAtATime.withLock {
                session.flush()
                for (conflict in conflicts) {
                    if (sealed?.resolve(conflict.noteUuid, choice) != true) engine.resolve(conflict.noteUuid, choice)
                }
            }
            syncNow()
        }.await()
    }
}

private val RESUME_SYNC_COOLDOWN: Duration = 30.seconds
private val QUOTA_REFRESH_INTERVAL: Duration = 30.minutes

private fun latestInstant(a: Instant?, b: Instant?): Instant? = when {
    a == null -> b
    b == null -> a
    else -> maxOf(a, b)
}

private fun DriveConflictEntity.toDriveConflict(noteId: Long?, isExternalEdit: Boolean = false) = DriveConflict(
    noteUuid = noteUuid,
    noteId = noteId,
    thisDevice = ConflictSide(localTitle, localText, localDeleted, Instant.fromEpochMilliseconds(localMillis)),
    drive = ConflictSide(driveTitle, driveText, driveDeleted, driveMillis?.let(Instant::fromEpochMilliseconds)),
    driveDeletedForGood = driveFileId == null && driveMillis == null,
    mergingByHand = mergingByHand,
    isExternalEdit = isExternalEdit,
)
