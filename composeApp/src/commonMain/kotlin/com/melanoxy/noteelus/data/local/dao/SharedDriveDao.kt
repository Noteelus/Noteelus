package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedRemoteItemEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SharedDriveDao {

    // ---- OUTGOING PUBLIC SHARES ----

    @Query("SELECT * FROM sharedOut ORDER BY sharedAtMillis DESC")
    fun sharedOutFlow(): Flow<List<SharedOutEntity>>

    @Query("SELECT * FROM sharedOut")
    suspend fun allSharedOut(): List<SharedOutEntity>

    @Query("SELECT * FROM sharedOut WHERE accountKey = :accountKey AND itemKind = :itemKind AND itemUuid = :itemUuid")
    suspend fun sharedOut(accountKey: String, itemKind: String, itemUuid: String): SharedOutEntity?

    @Upsert
    suspend fun upsertSharedOut(entity: SharedOutEntity)

    @Query("DELETE FROM sharedOut WHERE accountKey = :accountKey AND itemKind = :itemKind AND itemUuid = :itemUuid")
    suspend fun deleteSharedOut(accountKey: String, itemKind: String, itemUuid: String)

    // ---- INCOMING CONNECTED SHARED LINKS ----

    @Query("SELECT * FROM sharedLink ORDER BY id ASC")
    fun sharedLinksFlow(): Flow<List<SharedLinkEntity>>

    @Query("SELECT * FROM sharedLink ORDER BY id ASC")
    suspend fun allSharedLinks(): List<SharedLinkEntity>

    @Query("SELECT * FROM sharedLink WHERE id = :id")
    suspend fun sharedLinkById(id: Long): SharedLinkEntity?

    @Query("SELECT * FROM sharedLink WHERE driveFileId = :driveFileId")
    suspend fun sharedLinkByDriveFileId(driveFileId: String): SharedLinkEntity?

    @Insert
    suspend fun insertSharedLink(entity: SharedLinkEntity): Long

    @Upsert
    suspend fun upsertSharedLink(entity: SharedLinkEntity): Long

    @Query("DELETE FROM sharedLink WHERE id = :id")
    suspend fun deleteSharedLink(id: Long)

    // ---- REMOTE BASELINE ITEMS ----

    @Query("SELECT * FROM sharedRemoteItem WHERE sharedLinkId = :sharedLinkId")
    suspend fun remoteItems(sharedLinkId: Long): List<SharedRemoteItemEntity>

    @Query("SELECT * FROM sharedRemoteItem")
    suspend fun allRemoteItems(): List<SharedRemoteItemEntity>

    @Query("SELECT * FROM sharedRemoteItem WHERE sharedLinkId = :sharedLinkId AND driveFileId = :driveFileId")
    suspend fun remoteItem(sharedLinkId: Long, driveFileId: String): SharedRemoteItemEntity?

    @Upsert
    suspend fun upsertRemoteItem(item: SharedRemoteItemEntity)

    @Query("DELETE FROM sharedRemoteItem WHERE sharedLinkId = :sharedLinkId AND driveFileId = :driveFileId")
    suspend fun deleteRemoteItem(sharedLinkId: Long, driveFileId: String)

    @Query("DELETE FROM sharedRemoteItem WHERE sharedLinkId = :sharedLinkId")
    suspend fun deleteRemoteItemsForLink(sharedLinkId: Long)

    // ---- READ-ONLY GUARD & LOCAL MATERIALIZED ITEMS ----

    // All local note IDs belonging to connected shared links where canEdit == 0.
    @Query(
        "SELECT note.id FROM $NOTE_TABLE_NAME AS note " +
            "WHERE note.deletedAt IS NULL AND (" +
            "note.id IN (SELECT localNoteId FROM sharedLink WHERE canEdit = 0 AND localNoteId IS NOT NULL) " +
            "OR note.id IN (SELECT sri.localId FROM sharedRemoteItem AS sri INNER JOIN sharedLink AS sl ON sl.id = sri.sharedLinkId WHERE sl.canEdit = 0 AND sri.kind = '$SHARED_KIND_NOTE') " +
            "OR note.folderId IN (SELECT localFolderId FROM sharedLink WHERE canEdit = 0 AND localFolderId IS NOT NULL) " +
            "OR note.folderId IN (SELECT sri.localId FROM sharedRemoteItem AS sri INNER JOIN sharedLink AS sl ON sl.id = sri.sharedLinkId WHERE sl.canEdit = 0 AND sri.kind = '$SHARED_KIND_FOLDER') " +
            "OR note.containerId IN (SELECT localContainerId FROM sharedLink WHERE canEdit = 0 AND localContainerId IS NOT NULL) " +
            "OR note.folderId IN (SELECT f.id FROM $FOLDER_TABLE_NAME AS f INNER JOIN sharedLink AS sl ON sl.localContainerId = f.containerId WHERE sl.canEdit = 0)" +
            ")"
    )
    fun readOnlySharedNoteIdsFlow(): Flow<List<Long>>

    // All local note IDs belonging to ANY connected shared link (read-only or collaborative).
    @Query(
        "SELECT note.id FROM $NOTE_TABLE_NAME AS note " +
            "WHERE note.deletedAt IS NULL AND (" +
            "note.id IN (SELECT localNoteId FROM sharedLink WHERE localNoteId IS NOT NULL) " +
            "OR note.id IN (SELECT localId FROM sharedRemoteItem WHERE kind = '$SHARED_KIND_NOTE') " +
            "OR note.folderId IN (SELECT localFolderId FROM sharedLink WHERE localFolderId IS NOT NULL) " +
            "OR note.folderId IN (SELECT localId FROM sharedRemoteItem WHERE kind = '$SHARED_KIND_FOLDER') " +
            "OR note.containerId IN (SELECT localContainerId FROM sharedLink WHERE localContainerId IS NOT NULL) " +
            "OR note.folderId IN (SELECT f.id FROM $FOLDER_TABLE_NAME AS f INNER JOIN sharedLink AS sl ON sl.localContainerId = f.containerId)" +
            ")"
    )
    suspend fun allSharedNoteIds(): List<Long>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE id = :id")
    suspend fun noteById(id: Long): NoteEntity?

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE id = :id")
    suspend fun folderById(id: Long): FolderEntity?

    @Query("SELECT * FROM $CONTAINER_TABLE_NAME WHERE id = :id")
    suspend fun containerById(id: Long): ContainerEntity?

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL ORDER BY position, id")
    suspend fun liveNotesInFolder(folderId: Long): List<NoteEntity>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId AND deletedAt IS NULL ORDER BY position, id")
    suspend fun liveNotesInContainer(containerId: Long): List<NoteEntity>

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE containerId = :containerId AND deletedAt IS NULL ORDER BY position, id")
    suspend fun liveFoldersInContainer(containerId: Long): List<FolderEntity>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId")
    suspend fun allNotesInFolder(folderId: Long): List<NoteEntity>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId")
    suspend fun allNotesInContainer(containerId: Long): List<NoteEntity>

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE containerId = :containerId")
    suspend fun allFoldersInContainer(containerId: Long): List<FolderEntity>

    @Query("UPDATE $NOTE_TABLE_NAME SET title = :title, content = :content, folderId = :folderId, containerId = :containerId, deletedAt = :deletedAt, updatedInstant = :updatedAt WHERE id = :id")
    suspend fun updateNoteFromShared(
        id: Long,
        title: String,
        content: String,
        folderId: Long?,
        containerId: Long?,
        deletedAt: Long?,
        updatedAt: Long,
    )

    @Query("UPDATE $FOLDER_TABLE_NAME SET name = :name, deletedAt = :deletedAt, updatedInstant = :updatedAt WHERE id = :id")
    suspend fun updateFolderFromShared(id: Long, name: String, deletedAt: Long?, updatedAt: Long)

    @Query("UPDATE $CONTAINER_TABLE_NAME SET name = :name, deletedAt = :deletedAt, updatedInstant = :updatedAt WHERE id = :id")
    suspend fun updateContainerFromShared(id: Long, name: String, deletedAt: Long?, updatedAt: Long)

    @Query("DELETE FROM $NOTE_TABLE_NAME WHERE id = :id")
    suspend fun hardDeleteNote(id: Long)

    @Query("DELETE FROM $FOLDER_TABLE_NAME WHERE id = :id")
    suspend fun hardDeleteFolder(id: Long)

    @Query("DELETE FROM $CONTAINER_TABLE_NAME WHERE id = :id")
    suspend fun hardDeleteContainer(id: Long)
}
