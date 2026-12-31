package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.common.platformIsWeb
import com.melanoxy.noteelus.core.crypto.sha256
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_MANIFEST_HASH
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_MANIFEST_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_PACK_ID
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_CATALOG_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_CATALOG_HASH
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_MANIFEST
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS_CATALOG
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.SEALED_MIME_TYPE
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.decodeDeflateWire
import com.melanoxy.noteelus.core.platform.encodeDeflateWire
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStatesPayload
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicContinueIgnoreDtos
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicReadingOrderDtos
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicStateDtos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
    private val coverBridge: ComicCoverSyncBridge? = null,
    private val scope: CoroutineScope? = null,
    private val debounceMillis: Long = 2_500L,
    private val maxPackBytes: Int = 10 * 1024 * 1024,
    private val enableCoverSync: Boolean = !platformIsWeb(),
) {
    private val mutex = Mutex()
    private val coverSyncMutex = Mutex()
    private var scheduledJob: Job? = null
    private var coverSyncJob: Job? = null
    @OptIn(ExperimentalAtomicApi::class)
    private val coverSyncRunning = AtomicBoolean(false)
    @OptIn(ExperimentalAtomicApi::class)
    private val coverSyncPending = AtomicBoolean(false)
    private val lastCleanCoverSignatureByAccount = HashMap<String, String>()

    /**
     * Schedules a debounced Drive sync when a coroutine [scope] is attached, coalescing burst
     * writes (e.g. rapid page turns or batch metadata enrichment) into a single upload.
     */
    fun scheduleSync() {
        val targetScope = scope ?: return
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

    suspend fun syncAllAccounts(): ComicDriveSyncOutcome = mutex.withLock {
        val signedInPairs = buildList<Pair<String, DriveAuth>> {
            val primary = auth.account.value as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
            if (primary != null) add(primary.email.lowercase() to auth)
            for (sec in auth.secondaryAccounts.value) {
                val signedIn = sec.account as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn ?: continue
                val secAuth = auth.authForSecondary(signedIn.email) ?: continue
                add(signedIn.email.lowercase() to secAuth)
            }
        }
        if (signedInPairs.isEmpty()) return@withLock ComicDriveSyncOutcome()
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
                val localIgnored = continueIgnoreBridge?.exportLocalContinueIgnored().orEmpty()
                val localReadingOrders = readingOrderBridge?.exportLocalReadingOrders().orEmpty()
                val remoteFiles = accountDrive.listComicStateFiles(rootFolderId)
                val canonicalFile = remoteFiles.firstOrNull()
                var remoteItems = emptyList<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto>()
                var canonicalItems = emptyList<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto>()
                var remoteIgnored = emptyList<ComicContinueIgnoreDto>()
                var canonicalIgnored = emptyList<ComicContinueIgnoreDto>()
                var remoteReadingOrders = emptyList<ComicReadingOrderDto>()
                var canonicalReadingOrders = emptyList<ComicReadingOrderDto>()

                for ((index, file) in remoteFiles.withIndex()) {
                    val raw = accountDrive.download(file.id)
                    val decoded = runCatching { comicSyncJson.decodeFromString<ComicStatesPayload>(raw) }.getOrNull() ?: continue
                    if (index == 0) {
                        canonicalItems = decoded.items.sortedBy { it.storedName }
                        canonicalIgnored = decoded.continueIgnored.sortedBy { it.key }
                        canonicalReadingOrders = decoded.readingOrders.sortedBy { it.id }
                    }
                    remoteItems = mergeComicStateDtos(remoteItems, decoded.items)
                    remoteIgnored = mergeComicContinueIgnoreDtos(remoteIgnored, decoded.continueIgnored)
                    remoteReadingOrders = mergeComicReadingOrderDtos(remoteReadingOrders, decoded.readingOrders)
                }

                if (localItems.isNotEmpty() || remoteItems.isNotEmpty() ||
                    localIgnored.isNotEmpty() || remoteIgnored.isNotEmpty() ||
                    localReadingOrders.isNotEmpty() || remoteReadingOrders.isNotEmpty()
                ) {
                    val merged = mergeComicStateDtos(localItems, remoteItems)
                    if (merged != localItems) {
                        if (repository.mergeRemoteDtos(merged)) {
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

                    val needsUpload = canonicalFile == null ||
                        merged != canonicalItems ||
                        mergedIgnored != canonicalIgnored ||
                        mergedReadingOrders != canonicalReadingOrders
                    if (needsUpload) {
                        val encoded = comicSyncJson.encodeToString(
                            ComicStatesPayload.serializer(),
                            ComicStatesPayload(
                                items = merged,
                                continueIgnored = mergedIgnored,
                                readingOrders = mergedReadingOrders,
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

            if (catalogBridge != null) {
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
        if (coverBridge != null && enableCoverSync && scope != null) {
            triggerCoverPackSync()
        }
        ComicDriveSyncOutcome(syncedAccounts = synced, localChanged = anyLocalChanged)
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
                        if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                            AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cover_pack_sync_failed", throwable = e)
                        }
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
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cover_pack_sync_failed", throwable = e)
                }
            }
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
                            currentDeferred.await().getOrElse {
                                hadError = true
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
        val toUpload = localUploadKeys.filter { it !in survivingRemoteKeys }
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
                                if (batch.isNotEmpty() && batchBytes + coverBytes.size > maxPackBytes) {
                                    emitBatch()
                                }
                                batch += key to coverBytes
                                batchBytes += coverBytes.size + key.length + 6
                                if (batchBytes >= maxPackBytes) {
                                    emitBatch()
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
