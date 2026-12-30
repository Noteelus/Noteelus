package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.dao.BorderDao
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.dao.NoteOrderRow
import com.melanoxy.noteelus.core.database.dao.SealedDao
import com.melanoxy.noteelus.core.database.dao.SyncedNoteRow
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.ContainerSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveAccountRootEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity
import com.melanoxy.noteelus.core.database.entities.drive.ExplorerOrderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.SpaceSyncEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedConflictEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedSyncEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.kind
import kotlinx.coroutines.flow.Flow

internal fun normalizeAccountKey(email: String?): String = email?.trim()?.lowercase().orEmpty()

// Resolved Space mapping for a single Drive sync pass (inactive for legacy DB tests without Spaces).
internal class DriveSpaceContext(
    val active: Boolean = false,
    val spaceFolderIds: Map<String, String> = emptyMap(), // spaceUuid -> remote Drive folder id
    val spaceUuidOfFolderId: Map<String, String> = emptyMap(), // remote Drive folder id -> spaceUuid
    val spaceIdByUuid: Map<String, Long> = emptyMap(), // spaceUuid -> local SpaceEntity.id
    val spaceUuidById: Map<Long, String> = emptyMap(), // local SpaceEntity.id -> spaceUuid
    val defaultSpaceId: Long? = null,
    val defaultSpaceUuid: String? = null,
) {
    fun parentFileIdOfSpace(spaceId: Long?, fallbackRootId: String): String {
        if (!active) return fallbackRootId
        val uuid = spaceId?.let { spaceUuidById[it] } ?: defaultSpaceUuid
        return (uuid?.let { spaceFolderIds[it] } ?: spaceFolderIds.values.firstOrNull()) ?: fallbackRootId
    }

    fun localSpaceUuidOf(spaceId: Long?): String? =
        if (!active) null else (spaceId?.let { spaceUuidById[it] } ?: defaultSpaceUuid)

    fun remoteSpaceUuidOf(file: DriveFile): String? =
        if (!active) null else (file.parents.firstNotNullOfOrNull { spaceUuidOfFolderId[it] } ?: defaultSpaceUuid)

    fun localSpaceIdForRemoteUuid(spaceUuid: String?): Long? =
        if (!active) null else (spaceUuid?.let { spaceIdByUuid[it] } ?: defaultSpaceId)

    companion object {
        val Legacy = DriveSpaceContext(active = false)
    }
}

