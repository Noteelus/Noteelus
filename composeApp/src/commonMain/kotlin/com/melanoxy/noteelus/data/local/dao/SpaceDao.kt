package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.data.local.domain.entities.space.SHARED_WITH_ME_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.data.local.domain.entities.space.SHARED_WITH_ME_SPACE_UUID
import com.melanoxy.noteelus.data.local.domain.entities.space.SPACE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.syncUuid
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import kotlinx.coroutines.flow.Flow

@Dao
interface SpaceDao {

    @Insert
    suspend fun insert(space: SpaceEntity): Long

    @Upsert
    suspend fun upsert(space: SpaceEntity): Long

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $SPACE_TABLE_NAME WHERE deletedAt IS NULL")
    suspend fun nextPosition(): Int

    @Transaction
    suspend fun insertLast(space: SpaceEntity): Long =
        insert(space.copy(position = nextPosition()))

    @Query("SELECT * FROM $SPACE_TABLE_NAME WHERE deletedAt IS NULL AND uuid != '$SHARED_WITH_ME_SPACE_UUID' ORDER BY position, id")
    fun getAllSpacesFlow(): Flow<List<SpaceEntity>>

    @Query("SELECT * FROM $SPACE_TABLE_NAME WHERE deletedAt IS NULL AND uuid != '$SHARED_WITH_ME_SPACE_UUID' ORDER BY position, id")
    suspend fun liveSpaces(): List<SpaceEntity>

    @Query("SELECT * FROM $SPACE_TABLE_NAME WHERE uuid != '$SHARED_WITH_ME_SPACE_UUID' ORDER BY position, id")
    suspend fun allSpaces(): List<SpaceEntity>

    @Query("SELECT * FROM $SPACE_TABLE_NAME WHERE id = :id AND deletedAt IS NULL AND uuid != '$SHARED_WITH_ME_SPACE_UUID'")
    fun getSpaceById(id: Long): Flow<SpaceEntity?>

    @Query("SELECT * FROM $SPACE_TABLE_NAME WHERE id = :id AND deletedAt IS NULL AND uuid != '$SHARED_WITH_ME_SPACE_UUID'")
    suspend fun spaceById(id: Long): SpaceEntity?

    @Query("SELECT * FROM $SPACE_TABLE_NAME WHERE uuid = :uuid")
    suspend fun spaceByUuid(uuid: String): SpaceEntity?

    // Ensures the internal sentinel Space used to materialize « Partagés avec moi » items exists.
    @Transaction
    suspend fun ensureSharedWithMeSpace(nowMillis: Long): SpaceEntity {
        val existing = spaceByUuid(SHARED_WITH_ME_SPACE_UUID)
        if (existing != null) {
            if (existing.deletedAt != null) restoreSpaceRow(existing.id, nowMillis)
            return spaceByUuid(SHARED_WITH_ME_SPACE_UUID) ?: existing
        }
        val id = insert(
            SpaceEntity(
                name = "Shared",
                driveAccountEmail = SHARED_WITH_ME_ACCOUNT_SENTINEL,
                position = Int.MAX_VALUE,
                uuid = SHARED_WITH_ME_SPACE_UUID,
            )
        )
        return spaceByUuid(SHARED_WITH_ME_SPACE_UUID) ?: SpaceEntity(
            id = id,
            name = "Shared",
            driveAccountEmail = SHARED_WITH_ME_ACCOUNT_SENTINEL,
            position = Int.MAX_VALUE,
            uuid = SHARED_WITH_ME_SPACE_UUID,
        )
    }

    // Ensures a default Space exists when a fresh DB has none, attaching any unparented rows to it.
    @Transaction
    suspend fun ensureDefaultSpace(defaultName: String, nowMillis: Long): SpaceEntity {
        val existing = liveSpaces().firstOrNull()
        if (existing != null) return existing
        val byUuid = spaceByUuid(DEFAULT_SPACE_UUID)
        val space = if (byUuid != null) {
            restoreSpaceRow(byUuid.id, nowMillis)
            spaceById(byUuid.id) ?: byUuid
        } else {
            val id = insertLast(SpaceEntity(name = defaultName, uuid = DEFAULT_SPACE_UUID))
            spaceById(id)!!
        }
        attachOrphansToSpace(space.id)
        return space
    }

