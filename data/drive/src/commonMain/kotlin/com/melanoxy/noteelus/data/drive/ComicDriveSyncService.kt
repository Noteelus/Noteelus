package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.common.platformIsWeb
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.sha256
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_MANIFEST_HASH
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_MANIFEST_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_PACK_ID
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_EXT
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_CATALOG_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_CATALOG_HASH
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_CLOUD_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_MANIFEST
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS_CATALOG
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.SEALED_MIME_TYPE
import com.melanoxy.noteelus.core.drive.openDriveRangeSource
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.decodeDeflateWire
import com.melanoxy.noteelus.core.platform.encodeDeflateWire
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingActivityDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStatesPayload
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicCloudRequestDtos
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicContinueIgnoreDtos
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicHiddenRuleDtos
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicReadingActivityDtos
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicReadingOrderDtos
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicStateDtos
import kotlinx.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private val comicSyncJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

data class ComicDriveSyncOutcome(
    val syncedAccounts: Int = 0,
    val localChanged: Boolean = false,
)

/**
 * Optional bridge allowing `:composeApp` to sync non-sealed `.ntrad` comic translation bundles
 * through Google Drive without coupling `:data:drive` directly to `:data:comictranslation`.
 */
interface ComicTranslationDriveSyncBridge {
    suspend fun listLocalBundles(): List<Pair<String, String>> // (comicKey, lang)
    suspend fun exportBundleWire(comicKey: String, lang: String): String?
    suspend fun importBundleWire(rawWire: String): Boolean
}

/**
 * Syncs non-sealed comic reading progress, bookmarks, PDF comic-library opt-ins, and metadata
 * overrides (`comics-state.json`) across all signed-in Google Drive accounts using deterministic
 * per-file Last-Write-Wins merge.
 */