// Account-scoped view over DriveDao: reads only Spaces/Containers/Folders/Notes belonging to `accountKey`
// (or legacy un-spaced rows when `accountKey == ""`) and namespaces every sync/root/conflict row by `accountKey`.
internal class AccountDriveDao(
    val raw: DriveDao,
    val accountKey: String,
) : DriveDao by raw {

    override suspend fun allNotes(): List<SyncedNoteRow> = raw.allNotesForAccount(accountKey)

    override suspend fun allNoteOrderRows(): List<NoteOrderRow> = raw.allNoteOrderRowsForAccount(accountKey)

    override suspend fun allFolders(): List<FolderEntity> = raw.allFoldersForAccount(accountKey)

    override suspend fun allContainers(): List<ContainerEntity> = raw.allContainersForAccount(accountKey)

    override suspend fun allSpaces(): List<SpaceEntity> = raw.allSpacesForAccount(accountKey)

    override suspend fun encryptedContainerUuids(): List<String> =
        allContainers().filter { it.isEncrypted }.map { it.uuid }

    override suspend fun sealedFolderUuids(): List<String> {
        val encryptedIds = allContainers().filter { it.isEncrypted }.mapTo(HashSet()) { it.id }
        if (encryptedIds.isEmpty()) return emptyList()
        return allFolders().filter { it.containerId in encryptedIds }.map { it.uuid }
    }

    override suspend fun sealedNoteUuids(): List<String> {
        val encryptedIds = allContainers().filter { it.isEncrypted }.mapTo(HashSet()) { it.id }
        if (encryptedIds.isEmpty()) return emptyList()
        val encryptedFolderIds = allFolders().filter { it.containerId in encryptedIds }.mapTo(HashSet()) { it.id }
        return allNotes().filter { it.containerId in encryptedIds || it.folderId in encryptedFolderIds }.map { it.uuid }
    }

    override suspend fun oldPlainUuids(kind: String): List<String> = raw.oldPlainUuids(kind, accountKey)

    override suspend fun noteSyncRows(): List<NoteSyncEntity> = raw.noteSyncRows(accountKey)

    override suspend fun noteSyncRow(uuid: String): NoteSyncEntity? = raw.noteSyncRow(uuid, accountKey)

    override suspend fun upsertNoteSyncRow(row: NoteSyncEntity) =
        raw.upsertNoteSyncRow(row.copy(accountKey = accountKey))

    override suspend fun deleteNoteSyncRow(uuid: String) = raw.deleteNoteSyncRow(uuid, accountKey)

    override suspend fun folderSyncRows(): List<FolderSyncEntity> = raw.folderSyncRows(accountKey)

    override suspend fun upsertFolderSyncRow(row: FolderSyncEntity) =
        raw.upsertFolderSyncRow(row.copy(accountKey = accountKey))

    override suspend fun deleteFolderSyncRow(uuid: String) = raw.deleteFolderSyncRow(uuid, accountKey)

    override suspend fun containerSyncRows(): List<ContainerSyncEntity> = raw.containerSyncRows(accountKey)

    override suspend fun upsertContainerSyncRow(row: ContainerSyncEntity) =
        raw.upsertContainerSyncRow(row.copy(accountKey = accountKey))

    override suspend fun deleteContainerSyncRow(uuid: String) = raw.deleteContainerSyncRow(uuid, accountKey)

    override suspend fun upsertSpaceSyncRow(row: SpaceSyncEntity) =
        raw.upsertSpaceSyncRow(row.copy(accountKey = accountKey))

    override suspend fun explorerOrderSync(): ExplorerOrderSyncEntity? =
        raw.explorerOrderSync(accountKey)

    override suspend fun upsertExplorerOrderSync(row: ExplorerOrderSyncEntity) =
        raw.upsertExplorerOrderSync(row.copy(accountKey = accountKey))

    override suspend fun deleteExplorerOrderSync() =
        raw.deleteExplorerOrderSync(accountKey)

    override suspend fun deleteAllContainerSyncRows() = raw.deleteAllContainerSyncRows(accountKey)

    override suspend fun deleteAllNoteSyncRows() = raw.deleteAllNoteSyncRows(accountKey)

    override suspend fun deleteAllFolderSyncRows() = raw.deleteAllFolderSyncRows(accountKey)

    override suspend fun detachConflictsFromTheirFiles() = raw.detachConflictsFromTheirFiles(accountKey)

    override suspend fun startOverWithRoot(rootFolderId: String, accountKey: String) =
        raw.startOverWithRoot(rootFolderId, this.accountKey)

    override suspend fun rootFolderId(): String? = raw.rootFolderId(accountKey)

    override fun rootFolderIdFlow(): Flow<String?> = raw.rootFolderIdFlow(accountKey)

    override suspend fun setAccountRoot(root: DriveAccountRootEntity) =
        raw.setAccountRoot(root.copy(accountKey = accountKey))

    override suspend fun accountRoot(): DriveAccountRootEntity? = raw.accountRoot(accountKey)

    override suspend fun updateChangePageToken(changePageToken: String?) =
        raw.updateChangePageToken(accountKey, changePageToken)

    override suspend fun markAttachmentsCacheSeeded(seeded: Boolean) =
        raw.markAttachmentsCacheSeeded(accountKey, seeded)

    override suspend fun remoteFiles(): List<DriveRemoteFileEntity> = raw.remoteFiles(accountKey)

    override suspend fun remoteFilesByKinds(kinds: List<String>): List<DriveRemoteFileEntity> =
        raw.remoteFilesByKinds(accountKey, kinds)

    override suspend fun remoteFile(fileId: String): DriveRemoteFileEntity? =
        raw.remoteFile(accountKey, fileId)

    override suspend fun upsertRemoteFiles(files: List<DriveRemoteFileEntity>) {
        if (files.isNotEmpty()) {
            raw.upsertRemoteFiles(files.map { if (it.accountKey == accountKey) it else it.copy(accountKey = accountKey) })
        }
    }

    override suspend fun deleteRemoteFiles(fileIds: List<String>) =
        raw.deleteRemoteFiles(accountKey, fileIds)

    override suspend fun deleteRemoteFilesByKinds(kinds: List<String>) =
        raw.deleteRemoteFilesByKinds(accountKey, kinds)

    override suspend fun clearRemoteFiles() = raw.clearRemoteFiles(accountKey)

    override suspend fun replaceRemoteFilesByKinds(kinds: List<String>, files: List<DriveRemoteFileEntity>) =
        raw.replaceRemoteFilesByKinds(
            accountKey,
            kinds,
            files.map { if (it.accountKey == accountKey) it else it.copy(accountKey = accountKey) },
        )

    override fun conflictsFlow(): Flow<List<DriveConflictEntity>> = raw.conflictsFlow(accountKey)

    override suspend fun conflicts(): List<DriveConflictEntity> = raw.conflicts(accountKey)

    override suspend fun conflict(uuid: String): DriveConflictEntity? = raw.conflict(uuid, accountKey)

    override suspend fun upsertConflict(conflict: DriveConflictEntity) =
        raw.upsertConflict(conflict.copy(accountKey = accountKey))

    override suspend fun deleteConflict(uuid: String) = raw.deleteConflict(uuid, accountKey)
}