    @Query("UPDATE $SPACE_TABLE_NAME SET deletedAt = NULL, updatedInstant = :nowMillis WHERE id = :spaceId")
    suspend fun restoreSpaceRow(spaceId: Long, nowMillis: Long)

    @Query("UPDATE $CONTAINER_TABLE_NAME SET spaceId = :spaceId WHERE spaceId IS NULL")
    suspend fun attachOrphanContainers(spaceId: Long)

    @Query("UPDATE $FOLDER_TABLE_NAME SET spaceId = :spaceId WHERE containerId IS NULL AND spaceId IS NULL")
    suspend fun attachOrphanRootFolders(spaceId: Long)

    @Transaction
    suspend fun attachOrphansToSpace(spaceId: Long) {
        attachOrphanContainers(spaceId)
        attachOrphanRootFolders(spaceId)
    }

    @Query("UPDATE $SPACE_TABLE_NAME SET name = :name, updatedInstant = :updatedInstant WHERE id = :spaceId AND deletedAt IS NULL")
    suspend fun rename(spaceId: Long, name: String, updatedInstant: Long)

    @Query("UPDATE $SPACE_TABLE_NAME SET accentColor = :accentColor, updatedInstant = :updatedInstant WHERE id = :spaceId AND deletedAt IS NULL")
    suspend fun setAccentColor(spaceId: Long, accentColor: AccentColor?, updatedInstant: Long)

    @Query("UPDATE $SPACE_TABLE_NAME SET name = :name, updatedInstant = CASE WHEN updatedInstant >= :updatedInstant THEN updatedInstant + 1 ELSE :updatedInstant END WHERE id = :spaceId AND deletedAt IS NULL")
    suspend fun renameLocal(spaceId: Long, name: String, updatedInstant: Long)

    @Query("UPDATE $SPACE_TABLE_NAME SET accentColor = :accentColor, updatedInstant = CASE WHEN updatedInstant >= :updatedInstant THEN updatedInstant + 1 ELSE :updatedInstant END WHERE id = :spaceId AND deletedAt IS NULL")
    suspend fun setAccentColorLocal(spaceId: Long, accentColor: AccentColor?, updatedInstant: Long)

    @Query("UPDATE $SPACE_TABLE_NAME SET updatedInstant = :updatedInstant WHERE id = :spaceId AND deletedAt IS NULL AND updatedInstant < :updatedInstant")
    suspend fun advanceUpdatedInstant(spaceId: Long, updatedInstant: Long)

    @Query("UPDATE $SPACE_TABLE_NAME SET driveAccountEmail = :email, updatedInstant = :updatedInstant WHERE id = :spaceId AND deletedAt IS NULL")
    suspend fun setDriveAccountEmail(spaceId: Long, email: String?, updatedInstant: Long)

    @Transaction
    suspend fun updateSpaceDriveAccount(spaceId: Long, email: String?, updatedInstant: Long) {
        val current = spaceById(spaceId) ?: return
        val normalizedNew = email?.trim()?.takeIf { it.isNotEmpty() }
        val oldAccountKey = current.driveAccountEmail?.trim()?.lowercase().orEmpty()
        val newAccountKey = normalizedNew?.lowercase().orEmpty()
        if (oldAccountKey != newAccountKey) {
            detachSpaceFromAccount(oldAccountKey, current.syncUuid, spaceId)
            if (current.remoteUuid != null) clearRemoteUuid(spaceId)
        }
        setDriveAccountEmail(spaceId, normalizedNew, updatedInstant)
    }

    @Query("UPDATE $SPACE_TABLE_NAME SET lastOpenNoteId = :noteId WHERE id = :spaceId")
    suspend fun setLastOpenNoteId(spaceId: Long, noteId: Long?)

    @Query("UPDATE $SPACE_TABLE_NAME SET position = :position WHERE id = :spaceId")
    suspend fun writeSpacePosition(spaceId: Long, position: Int)

