package com.melanoxy.noteelus.core.database.dao

import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.core.database.converters.InstantConverter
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
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.LAN_SPACE_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_LOCAL
import com.melanoxy.noteelus.core.database.model.NotePlace
import kotlinx.coroutines.flow.Flow

data class SyncedNoteRow(
    val id: Long,
    val uuid: String,
    val title: String,
    val content: String,
    val folderId: Long?,
    val containerId: Long?,
    val folderUuid: String,
    val deletedAt: Long?,
    val updatedInstant: Long,
    val mediaStorage: String = MEDIA_STORAGE_LOCAL,
    val icon: String? = null,
    val iconColor: String? = null,
) {
    val place: NotePlace get() = folderId?.let { NotePlace.Folder(it) } ?: NotePlace.Container(checkNotNull(containerId))
}

data class NoteOrderRow(
    val id: Long,
    val uuid: String,
    val folderId: Long?,
    val containerId: Long?,
    val position: Int,
    val deletedAt: Long?,
    val waitsForSeal: Boolean,
)

private const val SYNCED_NOTE_ROWS =
    "SELECT note.id, note.uuid, note.title, note.content, note.folderId, note.containerId, " +
        "COALESCE(folder.uuid, container.uuid) AS folderUuid, note.deletedAt, note.updatedInstant, note.mediaStorage, note.icon, note.iconColor FROM note " +
        "LEFT JOIN folder ON folder.id = note.folderId LEFT JOIN container ON container.id = note.containerId"

@Dao
@ColumnTypeConverters(InstantConverter::class)
interface DriveDao {

    // ---- LOCAL ----

    @Query(SYNCED_NOTE_ROWS)
    suspend fun allNotes(): List<SyncedNoteRow>

    @Query(
        "SELECT note.id, note.uuid, note.title, note.content, note.folderId, note.containerId, " +
            "COALESCE(folder.uuid, container.uuid) AS folderUuid, note.deletedAt, note.updatedInstant, note.mediaStorage, note.icon, note.iconColor FROM note " +
            "LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "LEFT JOIN space ON space.id = COALESCE(container.spaceId, folder.spaceId) " +
            "WHERE (space.uuid IS NULL OR space.uuid != '$SHARED_WITH_ME_SPACE_UUID') " +
            "AND ((:accountKey = '' AND (space.id IS NULL OR space.driveAccountEmail IS NULL OR space.driveAccountEmail = '')) " +
            "OR (:accountKey != '' AND LOWER(space.driveAccountEmail) = LOWER(:accountKey)))"
    )
    suspend fun allNotesForAccount(accountKey: String): List<SyncedNoteRow>

    @Query(
        "SELECT note.id, note.uuid, note.folderId, note.containerId, note.position, note.deletedAt, note.waitsForSeal FROM note " +
            "LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "LEFT JOIN space ON space.id = COALESCE(container.spaceId, folder.spaceId) " +
            "WHERE (space.uuid IS NULL OR space.uuid != '$SHARED_WITH_ME_SPACE_UUID') " +
            "AND ((:accountKey = '' AND (space.id IS NULL OR space.driveAccountEmail IS NULL OR space.driveAccountEmail = '')) " +
            "OR (:accountKey != '' AND LOWER(space.driveAccountEmail) = LOWER(:accountKey)))"
    )
    suspend fun allNoteOrderRowsForAccount(accountKey: String): List<NoteOrderRow>

    suspend fun allNoteOrderRows(): List<NoteOrderRow> = allNoteOrderRowsForAccount("")

    @Query("$SYNCED_NOTE_ROWS WHERE note.uuid = :uuid")
    suspend fun note(uuid: String): SyncedNoteRow?

    @Query("SELECT * FROM note WHERE uuid = :uuid LIMIT 1")
    suspend fun rawNoteByUuid(uuid: String): NoteEntity?

    @Query("SELECT * FROM folder")
    suspend fun allFolders(): List<FolderEntity>

    @Query("SELECT * FROM folder WHERE uuid = :uuid LIMIT 1")
    suspend fun folder(uuid: String): FolderEntity?

    @Query(
        "SELECT folder.* FROM folder " +
            "LEFT JOIN container ON container.id = folder.containerId " +
            "LEFT JOIN space ON space.id = COALESCE(container.spaceId, folder.spaceId) " +
            "WHERE (space.uuid IS NULL OR space.uuid != '$SHARED_WITH_ME_SPACE_UUID') " +
            "AND ((:accountKey = '' AND (space.id IS NULL OR space.driveAccountEmail IS NULL OR space.driveAccountEmail = '')) " +
            "OR (:accountKey != '' AND LOWER(space.driveAccountEmail) = LOWER(:accountKey)))"
    )
    suspend fun allFoldersForAccount(accountKey: String): List<FolderEntity>