class ComicDriveSyncService(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val repository: ComicStateRepository,
    private val catalogBridge: ComicCatalogSyncBridge? = null,
    private val continueIgnoreBridge: ComicContinueIgnoreSyncBridge? = null,
    private val readingOrderBridge: ComicReadingOrderSyncBridge? = null,
    private val hiddenBridge: ComicHiddenSyncBridge? = null,
    private val coverBridge: ComicCoverSyncBridge? = null,
    private val cloudBackingBridge: ComicCloudBackingBridge? = null,
    private val scope: CoroutineScope? = null,
    private val debounceMillis: Long = 2_500L,
    private val progressDebounceMillis: Long = 20_000L,
    private val maxPackBytes: Int = 10 * 1024 * 1024,
    private val enableCoverSync: Boolean = !platformIsWeb(),
    private val enableCloudBackingSync: Boolean = !platformIsWeb(),
) {
    private val mutex = Mutex()
    private val coverSyncMutex = Mutex()
    private val cloudFilesSyncMutex = Mutex()
    private var scheduledJob: Job? = null
    private var stateOnlyScheduledJob: Job? = null
    private var coverSyncJob: Job? = null
    private var cloudFilesSyncJob: Job? = null
    @OptIn(ExperimentalAtomicApi::class)
    private val coverSyncRunning = AtomicBoolean(false)
    @OptIn(ExperimentalAtomicApi::class)
    private val coverSyncPending = AtomicBoolean(false)
    @OptIn(ExperimentalAtomicApi::class)
    private val cloudFilesSyncRunning = AtomicBoolean(false)
    @OptIn(ExperimentalAtomicApi::class)
    private val cloudFilesSyncPending = AtomicBoolean(false)
    private val lastCleanCoverSignatureByAccount = HashMap<String, String>()
    private val _coverSyncStatus = MutableStateFlow(ComicCoverSyncStatus())
    val coverSyncStatus: StateFlow<ComicCoverSyncStatus> = _coverSyncStatus.asStateFlow()

    val isDriveSignedIn: Boolean
        get() = auth.account.value is DriveAccount.SignedIn ||
            auth.secondaryAccounts.value.any { it.account is DriveAccount.SignedIn }

    /**
     * Schedules a debounced Drive sync when a coroutine [scope] is attached, coalescing burst
     * writes (e.g. rapid page turns or batch metadata enrichment) into a single upload.
     */
    fun scheduleSync() {
        val targetScope = scope ?: return
        stateOnlyScheduledJob?.cancel()
        stateOnlyScheduledJob = null
        scheduledJob?.cancel()
        scheduledJob = targetScope.launch {
            delay(debounceMillis)
            try {
                syncAllAccounts()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(
                        tag = "ComicDriveSync",
                        event = "scheduled_sync_failed",
                        throwable = e,
                    )
                }
            }
        }
    }

    /**
     * Schedules a lightweight reading-progress-only sync (`comics-state.json`) that skips
     * catalog, cover-pack, and cloud-file passes so turning pages does not wake Drive heavily.
     */
    fun scheduleStateOnlySync(delayMillis: Long = progressDebounceMillis) {
        val targetScope = scope ?: return
        if (scheduledJob?.isActive == true) return
        stateOnlyScheduledJob?.cancel()
        stateOnlyScheduledJob = targetScope.launch {
            delay(delayMillis)
            try {
                syncReadingStateOnly()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(
                        tag = "ComicDriveSync",
                        event = "scheduled_progress_sync_failed",
                        throwable = e,
                    )
                }
            } finally {
                if (stateOnlyScheduledJob === coroutineContext[Job]) {
                    stateOnlyScheduledJob = null
                }
            }
        }
    }

    /**
     * Immediately flushes any pending debounced progress-only sync (e.g. when closing the reader).
     */
    fun flushPendingProgressSync() {
        val targetScope = scope ?: return
        val pending = stateOnlyScheduledJob
        if (pending?.isActive != true) return
        pending.cancel()
        stateOnlyScheduledJob = null
        targetScope.launch {
            try {
                syncReadingStateOnly()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(
                        tag = "ComicDriveSync",
                        event = "flush_progress_sync_failed",
                        throwable = e,
                    )
                }
            }
        }
    }

    suspend fun syncAllAccounts(): ComicDriveSyncOutcome = mutex.withLock {
        syncAccountsLocked(includeCatalogAndCovers = true)
    }

    suspend fun syncReadingStateOnly(): ComicDriveSyncOutcome = mutex.withLock {
        syncAccountsLocked(includeCatalogAndCovers = false)
    }

    private suspend fun syncAccountsLocked(includeCatalogAndCovers: Boolean): ComicDriveSyncOutcome {
        val signedInPairs = buildList<Pair<String, DriveAuth>> {
            val primary = auth.account.value as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
            if (primary != null) add(primary.email.lowercase() to auth)
            for (sec in auth.secondaryAccounts.value) {
                val signedIn = sec.account as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn ?: continue
                val secAuth = auth.authForSecondary(signedIn.email) ?: continue
                add(signedIn.email.lowercase() to secAuth)
            }
        }
        if (signedInPairs.isEmpty()) return ComicDriveSyncOutcome()
        var synced = 0
        var anyLocalChanged = false
        val driveDao = database.driveDao()

        for ((accountKey, accountAuth) in signedInPairs) {
            val rootFolderId = if (accountAuth === auth) {
                driveDao.accountRoot("")?.rootFolderId?.takeIf { it.isNotBlank() }
                    ?: driveDao.accountRoot(accountKey)?.rootFolderId?.takeIf { it.isNotBlank() }
            } else {
                driveDao.accountRoot(accountKey)?.rootFolderId?.takeIf { it.isNotBlank() }
            } ?: continue
            val accountDrive = if (accountAuth === auth) drive else drive.withAuth(accountAuth)
            try {
                val localItems = repository.exportPlainDtos()
                val localActivity = repository.exportPlainActivityDtos()
                val localIgnored = continueIgnoreBridge?.exportLocalContinueIgnored().orEmpty()
                val localReadingOrders = readingOrderBridge?.exportLocalReadingOrders().orEmpty()
                val localCloudRequests = cloudBackingBridge?.exportLocalCloudRequests().orEmpty()
                val localHidden = hiddenBridge?.exportLocalHiddenRules().orEmpty()
                val remoteFiles = accountDrive.listComicStateFiles(rootFolderId)
                val canonicalFile = remoteFiles.firstOrNull()
                var remoteItems = emptyList<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto>()
                var canonicalItems = emptyList<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto>()
                var remoteActivity = emptyList<ComicReadingActivityDto>()
                var canonicalActivity = emptyList<ComicReadingActivityDto>()
                var remoteIgnored = emptyList<ComicContinueIgnoreDto>()
                var canonicalIgnored = emptyList<ComicContinueIgnoreDto>()
                var remoteReadingOrders = emptyList<ComicReadingOrderDto>()
                var canonicalReadingOrders = emptyList<ComicReadingOrderDto>()
                var remoteCloudRequests = emptyList<ComicCloudRequestDto>()
                var canonicalCloudRequests = emptyList<ComicCloudRequestDto>()
                var remoteHidden = emptyList<ComicHiddenRuleDto>()
                var canonicalHidden = emptyList<ComicHiddenRuleDto>()

                for ((index, file) in remoteFiles.withIndex()) {
                    val raw = accountDrive.download(file.id)
                    val decoded = runCatching { comicSyncJson.decodeFromString<ComicStatesPayload>(raw) }.getOrNull() ?: continue
                    if (index == 0) {
                        canonicalItems = decoded.items.sortedBy { it.storedName }
                        canonicalActivity = decoded.readingActivity.sortedWith(compareBy<ComicReadingActivityDto> { it.dateIso }.thenBy { it.deviceId })
                        canonicalIgnored = decoded.continueIgnored.sortedBy { it.key }
                        canonicalReadingOrders = decoded.readingOrders.sortedBy { it.id }
                        canonicalCloudRequests = decoded.cloudRequests.sortedBy { it.comicKey }
                        canonicalHidden = decoded.hiddenRules.sortedBy { it.key }
                    }
                    remoteItems = mergeComicStateDtos(remoteItems, decoded.items)
                    remoteActivity = mergeComicReadingActivityDtos(remoteActivity, decoded.readingActivity)
                    remoteIgnored = mergeComicContinueIgnoreDtos(remoteIgnored, decoded.continueIgnored)
                    remoteReadingOrders = mergeComicReadingOrderDtos(remoteReadingOrders, decoded.readingOrders)
                    remoteCloudRequests = mergeComicCloudRequestDtos(remoteCloudRequests, decoded.cloudRequests)
                    remoteHidden = mergeComicHiddenRuleDtos(remoteHidden, decoded.hiddenRules)
                }

                if (localItems.isNotEmpty() || remoteItems.isNotEmpty() ||
                    localActivity.isNotEmpty() || remoteActivity.isNotEmpty() ||
                    localIgnored.isNotEmpty() || remoteIgnored.isNotEmpty() ||
                    localReadingOrders.isNotEmpty() || remoteReadingOrders.isNotEmpty() ||
                    localCloudRequests.isNotEmpty() || remoteCloudRequests.isNotEmpty() ||
                    localHidden.isNotEmpty() || remoteHidden.isNotEmpty()
                ) {
                    val merged = mergeComicStateDtos(localItems, remoteItems)
                    if (merged != localItems) {
                        if (repository.mergeRemoteDtos(merged)) {
                            anyLocalChanged = true
                        }
                    }
                    val mergedActivity = mergeComicReadingActivityDtos(localActivity, remoteActivity)
                    if (mergedActivity != localActivity) {
                        if (repository.mergeRemoteActivityDtos(mergedActivity)) {
                            anyLocalChanged = true
                        }
                    }
                    val mergedIgnored = mergeComicContinueIgnoreDtos(localIgnored, remoteIgnored)
                    if (continueIgnoreBridge != null && mergedIgnored != localIgnored) {
                        if (continueIgnoreBridge.applyMergedContinueIgnored(mergedIgnored)) {
                            anyLocalChanged = true
                        }
                    }
                    val mergedReadingOrders = mergeComicReadingOrderDtos(localReadingOrders, remoteReadingOrders)
                    if (readingOrderBridge != null && mergedReadingOrders != localReadingOrders) {
                        if (readingOrderBridge.applyMergedReadingOrders(mergedReadingOrders)) {
                            anyLocalChanged = true
                        }
                    }
                    val mergedCloudRequests = mergeComicCloudRequestDtos(localCloudRequests, remoteCloudRequests)
                    if (cloudBackingBridge != null && mergedCloudRequests != localCloudRequests) {
                        if (cloudBackingBridge.applyMergedCloudRequests(mergedCloudRequests)) {
                            anyLocalChanged = true
                        }
                    }
                    val mergedHidden = mergeComicHiddenRuleDtos(localHidden, remoteHidden)
                    if (hiddenBridge != null && mergedHidden != localHidden) {
                        if (hiddenBridge.applyMergedHiddenRules(mergedHidden)) {
                            anyLocalChanged = true
                        }
                    }

                    val needsUpload = canonicalFile == null ||
                        merged != canonicalItems ||
                        mergedActivity != canonicalActivity ||
                        mergedIgnored != canonicalIgnored ||
                        mergedReadingOrders != canonicalReadingOrders ||
                        mergedCloudRequests != canonicalCloudRequests ||
                        mergedHidden != canonicalHidden
                    if (needsUpload) {
                        val encoded = comicSyncJson.encodeToString(
                            ComicStatesPayload.serializer(),
                            ComicStatesPayload(
                                items = merged,
                                continueIgnored = mergedIgnored,
                                readingOrders = mergedReadingOrders,
                                cloudRequests = mergedCloudRequests,
                                hiddenRules = mergedHidden,
                                readingActivity = mergedActivity,
                            ),
                        )
                        val props = mapOf(DRIVE_KIND to DRIVE_KIND_COMICS)
                        if (canonicalFile == null) {
                            accountDrive.createFile(
                                name = DRIVE_COMICS_FILE_NAME,
                                parentId = rootFolderId,
                                appProperties = props,
                                content = encoded,
                                mimeType = "application/json",
                            )
                        } else {
                            accountDrive.update(
                                fileId = canonicalFile.id,
                                appProperties = props,
                                content = encoded,
                                mimeType = "application/json",
                            )
                        }
                    }
                }
                synced++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                // Non-fatal: comic reading progress sync never blocks notes sync
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(tag = "ComicDriveSync", event = "state_sync_failed", throwable = e)
                }
            }

            if (includeCatalogAndCovers && catalogBridge != null) {
                try {
                    if (syncCatalogForAccount(accountDrive, rootFolderId, catalogBridge)) {
                        anyLocalChanged = true
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    // Non-fatal: comic catalog anchoring never blocks notes or progress sync
                    AppDiagnostics.recordError(tag = "ComicDriveSync", event = "catalog_sync_failed", throwable = e)
                }
            }
        }
        if (includeCatalogAndCovers && coverBridge != null && enableCoverSync && scope != null) {
            triggerCoverPackSync()
        }
        if (includeCatalogAndCovers && cloudBackingBridge != null && enableCloudBackingSync && scope != null) {
            triggerCloudFilesSync()
        }
        return ComicDriveSyncOutcome(syncedAccounts = synced, localChanged = anyLocalChanged)
    }

    private fun signedInDriveAccounts(): List<Pair<String, DriveAuth>> = buildList {
        val primary = auth.account.value as? DriveAccount.SignedIn
        if (primary != null) add(primary.email.lowercase() to auth)
        for (sec in auth.secondaryAccounts.value) {
            val signedIn = sec.account as? DriveAccount.SignedIn ?: continue
            val secAuth = auth.authForSecondary(signedIn.email) ?: continue
            add(signedIn.email.lowercase() to secAuth)
        }
    }

    private suspend fun primaryCloudAccount(): Triple<String, DriveClient, String>? {
        val (accountKey, accountAuth) = signedInDriveAccounts().firstOrNull() ?: return null
        val driveDao = database.driveDao()
        val rootFolderId = if (accountAuth === auth) {
            driveDao.accountRoot("")?.rootFolderId?.takeIf { it.isNotBlank() }
                ?: driveDao.accountRoot(accountKey)?.rootFolderId?.takeIf { it.isNotBlank() }
        } else {
            driveDao.accountRoot(accountKey)?.rootFolderId?.takeIf { it.isNotBlank() }
        } ?: return null
        val accountDrive = if (accountAuth === auth) drive else drive.withAuth(accountAuth)
        return Triple(accountKey, accountDrive, rootFolderId)
    }

    @OptIn(ExperimentalAtomicApi::class)
    fun triggerCloudFilesSync() {
        val targetScope = scope ?: return
        if (cloudBackingBridge == null || !enableCloudBackingSync) return
        cloudFilesSyncPending.store(true)
        if (!cloudFilesSyncRunning.compareAndSet(expectedValue = false, newValue = true)) {
            return
        }
        cloudFilesSyncJob = targetScope.launch(IoDispatcher) {
            var wasCancelled = false
            try {
                while (cloudFilesSyncPending.exchange(false)) {
                    try {
                        syncCloudFilesNow()
                    } catch (cancelled: CancellationException) {
                        wasCancelled = true
                        throw cancelled
                    } catch (e: Exception) {
                        if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                            AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cloud_files_sync_failed", throwable = e)
                        }
                    }
                }
            } finally {
                cloudFilesSyncRunning.store(false)
                if (!wasCancelled && cloudFilesSyncPending.load()) {
                    triggerCloudFilesSync()
                }
            }
        }
    }

    /**
     * Synchronizes cloud-backed comic files in the `ComicCloud` Google Drive folder:
     * 1. Discovers live files and permanently removes duplicates.
     * 2. Permanently deletes any file no longer wanted (e.g. finished `isRead == true` or cancelled request).
     * 3. Streams wanted files (manual requisitions first, then ongoing readings if enabled) from local disk.
     */
    suspend fun syncCloudFilesNow(): Boolean = cloudFilesSyncMutex.withLock {
        val bridge = cloudBackingBridge ?: return@withLock false
        if (!enableCloudBackingSync) return@withLock false
        val (accountKey, accountDrive, rootFolderId) = primaryCloudAccount() ?: return@withLock false

        val states = repository.exportPlainDtos()
        val requests = bridge.exportLocalCloudRequests()
        val ignoredOngoing = runCatching { bridge.ignoredOngoingComicKeys() }.getOrDefault(emptySet())
        val plan = computeWantedCloudComicKeys(states, requests, ignoredOngoing)
        if (plan.completedRequestsToClear.isNotEmpty()) {
            val cleared = bridge.clearCompletedCloudRequests(plan.completedRequestsToClear)
            if (cleared) {
                scheduleSync()
            }
        }

        var cloudFolder = accountDrive.findComicCloudFolder(rootFolderId)
        val remoteFiles = if (cloudFolder != null) {
            accountDrive.listComicCloudFiles(cloudFolder.id)
        } else {
            emptyList()
        }

        val liveMap = LinkedHashMap<String, ComicCloudFileRef>()
        val grouped = remoteFiles.groupBy { it.appProperties[DRIVE_COMIC_KEY].orEmpty() }
        for ((comicKey, files) in grouped) {
            if (comicKey.isBlank()) {
                for (orphan in files) {
                    runCatching { accountDrive.delete(orphan.id) }
                }
                continue
            }
            val winner = files.maxWithOrNull(compareBy<DriveFile> { it.createdTime }.thenBy { it.id }) ?: continue
            for (dup in files) {
                if (dup.id != winner.id) {
                    runCatching { accountDrive.delete(dup.id) }
                }
            }
            val ext = winner.appProperties[DRIVE_COMIC_EXT]
                ?.takeIf { it.isNotBlank() }
                ?: winner.name.substringAfterLast('.', "cbz").lowercase()
            liveMap[comicKey] = ComicCloudFileRef(
                comicKey = comicKey,
                fileId = winner.id,
                accountEmail = accountKey,
                byteSize = winner.size ?: 0L,
                ext = ext,
                uploadedAtMillis = winner.createdTime.toEpochMilliseconds(),
            )
        }
        bridge.updateAvailableCloudFiles(liveMap.toMap())

        var changed = false

        // Delete unwanted files (finished readings, cancelled requests, etc.) permanently so quota is freed immediately.
        val keysToDelete = liveMap.keys.filterNot { it in plan.keepOnDrive }
        for (comicKey in keysToDelete) {
            val ref = liveMap[comicKey] ?: continue
            bridge.updateTransferState(comicKey, ComicCloudTransferState.Deleting)
            try {
                accountDrive.delete(ref.fileId)
                bridge.deleteLocalTempCopy(comicKey, ref.ext)
                liveMap.remove(comicKey)
                bridge.updateAvailableCloudFiles(liveMap.toMap())
                changed = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: DriveException) {
                if (e is DriveException.Offline || e is DriveException.Unauthorized) {
                    bridge.updateTransferState(comicKey, ComicCloudTransferState.Failed(e.message))
                    return@withLock changed
                }
                bridge.updateTransferState(comicKey, ComicCloudTransferState.Failed(e.message))
            } catch (e: Exception) {
                bridge.updateTransferState(comicKey, ComicCloudTransferState.Failed(e.message))
            } finally {
                bridge.updateTransferState(comicKey, null)
            }
        }

        // Upload missing wanted files: manual requests first (most recently requested), then ongoing readings.
        val reqUpdatedByKey = requests.associateBy({ it.comicKey }, { it.updatedAt })
        val stateLastReadByKey = states.associateBy({ it.storedName }, { it.lastReadAt })
        val manualOrdered = plan.manualRequested.sortedByDescending { reqUpdatedByKey[it] ?: 0L }
        val ongoingOrdered = if (bridge.isAutoBackOngoingReadingEnabled()) {
            plan.ongoingReading.sortedByDescending { stateLastReadByKey[it] ?: 0L }
        } else {
            emptyList()
        }
        val uploadOrder = buildList {
            addAll(manualOrdered)
            addAll(ongoingOrdered)
        }.distinct().filter { it !in liveMap }

        for (comicKey in uploadOrder) {
            val local = bridge.openLocalFileForUpload(comicKey) ?: continue
            try {
                local.randomAccess.use { src ->
                    if (local.sizeBytes <= 0L || local.sizeBytes > MAX_COMIC_CLOUD_FILE_BYTES) {
                        return@use
                    }
                    val targetFolder = cloudFolder ?: accountDrive.findOrCreateComicCloudFolder(rootFolderId).also {
                        cloudFolder = it
                    }
                    bridge.updateTransferState(comicKey, ComicCloudTransferState.Uploading(0f))
                    val safeExt = local.ext.lowercase().ifBlank { "cbz" }
                    val uploaded = accountDrive.uploadFile(
                        name = "$comicKey.$safeExt",
                        parentId = targetFolder.id,
                        appProperties = mapOf(
                            DRIVE_KIND to DRIVE_KIND_COMIC_CLOUD_FILE,
                            DRIVE_COMIC_KEY to comicKey,
                            DRIVE_COMIC_EXT to safeExt,
                        ),
                        size = local.sizeBytes,
                        mimeType = mimeTypeForComicExt(safeExt),
                    ) { offset, length ->
                        val piece = readFullyFromSource(src, offset, length)
                        val progress = ((offset + length).toFloat() / local.sizeBytes.toFloat()).coerceIn(0f, 0.99f)
                        bridge.updateTransferState(comicKey, ComicCloudTransferState.Uploading(progress))
                        piece
                    }
                    liveMap[comicKey] = ComicCloudFileRef(
                        comicKey = comicKey,
                        fileId = uploaded.id,
                        accountEmail = accountKey,
                        byteSize = uploaded.size ?: local.sizeBytes,
                        ext = safeExt,
                        uploadedAtMillis = uploaded.createdTime.toEpochMilliseconds(),
                    )
                    bridge.updateAvailableCloudFiles(liveMap.toMap())
                    bridge.updateTransferState(comicKey, null)
                    changed = true
                }
            } catch (cancelled: CancellationException) {
                bridge.updateTransferState(comicKey, null)
                throw cancelled
            } catch (e: DriveException.Offline) {
                bridge.updateTransferState(comicKey, ComicCloudTransferState.Failed(e.message))
                break
            } catch (e: DriveException.Unauthorized) {
                bridge.updateTransferState(comicKey, ComicCloudTransferState.Failed(e.message))
                break
            } catch (e: DriveException.Http) {
                bridge.updateTransferState(comicKey, ComicCloudTransferState.Failed(e.reason ?: e.message))
                AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cloud_files_sync_failed", throwable = e)
                if (e.reason == "storageQuotaExceeded" || e.status == 403) break
            } catch (e: Exception) {
                bridge.updateTransferState(comicKey, ComicCloudTransferState.Failed(e.message))
                AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cloud_files_sync_failed", throwable = e)
            }
        }
        changed
    }

    /**
     * Permanently deletes every cloud-backed comic file in `ComicCloud` on the primary Drive
     * account and removes any cached local temp copies.
     */
    suspend fun purgeAllCloudFiles(): Boolean = cloudFilesSyncMutex.withLock {
        val bridge = cloudBackingBridge ?: return@withLock false
        val (_, accountDrive, rootFolderId) = primaryCloudAccount() ?: return@withLock false
        val cloudFolder = accountDrive.findComicCloudFolder(rootFolderId)
        val remoteFiles = if (cloudFolder != null) accountDrive.listComicCloudFiles(cloudFolder.id) else emptyList()
        var deletedAny = false
        for (file in remoteFiles) {
            val comicKey = file.appProperties[DRIVE_COMIC_KEY].orEmpty()
            val ext = file.appProperties[DRIVE_COMIC_EXT]
                ?.takeIf { it.isNotBlank() }
                ?: file.name.substringAfterLast('.', "cbz").lowercase()
            try {
                accountDrive.delete(file.id)
                if (comicKey.isNotBlank()) {
                    bridge.deleteLocalTempCopy(comicKey, ext)
                }
                deletedAny = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort purge per file
            }
        }
        bridge.updateAvailableCloudFiles(emptyMap())
        deletedAny
    }

    /**
     * Opens a Drive-staged comic volume seamlessly without requiring the local external disk:
     * - Reuses an already-downloaded temp copy when present.
     * - Streams `.cbz` / `.cbt` directly over Google Drive HTTP Range requests.
     * - Streams `.cbr` / `.cb7` / `.pdf` (or Range fallback) to a bounded temp cache file.
     */
    suspend fun openCloudComicSession(
        comicKey: String,
        fileName: String,
        format: ComicFormat,
        comicOpener: ComicBookOpener,
        storage: FileStorageManager,
        onDownloadProgress: (Float?) -> Unit = {},
    ): ComicBookSession? {
        val ref = cloudBackingBridge?.currentAvailableCloudFiles()?.get(comicKey) ?: return null
        val targetEmail = ref.accountEmail.lowercase()
        val matchingAuth = signedInDriveAccounts().firstOrNull { (email, _) -> email == targetEmail }?.second
            ?: signedInDriveAccounts().firstOrNull()?.second
            ?: return null
        val accountDrive = if (matchingAuth === auth) drive else drive.withAuth(matchingAuth)

        val tempName = comicCloudTempFileName(comicKey, ref.ext)
        if (runCatching { storage.tempFileExists(tempName) }.getOrDefault(false)) {
            val tempPath = "${storage.getTempStoragePath()}/$tempName"
            comicOpener.open(tempPath, fileName)?.let { return it }
        }

        if ((format == ComicFormat.CBZ || format == ComicFormat.CBT) && ref.byteSize > 0L) {
            val stream = runCatching { openDriveRangeSource(accountDrive, ref.fileId, ref.byteSize) }.getOrNull()
            if (stream != null) {
                val session = runCatching { comicOpener.openSource(stream, format, fileName) }.getOrNull()
                if (session != null) return session
                runCatching { stream.close() }
            }
        }

        onDownloadProgress(0.15f)
        return try {
            accountDrive.downloadTo(ref.fileId) { channel ->
                storage.saveTempFile(tempName, channel, ref.byteSize.takeIf { it > 0L })
            }
            onDownloadProgress(0.95f)
            val tempPath = "${storage.getTempStoragePath()}/$tempName"
            comicOpener.open(tempPath, fileName)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        } finally {
            onDownloadProgress(null)
        }
    }

    private fun readFullyFromSource(source: RandomAccessByteSource, offset: Long, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var filled = 0
        while (filled < length) {
            val n = source.readAt(offset + filled, buffer, filled, length - filled)
            if (n <= 0) throw IOException("Unexpected EOF while reading comic for Drive upload at ${offset + filled}")
            filled += n
        }
        return buffer
    }

    fun triggerCoverPackSyncNow() {
        triggerCoverPackSync()
    }

    @OptIn(ExperimentalAtomicApi::class)
    private fun triggerCoverPackSync() {
        val targetScope = scope ?: return
        coverSyncPending.store(true)
        if (!coverSyncRunning.compareAndSet(expectedValue = false, newValue = true)) {
            return
        }
        coverSyncJob = targetScope.launch(IoDispatcher) {
            var wasCancelled = false
            try {
                while (coverSyncPending.exchange(false)) {
                    try {
                        syncCoversNow()
                    } catch (cancelled: CancellationException) {
                        wasCancelled = true
                        throw cancelled
                    } catch (e: Exception) {
                        if (e !is DriveException.Offline && e !is DriveException.Unauthorized) {
                            AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cover_pack_sync_failed", throwable = e)
                        }
                        _coverSyncStatus.value = _coverSyncStatus.value.copy(
                            isRunning = false,
                            lastError = e.message ?: e::class.simpleName,
                        )
                    }
                }
            } finally {
                coverSyncRunning.store(false)
                if (!wasCancelled && coverSyncPending.load()) {
                    triggerCoverPackSync()
                }
            }
        }
    }

    /**
     * Synchronizes immutable sharded comic cover packs (`ComicCovers/pack-*.nccp`) across all
     * signed-in Google Drive accounts. Safe to invoke concurrently; serialized under [coverSyncMutex].
     */
    suspend fun syncCoversNow(): Boolean = coverSyncMutex.withLock {
        val bridge = coverBridge ?: return@withLock false
        if (!enableCoverSync) return@withLock false
        val signedInPairs = buildList<Pair<String, DriveAuth>> {
            val primary = auth.account.value as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
            if (primary != null) add(primary.email.lowercase() to auth)
            for (sec in auth.secondaryAccounts.value) {
                val signedIn = sec.account as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn ?: continue
                val secAuth = auth.authForSecondary(signedIn.email) ?: continue
                add(signedIn.email.lowercase() to secAuth)
            }
        }
        if (signedInPairs.isEmpty()) return@withLock false
        val driveDao = database.driveDao()
        var anyChanged = false
        _coverSyncStatus.value = _coverSyncStatus.value.copy(isRunning = true, lastError = null)
        try {
            for ((accountKey, accountAuth) in signedInPairs) {
                val rootFolderId = if (accountAuth === auth) {
                    driveDao.accountRoot("")?.rootFolderId?.takeIf { it.isNotBlank() }
                        ?: driveDao.accountRoot(accountKey)?.rootFolderId?.takeIf { it.isNotBlank() }
                } else {
                    driveDao.accountRoot(accountKey)?.rootFolderId?.takeIf { it.isNotBlank() }
                } ?: continue
                val accountDrive = if (accountAuth === auth) drive else drive.withAuth(accountAuth)
                try {
                    if (syncCoversForAccount(accountKey, accountDrive, rootFolderId, bridge)) {
                        anyChanged = true
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    if (e !is DriveException.Offline && e !is DriveException.Unauthorized) {
                        AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cover_pack_sync_failed", throwable = e)
                    }
                    _coverSyncStatus.value = _coverSyncStatus.value.copy(
                        lastError = e.message ?: e::class.simpleName,
                    )
                }
            }
        } finally {
            _coverSyncStatus.value = _coverSyncStatus.value.copy(isRunning = false)
        }
        anyChanged
    }

    private suspend fun syncCoversForAccount(
        accountKey: String,
        accountDrive: DriveClient,
        rootFolderId: String,
        bridge: ComicCoverSyncBridge,
    ): Boolean {
        val existingLocalKeys = bridge.existingLocalCoverKeys().toMutableSet()
        val localUploadKeys = bridge.listLocalCoverKeysPrioritized(existingLocalKeys)
        val knownLiveKeys = bridge.knownLiveCatalogCoverKeys()
        fun isWantedKey(key: String): Boolean = knownLiveKeys == null || key in knownLiveKeys
        var coversFolder = accountDrive.findComicCoversFolder(rootFolderId)
        if (coversFolder == null && localUploadKeys.isEmpty()) {
            return false
        }
        if (coversFolder == null) {
            coversFolder = accountDrive.findOrCreateComicCoversFolder(rootFolderId)
        }

        val manifestFiles = accountDrive.listComicCoverManifestFiles(coversFolder.id)
        var canonicalManifestFile = manifestFiles.firstOrNull()
        val remoteHash = canonicalManifestFile?.appProperties?.get(DRIVE_COMIC_COVER_MANIFEST_HASH)
        val uploadKeysFingerprint = fingerprintOrderedKeys(localUploadKeys)
        val knownLiveFingerprint = knownLiveKeys?.let(::fingerprintKeySet) ?: "null"
        if (manifestFiles.size == 1 && remoteHash != null) {
            val sig = "$remoteHash|$uploadKeysFingerprint|${fingerprintKeySet(existingLocalKeys)}|$knownLiveFingerprint"
            if (lastCleanCoverSignatureByAccount[accountKey] == sig) {
                return false
            }
        }

        var mergedPacks = emptyList<ComicCoverPackRefDto>()
        for (file in manifestFiles) {
            val raw = accountDrive.download(file.id)
            val decodedJson = decodeDeflateWire(raw) ?: continue
            val decoded = runCatching {
                comicSyncJson.decodeFromString<ComicCoverManifestPayload>(decodedJson)
            }.getOrNull() ?: continue
            mergedPacks = mergeComicCoverPacks(mergedPacks, decoded.packs)
        }

        var localChanged = false
        var hadError = false

        // 1. Download phase (priority packs first, skipping packs with zero wanted missing keys; depth-1 prefetch)
        val packsToDownload = mergedPacks.filter { pack ->
            pack.keys.any { it !in existingLocalKeys && isWantedKey(it) }
        }
        var downloadedPacksRemaining = packsToDownload.size
        fun countUniqueKeys(packs: List<ComicCoverPackRefDto>): Int {
            val set = HashSet<String>()
            for (p in packs) set.addAll(p.keys)
            return set.size
        }
        _coverSyncStatus.value = _coverSyncStatus.value.copy(
            isRunning = true,
            remotePackCount = mergedPacks.size,
            remoteCoverCount = countUniqueKeys(mergedPacks),
            localCoverCount = existingLocalKeys.size,
            pendingDownloadPacks = downloadedPacksRemaining,
            lastError = null,
        )
        if (packsToDownload.isNotEmpty()) {
            coroutineScope {
                suspend fun startDownload(pack: ComicCoverPackRefDto): Deferred<Result<ByteArray>> =
                    async(IoDispatcher) {
                        try {
                            Result.success(accountDrive.downloadBytes(pack.fileId))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }

                var nextPrefetch: Deferred<Result<ByteArray>>? = startDownload(packsToDownload[0])
                try {
                    for (idx in packsToDownload.indices) {
                        val currentDeferred = nextPrefetch ?: startDownload(packsToDownload[idx])
                        nextPrefetch = if (idx + 1 < packsToDownload.size) {
                            val upcoming = packsToDownload[idx + 1]
                            if (upcoming.keys.any { it !in existingLocalKeys && isWantedKey(it) }) {
                                startDownload(upcoming)
                            } else null
                        } else null

                        val bytes = try {
                            currentDeferred.await().getOrElse { err ->
                                hadError = true
                                _coverSyncStatus.value = _coverSyncStatus.value.copy(
                                    lastError = err.message ?: err::class.simpleName,
                                )
                                continue
                            }
                        } catch (cancelled: CancellationException) {
                            nextPrefetch?.cancel()
                            throw cancelled
                        }
                        val decoded = decodeComicCoverPack(bytes)
                        if (decoded.isEmpty()) {
                            if (bytes.isNotEmpty()) hadError = true
                            continue
                        }
                        val missing = LinkedHashMap<String, ByteArray>()
                        for ((k, v) in decoded) {
                            if (k !in existingLocalKeys && isWantedKey(k)) {
                                missing[k] = v
                            }
                        }
                        if (missing.isNotEmpty()) {
                            val saved = bridge.saveCloudCoversBatch(missing)
                            existingLocalKeys.addAll(missing.keys)
                            if (saved > 0) localChanged = true
                        }
                        downloadedPacksRemaining = (downloadedPacksRemaining - 1).coerceAtLeast(0)
                        _coverSyncStatus.value = _coverSyncStatus.value.copy(
                            localCoverCount = existingLocalKeys.size,
                            pendingDownloadPacks = downloadedPacksRemaining,
                        )
                    }
                } finally {
                    nextPrefetch?.cancel()
                }
            }
        }

        // 2. Crash-safe GC & Compaction + Upload phase
        val canGc = !hadError && knownLiveKeys != null && (localUploadKeys.isNotEmpty() || knownLiveKeys.isEmpty())
        val deadPacksToDrop = ArrayList<ComicCoverPackRefDto>()
        val mixedPacksToCompact = ArrayList<ComicCoverPackRefDto>()
        if (canGc) {
            val localUploadKeySet = localUploadKeys.toHashSet()
            for (pack in mergedPacks) {
                var liveCount = 0
                var allLiveLocal = true
                for (k in pack.keys) {
                    if (k in knownLiveKeys) {
                        liveCount++
                        if (k !in localUploadKeySet) {
                            allLiveLocal = false
                        }
                    }
                }
                val deadCount = pack.keys.size - liveCount
                when {
                    liveCount == 0 && pack.keys.isNotEmpty() -> deadPacksToDrop += pack
                    liveCount > 0 && deadCount > 0 && deadCount * 2 >= pack.keys.size && allLiveLocal ->
                        mixedPacksToCompact += pack
                }
            }
        }
        val deadPackIds = deadPacksToDrop.mapTo(HashSet()) { it.packId }
        val mixedPackIds = mixedPacksToCompact.mapTo(HashSet()) { it.packId }
        // Keep mixedPacksToCompact in mutablePacks until their surviving live keys are safely uploaded.
        val mutablePacks = mergedPacks.filterNot { it.packId in deadPackIds }.toMutableList()
        val survivingRemoteKeys = mutablePacks
            .asSequence()
            .filter { it.packId !in mixedPackIds }
            .flatMapTo(HashSet()) { it.keys }
        val rawToUpload = localUploadKeys.filter { it !in survivingRemoteKeys }
        val toUpload = if (rawToUpload.size > 1) {
            val stateDtos = runCatching { repository.exportPlainDtos() }.getOrDefault(emptyList())
            val priorityRank = HashMap<String, Int>(stateDtos.size)
            val orderedStates = stateDtos.sortedWith(
                compareByDescending<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto> {
                    !it.isRead && it.currentPage > 0
                }.thenByDescending { it.lastReadAt },
            )
            for ((idx, s) in orderedStates.withIndex()) {
                if (s.storedName !in priorityRank) priorityRank[s.storedName] = idx
            }
            if (priorityRank.isEmpty()) rawToUpload
            else rawToUpload.sortedBy { priorityRank[it] ?: Int.MAX_VALUE }
        } else {
            rawToUpload
        }
        var pendingUploadsRemaining = toUpload.size
        _coverSyncStatus.value = _coverSyncStatus.value.copy(
            remotePackCount = mutablePacks.size,
            remoteCoverCount = countUniqueKeys(mutablePacks),
            localCoverCount = existingLocalKeys.size,
            pendingUploadCount = pendingUploadsRemaining,
        )
        var currentManifestHash = remoteHash
        var manifestWritten = false

        suspend fun writeManifest(packs: List<ComicCoverPackRefDto>) {
            val manifestJson = comicSyncJson.encodeToString(
                ComicCoverManifestPayload.serializer(),
                ComicCoverManifestPayload(packs = packs),
            )
            val hash = sha256Hex(manifestJson)
            val wire = encodeDeflateWire(manifestJson)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_COMIC_COVER_MANIFEST,
                DRIVE_COMIC_COVER_MANIFEST_HASH to hash,
            )
            val existingManifest = canonicalManifestFile
            if (existingManifest == null) {
                canonicalManifestFile = accountDrive.createFile(
                    name = DRIVE_COMIC_COVER_MANIFEST_NAME,
                    parentId = coversFolder.id,
                    appProperties = props,
                    content = wire,
                    mimeType = "application/json",
                )
            } else {
                accountDrive.update(
                    fileId = existingManifest.id,
                    appProperties = props,
                    content = wire,
                    mimeType = "application/json",
                )
            }
            currentManifestHash = hash
            manifestWritten = true
        }

        if (toUpload.isNotEmpty()) {
            data class PreparedCoverPack(
                val packId: String,
                val packBytes: ByteArray,
                val keys: List<String>,
            )

            coroutineScope {
                val preparedChannel = Channel<PreparedCoverPack>(capacity = 1)
                val readSemaphore = Semaphore(4)

                val producer = launch(IoDispatcher) {
                    val batch = ArrayList<Pair<String, ByteArray>>()
                    var batchBytes = 0

                    suspend fun emitBatch() {
                        if (batch.isEmpty()) return
                        val packBytes = encodeComicCoverPack(batch)
                        if (packBytes.size <= 8) {
                            batch.clear()
                            batchBytes = 0
                            return
                        }
                        val packId = sha256(packBytes)
                            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
                            .take(16)
                        val keys = batch.map { it.first }.sorted()
                        batch.clear()
                        batchBytes = 0
                        preparedChannel.send(PreparedCoverPack(packId, packBytes, keys))
                    }

                    var emittedAnyPack = false
                    val firstPackCap = minOf(maxPackBytes, 2 * 1024 * 1024)
                    try {
                        val chunkSize = 32
                        var offset = 0
                        while (offset < toUpload.size) {
                            val end = minOf(offset + chunkSize, toUpload.size)
                            val chunkDeferreds = ArrayList<Deferred<Pair<String, ByteArray?>>>(end - offset)
                            for (i in offset until end) {
                                val key = toUpload[i]
                                chunkDeferreds += async(IoDispatcher) {
                                    readSemaphore.withPermit {
                                        key to bridge.readCoverBytesForCloudPack(key)
                                    }
                                }
                            }
                            for (deferred in chunkDeferreds) {
                                val (key, coverBytes) = deferred.await()
                                if (coverBytes == null || coverBytes.isEmpty()) continue
                                val activeCap = if (mutablePacks.isEmpty() && !emittedAnyPack) firstPackCap else maxPackBytes
                                if (batch.isNotEmpty() && batchBytes + coverBytes.size > activeCap) {
                                    emitBatch()
                                    emittedAnyPack = true
                                }
                                batch += key to coverBytes
                                batchBytes += coverBytes.size + key.length + 6
                                if (batchBytes >= activeCap) {
                                    emitBatch()
                                    emittedAnyPack = true
                                }
                            }
                            offset = end
                        }
                        emitBatch()
                        preparedChannel.close()
                    } catch (t: Throwable) {
                        preparedChannel.close(t)
                        throw t
                    }
                }

                try {
                    for (pack in preparedChannel) {
                        val uploaded = accountDrive.uploadFile(
                            name = "pack-${pack.packId}.nccp",
                            parentId = coversFolder.id,
                            appProperties = mapOf(
                                DRIVE_KIND to DRIVE_KIND_COMIC_COVER_PACK,
                                DRIVE_COMIC_COVER_PACK_ID to pack.packId,
                            ),
                            bytes = pack.packBytes,
                            mimeType = SEALED_MIME_TYPE,
                        )
                        mutablePacks += ComicCoverPackRefDto(
                            packId = pack.packId,
                            fileId = uploaded.id,
                            byteSize = pack.packBytes.size.toLong(),
                            keys = pack.keys,
                        )
                        writeManifest(mutablePacks)
                        pendingUploadsRemaining = (pendingUploadsRemaining - pack.keys.size).coerceAtLeast(0)
                        _coverSyncStatus.value = _coverSyncStatus.value.copy(
                            remotePackCount = mutablePacks.size,
                            remoteCoverCount = countUniqueKeys(mutablePacks),
                            pendingUploadCount = pendingUploadsRemaining,
                        )
                    }
                    producer.join()
                } catch (t: Throwable) {
                    preparedChannel.cancel()
                    producer.cancel()
                    throw t
                }
            }
        }

        // Remove compacted mixed packs only after every surviving live key is present in fresh packs.
        val compactedPackIds = HashSet<String>()
        if (mixedPacksToCompact.isNotEmpty() && knownLiveKeys != null) {
            val freshKeys = mutablePacks
                .asSequence()
                .filter { it.packId !in mixedPackIds }
                .flatMapTo(HashSet()) { it.keys }
            for (mp in mixedPacksToCompact) {
                if (mp.keys.all { it !in knownLiveKeys || it in freshKeys }) {
                    compactedPackIds += mp.packId
                }
            }
        }
        if (compactedPackIds.isNotEmpty()) {
            mutablePacks.removeAll { it.packId in compactedPackIds }
        }
        if (compactedPackIds.isNotEmpty() || (!manifestWritten && (deadPacksToDrop.isNotEmpty() || manifestFiles.size > 1))) {
            val existingManifest = canonicalManifestFile
            if (existingManifest != null) {
                writeManifest(mutablePacks)
            }
        }

        // Best-effort trash of unreferenced dead/compacted packs and duplicate manifests AFTER manifest write.
        if (manifestWritten && !hadError) {
            val survivingFileIds = mutablePacks.mapTo(HashSet()) { it.fileId }
            for (pack in deadPacksToDrop) {
                if (pack.fileId !in survivingFileIds) {
                    runCatching { accountDrive.trash(pack.fileId) }
                }
            }
            for (pack in mixedPacksToCompact) {
                if (pack.packId in compactedPackIds && pack.fileId !in survivingFileIds) {
                    runCatching { accountDrive.trash(pack.fileId) }
                }
            }
            if (manifestFiles.size > 1) {
                for (dup in manifestFiles.drop(1)) {
                    runCatching { accountDrive.trash(dup.id) }
                }
            }
        }

        if (!hadError && currentManifestHash != null) {
            lastCleanCoverSignatureByAccount[accountKey] =
                "$currentManifestHash|$uploadKeysFingerprint|${fingerprintKeySet(existingLocalKeys)}|$knownLiveFingerprint"
        }
        _coverSyncStatus.value = _coverSyncStatus.value.copy(
            remotePackCount = mutablePacks.size,
            remoteCoverCount = countUniqueKeys(mutablePacks),
            localCoverCount = existingLocalKeys.size,
            pendingUploadCount = if (!hadError) 0 else pendingUploadsRemaining,
            pendingDownloadPacks = if (!hadError) 0 else downloadedPacksRemaining,
        )
        return localChanged
    }

    private fun fnv1a64(value: String): Long {
        var hash = -3750763034362895579L
        for (i in value.indices) {
            hash = (hash xor value[i].code.toLong()) * 1099511628211L
        }
        return hash
    }

    private fun fingerprintOrderedKeys(keys: List<String>): String {
        var hash = -3750763034362895579L
        for (key in keys) {
            hash = (hash xor key.length.toLong()) * 1099511628211L
            for (i in key.indices) {
                hash = (hash xor key[i].code.toLong()) * 1099511628211L
            }
            hash = (hash xor 0xffL) * 1099511628211L
        }
        return "${keys.size}:${hash.toULong().toString(16)}"
    }

    private fun fingerprintKeySet(keys: Set<String>): String {
        var xorAcc = 0L
        var sumAcc = 0L
        for (key in keys) {
            val h = fnv1a64(key)
            xorAcc = xorAcc xor h
            sumAcc += h
        }
        return "${keys.size}:${xorAcc.toULong().toString(16)}:${sumAcc.toULong().toString(16)}"
    }

    private suspend fun syncCatalogForAccount(
        accountDrive: DriveClient,
        rootFolderId: String,
        bridge: ComicCatalogSyncBridge,
    ): Boolean {
        val localSources = bridge.exportLocalCatalogSources()
        val remoteFiles = accountDrive.listComicCatalogFiles(rootFolderId)
        val canonicalFile = remoteFiles.firstOrNull()
        val canonicalRemoteHash = canonicalFile?.appProperties?.get(DRIVE_COMICS_CATALOG_HASH)

        // Steady-state fast path: skip downloading/uploading when the remote hash already matches.
        val localHash = bridge.currentSyncedCatalogHash()
        if (remoteFiles.size == 1 && canonicalFile != null && localHash != null && canonicalRemoteHash == localHash) {
            return false
        }

        var remoteSources = emptyList<CloudComicSourceCatalogDto>()
        for (file in remoteFiles) {
            val raw = accountDrive.download(file.id)
            val decodedJson = decodeDeflateWire(raw) ?: continue
            val decoded = runCatching {
                comicSyncJson.decodeFromString<CloudComicCatalogPayload>(decodedJson)
            }.getOrNull() ?: continue
            remoteSources = mergeCloudComicCatalogSources(remoteSources, decoded.sources)
        }

        if (localSources.isEmpty() && remoteSources.isEmpty()) {
            return false
        }

        val merged = mergeCloudComicCatalogSources(localSources, remoteSources)
        val canonicalJson = comicSyncJson.encodeToString(
            CloudComicCatalogPayload.serializer(),
            CloudComicCatalogPayload(sources = merged),
        )
        val mergedHash = sha256Hex(canonicalJson)
        val localChanged = bridge.applyMergedCloudCatalog(merged, mergedHash)

        if (canonicalFile == null || mergedHash != canonicalRemoteHash) {
            val wire = encodeDeflateWire(canonicalJson)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_COMICS_CATALOG,
                DRIVE_COMICS_CATALOG_HASH to mergedHash,
            )
            if (canonicalFile == null) {
                accountDrive.createFile(
                    name = DRIVE_COMICS_CATALOG_FILE_NAME,
                    parentId = rootFolderId,
                    appProperties = props,
                    content = wire,
                    mimeType = "application/json",
                )
            } else {
                accountDrive.update(
                    fileId = canonicalFile.id,
                    appProperties = props,
                    content = wire,
                    mimeType = "application/json",
                )
            }
        }
        return localChanged
    }
}
