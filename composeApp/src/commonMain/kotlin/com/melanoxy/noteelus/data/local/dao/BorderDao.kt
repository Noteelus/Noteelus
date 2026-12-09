package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedSyncEntity

@Dao
interface BorderDao {

    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = '', content = '', " +
            "creationInstant = 0, updatedInstant = 0, icon = NULL, iconColor = NULL, sealedHead = :head, sealedBody = :body WHERE id = :noteId"
    )
    suspend fun placeSealedNote(noteId: Long, folderId: Long?, containerId: Long?, position: Int, head: ByteArray, body: ByteArray): Int

    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = :title, content = :content, " +
            "creationInstant = :created, updatedInstant = :edited, mediaStorage = :mediaStorage, icon = :icon, iconColor = :iconColor, sealedHead = NULL, sealedBody = NULL WHERE id = :noteId"
    )
    suspend fun placeOpenedNote(
        noteId: Long,
        folderId: Long?,
        containerId: Long?,
        position: Int,
        title: String,
        content: String,
        created: Long,
        edited: Long,
        mediaStorage: String = com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_LOCAL,
        icon: String? = null,
        iconColor: String? = null,
    ): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, spaceId = NULL, position = :position, name = '', creationInstant = 0, updatedInstant = 0, " +
            "sealedHead = :head WHERE id = :folderId"
    )
    suspend fun placeSealedFolder(folderId: Long, containerId: Long, position: Int, head: ByteArray): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, spaceId = :spaceId, position = :position, name = :name, creationInstant = :created, " +
            "updatedInstant = :edited, sealedHead = NULL WHERE id = :folderId"
    )
    suspend fun placeOpenedFolder(folderId: Long, containerId: Long?, position: Int, name: String, created: Long, edited: Long, spaceId: Long? = null): Int

    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = '', content = '', " +
            "creationInstant = 0, updatedInstant = 0, icon = NULL, iconColor = NULL, sealedHead = :head, sealedBody = :body, deletedAt = :deletedAt, waitsForSeal = 0 WHERE id = :noteId"
    )
    suspend fun placeSealedNoteAt(noteId: Long, folderId: Long?, containerId: Long?, position: Int, head: ByteArray, body: ByteArray, deletedAt: Long?): Int

    @Query("UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, waitsForSeal = 1 WHERE id = :noteId")
    suspend fun placeWaitingNote(noteId: Long, folderId: Long?, containerId: Long?, position: Int): Int

    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = :title, content = :content, " +
            "creationInstant = :created, updatedInstant = :edited, mediaStorage = :mediaStorage, icon = :icon, iconColor = :iconColor, sealedHead = NULL, sealedBody = NULL, deletedAt = :deletedAt, waitsForSeal = 0 " +
            "WHERE id = :noteId"
    )
    suspend fun placeOpenedNoteAt(
        noteId: Long, folderId: Long?, containerId: Long?, position: Int, title: String, content: String, created: Long, edited: Long, deletedAt: Long?,
        mediaStorage: String = com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_LOCAL,
        icon: String? = null, iconColor: String? = null,
    ): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, spaceId = NULL, position = :position, name = '', creationInstant = 0, updatedInstant = 0, " +
            "sealedHead = :head, deletedAt = :deletedAt, waitsForSeal = 0 WHERE id = :folderId"
    )
    suspend fun placeSealedFolderAt(folderId: Long, containerId: Long, position: Int, head: ByteArray, deletedAt: Long?): Int

    @Query("UPDATE folder SET containerId = :containerId, spaceId = NULL, position = :position, waitsForSeal = 1 WHERE id = :folderId")
    suspend fun placeWaitingFolder(folderId: Long, containerId: Long, position: Int): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, spaceId = :spaceId, position = :position, name = :name, creationInstant = :created, " +
            "updatedInstant = :edited, sealedHead = NULL, deletedAt = :deletedAt, waitsForSeal = 0 WHERE id = :folderId"
    )
    suspend fun placeOpenedFolderAt(folderId: Long, containerId: Long?, position: Int, name: String, created: Long, edited: Long, deletedAt: Long?, spaceId: Long? = null): Int

    @Query("UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position WHERE id = :noteId AND sealedHead IS NULL")
    suspend fun movePlainNote(noteId: Long, folderId: Long?, containerId: Long?, position: Int): Int

    @Query("SELECT * FROM note WHERE folderId = :folderId ORDER BY id")
    suspend fun everyNoteOf(folderId: Long): List<NoteEntity>

    @Query(
        "SELECT LOWER(COALESCE(space.driveAccountEmail, '')) FROM note " +
            "LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "LEFT JOIN space ON space.id = COALESCE(container.spaceId, folder.spaceId) " +
            "WHERE note.uuid = :uuid"
    )
    suspend fun accountKeyOfNoteUuid(uuid: String): String?

    @Query(
        "SELECT LOWER(COALESCE(space.driveAccountEmail, '')) FROM folder " +
            "LEFT JOIN container ON container.id = folder.containerId " +
            "LEFT JOIN space ON space.id = COALESCE(container.spaceId, folder.spaceId) " +
            "WHERE folder.uuid = :uuid"
    )
    suspend fun accountKeyOfFolderUuid(uuid: String): String?

    // ---- WHAT DRIVE KEPT OF ONE ROW ----

    @Query("SELECT * FROM noteSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun noteSyncRow(uuid: String, accountKey: String): NoteSyncEntity?
    suspend fun noteSyncRow(uuid: String): NoteSyncEntity? = noteSyncRow(uuid, "")

    @Query("DELETE FROM noteSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteNoteSyncRow(uuid: String, accountKey: String)
    suspend fun deleteNoteSyncRow(uuid: String) = deleteNoteSyncRow(uuid, "")

    @Upsert
    suspend fun upsertNoteSyncRow(row: NoteSyncEntity)

    @Query("SELECT * FROM folderSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun folderSyncRow(uuid: String, accountKey: String): FolderSyncEntity?
    suspend fun folderSyncRow(uuid: String): FolderSyncEntity? = folderSyncRow(uuid, "")

    @Query("DELETE FROM folderSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteFolderSyncRow(uuid: String, accountKey: String)
    suspend fun deleteFolderSyncRow(uuid: String) = deleteFolderSyncRow(uuid, "")

    @Upsert
    suspend fun upsertFolderSyncRow(row: FolderSyncEntity)

    @Query("SELECT * FROM sealedSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun sealedSyncRow(uuid: String, accountKey: String): SealedSyncEntity?
    suspend fun sealedSyncRow(uuid: String): SealedSyncEntity? = sealedSyncRow(uuid, "")

    @Query("DELETE FROM sealedSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteSealedSyncRow(uuid: String, accountKey: String)
    suspend fun deleteSealedSyncRow(uuid: String) = deleteSealedSyncRow(uuid, "")

    @Query("DELETE FROM sealedConflict WHERE accountKey = :accountKey AND noteUuid = :uuid")
    suspend fun deleteSealedConflict(uuid: String, accountKey: String)
    suspend fun deleteSealedConflict(uuid: String) = deleteSealedConflict(uuid, "")
}