    @Query("SELECT * FROM container")
    suspend fun allContainers(): List<ContainerEntity>

    @Query("SELECT * FROM container WHERE uuid = :uuid LIMIT 1")
    suspend fun container(uuid: String): ContainerEntity?

    @Query(
        "SELECT container.* FROM container LEFT JOIN space ON space.id = container.spaceId " +
            "WHERE (space.uuid IS NULL OR space.uuid != '$SHARED_WITH_ME_SPACE_UUID') " +
            "AND ((:accountKey = '' AND (space.id IS NULL OR space.driveAccountEmail IS NULL OR space.driveAccountEmail = '')) " +
            "OR (:accountKey != '' AND LOWER(space.driveAccountEmail) = LOWER(:accountKey)))"
    )
    suspend fun allContainersForAccount(accountKey: String): List<ContainerEntity>

    @Query(
        "SELECT * FROM space WHERE uuid != '$SHARED_WITH_ME_SPACE_UUID' " +
            "AND (driveAccountEmail IS NULL OR driveAccountEmail != '$LAN_SPACE_ACCOUNT_SENTINEL') " +
            "ORDER BY position, id"
    )
    suspend fun allSpaces(): List<SpaceEntity>

    @Query(
        "SELECT * FROM space WHERE uuid != '$SHARED_WITH_ME_SPACE_UUID' " +
            "AND ((:accountKey = '' AND (driveAccountEmail IS NULL OR driveAccountEmail = '')) " +
            "OR (:accountKey != '' AND LOWER(driveAccountEmail) = LOWER(:accountKey))) ORDER BY position, id"
    )
    suspend fun allSpacesForAccount(accountKey: String): List<SpaceEntity>

    @Query(
        "SELECT * FROM space WHERE uuid != '$SHARED_WITH_ME_SPACE_UUID' " +
            "AND ((:accountKey = '' AND (driveAccountEmail IS NULL OR driveAccountEmail = '')) " +
            "OR (:accountKey != '' AND LOWER(driveAccountEmail) = LOWER(:accountKey))) " +
            "AND COALESCE(remoteUuid, uuid) = :remoteUuid LIMIT 1"
    )
    suspend fun spaceByRemoteUuid(remoteUuid: String, accountKey: String): SpaceEntity?

    @Query("SELECT * FROM space WHERE id = :id LIMIT 1")
    suspend fun spaceById(id: Long): SpaceEntity?

    @Query("SELECT * FROM space WHERE uuid = :uuid")
    suspend fun space(uuid: String): SpaceEntity?

    @Query(
        "SELECT LOWER(COALESCE(space.driveAccountEmail, '')) FROM note " +
            "LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "LEFT JOIN space ON space.id = COALESCE(container.spaceId, folder.spaceId) " +
            "WHERE note.uuid = :uuid LIMIT 1"
    )
    suspend fun noteAccountKey(uuid: String): String?

    @Query(
        "SELECT LOWER(COALESCE(space.driveAccountEmail, '')) FROM folder " +
            "LEFT JOIN container ON container.id = folder.containerId " +
            "LEFT JOIN space ON space.id = COALESCE(container.spaceId, folder.spaceId) " +
            "WHERE folder.uuid = :uuid LIMIT 1"
    )
    suspend fun folderAccountKey(uuid: String): String?

    @Query(
        "SELECT LOWER(COALESCE(space.driveAccountEmail, '')) FROM container " +
            "LEFT JOIN space ON space.id = container.spaceId " +
            "WHERE container.uuid = :uuid LIMIT 1"
    )
    suspend fun containerAccountKey(uuid: String): String?

    @Query("SELECT * FROM space WHERE uuid = :uuid LIMIT 1")
    suspend fun anySpaceByUuid(uuid: String): SpaceEntity?

    // ---- ENCRYPTED CONTAINERS, WHICH THE PLAIN PASS LEAVES OUT ----

    @Query("SELECT uuid FROM container WHERE isEncrypted = 1")
    suspend fun encryptedContainerUuids(): List<String>

    @Query("SELECT uuid FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1)")
    suspend fun sealedFolderUuids(): List<String>

    @Query(
        "SELECT uuid FROM note WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1) " +
            "OR folderId IN (SELECT id FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1))"
    )
    suspend fun sealedNoteUuids(): List<String>

    @Query("SELECT uuid FROM sealedSync WHERE accountKey = :accountKey AND isOldPlainFile = 1 AND kind = :kind")
    suspend fun oldPlainUuids(kind: String, accountKey: String): List<String>

    suspend fun oldPlainUuids(kind: String): List<String> = oldPlainUuids(kind, "")

