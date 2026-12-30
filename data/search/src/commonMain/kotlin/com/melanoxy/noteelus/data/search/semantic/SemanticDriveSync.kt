package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.drive.DRIVE_COMIC_SEMANTIC_INDEX_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_SEMANTIC_INDEX
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_SEMANTIC_INDEX
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEMANTIC_INDEX
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_SEMANTIC_INDEX_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_SEMANTIC_INDEX_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_COMIC_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.database.entities.space.syncUuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.time.Clock

private const val SEMANTIC_SNAPSHOT_SCHEMA_VERSION = 1
private const val SEMANTIC_TOMBSTONE_RETENTION_MILLIS = 90L * 24 * 60 * 60 * 1000L

@Serializable
data class SemanticIndexEntryDto(
    val itemKey: String,
    val ownerKind: String,
    val ownerUuid: String,
    val modality: String,
    val modelId: String,
    val modelVersion: String,
    val dims: Int,
    val contentHash: String,
    val vectorB64: String? = null,
    val snippet: String? = null,
    val lineNumber: Int? = null,
    val sealedB64: String? = null,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class SemanticIndexSnapshotV1(
    val schemaVersion: Int = SEMANTIC_SNAPSHOT_SCHEMA_VERSION,
    val scopeUuid: String,
    val isSealed: Boolean = false,
    val modelId: String = SEMANTIC_MODEL_ID,
    val modelVersion: String = "",
    val dims: Int = SEMANTIC_DEFAULT_DIMS,
    val entries: List<SemanticIndexEntryDto> = emptyList(),
)

private val semanticSyncJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Syncs semantic search index snapshots over Google Drive:
 * - Plain per-Space index (`semantic-index.nidx`)
 * - Sealed per-encrypted-container index (`sealed-semantic-index.nidx`, ciphertext-only, never Keychain)
 *
 * Desktop pushes and pulls when enabled; Android/iOS pulls read-only when `showSimilarNotes` is on.
 */
class SemanticDriveSyncService(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val scope: CoroutineScope,
    private val settingsStore: SemanticSettingsStore,
    private val canWriteIndex: Boolean,
    private val clock: Clock = Clock.System,
    private val isHeld: () -> Boolean = { false },
    private val debounceMillis: Long = 3_000L,
) {
    private val vectorDao = database.semanticVectorDao()
    private val driveDao = database.driveDao()
    private val sealedDao = database.sealedDao()
    private val spaceDao = database.spaceDao()
    private val syncMutex = Mutex()
    private var scheduledJob: Job? = null

    fun scheduleSync() {
        if (!canWriteIndex) return
        val cfg = settingsStore.current
        if (!cfg.enabled || !cfg.driveSyncEnabled) return
        scheduledJob?.cancel()
        scheduledJob = scope.launch {
            delay(debounceMillis)
            try {
                syncAllAccounts()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(
                        tag = "search",
                        event = "semantic_drive_sync_unexpected",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                }
            }
        }
    }

    suspend fun syncAllAccounts() = syncMutex.withLock {
        if (isHeld()) return@withLock
        val cfg = settingsStore.current
        val shouldSync = if (canWriteIndex) {
            cfg.enabled && cfg.driveSyncEnabled
        } else {
            cfg.driveSyncEnabled
        }
        if (!shouldSync) return@withLock

        val spaces = spaceDao.liveSpaces().filterNot {
            it.isLanSpace || it.driveAccountEmail == SHARED_WITH_ME_ACCOUNT_SENTINEL
        }

        val primaryAccount = auth.account.value
        val primaryEmail = (primaryAccount as? DriveAccount.SignedIn)?.email

        val cutoff = clock.now().toEpochMilliseconds() - SEMANTIC_TOMBSTONE_RETENTION_MILLIS
        vectorDao.purgeTombstonesOlderThan(cutoff)

        val encryptedContainersBySpaceId = sealedDao.encryptedContainers()
            .filterNot { it.isKeychain || it.deletedAt != null }
            .groupBy { it.spaceId }

        for (space in spaces) {
            val targetEmail = space.driveAccountEmail?.takeIf { it.isNotBlank() }
            val (accountKey, accountAuth) = if (targetEmail == null || (primaryEmail != null && targetEmail.equals(primaryEmail, ignoreCase = true))) {
                if (primaryAccount !is DriveAccount.SignedIn) continue
                "" to auth
            } else {
                val secAuth = auth.authForSecondary(targetEmail) ?: continue
                if (secAuth.account.value !is DriveAccount.SignedIn) continue
                targetEmail.lowercase() to secAuth
            }
            val accountDrive = if (accountKey.isEmpty()) drive else drive.withAuth(accountAuth)
            syncPlainSpace(space, accountKey, accountDrive)

            val encContainers = encryptedContainersBySpaceId[space.id].orEmpty()
            for (container in encContainers) {
                if (container.isKeychain) continue
                syncSealedContainer(container.uuid, accountKey, accountDrive)
            }
        }

        if (primaryAccount is DriveAccount.SignedIn && primaryEmail != null) {
            val rootFolderId = driveDao.accountRoot("")?.rootFolderId?.takeIf { it.isNotBlank() }
                ?: driveDao.accountRoot(primaryEmail.lowercase())?.rootFolderId?.takeIf { it.isNotBlank() }
            if (rootFolderId != null) {
                syncComicSemanticIndex(rootFolderId, drive)
            }
        }
    }

    private suspend fun syncComicSemanticIndex(
        rootFolderId: String,
        accountDrive: DriveClient,
    ) {
        val localRows = vectorDao.getAllPlainForSpaceIncludingDeleted(SEMANTIC_COMIC_SPACE_UUID)
        val localDtos = localRows.map { it.toDto(isSealed = false) }
        val localModelVersion = localRows.firstOrNull { it.deletedAt == null }?.modelVersion
            ?: settingsStore.current.installedVersion.orEmpty()

        val remoteFile: DriveFile? = accountDrive.listComicSemanticIndexFiles(rootFolderId).firstOrNull()
        val remoteSnapshot: SemanticIndexSnapshotV1? = remoteFile?.let { file ->
            val raw = runCatching { accountDrive.download(file.id) }.getOrNull() ?: return@let null
            val json = decodeSemanticSnapshotWire(raw) ?: return@let null
            runCatching { semanticSyncJson.decodeFromString<SemanticIndexSnapshotV1>(json) }.getOrNull()
        }

        if (remoteSnapshot == null && localDtos.isEmpty()) return

        val mergedDtos = mergeSnapshotEntries(
            local = localDtos,
            remote = remoteSnapshot?.entries.orEmpty(),
            preferredModelVersion = pickModelVersion(
                localModelVersion,
                remoteSnapshot?.modelVersion.orEmpty(),
                localDtos,
                remoteSnapshot?.entries.orEmpty(),
            ),
        )

        if (mergedDtos != localDtos) {
            val entities = mergedDtos.mapNotNull { dto ->
                dto.toEntity(spaceUuid = SEMANTIC_COMIC_SPACE_UUID, containerUuid = null)
            }
            if (entities.isNotEmpty()) {
                vectorDao.upsertAll(entities)
            }
        }

        if (!canWriteIndex) return

        val outSnapshot = SemanticIndexSnapshotV1(
            schemaVersion = SEMANTIC_SNAPSHOT_SCHEMA_VERSION,
            scopeUuid = SEMANTIC_COMIC_SPACE_UUID,
            isSealed = false,
            modelId = SEMANTIC_MODEL_ID,
            modelVersion = mergedDtos.firstOrNull { it.deletedAt == null }?.modelVersion ?: localModelVersion,
            dims = SEMANTIC_DEFAULT_DIMS,
            entries = mergedDtos,
        )
        if (remoteFile == null || outSnapshot.entries != remoteSnapshot?.entries) {
            val encodedJson = semanticSyncJson.encodeToString(SemanticIndexSnapshotV1.serializer(), outSnapshot)
            val encoded = encodeSemanticSnapshotWire(encodedJson)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_COMIC_SEMANTIC_INDEX,
                DRIVE_UUID to SEMANTIC_COMIC_SPACE_UUID,
            )
            if (remoteFile == null) {
                accountDrive.createFile(
                    name = DRIVE_COMIC_SEMANTIC_INDEX_FILE_NAME,
                    parentId = rootFolderId,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            } else {
                accountDrive.update(
                    fileId = remoteFile.id,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            }
        }
    }

    private suspend fun syncPlainSpace(
        space: SpaceEntity,
        accountKey: String,
        accountDrive: DriveClient,
    ) {
        val spaceSync = driveDao.spaceSyncRows(accountKey).firstOrNull { it.uuid == space.syncUuid } ?: return
        val spaceFolderId = spaceSync.fileId.takeIf { it.isNotBlank() } ?: return

        val localRows = vectorDao.getAllPlainForSpaceIncludingDeleted(space.uuid)
        val localDtos = localRows.map { it.toDto(isSealed = false) }
        val localModelVersion = localRows.firstOrNull { it.deletedAt == null }?.modelVersion
            ?: settingsStore.current.installedVersion.orEmpty()

        val remoteFile: DriveFile? = accountDrive.listSemanticIndexFiles(spaceFolderId).firstOrNull()
        val remoteSnapshot: SemanticIndexSnapshotV1? = remoteFile?.let { file ->
            val raw = runCatching { accountDrive.download(file.id) }.getOrNull() ?: return@let null
            val json = decodeSemanticSnapshotWire(raw) ?: return@let null
            runCatching { semanticSyncJson.decodeFromString<SemanticIndexSnapshotV1>(json) }.getOrNull()
        }

        if (remoteSnapshot == null && localDtos.isEmpty()) return

        val mergedDtos = mergeSnapshotEntries(
            local = localDtos,
            remote = remoteSnapshot?.entries.orEmpty(),
            preferredModelVersion = pickModelVersion(localModelVersion, remoteSnapshot?.modelVersion.orEmpty(), localDtos, remoteSnapshot?.entries.orEmpty()),
        )

        if (mergedDtos != localDtos) {
            val entities = mergedDtos.mapNotNull { dto ->
                dto.toEntity(spaceUuid = space.uuid, containerUuid = null)
            }
            if (entities.isNotEmpty()) {
                vectorDao.upsertAll(entities)
            }
        }

        if (!canWriteIndex) return

        val outSnapshot = SemanticIndexSnapshotV1(
            schemaVersion = SEMANTIC_SNAPSHOT_SCHEMA_VERSION,
            scopeUuid = space.syncUuid,
            isSealed = false,
            modelId = SEMANTIC_MODEL_ID,
            modelVersion = mergedDtos.firstOrNull { it.deletedAt == null }?.modelVersion ?: localModelVersion,
            dims = SEMANTIC_DEFAULT_DIMS,
            entries = mergedDtos,
        )
        if (remoteFile == null || outSnapshot.entries != remoteSnapshot?.entries) {
            val encodedJson = semanticSyncJson.encodeToString(SemanticIndexSnapshotV1.serializer(), outSnapshot)
            val encoded = encodeSemanticSnapshotWire(encodedJson)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_SEMANTIC_INDEX,
                DRIVE_UUID to space.syncUuid,
            )
            if (remoteFile == null) {
                accountDrive.createFile(
                    name = DRIVE_SEMANTIC_INDEX_FILE_NAME,
                    parentId = spaceFolderId,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            } else {
                accountDrive.update(
                    fileId = remoteFile.id,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            }
        }
    }

    private suspend fun syncSealedContainer(
        containerUuid: String,
        accountKey: String,
        accountDrive: DriveClient,
    ) {
        val sealedSyncRow = sealedDao.sealedSyncRow(SEALED_CONTAINER, containerUuid, accountKey) ?: return
        val containerFolderId = sealedSyncRow.fileId?.takeIf { it.isNotBlank() } ?: return

        val localRows = vectorDao.getAllForContainerIncludingDeleted(containerUuid)
        val localDtos = localRows.map { it.toDto(isSealed = true) }
        val localModelVersion = localRows.firstOrNull { it.deletedAt == null }?.modelVersion
            ?: settingsStore.current.installedVersion.orEmpty()

        val remoteFile: DriveFile? = accountDrive.listSealedSemanticIndexFiles(containerFolderId).firstOrNull()
        val remoteSnapshot: SemanticIndexSnapshotV1? = remoteFile?.let { file ->
            val raw = runCatching { accountDrive.download(file.id) }.getOrNull() ?: return@let null
            val json = decodeSemanticSnapshotWire(raw) ?: return@let null
            runCatching { semanticSyncJson.decodeFromString<SemanticIndexSnapshotV1>(json) }.getOrNull()
        }

        if (remoteSnapshot == null && localDtos.isEmpty()) return

        val mergedDtos = mergeSnapshotEntries(
            local = localDtos,
            remote = remoteSnapshot?.entries.orEmpty(),
            preferredModelVersion = pickModelVersion(localModelVersion, remoteSnapshot?.modelVersion.orEmpty(), localDtos, remoteSnapshot?.entries.orEmpty()),
        )

        if (mergedDtos != localDtos) {
            val entities = mergedDtos.mapNotNull { dto ->
                dto.toEntity(spaceUuid = null, containerUuid = containerUuid)
            }
            if (entities.isNotEmpty()) {
                vectorDao.upsertAll(entities)
            }
        }

        if (!canWriteIndex) return

        val outSnapshot = SemanticIndexSnapshotV1(
            schemaVersion = SEMANTIC_SNAPSHOT_SCHEMA_VERSION,
            scopeUuid = containerUuid,
            isSealed = true,
            modelId = SEMANTIC_MODEL_ID,
            modelVersion = mergedDtos.firstOrNull { it.deletedAt == null }?.modelVersion ?: localModelVersion,
            dims = SEMANTIC_DEFAULT_DIMS,
            entries = mergedDtos,
        )
        if (remoteFile == null || outSnapshot.entries != remoteSnapshot?.entries) {
            val encodedJson = semanticSyncJson.encodeToString(SemanticIndexSnapshotV1.serializer(), outSnapshot)
            val encoded = encodeSemanticSnapshotWire(encodedJson)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_SEALED_SEMANTIC_INDEX,
                DRIVE_UUID to containerUuid,
            )
            if (remoteFile == null) {
                accountDrive.createFile(
                    name = DRIVE_SEALED_SEMANTIC_INDEX_FILE_NAME,
                    parentId = containerFolderId,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            } else {
                accountDrive.update(
                    fileId = remoteFile.id,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            }
        }
    }

    private fun pickModelVersion(
        localVersion: String,
        remoteVersion: String,
        local: List<SemanticIndexEntryDto>,
        remote: List<SemanticIndexEntryDto>,
    ): String {
        val newestEntry = (local + remote).filter { it.deletedAt == null }.maxByOrNull { it.updatedAt }
        return newestEntry?.modelVersion?.takeIf { it.isNotBlank() }
            ?: localVersion.takeIf { it.isNotBlank() }
            ?: remoteVersion
    }

    private fun mergeSnapshotEntries(
        local: List<SemanticIndexEntryDto>,
        remote: List<SemanticIndexEntryDto>,
        preferredModelVersion: String,
    ): List<SemanticIndexEntryDto> {
        val merged = LinkedHashMap<String, SemanticIndexEntryDto>()
        for (item in local) merged[item.itemKey] = item
        for (item in remote) {
            val cur = merged[item.itemKey]
            if (cur == null || item.updatedAt > cur.updatedAt) {
                merged[item.itemKey] = item
            }
        }
        return merged.values
            .filter { preferredModelVersion.isBlank() || it.deletedAt != null || it.modelVersion == preferredModelVersion }
            .sortedBy { it.itemKey }
    }

    private fun SemanticVectorEntity.toDto(isSealed: Boolean): SemanticIndexEntryDto = SemanticIndexEntryDto(
        itemKey = itemKey,
        ownerKind = ownerKind,
        ownerUuid = ownerUuid,
        modality = if (isSealed) SEMANTIC_MODALITY_SEALED else modality,
        modelId = modelId,
        modelVersion = modelVersion,
        dims = dims,
        contentHash = contentHash,
        vectorB64 = if (isSealed) null else vectorBytes?.let { Base64.encode(it) },
        snippet = if (isSealed) null else snippet,
        lineNumber = if (isSealed) null else lineNumber,
        sealedB64 = if (isSealed) sealedPayload?.let { Base64.encode(it) } else null,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

    private fun SemanticIndexEntryDto.toEntity(
        spaceUuid: String?,
        containerUuid: String?,
    ): SemanticVectorEntity? {
        if (containerUuid != null) {
            val sealedBytes = sealedB64?.let { runCatching { Base64.decode(it) }.getOrNull() }
            if (deletedAt == null && sealedBytes == null) return null
            return SemanticVectorEntity(
                itemKey = itemKey,
                ownerKind = ownerKind,
                ownerUuid = ownerUuid,
                containerUuid = containerUuid,
                spaceUuid = null,
                modality = SEMANTIC_MODALITY_SEALED,
                modelId = modelId,
                modelVersion = modelVersion,
                dims = dims,
                contentHash = contentHash,
                vectorBytes = null,
                snippet = null,
                lineNumber = null,
                sealedPayload = sealedBytes,
                updatedAt = updatedAt,
                deletedAt = deletedAt,
            )
        } else {
            val vecBytes = vectorB64?.let { runCatching { Base64.decode(it) }.getOrNull() }
            if (deletedAt == null && vecBytes == null) return null
            return SemanticVectorEntity(
                itemKey = itemKey,
                ownerKind = ownerKind,
                ownerUuid = ownerUuid,
                containerUuid = null,
                spaceUuid = spaceUuid,
                modality = modality,
                modelId = modelId,
                modelVersion = modelVersion,
                dims = dims,
                contentHash = contentHash,
                vectorBytes = vecBytes,
                snippet = snippet,
                lineNumber = lineNumber,
                sealedPayload = null,
                updatedAt = updatedAt,
                deletedAt = deletedAt,
            )
        }
    }
}
