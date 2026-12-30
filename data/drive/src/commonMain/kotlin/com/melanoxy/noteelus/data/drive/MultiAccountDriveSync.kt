package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.RecoveryKey
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.SecondaryDriveAccount
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.services.forgetFilesGone
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.ExitPass
import com.melanoxy.noteelus.data.notes.vault.MergeAnswer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// Live status of one connected secondary Google account for Réglages > Google Drive.
data class SecondaryDriveStatus(
    val email: String,
    val account: DriveAccount,
    val state: DriveSyncState,
    val quota: DriveQuota?,
    val folderId: String?,
    val spaceCount: Int,
)

// Coordinates Google Drive sync across the primary Google account (`accountKey = ""`) and any
// number of secondary Google accounts (`accountKey = email.lowercase()`), presenting one unified
// DriveSync facade to the app shell while keeping every account's sync rows isolated.
@OptIn(ExperimentalCoroutinesApi::class)
class MultiAccountDriveSync(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val noteRepository: NoteRepository,
    private val scope: CoroutineScope,
    private val context: CoroutineContext = Dispatchers.Default,
    private val clock: Clock = Clock.System,
    private val afterAnEdit: Duration = 2.seconds,
    private val every: Duration = 5.minutes,
    private val isHeld: () -> Boolean = { false },
    private val storage: FileStorageManager? = null,
    private val vault: ContainerVault? = null,
    private val filesAfterNotes: Boolean = true,
    private val lookAgainFirst: Duration = 15.seconds,
    private val settlesAtUnlock: Boolean = true,
    private val readsQuota: Boolean = filesAfterNotes,
    private val onAfterSync: (suspend () -> Unit)? = null,
    private val captureVideoPoster: (suspend (filePath: String, storedName: String) -> Unit)? = null,
    private val captureAudioWaveform: (suspend (filePath: String, storedName: String) -> Unit)? = null,
    private val backgroundSync: DriveBackgroundSync = NoOpDriveBackgroundSync,
    private val isFileActivelyPlaying: (String) -> Boolean = { false },
    private val versionHistory: NoteVersionHistoryStore? = storage?.let { NoteVersionHistoryStore(it) },
    private val forceOnlineOnlyMedia: Boolean = false,
) : DriveSync {

    private val driveDao = database.driveDao()
    private val spaceDao = database.spaceDao()
    private val session = noteRepository.noteEditorSession

    private class Worker(
        val email: String,
        val emailKey: String,
        val childAuth: DriveAuth,
        val workerScope: CoroutineScope,
        val service: DriveSyncService,
    )

    private val workerMutex = Mutex()
    private val disconnectingKeys = mutableSetOf<String>()
    private val workersMap = linkedMapOf<String, Worker>()
    private val workersFlow = MutableStateFlow<List<Worker>>(emptyList())
    private var started = false

    // Coordinates forgetting locally-removed attachment names individually until every signed-in account has
    // inspected each name during its own clean-up pass.
    private val forgetMutex = Mutex()
    private val pendingForgetByName = linkedMapOf<String, MutableSet<String>>()

    private suspend fun forgetGoneForAccount(accountKey: String, names: Set<String>) {
        if (names.isEmpty()) return
        val manager = storage ?: return
        val signedInKeys = buildSet {
            if (auth.account.value is DriveAccount.SignedIn) add("")
            workersFlow.value.forEach { if (it.childAuth.account.value is DriveAccount.SignedIn) add(it.emailKey) }
        }
        val ready = forgetMutex.withLock {
            if (signedInKeys.size <= 1) {
                pendingForgetByName.keys.removeAll(names)
                names
            } else {
                val done = mutableSetOf<String>()
                for (name in names) {
                    val seenBy = pendingForgetByName.getOrPut(name) { mutableSetOf() }
                    seenBy += accountKey
                    if (signedInKeys.all { it in seenBy }) {
                        pendingForgetByName.remove(name)
                        done += name
                    }
                }
                done
            }
        }
        if (ready.isNotEmpty()) manager.forgetFilesGone(ready)
    }

    private suspend fun flushPendingForgetAfterDisconnect(disconnectedAccountKey: String) {
        val manager = storage ?: return
        val signedInKeys = buildSet {
            if (auth.account.value is DriveAccount.SignedIn) add("")
            workersFlow.value.forEach { if (it.childAuth.account.value is DriveAccount.SignedIn) add(it.emailKey) }
        }
        val ready = forgetMutex.withLock {
            if (pendingForgetByName.isEmpty()) return@withLock emptySet()
            val done = mutableSetOf<String>()
            val it = pendingForgetByName.entries.iterator()
            while (it.hasNext()) {
                val (name, seenBy) = it.next()
                seenBy.remove(disconnectedAccountKey)
                if (signedInKeys.isEmpty() || signedInKeys.all { k -> k in seenBy }) {
                    it.remove()
                    done += name
                }
            }
            done
        }
        if (ready.isNotEmpty()) manager.forgetFilesGone(ready)
    }

    val primary: DriveSyncService = DriveSyncService(
        auth = auth,
        drive = drive,
        dao = driveDao,
        session = session,
        scope = scope,
        context = context,
        clock = clock,
        afterAnEdit = afterAnEdit,
        every = every,
        isHeld = isHeld,
        storage = storage,
        filesAfterNotes = filesAfterNotes,
        lookAgainFirst = lookAgainFirst,
        vault = vault,
        database = database,
        settlesAtUnlock = settlesAtUnlock,
        readsQuota = readsQuota,
        accountKey = "",
        onForgetGone = { names -> forgetGoneForAccount("", names) },
        captureVideoPoster = captureVideoPoster,
        captureAudioWaveform = captureAudioWaveform,
        isFileActivelyPlaying = isFileActivelyPlaying,
        versionHistory = versionHistory,
        forceOnlineOnlyMedia = forceOnlineOnlyMedia,
        onAutoSyncComplete = onAfterSync,
    )

    val primaryState: StateFlow<DriveSyncState> = primary.state

    override val quota: StateFlow<DriveQuota?> = primary.quota
    override val folderId: Flow<String?> = primary.folderId

    private val stateMutable = MutableStateFlow<DriveSyncState>(primary.state.value)
    override val state: StateFlow<DriveSyncState> = stateMutable.asStateFlow()

    private fun currentAggregateState(workers: List<Worker> = workersFlow.value): DriveSyncState =
        if (workers.isEmpty()) primary.state.value
        else aggregateSyncState(listOf(primary.state.value) + workers.map { it.service.state.value })

    init {
        scope.launch {
            var previousState = stateMutable.value
            workersFlow
                .flatMapLatest { workers ->
                    if (workers.isEmpty()) primary.state
                    else combine(listOf(primary.state) + workers.map { it.service.state }) { states ->
                        aggregateSyncState(states.toList())
                    }
                }
                .collect {
                    val aggregate = currentAggregateState()
                    stateMutable.value = aggregate
                    when {
                        aggregate is DriveSyncState.Offline ||
                            (aggregate is DriveSyncState.Error && aggregate.error != DriveSyncError.MustReconnect) ->
                            backgroundSync.schedulePendingSync(includeFiles = true)
                        aggregate is DriveSyncState.Off && previousState !is DriveSyncState.Off ->
                            backgroundSync.cancelPendingSync()
                    }
                    previousState = aggregate
                }
        }
    }

    override val conflicts: Flow<List<DriveConflict>> = workersFlow.flatMapLatest { workers ->
        if (workers.isEmpty()) primary.conflicts
        else combine(listOf(primary.conflicts) + workers.map { it.service.conflicts }) { lists ->
            lists.flatMap { it }
        }
    }

    override val keptOutOfDrive: StateFlow<List<String>> = workersFlow
        .flatMapLatest { workers ->
            if (workers.isEmpty()) primary.keptOutOfDrive
            else combine(listOf(primary.keptOutOfDrive) + workers.map { it.service.keptOutOfDrive }) { lists ->
                lists.flatMap { it }.distinct()
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val takenOutElsewhere: StateFlow<List<TakenOutElsewhere>> = workersFlow
        .flatMapLatest { workers ->
            if (workers.isEmpty()) primary.takenOutElsewhere
            else combine(listOf(primary.takenOutElsewhere) + workers.map { it.service.takenOutElsewhere }) { lists ->
                lists.flatMap { it }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val attachments: StateFlow<Map<String, AttachmentTransfer>> = workersFlow
        .flatMapLatest { workers ->
            if (workers.isEmpty()) primary.attachments
            else combine(listOf(primary.attachments) + workers.map { it.service.attachments }) { maps ->
                mergeAttachmentMaps(maps.toList())
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    override val syncProgress: StateFlow<DriveSyncProgress?> = workersFlow
        .flatMapLatest { workers ->
            if (workers.isEmpty()) primary.syncProgress
            else combine(listOf(primary.syncProgress) + workers.map { it.service.syncProgress }) { progresses ->
                val list = progresses.filterNotNull()
                if (list.isEmpty()) {
                    null
                } else {
                    val fileStages = list.filter { it.stage == DriveSyncStage.Files && it.totalFiles > 0 }
                    if (fileStages.isNotEmpty()) {
                        DriveSyncProgress(
                            stage = DriveSyncStage.Files,
                            completedFiles = fileStages.sumOf { it.completedFiles },
                            totalFiles = fileStages.sumOf { it.totalFiles },
                        )
                    } else {
                        list.firstOrNull { it.stage == DriveSyncStage.Files } ?: list.first()
                    }
                }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val remoteAttachments: StateFlow<Map<String, DriveAttachmentInfo>> = workersFlow
        .flatMapLatest { workers ->
            if (workers.isEmpty()) primary.remoteAttachments
            else combine(listOf(primary.remoteAttachments) + workers.map { it.service.remoteAttachments }) { maps ->
                buildMap { maps.forEach { putAll(it) } }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    override val tempTransfers: StateFlow<Map<String, AttachmentTransfer>> = workersFlow
        .flatMapLatest { workers ->
            if (workers.isEmpty()) primary.tempTransfers
            else combine(listOf(primary.tempTransfers) + workers.map { it.service.tempTransfers }) { maps ->
                mergeAttachmentMaps(maps.toList())
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    override val localMediaVersion: StateFlow<Long> = workersFlow
        .flatMapLatest { workers ->
            if (workers.isEmpty()) primary.localMediaVersion
            else combine(listOf(primary.localMediaVersion) + workers.map { it.service.localMediaVersion }) { versions ->
                versions.sum()
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, 0L)

    val secondaryStatuses: StateFlow<List<SecondaryDriveStatus>> = combine(
        auth.secondaryAccounts,
        workersFlow,
        noteRepository.spacesFlow,
    ) { accounts, workers, spaces ->
        Triple(accounts, workers, spaces)
    }.flatMapLatest { (accounts, workers, spaces) ->
        if (accounts.isEmpty()) {
            flowOf(emptyList())
        } else {
            val workerByKey = workers.associateBy { it.emailKey }
            val perAccountFlows: List<Flow<SecondaryDriveStatus>> = accounts.map { sec ->
                val key = sec.email.lowercase()
                val spaceCount = spaces.count { normalizeAccountKey(it.driveAccountEmail) == key }
                val worker = workerByKey[key]
                if (worker == null) {
                    flowOf(SecondaryDriveStatus(sec.email, sec.account, DriveSyncState.Off, null, null, spaceCount))
                } else {
                    combine(worker.service.state, worker.service.quota, worker.service.folderId) { st, q, fId ->
                        SecondaryDriveStatus(sec.email, sec.account, st, q, fId, spaceCount)
                    }
                }
            }
            combine(perAccountFlows) { statuses: Array<SecondaryDriveStatus> -> statuses.toList() }
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override fun start() {
        if (started) return
        started = true
        primary.start()
        scope.launch(context) {
            auth.secondaryAccounts.collect { accounts ->
                reconcileWorkers(accounts, startNew = true)
            }
        }
    }

    private suspend fun reconcileWorkers(accounts: List<SecondaryDriveAccount>, startNew: Boolean): List<Worker> {
        val currentMap = accounts.associateBy { it.email.lowercase() }
        val added = mutableListOf<Worker>()
        val removed = mutableListOf<Worker>()
        workerMutex.withLock {
            workersMap.keys.filter { it !in currentMap }.forEach { goneKey ->
                workersMap.remove(goneKey)?.let { removed += it }
            }
            currentMap.forEach { (key, sec) ->
                if (key !in workersMap && key !in disconnectingKeys) {
                    val childAuth = auth.authForSecondary(sec.email) ?: return@forEach
                    val parentJob = scope.coroutineContext[Job]
                    val workerScope = CoroutineScope(scope.coroutineContext + SupervisorJob(parentJob))
                    val service = DriveSyncService(
                        auth = childAuth,
                        drive = drive.withAuth(childAuth),
                        dao = driveDao,
                        session = session,
                        scope = workerScope,
                        context = context,
                        clock = clock,
                        afterAnEdit = afterAnEdit,
                        every = every,
                        isHeld = isHeld,
                        storage = storage,
                        filesAfterNotes = filesAfterNotes,
                        lookAgainFirst = lookAgainFirst,
                        vault = vault,
                        database = database,
                        settlesAtUnlock = settlesAtUnlock,
                        readsQuota = readsQuota,
                        accountKey = key,
                        onForgetGone = { names -> forgetGoneForAccount(key, names) },
                        captureVideoPoster = captureVideoPoster,
                        captureAudioWaveform = captureAudioWaveform,
                        isFileActivelyPlaying = isFileActivelyPlaying,
                        versionHistory = versionHistory,
                        forceOnlineOnlyMedia = forceOnlineOnlyMedia,
                        onAutoSyncComplete = onAfterSync,
                    )
                    val worker = Worker(sec.email, key, childAuth, workerScope, service)
                    workersMap[key] = worker
                    added += worker
                }
            }
            workersFlow.value = workersMap.values.toList()
        }
        removed.forEach { it.workerScope.cancel() }
        if (startNew) {
            added.forEach { it.service.start() }
        }
        return workersFlow.value
    }

    override suspend fun syncNow() {
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        coroutineScope {
            launch { primary.syncNow() }
            workers.forEach { worker -> launch { worker.service.syncNow() } }
        }
        stateMutable.value = currentAggregateState(workers)
        runCatching { onAfterSync?.invoke() }
        val stillPending = primary.hasPendingWork() || workers.any { it.service.hasPendingWork() }
        if (!stillPending) {
            backgroundSync.cancelPendingSync()
        }
    }

    override suspend fun syncOnResume() {
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        coroutineScope {
            launch { primary.syncOnResume() }
            workers.forEach { worker -> launch { worker.service.syncOnResume() } }
        }
        stateMutable.value = currentAggregateState(workers)
        if (stateMutable.value is DriveSyncState.Synced) {
            runCatching { onAfterSync?.invoke() }
        }
        val stillPending = primary.hasPendingWork() || workers.any { it.service.hasPendingWork() }
        if (!stillPending) {
            backgroundSync.cancelPendingSync()
        }
    }

    suspend fun syncSecondaryNow(email: String) {
        val key = email.trim().lowercase()
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        workers.firstOrNull { it.emailKey == key }?.service?.syncNow()
    }

    suspend fun syncFilesNow() {
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        coroutineScope {
            launch { primary.syncFilesNow() }
            workers.forEach { worker -> launch { worker.service.syncFilesNow() } }
        }
    }

    override suspend fun hasPendingWork(): Boolean {
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        return primary.hasPendingWork() || workers.any { it.service.hasPendingWork() }
    }

    override suspend fun flush() {
        session.flush()
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        val pendingBefore = primary.hasPendingWork() || workers.any { it.service.hasPendingWork() }
        if (pendingBefore) {
            backgroundSync.schedulePendingSync(includeFiles = true)
        }
        val syncedAny = coroutineScope {
            val primaryTask = async { primary.flushReturningSynced() }
            val workerTasks = workers.map { worker -> async { worker.service.flushReturningSynced() } }
            primaryTask.await() || workerTasks.awaitAll().any { it }
        }
        stateMutable.value = currentAggregateState(workers)
        if (syncedAny) {
            runCatching { onAfterSync?.invoke() }
        }
        val stillPending = primary.hasPendingWork() || workers.any { it.service.hasPendingWork() }
        if (!stillPending) {
            backgroundSync.cancelPendingSync()
        }
    }

    override suspend fun flushForExit() {
        session.flush()
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        val pendingBefore = primary.hasPendingWork() || workers.any { it.service.hasPendingWork() }
        if (pendingBefore) {
            backgroundSync.schedulePendingSync(includeFiles = true)
        }
        val syncedAny = coroutineScope {
            val primaryTask = async { primary.flushForExitReturningSynced() }
            val workerTasks = workers.map { worker -> async { worker.service.flushForExitReturningSynced() } }
            primaryTask.await() || workerTasks.awaitAll().any { it }
        }
        stateMutable.value = currentAggregateState(workers)
        if (syncedAny) {
            runCatching { onAfterSync?.invoke() }
        }
        val stillPending = primary.hasPendingWork() || workers.any { it.service.hasPendingWork() }
        if (!stillPending) {
            backgroundSync.cancelPendingSync()
        }
    }

    override suspend fun flushForBackground(includeFiles: Boolean): BackgroundSyncOutcome {
        val workers = reconcileWorkers(auth.secondaryAccounts.value, startNew = started)
        val results = coroutineScope {
            val primaryTask = async { primary.flushForBackgroundDetailed(includeFiles) }
            val workerTasks = workers.map { worker -> async { worker.service.flushForBackgroundDetailed(includeFiles) } }
            listOf(primaryTask.await()) + workerTasks.awaitAll()
        }
        stateMutable.value = currentAggregateState(workers)
        if (results.any { it.second }) {
            runCatching { onAfterSync?.invoke() }
        }
        return if (results.any { it.first == BackgroundSyncOutcome.Retry }) {
            BackgroundSyncOutcome.Retry
        } else {
            BackgroundSyncOutcome.Done
        }
    }

    override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {
        resolveAll(listOf(conflict), choice)
    }

    override suspend fun resolveAll(conflicts: List<DriveConflict>, choice: ConflictChoice) {
        if (conflicts.isEmpty()) return
        scope.async(context) {
            val grouped = conflicts.groupBy { serviceForConflict(it.noteUuid) }
            grouped.forEach { (service, group) -> service.resolveAll(group, choice) }
        }.await()
    }

    private suspend fun serviceForConflict(noteUuid: String): DriveSyncService {
        val workers = workersFlow.value
        for (worker in workers) {
            if (driveDao.conflict(noteUuid, worker.emailKey) != null ||
                database.sealedDao().sealedConflict(noteUuid, worker.emailKey) != null
            ) {
                return worker.service
            }
        }
        return primary
    }

    override suspend fun followOut(taken: TakenOutElsewhere, pass: ExitPass): Boolean =
        serviceForSpace(taken.container.spaceId)?.followOut(taken, pass) ?: false

    override suspend fun merge(
        containerUuid: String,
        thisPassword: CharArray?,
        otherPassword: CharArray?,
        otherRecovery: RecoveryKey?,
    ): MergeAnswer {
        val spaceId = driveDao.container(containerUuid)?.spaceId
        return serviceForSpace(spaceId)?.merge(containerUuid, thisPassword, otherPassword, otherRecovery)
            ?: MergeAnswer.Refused(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.NotThere)
    }

    private suspend fun strictServiceForContainerUuid(containerUuid: String): DriveSyncService? =
        serviceForContainerUuid(containerUuid)

    private suspend fun serviceForSpace(spaceId: Long?): DriveSyncService? {
        if (spaceId == null) return if (driveDao.allSpaces().isEmpty()) primary else null
        val space = driveDao.spaceById(spaceId) ?: return null
        if (space.isLanSpace || space.uuid == SHARED_WITH_ME_SPACE_UUID ||
            space.driveAccountEmail == SHARED_WITH_ME_ACCOUNT_SENTINEL
        ) {
            return null
        }
        val key = normalizeAccountKey(space.driveAccountEmail)
        if (key.isEmpty()) return primary
        return workersFlow.value.firstOrNull { it.emailKey == key }?.service
    }

    override fun fetchAttachments(names: Set<String>) {
        primary.fetchAttachments(names)
        workersFlow.value.forEach { it.service.fetchAttachments(names) }
    }

    override fun retryAttachments(names: Set<String>) {
        primary.retryAttachments(names)
        workersFlow.value.forEach { it.service.retryAttachments(names) }
    }

    override fun fetchTempAttachments(names: Set<String>) {
        if (names.isEmpty()) return
        val workers = workersFlow.value
        if (workers.isEmpty()) {
            primary.fetchTempAttachments(names)
            return
        }
        scope.launch(context) {
            val allServices = listOf(primary) + workers.map { it.service }
            val byService = mutableMapOf<DriveSyncService, MutableSet<String>>()
            val notes = driveDao.allNotes()
            for (name in names) {
                val ownerNote = notes.firstOrNull { name in attachmentNamesOf(it.content) }
                if (ownerNote != null) {
                    val target = serviceForNote(ownerNote.id) ?: continue
                    byService.getOrPut(target) { mutableSetOf() } += name
                } else {
                    allServices.forEach { target ->
                        byService.getOrPut(target) { mutableSetOf() } += name
                    }
                }
            }
            byService.forEach { (service, set) -> service.fetchTempAttachments(set) }
        }
    }

    override fun clearTempAttachments(clearAll: Boolean) {
        primary.clearTempAttachments(clearAll = clearAll)
        workersFlow.value.forEach { it.service.clearTempAttachments(clearAll = clearAll) }
    }

    override suspend fun downloadAttachmentLocally(name: String, noteId: Long?): Boolean {
        if (noteId != null) {
            return serviceForNote(noteId)?.downloadAttachmentLocally(name, noteId) ?: false
        }
        val service = serviceForAttachment(name, null)
        if (service != null && service.downloadAttachmentLocally(name, null)) return true
        for (other in (listOf(primary) + workersFlow.value.map { it.service })) {
            if (other !== service && other.downloadAttachmentLocally(name, null)) return true
        }
        return false
    }

    override suspend fun evictAttachmentLocally(name: String, noteId: Long?): Boolean {
        val targetNoteId = noteId ?: return false
        val service = serviceForNote(targetNoteId) ?: return false
        val sealedContainerUuid = vault?.containerOfNote(targetNoteId)?.uuid
        return service.evictAttachmentLocallyInContainer(name, sealedContainerUuid)
    }

    override suspend fun applyNoteMediaStorage(noteId: Long, mode: NoteMediaStorage) {
        serviceForNote(noteId)?.applyNoteMediaStorage(noteId, mode)
    }

    override suspend fun readAttachmentBytesForExport(name: String, noteId: Long?): ByteArray? {
        if (noteId != null) {
            return serviceForNote(noteId)?.readAttachmentBytesForExport(name, noteId)
        }
        val service = serviceForAttachment(name, null)
        service?.readAttachmentBytesForExport(name, null)?.let { return it }
        for (other in (listOf(primary) + workersFlow.value.map { it.service })) {
            if (other !== service) {
                other.readAttachmentBytesForExport(name, null)?.let { return it }
            }
        }
        return null
    }

    override suspend fun fetchVideoPoster(storedName: String): String? {
        val service = serviceForAttachment(storedName, null)
        service?.fetchVideoPoster(storedName)?.let { return it }
        for (other in (listOf(primary) + workersFlow.value.map { it.service })) {
            if (other !== service) {
                other.fetchVideoPoster(storedName)?.let { return it }
            }
        }
        return null
    }

    override suspend fun fetchSealedVideoPoster(containerUuid: String, storedName: String): String? {
        val service = serviceForContainerUuid(containerUuid) ?: return null
        return service.fetchSealedVideoPoster(containerUuid, storedName)
    }

    override suspend fun uploadSealedVideoPoster(containerUuid: String, storedName: String, replace: Boolean) {
        serviceForContainerUuid(containerUuid)?.uploadSealedVideoPoster(containerUuid, storedName, replace = replace)
    }

    override suspend fun openVideoStream(
        storedName: String,
        sealedContainerUuid: String?,
    ): com.melanoxy.noteelus.core.crypto.RandomAccessByteSource? {
        val targetService = if (sealedContainerUuid != null) {
            serviceForContainerUuid(sealedContainerUuid)
        } else {
            serviceForAttachment(storedName, null)
        }
        targetService?.openVideoStream(storedName, sealedContainerUuid)?.let { return it }
        if (sealedContainerUuid == null && targetService == null) {
            val candidates = listOf(primary) + workersFlow.value.map { it.service }
            for (other in candidates) {
                other.openVideoStream(storedName, null, logUnavailable = false)?.let { return it }
            }
            if (candidates.any { it.isSignedIn }) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "open_video_stream_unavailable",
                    details = "ext=${AppDiagnostics.safeExtensionOf(storedName)} sealed=false reason=not_on_drive",
                )
            }
        }
        return null
    }

    override suspend fun downloadSealedContainerFiles(
        containerUuid: String,
        storedNames: Set<String>,
    ): Boolean {
        val service = strictServiceForContainerUuid(containerUuid) ?: return false
        return service.downloadSealedContainerFiles(containerUuid, storedNames)
    }

    override suspend fun trashRemoteFiles(accountKey: String, fileIds: Collection<String>): Int {
        if (fileIds.isEmpty()) return 0
        val service = serviceForAccountKey(accountKey) ?: primary
        return service.trashRemoteFiles(accountKey, fileIds)
    }

    override suspend fun cleanAttachmentDuplicates(
        storedName: String,
        sealedContainerUuid: String?,
        accountKey: String,
    ): DriveDuplicateCleanupResult {
        val service = (
            if (accountKey.isNotEmpty()) {
                serviceForAccountKey(accountKey)
            } else if (sealedContainerUuid != null) {
                serviceForContainerUuid(sealedContainerUuid)
            } else {
                serviceForAttachment(storedName, null)
            }
        ) ?: primary
        return service.cleanAttachmentDuplicates(storedName, sealedContainerUuid, accountKey)
    }

    private suspend fun serviceForAccountKey(accountKey: String): DriveSyncService? {
        val normalized = normalizeAccountKey(accountKey)
        if (normalized.isEmpty()) return primary
        return workerMutex.withLock { workersMap[normalized]?.service }
    }

    private suspend fun serviceForContainerUuid(containerUuid: String): DriveSyncService? {
        val container = database.sealedDao().containerByUuid(containerUuid) ?: return null
        return serviceForSpace(container.spaceId)
    }

    private suspend fun serviceForNote(noteId: Long): DriveSyncService? {
        val spaceId = noteRepository.spaceOfNote(noteId)
        return serviceForSpace(spaceId)
    }

    private suspend fun serviceForAttachment(name: String, noteId: Long?): DriveSyncService? {
        if (noteId != null) return serviceForNote(noteId)
        val owner = driveDao.allNotes().firstOrNull { name in attachmentNamesOf(it.content) }
        return if (owner != null) serviceForNote(owner.id) else null
    }

    private suspend fun deleteSafeUnreferencedPlainAttachments(usedAttachments: Set<String>) {
        val mgr = storage ?: return
        if (usedAttachments.isEmpty()) return
        val sealedDao = database.sealedDao()
        val conflictRefs = driveDao.allConflicts().flatMapTo(HashSet()) {
            attachmentNamesOf(it.localText) + attachmentNamesOf(it.driveText)
        }
        val openEditorRefs = attachmentNamesOf(session.editorStateFlow.value.textFieldValue.text)
        val dir = mgr.getStoragePath()
        for (name in usedAttachments) {
            if (name in conflictRefs || name in openEditorRefs) continue
            if (sealedDao.aPlainNoteNames(name)) continue
            if (vault != null && !vault.plainCopyMayGo(name)) continue
            runCatching { mgr.deleteFile("$dir/$name") }
        }
    }

    // Disconnects one secondary Google account.
    // Default (`deleteOnDrive = false`): removes the account's Spaces/containers/folders/notes/sync
    // rows from this device cleanly while leaving everything intact on that Google Drive.
    // Explicit opt-in (`deleteOnDrive = true`): trashes the « Noteelus » folder on that Drive first
    // before removing local data and signing out.
    suspend fun disconnectSecondaryAccount(email: String, deleteOnDrive: Boolean) {
        val emailKey = normalizeAccountKey(email)
        if (emailKey.isEmpty()) return
        withContext(context) {
            val worker = workerMutex.withLock {
                disconnectingKeys += emailKey
                workersMap.remove(emailKey).also { workersFlow.value = workersMap.values.toList() }
            }
            try {
                suspend fun performDisconnect() {
                    val secondaryAuth = worker?.childAuth ?: auth.authForSecondary(email)
                    if (deleteOnDrive && secondaryAuth != null && secondaryAuth.account.value is DriveAccount.SignedIn) {
                        try {
                            val secClient = drive.withAuth(secondaryAuth)
                            secClient.findRoot()?.let { root -> secClient.trash(root.id) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Best-effort Drive trash when explicitly requested; still remove cleanly locally if offline.
                        }
                    }

                    session.flush()
                    val accountSpaces = driveDao.allSpacesForAccount(emailKey)
                    val removingSpaceIds = accountSpaces.mapTo(HashSet()) { it.id }
                    val containersToLock = driveDao.allContainersForAccount(emailKey).filter { it.isEncrypted }
                    val accountNotes = driveDao.allNotesForAccount(emailKey)
                    val removingNoteIds = accountNotes.mapTo(HashSet()) { it.id }
                    val removingNoteUuids = accountNotes.map { it.uuid }
                    val usedAttachments = accountNotes.flatMapTo(HashSet()) { attachmentNamesOf(it.content) }

                    containersToLock.forEach { container ->
                        vault?.lock(container.id)
                    }

                    spaceDao.hardDeleteAccountData(email)

                    containersToLock.forEach { container ->
                        vault?.disableSystemUnlock(container.uuid)
                        vault?.forgetSealedFiles(container.uuid)
                    }

                    val remainingSpace = spaceDao.liveSpaces().firstOrNull()
                        ?: noteRepository.ensureDefaultSpace("Personal", reopenLastNote = false)
                    val activeId = noteRepository.activeSpaceIdFlow.value
                    val switchTo = remainingSpace.id
                    removingSpaceIds.forEach { removedId ->
                        session.spaceDeleted(
                            deletedSpaceId = removedId,
                            fallbackSpaceId = switchTo,
                            fallbackNoteId = remainingSpace.lastOpenNoteId,
                            reopenFallback = true,
                        ) { noteId -> noteId in removingNoteIds }
                    }
                    if (activeId in removingSpaceIds || activeId == null) {
                        noteRepository.selectSpace(switchTo, reopenLastNote = true)
                    }

                    auth.signOutSecondary(email)
                    flushPendingForgetAfterDisconnect(emailKey)

                    versionHistory?.let { history ->
                        removingNoteUuids.forEach { uuid ->
                            history.deleteForNote(uuid)
                            history.clearExternalConflict(emailKey, uuid)
                        }
                    }

                    deleteSafeUnreferencedPlainAttachments(usedAttachments)
                }

                if (worker != null) {
                    try {
                        worker.service.runAfterDraining { performDisconnect() }
                    } finally {
                        worker.workerScope.cancel()
                    }
                } else {
                    performDisconnect()
                }
            } finally {
                workerMutex.withLock {
                    disconnectingKeys -= emailKey
                }
            }
        }
    }

    // Signs out the primary Google account on this device only (leaving Drive and other devices
    // untouched), and optionally wipes the primary account's local workspace (Spaces, containers,
    // folders, notes, sealed files, unreferenced attachments, version snapshots, and primary sync rows).
    suspend fun disconnectPrimaryAccount(
        deleteLocalWorkspace: Boolean,
        defaultSpaceName: String = "Personal",
    ) {
        withContext(context) {
            session.flush()
            auth.signOut()
            flushPendingForgetAfterDisconnect("")
            if (!deleteLocalWorkspace) return@withContext

            primary.runAfterDraining {
                session.flush()
                val primarySpaces = driveDao.allSpaces().filter {
                    it.driveAccountEmail.isNullOrBlank() && it.uuid != SHARED_WITH_ME_SPACE_UUID
                }
                val removingSpaceIds = primarySpaces.mapTo(HashSet()) { it.id }
                val containersToLock = driveDao.allContainersForAccount("").filter { it.isEncrypted }
                val primaryNotes = driveDao.allNotesForAccount("")
                val removingNoteIds = primaryNotes.mapTo(HashSet()) { it.id }
                val removingNoteUuids = primaryNotes.map { it.uuid }
                val usedAttachments = primaryNotes.flatMapTo(HashSet()) { attachmentNamesOf(it.content) }

                containersToLock.forEach { container ->
                    vault?.lock(container.id)
                }

                spaceDao.hardDeletePrimaryAccountData()

                containersToLock.forEach { container ->
                    vault?.disableSystemUnlock(container.uuid)
                    vault?.forgetSealedFiles(container.uuid)
                }

                val remainingSpace = spaceDao.liveSpaces().firstOrNull()
                val targetSpace = remainingSpace
                    ?: noteRepository.ensureDefaultSpace(defaultSpaceName, reopenLastNote = false)
                val removedIds = removingSpaceIds.ifEmpty { setOfNotNull(noteRepository.activeSpaceIdFlow.value) }
                removedIds.forEach { removedId ->
                    session.spaceDeleted(
                        deletedSpaceId = removedId,
                        fallbackSpaceId = targetSpace.id,
                        fallbackNoteId = remainingSpace?.lastOpenNoteId,
                        reopenFallback = remainingSpace != null,
                    ) { noteId -> noteId in removingNoteIds }
                }

                if (noteRepository.activeSpaceIdFlow.value in removingSpaceIds || noteRepository.activeSpaceIdFlow.value == null) {
                    noteRepository.selectSpace(targetSpace.id, reopenLastNote = remainingSpace != null)
                }

                versionHistory?.let { history ->
                    removingNoteUuids.forEach { uuid ->
                        history.deleteForNote(uuid)
                        history.clearExternalConflict("", uuid)
                    }
                }

                deleteSafeUnreferencedPlainAttachments(usedAttachments)
            }
        }
    }
}

private fun aggregateSyncState(states: List<DriveSyncState>): DriveSyncState {
    states.firstOrNull { it is DriveSyncState.Error && it.error == DriveSyncError.MustReconnect }?.let { return it }
    states.firstOrNull { it is DriveSyncState.Error }?.let { return it }
    if (states.any { it is DriveSyncState.Syncing }) return DriveSyncState.Syncing
    if (states.any { it is DriveSyncState.Offline }) return DriveSyncState.Offline
    val syncedTimes = states.filterIsInstance<DriveSyncState.Synced>().map { it.at }
    if (syncedTimes.isNotEmpty()) return DriveSyncState.Synced(syncedTimes.max())
    return DriveSyncState.Off
}

private fun mergeAttachmentMaps(maps: List<Map<String, AttachmentTransfer>>): Map<String, AttachmentTransfer> {
    if (maps.isEmpty()) return emptyMap()
    val merged = linkedMapOf<String, AttachmentTransfer>()
    for (map in maps) {
        for ((name, status) in map) {
            val prev = merged[name]
            if (prev == null || status.priority() > prev.priority()) {
                merged[name] = status
            }
        }
    }
    return merged
}

private fun AttachmentTransfer.priority(): Int = when (this) {
    AttachmentTransfer.NotOnDrive -> 0
    AttachmentTransfer.Coming -> 1
    AttachmentTransfer.Failed -> 2
}