    @Query(
        "SELECT (SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) + COALESCE(SUM(deletedAt), 0) + " +
            "COALESCE(SUM(CASE mediaStorage WHEN 'ONLINE_ONLY' THEN 1 WHEN 'ONLINE_ONLY_LARGE' THEN 2 ELSE 0 END), 0) + " +
            "COALESCE(SUM(COALESCE(LENGTH(icon), 0) * 131 + COALESCE(UNICODE(SUBSTR(icon, 1, 1)), 0) * 3 + " +
            "COALESCE(UNICODE(SUBSTR(icon, 2, 1)), 0) * 5 + COALESCE(UNICODE(SUBSTR(icon, 3, 1)), 0) * 7 + " +
            "COALESCE(UNICODE(SUBSTR(icon, 4, 1)), 0) * 11 + COALESCE(LENGTH(iconColor), 0) * 173 + " +
            "COALESCE(UNICODE(SUBSTR(iconColor, 1, 1)), 0) * 13 + COALESCE(UNICODE(SUBSTR(iconColor, 2, 1)), 0) * 19), 0) + " +
            "COALESCE(SUM(COALESCE(folderId, 0) * 31 + COALESCE(containerId, 0) * 17 + id * (COALESCE(folderId, 0) + COALESCE(containerId, 0) * 3)), 0) + " +
            "COALESCE(SUM(id * (position + 1) * 13), 0) FROM note) + " +
            "(SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) + COALESCE(SUM(deletedAt), 0) + " +
            "COALESCE(SUM(COALESCE(containerId, 0) * 31 + COALESCE(spaceId, 0) * 17 + id * (COALESCE(containerId, 0) + COALESCE(spaceId, 0) * 3)), 0) + " +
            "COALESCE(SUM(id * (position + 1) * 29), 0) FROM folder) + " +
            "(SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) + COALESCE(SUM(deletedAt), 0) + " +
            "COALESCE(SUM(id * (position + 1) * 41), 0) FROM container) + " +
            "(SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) + COALESCE(SUM(deletedAt), 0) + " +
            "COALESCE(SUM(CASE WHEN uuid = '$SHARED_WITH_ME_SPACE_UUID' THEN 0 ELSE id * (position + 1) * 53 END), 0) FROM space)"
    )
    fun changes(): Flow<Long>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM note WHERE folderId = :folderId")
    suspend fun nextNotePosition(folderId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM note WHERE folderId IS NULL AND containerId = :containerId")
    suspend fun nextNotePositionInContainer(containerId: Long): Int

    suspend fun nextNotePosition(place: NotePlace): Int = when (place) {
        is NotePlace.Folder -> nextNotePosition(place.folderId)
        is NotePlace.Container -> nextNotePositionInContainer(place.containerId)
    }

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM folder WHERE containerId = :containerId")
    suspend fun nextFolderPositionInContainer(containerId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM folder WHERE containerId IS NULL AND spaceId IS :spaceId")
    suspend fun nextRootFolderPosition(spaceId: Long?): Int

    suspend fun nextFolderPosition(containerId: Long?, spaceId: Long? = null): Int =
        if (containerId != null) nextFolderPositionInContainer(containerId) else nextRootFolderPosition(spaceId)

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM container WHERE spaceId IS :spaceId")
    suspend fun nextContainerPosition(spaceId: Long?): Int

    suspend fun nextContainerPosition(): Int = nextContainerPosition(null)

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM space")
    suspend fun nextSpacePosition(): Int

    @Query("UPDATE space SET position = :position WHERE id = :id AND position != :position")
    suspend fun writeSpacePosition(id: Long, position: Int)

    @Query("UPDATE container SET position = :position WHERE id = :id AND position != :position")
    suspend fun writeContainerPosition(id: Long, position: Int)

    @Query("UPDATE folder SET position = :position WHERE id = :id AND position != :position")
    suspend fun writeFolderPosition(id: Long, position: Int)

    @Query("UPDATE note SET position = :position WHERE id = :id AND position != :position")
    suspend fun writeNotePosition(id: Long, position: Int)

    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    @Insert
    suspend fun insertContainer(container: ContainerEntity): Long

    @Insert
    suspend fun insertSpace(space: SpaceEntity): Long

    @Query(
        "UPDATE note SET title = :title, content = :content, folderId = :folderId, containerId = :containerId, " +
            "deletedAt = :deletedAt, updatedInstant = :updatedAt WHERE id = :id AND title = :readTitle AND content = :readContent " +
            "AND folderId IS :readFolderId AND containerId IS :readContainerId AND deletedAt IS :readDeletedAt AND sealedHead IS NULL"
    )
    suspend fun updateNoteIfUnchanged(
        id: Long,
        title: String,
        content: String,
        folderId: Long?,
        containerId: Long?,
        deletedAt: Long?,
        updatedAt: Long,
        readTitle: String,
        readContent: String,
        readFolderId: Long?,
        readContainerId: Long?,
        readDeletedAt: Long?,
    ): Int

    @Query(
        "UPDATE note SET title = :title, content = :content, folderId = :folderId, containerId = :containerId, " +
            "deletedAt = :deletedAt, updatedInstant = :updatedAt, mediaStorage = :mediaStorage, icon = :icon, iconColor = :iconColor " +
            "WHERE id = :id AND title = :readTitle AND content = :readContent " +
            "AND folderId IS :readFolderId AND containerId IS :readContainerId AND deletedAt IS :readDeletedAt " +
            "AND mediaStorage = :readMediaStorage AND icon IS :readIcon AND iconColor IS :readIconColor AND sealedHead IS NULL"
    )
    suspend fun updateNoteWithStorageIfUnchanged(
        id: Long,
        title: String,
        content: String,
        folderId: Long?,
        containerId: Long?,
        deletedAt: Long?,
        updatedAt: Long,
        mediaStorage: String,
        readTitle: String,
        readContent: String,
        readFolderId: Long?,
        readContainerId: Long?,
        readDeletedAt: Long?,
        readMediaStorage: String,
        icon: String? = null,
        iconColor: String? = null,
        readIcon: String? = null,
        readIconColor: String? = null,
    ): Int

    @Query("DELETE FROM note WHERE id = :id AND deletedAt IS NOT NULL AND content = :readContent AND title = :readTitle AND sealedHead IS NULL")
    suspend fun deleteTrashedNoteIfUnchanged(id: Long, readTitle: String, readContent: String): Int

    @Query(
        "DELETE FROM note WHERE id = :id AND title = :readTitle AND content = :readContent " +
            "AND updatedInstant = :readUpdatedAt AND deletedAt IS NULL AND sealedHead IS NULL"
    )
    suspend fun deleteUntouchedNoteIfUnchanged(id: Long, readTitle: String, readContent: String, readUpdatedAt: Long): Int

    @Query(
        "UPDATE folder SET name = :name, deletedAt = :deletedAt, containerId = :containerId, spaceId = :spaceId, updatedInstant = :updatedAt " +
            "WHERE id = :id AND name = :readName AND deletedAt IS :readDeletedAt AND containerId IS :readContainerId AND spaceId IS :readSpaceId AND sealedHead IS NULL"
    )
    suspend fun updateFolderIfUnchangedInSpace(
        id: Long,
        name: String,
        deletedAt: Long?,
        containerId: Long?,
        spaceId: Long?,
        updatedAt: Long,
        readName: String,
        readDeletedAt: Long?,
        readContainerId: Long?,
        readSpaceId: Long?,
    ): Int

    @Query(
        "UPDATE folder SET name = :name, deletedAt = :deletedAt, containerId = :containerId, updatedInstant = :updatedAt " +
            "WHERE id = :id AND name = :readName AND deletedAt IS :readDeletedAt AND containerId IS :readContainerId AND sealedHead IS NULL"
    )
    suspend fun updateFolderIfUnchanged(
        id: Long,
        name: String,
        deletedAt: Long?,
        containerId: Long?,
        updatedAt: Long,
        readName: String,
        readDeletedAt: Long?,
        readContainerId: Long?,
    ): Int

    @Query(
        "UPDATE container SET name = :name, color = :color, deletedAt = :deletedAt, spaceId = :spaceId, updatedInstant = :updatedAt " +
            "WHERE id = :id AND name = :readName AND color = :readColor AND deletedAt IS :readDeletedAt AND spaceId IS :readSpaceId"
    )
    suspend fun updateContainerIfUnchangedInSpace(
        id: Long,
        name: String,
        color: ContainerColor,
        deletedAt: Long?,
        spaceId: Long?,
        updatedAt: Long,
        readName: String,
        readColor: ContainerColor,
        readDeletedAt: Long?,
        readSpaceId: Long?,
    ): Int

    @Query(
        "UPDATE container SET name = :name, color = :color, deletedAt = :deletedAt, updatedInstant = :updatedAt " +
            "WHERE id = :id AND name = :readName AND color = :readColor AND deletedAt IS :readDeletedAt"
    )
    suspend fun updateContainerIfUnchanged(
        id: Long,
        name: String,
        color: ContainerColor,
        deletedAt: Long?,
        updatedAt: Long,
        readName: String,
        readColor: ContainerColor,
        readDeletedAt: Long?,
    ): Int

    @Query(
        "UPDATE space SET name = :name, accentColor = :accentColor, position = :position, deletedAt = :deletedAt, updatedInstant = :updatedAt " +
            "WHERE id = :id AND name = :readName AND accentColor IS :readAccentColor AND position = :readPosition AND deletedAt IS :readDeletedAt"
    )
    suspend fun updateSpaceIfUnchanged(
        id: Long,
        name: String,
        accentColor: AccentColor?,
        position: Int,
        deletedAt: Long?,
        updatedAt: Long,
        readName: String,
        readAccentColor: AccentColor?,
        readPosition: Int,
        readDeletedAt: Long?,
    ): Int

    @Query("DELETE FROM folder WHERE id = :id AND NOT EXISTS (SELECT 1 FROM note WHERE note.folderId = :id)")
    suspend fun deleteFolderIfEmpty(id: Long): Int

    @Query(
        "DELETE FROM container WHERE id = :id AND NOT EXISTS (SELECT 1 FROM folder WHERE folder.containerId = :id) " +
            "AND NOT EXISTS (SELECT 1 FROM note WHERE note.containerId = :id)"
    )
    suspend fun deleteContainerIfEmpty(id: Long): Int

    @Query(
        "DELETE FROM space WHERE id = :id AND NOT EXISTS (SELECT 1 FROM container WHERE container.spaceId = :id) " +
            "AND NOT EXISTS (SELECT 1 FROM folder WHERE folder.spaceId = :id)"
    )
    suspend fun deleteSpaceIfEmpty(id: Long): Int

    @Query(
        "UPDATE folder SET deletedAt = NULL, updatedInstant = CASE WHEN sealedHead IS NULL THEN :updatedAt ELSE 0 END WHERE deletedAt IS NOT NULL " +
            "AND EXISTS (SELECT 1 FROM note WHERE note.folderId = folder.id AND note.deletedAt IS NULL)"
    )
    suspend fun restoreFoldersOfLiveNotesOnly(updatedAt: Long)

    @Query(
        "UPDATE container SET deletedAt = NULL, updatedInstant = :updatedAt WHERE deletedAt IS NOT NULL " +
            "AND (EXISTS (SELECT 1 FROM folder WHERE folder.containerId = container.id AND folder.deletedAt IS NULL) " +
            "OR EXISTS (SELECT 1 FROM note WHERE note.containerId = container.id AND note.deletedAt IS NULL))"
    )
    suspend fun restoreContainersOfLiveRows(updatedAt: Long)

    @Query(
        "UPDATE space SET deletedAt = NULL, updatedInstant = :updatedAt WHERE deletedAt IS NOT NULL " +
            "AND (EXISTS (SELECT 1 FROM container WHERE container.spaceId = space.id AND container.deletedAt IS NULL) " +
            "OR EXISTS (SELECT 1 FROM folder WHERE folder.spaceId = space.id AND folder.deletedAt IS NULL))"
    )
    suspend fun restoreSpacesOfLiveRows(updatedAt: Long)

    @Transaction
    suspend fun restoreFoldersOfLiveNotes(updatedAt: Long) {
        restoreFoldersOfLiveNotesOnly(updatedAt)
        restoreContainersOfLiveRows(updatedAt)
        restoreSpacesOfLiveRows(updatedAt)
    }

    @Query(
        "UPDATE note SET title = :title, content = :content, folderId = :folderId, containerId = :containerId, " +
            "deletedAt = :deletedAt, updatedInstant = :updatedAt, position = :position, " +
            "mediaStorage = :mediaStorage, icon = :icon, iconColor = :iconColor " +
            "WHERE uuid = :uuid AND sealedHead IS NULL"
    )
    suspend fun relocateNoteByUuid(
        uuid: String,
        folderId: Long?,
        containerId: Long?,
        title: String,
        content: String,
        deletedAt: Long?,
        updatedAt: Long,
        position: Int,
        mediaStorage: String,
        icon: String?,
        iconColor: String?,
    ): Int

    @Query(
        "UPDATE folder SET name = :name, deletedAt = :deletedAt, containerId = :containerId, spaceId = :spaceId, " +
            "updatedInstant = :updatedAt, position = :position WHERE uuid = :uuid AND sealedHead IS NULL"
    )
    suspend fun relocateFolderByUuid(
        uuid: String,
        name: String,
        deletedAt: Long?,
        containerId: Long?,
        spaceId: Long?,
        updatedAt: Long,
        position: Int,
    ): Int

    @Query(
        "UPDATE container SET name = :name, color = :color, deletedAt = :deletedAt, spaceId = :spaceId, " +
            "updatedInstant = :updatedAt, position = :position WHERE uuid = :uuid AND isEncrypted = 0"
    )
    suspend fun relocateContainerByUuid(
        uuid: String,
        name: String,
        color: ContainerColor,
        deletedAt: Long?,
        spaceId: Long?,
        updatedAt: Long,
        position: Int,
    ): Int

    @Query(
        "SELECT EXISTS(SELECT 1 FROM folder WHERE containerId = :containerId AND deletedAt IS NULL)"
    )
    suspend fun hasLiveFoldersInContainer(containerId: Long): Boolean

    @Query(
        "SELECT EXISTS(SELECT 1 FROM note WHERE containerId = :containerId AND deletedAt IS NULL)"
    )
    suspend fun hasLiveDirectNotesInContainer(containerId: Long): Boolean

    @Query(
        "SELECT EXISTS(SELECT 1 FROM note WHERE folderId = :folderId AND deletedAt IS NULL)"
    )
    suspend fun hasLiveNotesInFolder(folderId: Long): Boolean

    @Query(
        "SELECT EXISTS(SELECT 1 FROM container WHERE spaceId = :spaceId AND deletedAt IS NULL) " +
            "OR EXISTS(SELECT 1 FROM folder WHERE spaceId = :spaceId AND deletedAt IS NULL)"
    )
    suspend fun hasLiveChildrenInSpace(spaceId: Long): Boolean

    @Query("UPDATE folder SET deletedAt = :deletedAt, updatedInstant = :updatedAt WHERE id = :id AND sealedHead IS NULL AND deletedAt IS NULL")
    suspend fun softDeleteFolder(id: Long, deletedAt: Long, updatedAt: Long)

    @Query("UPDATE container SET deletedAt = :deletedAt, updatedInstant = :updatedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDeleteContainer(id: Long, deletedAt: Long, updatedAt: Long)

    @Query("UPDATE space SET deletedAt = :deletedAt, updatedInstant = :updatedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDeleteSpace(id: Long, deletedAt: Long, updatedAt: Long)

    // ---- SYNC ROWS ----

    @Query("SELECT * FROM noteSync WHERE accountKey = :accountKey")
    suspend fun noteSyncRows(accountKey: String): List<NoteSyncEntity>
    suspend fun noteSyncRows(): List<NoteSyncEntity> = noteSyncRows("")

    @Query("SELECT * FROM noteSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun noteSyncRow(uuid: String, accountKey: String): NoteSyncEntity?
    suspend fun noteSyncRow(uuid: String): NoteSyncEntity? = noteSyncRow(uuid, "")

    @Upsert
    suspend fun upsertNoteSyncRow(row: NoteSyncEntity)

    @Query("DELETE FROM noteSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteNoteSyncRow(uuid: String, accountKey: String)
    suspend fun deleteNoteSyncRow(uuid: String) = deleteNoteSyncRow(uuid, "")

    @Query("DELETE FROM noteSync WHERE accountKey != :accountKey AND uuid = :uuid")
    suspend fun deleteNoteSyncRowInOtherAccounts(uuid: String, accountKey: String)

    @Query("DELETE FROM folderSync WHERE accountKey != :accountKey AND uuid = :uuid")
    suspend fun deleteFolderSyncRowInOtherAccounts(uuid: String, accountKey: String)

    @Query("DELETE FROM containerSync WHERE accountKey != :accountKey AND uuid = :uuid")
    suspend fun deleteContainerSyncRowInOtherAccounts(uuid: String, accountKey: String)

    @Query("SELECT * FROM folderSync WHERE accountKey = :accountKey")
    suspend fun folderSyncRows(accountKey: String): List<FolderSyncEntity>
    suspend fun folderSyncRows(): List<FolderSyncEntity> = folderSyncRows("")

    @Upsert
    suspend fun upsertFolderSyncRow(row: FolderSyncEntity)

    @Query("DELETE FROM folderSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteFolderSyncRow(uuid: String, accountKey: String)
    suspend fun deleteFolderSyncRow(uuid: String) = deleteFolderSyncRow(uuid, "")

    @Query("SELECT * FROM containerSync WHERE accountKey = :accountKey")
    suspend fun containerSyncRows(accountKey: String): List<ContainerSyncEntity>
    suspend fun containerSyncRows(): List<ContainerSyncEntity> = containerSyncRows("")

    @Upsert
    suspend fun upsertContainerSyncRow(row: ContainerSyncEntity)

    @Query("DELETE FROM containerSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteContainerSyncRow(uuid: String, accountKey: String)
    suspend fun deleteContainerSyncRow(uuid: String) = deleteContainerSyncRow(uuid, "")

    @Query("SELECT * FROM spaceSync WHERE accountKey = :accountKey")
    suspend fun spaceSyncRows(accountKey: String): List<SpaceSyncEntity>

    @Upsert
    suspend fun upsertSpaceSyncRow(row: SpaceSyncEntity)

    @Query("DELETE FROM spaceSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteSpaceSyncRow(uuid: String, accountKey: String)

    @Query("DELETE FROM spaceSync WHERE accountKey = :accountKey")
    suspend fun deleteAllSpaceSyncRows(accountKey: String)

    @Query("SELECT * FROM explorerOrderSync WHERE accountKey = :accountKey LIMIT 1")
    suspend fun explorerOrderSync(accountKey: String): ExplorerOrderSyncEntity?
    suspend fun explorerOrderSync(): ExplorerOrderSyncEntity? = explorerOrderSync("")

    @Upsert
    suspend fun upsertExplorerOrderSync(row: ExplorerOrderSyncEntity)

    @Query("DELETE FROM explorerOrderSync WHERE accountKey = :accountKey")
    suspend fun deleteExplorerOrderSync(accountKey: String)
    suspend fun deleteExplorerOrderSync() = deleteExplorerOrderSync("")

    @Query("DELETE FROM containerSync WHERE accountKey = :accountKey")
    suspend fun deleteAllContainerSyncRows(accountKey: String)
    suspend fun deleteAllContainerSyncRows() = deleteAllContainerSyncRows("")

    @Query("DELETE FROM noteSync WHERE accountKey = :accountKey")
    suspend fun deleteAllNoteSyncRows(accountKey: String)
    suspend fun deleteAllNoteSyncRows() = deleteAllNoteSyncRows("")

    @Query("DELETE FROM folderSync WHERE accountKey = :accountKey")
    suspend fun deleteAllFolderSyncRows(accountKey: String)
    suspend fun deleteAllFolderSyncRows() = deleteAllFolderSyncRows("")

    @Query("UPDATE driveConflict SET driveFileId = NULL WHERE accountKey = :accountKey")
    suspend fun detachConflictsFromTheirFiles(accountKey: String)
    suspend fun detachConflictsFromTheirFiles() = detachConflictsFromTheirFiles("")

    @Transaction
    suspend fun startOverWithRoot(rootFolderId: String, accountKey: String = "") {
        deleteAllNoteSyncRows(accountKey)
        deleteAllFolderSyncRows(accountKey)
        deleteAllContainerSyncRows(accountKey)
        deleteAllSpaceSyncRows(accountKey)
        deleteExplorerOrderSync(accountKey)
        detachConflictsFromTheirFiles(accountKey)
        clearRemoteFiles(accountKey)
        setAccountRoot(DriveAccountRootEntity(accountKey = accountKey, rootFolderId = rootFolderId))
    }

    @Query("SELECT rootFolderId FROM driveAccountRoot WHERE accountKey = :accountKey")
    suspend fun rootFolderId(accountKey: String): String?
    suspend fun rootFolderId(): String? = rootFolderId("")

    @Query("SELECT rootFolderId FROM driveAccountRoot WHERE accountKey = :accountKey")
    fun rootFolderIdFlow(accountKey: String): Flow<String?>
    fun rootFolderIdFlow(): Flow<String?> = rootFolderIdFlow("")

    @Upsert
    suspend fun setAccountRoot(root: DriveAccountRootEntity)

    @Query("SELECT * FROM driveAccountRoot WHERE accountKey = :accountKey")
    suspend fun accountRoot(accountKey: String): DriveAccountRootEntity?
    suspend fun accountRoot(): DriveAccountRootEntity? = accountRoot("")

    @Query("UPDATE driveAccountRoot SET changePageToken = :changePageToken WHERE accountKey = :accountKey")
    suspend fun updateChangePageToken(accountKey: String, changePageToken: String?)
    suspend fun updateChangePageToken(changePageToken: String?) = updateChangePageToken("", changePageToken)

    @Query("UPDATE driveAccountRoot SET attachmentsCacheSeeded = :seeded WHERE accountKey = :accountKey")
    suspend fun markAttachmentsCacheSeeded(accountKey: String, seeded: Boolean)
    suspend fun markAttachmentsCacheSeeded(seeded: Boolean) = markAttachmentsCacheSeeded("", seeded)

    // ---- REMOTE FILE METADATA CACHE ----

    @Query("SELECT * FROM driveRemoteFile WHERE accountKey = :accountKey")
    suspend fun remoteFiles(accountKey: String): List<DriveRemoteFileEntity>
    suspend fun remoteFiles(): List<DriveRemoteFileEntity> = remoteFiles("")

    @Query("SELECT * FROM driveRemoteFile WHERE accountKey = :accountKey AND kind IN (:kinds)")
    suspend fun remoteFilesByKindsRaw(accountKey: String, kinds: List<String>): List<DriveRemoteFileEntity>

    suspend fun remoteFilesByKinds(accountKey: String, kinds: List<String>): List<DriveRemoteFileEntity> =
        if (kinds.isEmpty()) emptyList() else remoteFilesByKindsRaw(accountKey, kinds)

    suspend fun remoteFilesByKinds(kinds: List<String>): List<DriveRemoteFileEntity> =
        remoteFilesByKinds("", kinds)

    @Query("SELECT * FROM driveRemoteFile WHERE trashed = 0 AND kind IN (:kinds)")
    suspend fun allLiveRemoteFilesByKindsRaw(kinds: List<String>): List<DriveRemoteFileEntity>

    suspend fun allLiveRemoteFilesByKinds(kinds: List<String>): List<DriveRemoteFileEntity> =
        if (kinds.isEmpty()) emptyList() else allLiveRemoteFilesByKindsRaw(kinds)

    @Query("SELECT * FROM driveRemoteFile WHERE accountKey = :accountKey AND fileId = :fileId")
    suspend fun remoteFile(accountKey: String, fileId: String): DriveRemoteFileEntity?
    suspend fun remoteFile(fileId: String): DriveRemoteFileEntity? = remoteFile("", fileId)

    @Upsert
    suspend fun upsertRemoteFilesRaw(files: List<DriveRemoteFileEntity>)

    suspend fun upsertRemoteFiles(files: List<DriveRemoteFileEntity>) {
        if (files.isNotEmpty()) upsertRemoteFilesRaw(files)
    }

    @Query("DELETE FROM driveRemoteFile WHERE accountKey = :accountKey AND fileId IN (:fileIds)")
    suspend fun deleteRemoteFilesRaw(accountKey: String, fileIds: List<String>)

    suspend fun deleteRemoteFiles(accountKey: String, fileIds: List<String>) {
        if (fileIds.isEmpty()) return
        fileIds.chunked(500).forEach { chunk -> deleteRemoteFilesRaw(accountKey, chunk) }
    }

    suspend fun deleteRemoteFiles(fileIds: List<String>) = deleteRemoteFiles("", fileIds)

    @Query("DELETE FROM driveRemoteFile WHERE accountKey = :accountKey AND kind IN (:kinds)")
    suspend fun deleteRemoteFilesByKindsRaw(accountKey: String, kinds: List<String>)

    suspend fun deleteRemoteFilesByKinds(accountKey: String, kinds: List<String>) {
        if (kinds.isNotEmpty()) deleteRemoteFilesByKindsRaw(accountKey, kinds)
    }

    suspend fun deleteRemoteFilesByKinds(kinds: List<String>) = deleteRemoteFilesByKinds("", kinds)

    @Query("DELETE FROM driveRemoteFile WHERE accountKey = :accountKey")
    suspend fun clearRemoteFiles(accountKey: String)
    suspend fun clearRemoteFiles() = clearRemoteFiles("")

    @Transaction
    suspend fun replaceRemoteFilesByKinds(accountKey: String, kinds: List<String>, files: List<DriveRemoteFileEntity>) {
        deleteRemoteFilesByKinds(accountKey, kinds)
        if (files.isNotEmpty()) upsertRemoteFiles(files)
    }

    suspend fun replaceRemoteFilesByKinds(kinds: List<String>, files: List<DriveRemoteFileEntity>) =
        replaceRemoteFilesByKinds("", kinds, files)

    // ---- CONFLICTS ----

    @Query("SELECT * FROM driveConflict ORDER BY localMillis DESC")
    suspend fun allConflicts(): List<DriveConflictEntity>

    @Query("SELECT * FROM driveConflict ORDER BY localMillis DESC")
    fun conflictsFlow(): Flow<List<DriveConflictEntity>>

    @Query("SELECT * FROM driveConflict WHERE accountKey = :accountKey ORDER BY localMillis DESC")
    fun conflictsFlow(accountKey: String): Flow<List<DriveConflictEntity>>

    @Query("SELECT * FROM driveConflict WHERE accountKey = :accountKey")
    suspend fun conflicts(accountKey: String): List<DriveConflictEntity>
    suspend fun conflicts(): List<DriveConflictEntity> = conflicts("")

    @Query("SELECT * FROM driveConflict WHERE accountKey = :accountKey AND noteUuid = :uuid")
    suspend fun conflict(uuid: String, accountKey: String): DriveConflictEntity?
    suspend fun conflict(uuid: String): DriveConflictEntity? = conflict(uuid, "")

    @Upsert
    suspend fun upsertConflict(conflict: DriveConflictEntity)

    @Query("DELETE FROM driveConflict WHERE accountKey = :accountKey AND noteUuid = :uuid")
    suspend fun deleteConflict(uuid: String, accountKey: String)
    suspend fun deleteConflict(uuid: String) = deleteConflict(uuid, "")
}