internal class AccountSealedDao(
    val raw: SealedDao,
    private val accountDriveDao: AccountDriveDao,
    val accountKey: String,
) : SealedDao by raw {

    override suspend fun encryptedContainers(): List<ContainerEntity> =
        accountDriveDao.allContainers().filter { it.isEncrypted }

    override suspend fun sealedFolderUuids(): List<String> = accountDriveDao.sealedFolderUuids()

    override suspend fun sealedNoteUuids(): List<String> = accountDriveDao.sealedNoteUuids()

    override suspend fun noteSyncRowsOf(uuids: List<String>): List<NoteSyncEntity> =
        raw.noteSyncRowsOf(uuids, accountKey)

    override suspend fun folderSyncRowsOf(uuids: List<String>): List<FolderSyncEntity> =
        raw.folderSyncRowsOf(uuids, accountKey)

    override suspend fun containerSyncRow(uuid: String): ContainerSyncEntity? =
        raw.containerSyncRow(uuid, accountKey)

    override suspend fun deleteNoteSyncRows(uuids: List<String>) =
        raw.deleteNoteSyncRows(uuids, accountKey)

    override suspend fun deleteFolderSyncRows(uuids: List<String>) =
        raw.deleteFolderSyncRows(uuids, accountKey)

    override suspend fun deleteContainerSyncRow(uuid: String) =
        raw.deleteContainerSyncRow(uuid, accountKey)

    override suspend fun upsertSealedSync(row: SealedSyncEntity) =
        raw.upsertSealedSync(row.copy(accountKey = accountKey))

    override suspend fun sealedSyncRows(containerUuid: String): List<SealedSyncEntity> =
        raw.sealedSyncRows(containerUuid, accountKey)

    override suspend fun sealedSyncRowsOfKind(kind: String): List<SealedSyncEntity> =
        raw.sealedSyncRowsOfKind(kind, accountKey)

    override suspend fun sealedSyncRow(kind: String, uuid: String): SealedSyncEntity? =
        raw.sealedSyncRow(kind, uuid, accountKey)

    override suspend fun deleteSealedSyncRow(kind: String, uuid: String) =
        raw.deleteSealedSyncRow(kind, uuid, accountKey)

    override suspend fun deleteSealedSyncRows(containerUuid: String) =
        raw.deleteSealedSyncRows(containerUuid, accountKey)

    override suspend fun deleteSealedItemRows(containerUuid: String) =
        raw.deleteSealedItemRows(containerUuid, accountKey)

    override suspend fun setKeyRowSha(containerUuid: String, sha: String) =
        raw.setKeyRowSha(containerUuid, sha, accountKey)

    override suspend fun upsertDeleteForGood(row: DriveDeleteForGoodEntity) =
        raw.upsertDeleteForGood(row.copy(accountKey = accountKey))

    override suspend fun deleteForGoodRows(): List<DriveDeleteForGoodEntity> =
        raw.deleteForGoodRows(accountKey)

    override suspend fun deleteDeleteForGood(fileId: String) =
        raw.deleteDeleteForGood(fileId, accountKey)

    override suspend fun deleteOldPlainDeletions(containerUuid: String) =
        raw.deleteOldPlainDeletions(containerUuid, accountKey)

    override suspend fun deleteForGoodRowsOf(uuid: String): List<DriveDeleteForGoodEntity> =
        raw.deleteForGoodRowsOf(uuid, accountKey)

    override suspend fun sealedConflicts(): List<SealedConflictEntity> =
        raw.sealedConflicts(accountKey)

    override fun sealedConflictsFlow(): Flow<List<SealedConflictEntity>> =
        raw.sealedConflictsFlow(accountKey)

    override suspend fun sealedConflict(uuid: String): SealedConflictEntity? =
        raw.sealedConflict(uuid, accountKey)

    override suspend fun upsertSealedConflict(conflict: SealedConflictEntity) =
        raw.upsertSealedConflict(conflict.copy(accountKey = accountKey))

    override suspend fun deleteSealedConflict(uuid: String) =
        raw.deleteSealedConflict(uuid, accountKey)

    override suspend fun deleteSealedConflictsOf(containerUuid: String) =
        raw.deleteSealedConflictsOf(containerUuid, accountKey)

    override suspend fun deleteSealedRowsButOldPlainFiles() =
        raw.deleteSealedRowsButOldPlainFiles(accountKey)

    override suspend fun deleteSealedSyncRowsButOldPlainFiles(containerUuid: String) =
        raw.deleteSealedSyncRowsButOldPlainFiles(containerUuid, accountKey)

    override suspend fun deleteStaleDeletionsOf(containerUuid: String) =
        raw.deleteStaleDeletionsOf(containerUuid, accountKey)
}

