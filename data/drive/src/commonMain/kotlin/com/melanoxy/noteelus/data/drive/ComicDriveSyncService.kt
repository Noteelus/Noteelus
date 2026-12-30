package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_CATALOG_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_CATALOG_HASH
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS_CATALOG
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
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
    private val scope: CoroutineScope? = null,
    private val debounceMillis: Long = 2_500L,
) {
    private val mutex = Mutex()
    private var scheduledJob: Job? = null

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
        ComicDriveSyncOutcome(syncedAccounts = synced, localChanged = anyLocalChanged)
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
