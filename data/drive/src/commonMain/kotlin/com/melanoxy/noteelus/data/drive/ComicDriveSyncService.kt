package com.melanoxy.noteelus.data.drive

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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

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
    private var coverSyncPending: Boolean = false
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

    private fun triggerCoverPackSync() {
        val targetScope = scope ?: return
        if (coverSyncJob?.isActive == true) {
            coverSyncPending = true
            return
        }
        coverSyncPending = false
        coverSyncJob = targetScope.launch {
            do {
                coverSyncPending = false
                try {
                    syncCoversNow()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                        AppDiagnostics.recordError(tag = "ComicDriveSync", event = "cover_pack_sync_failed", throwable = e)
                    }
                }
            } while (coverSyncPending)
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
        val localUploadKeys = bridge.listLocalCoverKeysPrioritized()
        val existingLocalKeys = bridge.existingLocalCoverKeys().toMutableSet()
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
        if (manifestFiles.size == 1 && remoteHash != null) {
            val sig = "$remoteHash|${localUploadKeys.size}|${existingLocalKeys.size}"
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
        val remoteKeys = mergedPacks.flatMapTo(HashSet()) { it.keys }

        // 1. Download phase (priority packs first, skipping packs with zero missing keys)
        for (pack in mergedPacks) {
            val neededKeys = pack.keys.filter { it !in existingLocalKeys }
            if (neededKeys.isEmpty()) continue
            val bytes = try {
                accountDrive.downloadBytes(pack.fileId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                hadError = true
                continue
            }
            val decoded = decodeComicCoverPack(bytes)
            if (decoded.isEmpty()) continue
            val missing = LinkedHashMap<String, ByteArray>()
            for ((k, v) in decoded) {
                if (k !in existingLocalKeys) {
                    missing[k] = v
                }
            }
            if (missing.isNotEmpty()) {
                val saved = bridge.saveCloudCoversBatch(missing)
                existingLocalKeys.addAll(missing.keys)
                if (saved > 0) localChanged = true
            }
        }

        // 2. Upload phase (append-only incremental packs, checkpointing manifest.json after each pack)
        val toUpload = localUploadKeys.filter { it !in remoteKeys }
        val mutablePacks = mergedPacks.toMutableList()
        var currentManifestHash = remoteHash
        if (toUpload.isNotEmpty()) {
            val batch = ArrayList<Pair<String, ByteArray>>()
            var batchBytes = 0

            suspend fun flushBatch() {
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
                val uploaded = accountDrive.uploadFile(
                    name = "pack-$packId.nccp",
                    parentId = coversFolder.id,
                    appProperties = mapOf(
                        DRIVE_KIND to DRIVE_KIND_COMIC_COVER_PACK,
                        DRIVE_COMIC_COVER_PACK_ID to packId,
                    ),
                    bytes = packBytes,
                    mimeType = SEALED_MIME_TYPE,
                )
                val keys = batch.map { it.first }.sorted()
                mutablePacks += ComicCoverPackRefDto(
                    packId = packId,
                    fileId = uploaded.id,
                    byteSize = packBytes.size.toLong(),
                    keys = keys,
                )
                remoteKeys.addAll(keys)
                val manifestJson = comicSyncJson.encodeToString(
                    ComicCoverManifestPayload.serializer(),
                    ComicCoverManifestPayload(packs = mutablePacks),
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
                batch.clear()
                batchBytes = 0
            }

            for (key in toUpload) {
                val coverBytes = bridge.readCoverBytesForCloudPack(key) ?: continue
                if (coverBytes.isEmpty()) continue
                if (batch.isNotEmpty() && batchBytes + coverBytes.size > maxPackBytes) {
                    flushBatch()
                }
                batch += key to coverBytes
                batchBytes += coverBytes.size + key.length + 6
                if (batchBytes >= maxPackBytes) {
                    flushBatch()
                }
            }
            flushBatch()
        } else if (manifestFiles.size > 1 && mutablePacks.isNotEmpty()) {
            val manifestJson = comicSyncJson.encodeToString(
                ComicCoverManifestPayload.serializer(),
                ComicCoverManifestPayload(packs = mutablePacks),
            )
            val hash = sha256Hex(manifestJson)
            val wire = encodeDeflateWire(manifestJson)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_COMIC_COVER_MANIFEST,
                DRIVE_COMIC_COVER_MANIFEST_HASH to hash,
            )
            val existingManifest = canonicalManifestFile
            if (existingManifest != null) {
                accountDrive.update(
                    fileId = existingManifest.id,
                    appProperties = props,
                    content = wire,
                    mimeType = "application/json",
                )
                currentManifestHash = hash
            }
        }

        if (!hadError && currentManifestHash != null) {
            lastCleanCoverSignatureByAccount[accountKey] =
                "$currentManifestHash|${localUploadKeys.size}|${existingLocalKeys.size}"
        }
        return localChanged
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