internal class AccountBorderDao(
    val raw: BorderDao,
    val accountKey: String,
) : BorderDao by raw {

    override suspend fun noteSyncRow(uuid: String): NoteSyncEntity? = raw.noteSyncRow(uuid, accountKey)

    override suspend fun deleteNoteSyncRow(uuid: String) = raw.deleteNoteSyncRow(uuid, accountKey)

    override suspend fun upsertNoteSyncRow(row: NoteSyncEntity) =
        raw.upsertNoteSyncRow(row.copy(accountKey = accountKey))

    override suspend fun folderSyncRow(uuid: String): FolderSyncEntity? = raw.folderSyncRow(uuid, accountKey)

    override suspend fun deleteFolderSyncRow(uuid: String) = raw.deleteFolderSyncRow(uuid, accountKey)

    override suspend fun upsertFolderSyncRow(row: FolderSyncEntity) =
        raw.upsertFolderSyncRow(row.copy(accountKey = accountKey))

    override suspend fun sealedSyncRow(uuid: String): SealedSyncEntity? = raw.sealedSyncRow(uuid, accountKey)

    override suspend fun deleteSealedSyncRow(uuid: String) = raw.deleteSealedSyncRow(uuid, accountKey)

    override suspend fun deleteSealedConflict(uuid: String) = raw.deleteSealedConflict(uuid, accountKey)
}
