package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.dao.DriveDao
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveAccountRootEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveRemoteFileEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlin.time.Instant

internal val DRIVE_ITEM_KINDS = listOf(
    DRIVE_KIND_SPACE,
    DRIVE_KIND_ATTACHMENTS,
    DRIVE_KIND_CONTAINER,
    DRIVE_KIND_FOLDER,
    DRIVE_KIND_NOTE,
    DRIVE_KIND_SEALED_CONTAINER,
    DRIVE_KIND_CONTAINER_KEY,
    DRIVE_KIND_SEALED_FOLDER,
    DRIVE_KIND_SEALED_NOTE,
    DRIVE_KIND_AGENT_GUIDE,
    DRIVE_KIND_AGENT_INBOX,
    DRIVE_KIND_AGENT_INDEX,
)

internal val DRIVE_ITEM_KIND_SET = DRIVE_ITEM_KINDS.toSet()

internal val DRIVE_MEDIA_KINDS = listOf(
    DRIVE_KIND_ATTACHMENT,
    DRIVE_KIND_SEALED_FILE,
    DRIVE_KIND_SEALED_POSTER,
)

internal val DRIVE_MEDIA_KIND_SET = DRIVE_MEDIA_KINDS.toSet()

internal val DRIVE_FOLDER_KINDS = setOf(
    DRIVE_KIND_ROOT,
    DRIVE_KIND_SPACE,
    DRIVE_KIND_CONTAINER,
    DRIVE_KIND_FOLDER,
    DRIVE_KIND_SEALED_CONTAINER,
    DRIVE_KIND_ATTACHMENTS,
)

internal val DRIVE_TRACKED_KINDS = DRIVE_ITEM_KIND_SET + DRIVE_MEDIA_KIND_SET + DRIVE_KIND_ROOT

internal const val FULL_SYNC_RECONCILE_INTERVAL_MS = 24L * 60 * 60 * 1000

private val cacheJson = Json { ignoreUnknownKeys = true }

internal fun DriveFile.toRemoteEntity(accountKey: String): DriveRemoteFileEntity =
    DriveRemoteFileEntity(
        accountKey = accountKey,
        fileId = id,
        kind = appProperties[DRIVE_KIND].orEmpty(),
        name = name,
        parentsJson = cacheJson.encodeToString(parents),
        trashed = trashed,
        revision = revision,
        version = version,
        md5Checksum = md5Checksum,
        modifiedMillis = modifiedTime.toEpochMilliseconds(),
        createdMillis = createdTime.toEpochMilliseconds(),
        appPropertiesJson = cacheJson.encodeToString(appProperties),
        size = size,
        thumbnailLink = thumbnailLink,
    )

internal fun DriveRemoteFileEntity.toDriveFile(): DriveFile =
    DriveFile(
        id = fileId,
        name = name,
        parents = runCatching { cacheJson.decodeFromString<List<String>>(parentsJson) }.getOrDefault(emptyList()),
        trashed = trashed,
        revision = revision,
        modifiedTime = Instant.fromEpochMilliseconds(modifiedMillis),
        createdTime = Instant.fromEpochMilliseconds(createdMillis),
        appProperties = runCatching { cacheJson.decodeFromString<Map<String, String>>(appPropertiesJson) }.getOrDefault(emptyMap()),
        size = size,
        version = version,
        md5Checksum = md5Checksum,
        thumbnailLink = thumbnailLink,
    )

internal data class DeltaApplyResult(
    val requiresFullSync: Boolean,
    val remoteItemsChanged: Boolean,
    val remoteMediaChanged: Boolean,
)

internal suspend fun applyDriveChanges(
    drive: DriveClient,
    dao: DriveDao,
    accountRoot: DriveAccountRootEntity,
    accountKey: String,
    cacheMutex: Mutex = Mutex(),
): DeltaApplyResult {
    val pageToken = accountRoot.changePageToken?.takeIf { it.isNotBlank() }
        ?: return DeltaApplyResult(requiresFullSync = true, remoteItemsChanged = true, remoteMediaChanged = true)
    val delta = drive.listChanges(pageToken)
        ?: return DeltaApplyResult(requiresFullSync = true, remoteItemsChanged = true, remoteMediaChanged = true)

    val toUpsert = mutableListOf<DriveRemoteFileEntity>()
    val toDelete = mutableListOf<String>()
    var remoteItemsChanged = false
    var remoteMediaChanged = false

    for (change in delta.changes) {
        val file = change.file
        val kind = file?.appProperties?.get(DRIVE_KIND)
        if (change.removed || file == null || kind !in DRIVE_TRACKED_KINDS) {
            if (change.fileId == accountRoot.rootFolderId) {
                return DeltaApplyResult(requiresFullSync = true, remoteItemsChanged = true, remoteMediaChanged = true)
            }
            val existing = dao.remoteFile(change.fileId)
            if (existing != null) {
                if (existing.kind in DRIVE_FOLDER_KINDS) {
                    return DeltaApplyResult(requiresFullSync = true, remoteItemsChanged = true, remoteMediaChanged = true)
                }
                if (existing.kind in DRIVE_ITEM_KIND_SET) remoteItemsChanged = true
                if (existing.kind in DRIVE_MEDIA_KIND_SET || existing.kind == DRIVE_KIND_ATTACHMENTS) remoteMediaChanged = true
                toDelete += change.fileId
            }
            continue
        }

        if (change.fileId == accountRoot.rootFolderId && file.trashed) {
            return DeltaApplyResult(requiresFullSync = true, remoteItemsChanged = true, remoteMediaChanged = true)
        }
        if (kind == DRIVE_KIND_ROOT && change.fileId != accountRoot.rootFolderId && !file.trashed) {
            return DeltaApplyResult(requiresFullSync = true, remoteItemsChanged = true, remoteMediaChanged = true)
        }
        val existing = dao.remoteFile(change.fileId)
        val existingVersion = existing?.version?.toLongOrNull()
        val incomingVersion = file.version.toLongOrNull()
        if (existingVersion != null && incomingVersion != null && incomingVersion < existingVersion) {
            continue
        }
        if (kind in DRIVE_FOLDER_KINDS) {
            if (existing != null && existing.trashed != file.trashed) {
                return DeltaApplyResult(requiresFullSync = true, remoteItemsChanged = true, remoteMediaChanged = true)
            }
        }
        if (kind in DRIVE_ITEM_KIND_SET) remoteItemsChanged = true
        if (kind in DRIVE_MEDIA_KIND_SET || kind == DRIVE_KIND_ATTACHMENTS) remoteMediaChanged = true
        toUpsert += file.toRemoteEntity(accountKey)
    }

    cacheMutex.withLock {
        if (toUpsert.isNotEmpty()) dao.upsertRemoteFiles(toUpsert)
        if (toDelete.isNotEmpty()) dao.deleteRemoteFiles(toDelete)
        dao.updateChangePageToken(delta.newStartPageToken)
    }

    return DeltaApplyResult(
        requiresFullSync = false,
        remoteItemsChanged = remoteItemsChanged,
        remoteMediaChanged = remoteMediaChanged,
    )
}