    @Transaction
    suspend fun reorderSpaces(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> writeSpacePosition(id, index) }
    }

    // Live note count inside a Space (containers + root folders), used in delete confirmation.
    @Query(
        "SELECT COUNT(*) FROM $NOTE_TABLE_NAME WHERE deletedAt IS NULL AND (" +
            "containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId AND deletedAt IS NULL) " +
            "OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NULL AND ((containerId IS NULL AND spaceId = :spaceId) OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId AND deletedAt IS NULL)))" +
            ")"
    )
    fun liveNoteCountFlow(spaceId: Long): Flow<Int>

    @Query(
        "UPDATE $NOTE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = CASE WHEN sealedHead IS NULL THEN :deletedInstant ELSE 0 END " +
            "WHERE deletedAt IS NULL AND (" +
            "containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId) " +
            "OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE (containerId IS NULL AND spaceId = :spaceId) OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId))" +
            ")"
    )
    suspend fun softDeleteNotesOfSpace(spaceId: Long, deletedInstant: Long)

    @Query(
        "UPDATE $FOLDER_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = CASE WHEN sealedHead IS NULL THEN :deletedInstant ELSE 0 END " +
            "WHERE deletedAt IS NULL AND ((containerId IS NULL AND spaceId = :spaceId) OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId))"
    )
    suspend fun softDeleteFoldersOfSpace(spaceId: Long, deletedInstant: Long)

    @Query("UPDATE $CONTAINER_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = :deletedInstant WHERE spaceId = :spaceId AND deletedAt IS NULL")
    suspend fun softDeleteContainersOfSpace(spaceId: Long, deletedInstant: Long)

    @Query("UPDATE $SPACE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = :deletedInstant WHERE id = :spaceId AND deletedAt IS NULL")
    suspend fun softDeleteSpaceRow(spaceId: Long, deletedInstant: Long)

    @Transaction
    suspend fun softDeleteSpace(spaceId: Long, deletedInstant: Long) {
        softDeleteNotesOfSpace(spaceId, deletedInstant)
        softDeleteFoldersOfSpace(spaceId, deletedInstant)
        softDeleteContainersOfSpace(spaceId, deletedInstant)
        softDeleteSpaceRow(spaceId, deletedInstant)
    }

    @Query(
        "DELETE FROM $NOTE_TABLE_NAME WHERE " +
            "containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId) " +
            "OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE (containerId IS NULL AND spaceId = :spaceId) OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId))"
    )
    suspend fun hardDeleteNotesOfSpace(spaceId: Long)

    @Query(
        "DELETE FROM $FOLDER_TABLE_NAME WHERE " +
            "(containerId IS NULL AND spaceId = :spaceId) OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)"
    )
    suspend fun hardDeleteFoldersOfSpace(spaceId: Long)

    @Query("DELETE FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId")
    suspend fun hardDeleteContainersOfSpace(spaceId: Long)

    @Query("DELETE FROM $SPACE_TABLE_NAME WHERE id = :spaceId")
    suspend fun hardDeleteSpaceRow(spaceId: Long)

    @Transaction
    suspend fun hardDeleteSpaceContents(spaceId: Long) {
        hardDeleteNotesOfSpace(spaceId)
        hardDeleteFoldersOfSpace(spaceId)
        hardDeleteContainersOfSpace(spaceId)
    }

    @Transaction
    suspend fun hardDeleteSpaceData(spaceId: Long) {
        hardDeleteSpaceContents(spaceId)
        hardDeleteSpaceRow(spaceId)
    }

    // ---- DISCONNECT DRIVE ACCOUNTS ----

    @Query("DELETE FROM $SPACE_TABLE_NAME WHERE (driveAccountEmail IS NULL OR driveAccountEmail = '') AND uuid != '$SHARED_WITH_ME_SPACE_UUID'")
    suspend fun deletePrimarySpaces()

    @Query("DELETE FROM $CONTAINER_TABLE_NAME WHERE spaceId IS NULL")
    suspend fun deleteOrphanContainers()

    @Query("DELETE FROM $FOLDER_TABLE_NAME WHERE containerId IS NULL AND spaceId IS NULL")
    suspend fun deleteOrphanRootFolders()

    @Query("DELETE FROM $SPACE_TABLE_NAME WHERE LOWER(driveAccountEmail) = LOWER(:email)")
    suspend fun deleteSpacesForAccount(email: String)

    @Query("UPDATE $SPACE_TABLE_NAME SET remoteUuid = NULL WHERE id = :spaceId")
    suspend fun clearRemoteUuid(spaceId: Long)

    @Query("DELETE FROM spaceSync WHERE LOWER(accountKey) = LOWER(:accountKey) AND uuid = :spaceSyncUuid")
    suspend fun deleteSpaceSyncForUuid(accountKey: String, spaceSyncUuid: String)

    @Query("DELETE FROM containerSync WHERE LOWER(accountKey) = LOWER(:accountKey) AND uuid IN (SELECT uuid FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)")
    suspend fun deleteContainerSyncInSpace(accountKey: String, spaceId: Long)

    @Query(
        "DELETE FROM folderSync WHERE LOWER(accountKey) = LOWER(:accountKey) AND uuid IN (" +
            "SELECT uuid FROM $FOLDER_TABLE_NAME WHERE (containerId IS NULL AND spaceId = :spaceId) " +
            "OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId))"
    )
    suspend fun deleteFolderSyncInSpace(accountKey: String, spaceId: Long)

    @Query(
        "DELETE FROM noteSync WHERE LOWER(accountKey) = LOWER(:accountKey) AND uuid IN (" +
            "SELECT uuid FROM $NOTE_TABLE_NAME WHERE containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId) " +
            "OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE (containerId IS NULL AND spaceId = :spaceId) " +
            "OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)))"
    )
    suspend fun deleteNoteSyncInSpace(accountKey: String, spaceId: Long)

    @Query(
        "DELETE FROM driveConflict WHERE LOWER(accountKey) = LOWER(:accountKey) AND noteUuid IN (" +
            "SELECT uuid FROM $NOTE_TABLE_NAME WHERE containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId) " +
            "OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE (containerId IS NULL AND spaceId = :spaceId) " +
            "OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)))"
    )
    suspend fun deleteDriveConflictsInSpace(accountKey: String, spaceId: Long)

    @Query("DELETE FROM sealedSync WHERE LOWER(accountKey) = LOWER(:accountKey) AND containerUuid IN (SELECT uuid FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)")
    suspend fun deleteSealedSyncInSpace(accountKey: String, spaceId: Long)

    @Query("DELETE FROM sealedConflict WHERE LOWER(accountKey) = LOWER(:accountKey) AND containerUuid IN (SELECT uuid FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)")
    suspend fun deleteSealedConflictsInSpace(accountKey: String, spaceId: Long)

    @Query("DELETE FROM driveDeleteForGood WHERE LOWER(accountKey) = LOWER(:accountKey) AND containerUuid IN (SELECT uuid FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)")
    suspend fun deleteDriveDeleteForGoodInSpace(accountKey: String, spaceId: Long)

    @Query(
        "DELETE FROM sharedOut WHERE LOWER(accountKey) = LOWER(:accountKey) AND (" +
            "itemUuid IN (SELECT uuid FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId) " +
            "OR itemUuid IN (SELECT uuid FROM $FOLDER_TABLE_NAME WHERE (containerId IS NULL AND spaceId = :spaceId) OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId)) " +
            "OR itemUuid IN (SELECT uuid FROM $NOTE_TABLE_NAME WHERE containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId) " +
            "OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE (containerId IS NULL AND spaceId = :spaceId) OR containerId IN (SELECT id FROM $CONTAINER_TABLE_NAME WHERE spaceId = :spaceId))))"
    )
    suspend fun deleteSharedOutInSpace(accountKey: String, spaceId: Long)

    @Transaction
    suspend fun detachSpaceFromAccount(accountKey: String, spaceSyncUuid: String, spaceId: Long) {
        deleteSpaceSyncForUuid(accountKey, spaceSyncUuid)
        deleteContainerSyncInSpace(accountKey, spaceId)
        deleteFolderSyncInSpace(accountKey, spaceId)
        deleteNoteSyncInSpace(accountKey, spaceId)
        deleteDriveConflictsInSpace(accountKey, spaceId)
        deleteSealedSyncInSpace(accountKey, spaceId)
        deleteSealedConflictsInSpace(accountKey, spaceId)
        deleteDriveDeleteForGoodInSpace(accountKey, spaceId)
        deleteSharedOutInSpace(accountKey, spaceId)
    }

    @Query("DELETE FROM sealedConflict WHERE LOWER(accountKey) = LOWER(:accountKey) AND containerUuid = :containerUuid")
    suspend fun deleteSealedConflictsForContainerInAccount(accountKey: String, containerUuid: String)

    @Query(
        "DELETE FROM driveConflict WHERE LOWER(accountKey) = LOWER(:accountKey) AND noteUuid IN (" +
            "SELECT uuid FROM $NOTE_TABLE_NAME WHERE containerId = :containerId " +
            "OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE containerId = :containerId))"
    )
    suspend fun deleteDriveConflictsForContainerInAccount(accountKey: String, containerId: Long)

    @Transaction
    suspend fun clearContainerConflictsForAccount(accountKey: String, containerId: Long, containerUuid: String) {
        deleteSealedConflictsForContainerInAccount(accountKey, containerUuid)
        deleteDriveConflictsForContainerInAccount(accountKey, containerId)
    }

    @Query("DELETE FROM spaceSync WHERE accountKey = :accountKey")
    suspend fun deleteSpaceSyncForAccount(accountKey: String)

    @Query("DELETE FROM containerSync WHERE accountKey = :accountKey")
    suspend fun deleteContainerSyncForAccount(accountKey: String)

    @Query("DELETE FROM folderSync WHERE accountKey = :accountKey")
    suspend fun deleteFolderSyncForAccount(accountKey: String)

    @Query("DELETE FROM noteSync WHERE accountKey = :accountKey")
    suspend fun deleteNoteSyncForAccount(accountKey: String)

    @Query("DELETE FROM driveConflict WHERE accountKey = :accountKey")
    suspend fun deleteConflictsForAccount(accountKey: String)

    @Query("DELETE FROM sealedSync WHERE accountKey = :accountKey")
    suspend fun deleteSealedSyncForAccount(accountKey: String)

    @Query("DELETE FROM sealedConflict WHERE accountKey = :accountKey")
    suspend fun deleteSealedConflictsForAccount(accountKey: String)

    @Query("DELETE FROM driveDeleteForGood WHERE accountKey = :accountKey")
    suspend fun deleteDeleteForGoodForAccount(accountKey: String)

    @Query("DELETE FROM driveAccountRoot WHERE accountKey = :accountKey")
    suspend fun deleteAccountRoot(accountKey: String)

    @Query("DELETE FROM driveRemoteFile WHERE accountKey = :accountKey")
    suspend fun deleteRemoteFilesForAccount(accountKey: String)

    @Query("DELETE FROM sharedOut WHERE accountKey = :accountKey")
    suspend fun deleteSharedOutForAccount(accountKey: String)

    // Cleanly removes all Spaces, containers, folders, notes (via CASCADE) and sync state belonging
    // to a secondary Google account on this device without touching Drive itself.
    @Transaction
    suspend fun hardDeleteAccountData(email: String) {
        val accountKey = email.trim().lowercase()
        deleteSpacesForAccount(email)
        deleteSpaceSyncForAccount(accountKey)
        deleteContainerSyncForAccount(accountKey)
        deleteFolderSyncForAccount(accountKey)
        deleteNoteSyncForAccount(accountKey)
        deleteConflictsForAccount(accountKey)
        deleteSealedSyncForAccount(accountKey)
        deleteSealedConflictsForAccount(accountKey)
        deleteDeleteForGoodForAccount(accountKey)
        deleteAccountRoot(accountKey)
        deleteRemoteFilesForAccount(accountKey)
        deleteSharedOutForAccount(accountKey)
    }

    // Cleanly removes all primary-account Spaces (and unattached containers/root folders), their
    // contents (via CASCADE), and primary Drive sync rows on this device without touching Drive,
    // secondary accounts, LAN Spaces, or Shared-with-me items.
    @Transaction
    suspend fun hardDeletePrimaryAccountData() {
        deleteOrphanContainers()
        deleteOrphanRootFolders()
        deletePrimarySpaces()
        deleteSpaceSyncForAccount("")
        deleteContainerSyncForAccount("")
        deleteFolderSyncForAccount("")
        deleteNoteSyncForAccount("")
        deleteConflictsForAccount("")
        deleteSealedSyncForAccount("")
        deleteSealedConflictsForAccount("")
        deleteDeleteForGoodForAccount("")
        deleteAccountRoot("")
        deleteRemoteFilesForAccount("")
        deleteSharedOutForAccount("")
    }
}
