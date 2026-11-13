package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedSyncEntity

// The writes of a note or a folder crossing the border of an encrypted container (docs/design/
// encrypted-containers.md, §5, lot K4), for the vault's border alone. A row crossing changes its
// place and its columns in ONE write: the database's triggers (SealedRowsGuard) refuse a sealed row
// in a plain place and a plain row in an encrypted one, so that no half-way row is ever stored
@Dao
interface BorderDao {

    // Into an encrypted container: its place, its clear columns emptied, its head and body sealed
    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = '', content = '', " +
            "creationInstant = 0, updatedInstant = 0, sealedHead = :head, sealedBody = :body WHERE id = :noteId"
    )
    suspend fun placeSealedNote(noteId: Long, folderId: Long?, containerId: Long?, position: Int, head: ByteArray, body: ByteArray): Int

    // Out to a plain place: its place, its title, text and dates in clear, nothing sealed
    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = :title, content = :content, " +
            "creationInstant = :created, updatedInstant = :edited, sealedHead = NULL, sealedBody = NULL WHERE id = :noteId"
    )
    suspend fun placeOpenedNote(noteId: Long, folderId: Long?, containerId: Long?, position: Int, title: String, content: String, created: Long, edited: Long): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, position = :position, name = '', creationInstant = 0, updatedInstant = 0, " +
            "sealedHead = :head WHERE id = :folderId"
    )
    suspend fun placeSealedFolder(folderId: Long, containerId: Long, position: Int, head: ByteArray): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, position = :position, name = :name, creationInstant = :created, " +
            "updatedInstant = :edited, sealedHead = NULL WHERE id = :folderId"
    )
    suspend fun placeOpenedFolder(folderId: Long, containerId: Long?, position: Int, name: String, created: Long, edited: Long): Int

    // ---- A CROSSING MADE ON ANOTHER DEVICE, TAKEN FROM GOOGLE DRIVE ----

    // Into an encrypted container with Drive's sealed bytes as they are, its Corbeille as Drive's
    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = '', content = '', " +
            "creationInstant = 0, updatedInstant = 0, sealedHead = :head, sealedBody = :body, deletedAt = :deletedAt, waitsForSeal = 0 WHERE id = :noteId"
    )
    suspend fun placeSealedNoteAt(noteId: Long, folderId: Long?, containerId: Long?, position: Int, head: ByteArray, body: ByteArray, deletedAt: Long?): Int

    // Into an encrypted container in clear, kept aside (waitsForSeal) until it is sealed there
    @Query("UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, waitsForSeal = 1 WHERE id = :noteId")
    suspend fun placeWaitingNote(noteId: Long, folderId: Long?, containerId: Long?, position: Int): Int

    // Out to a plain place, in clear
    @Query(
        "UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position, title = :title, content = :content, " +
            "creationInstant = :created, updatedInstant = :edited, sealedHead = NULL, sealedBody = NULL, deletedAt = :deletedAt, waitsForSeal = 0 " +
            "WHERE id = :noteId"
    )
    suspend fun placeOpenedNoteAt(
        noteId: Long, folderId: Long?, containerId: Long?, position: Int, title: String, content: String, created: Long, edited: Long, deletedAt: Long?,
    ): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, position = :position, name = '', creationInstant = 0, updatedInstant = 0, " +
            "sealedHead = :head, deletedAt = :deletedAt, waitsForSeal = 0 WHERE id = :folderId"
    )
    suspend fun placeSealedFolderAt(folderId: Long, containerId: Long, position: Int, head: ByteArray, deletedAt: Long?): Int

    @Query("UPDATE folder SET containerId = :containerId, position = :position, waitsForSeal = 1 WHERE id = :folderId")
    suspend fun placeWaitingFolder(folderId: Long, containerId: Long, position: Int): Int

    @Query(
        "UPDATE folder SET containerId = :containerId, position = :position, name = :name, creationInstant = :created, " +
            "updatedInstant = :edited, sealedHead = NULL, deletedAt = :deletedAt, waitsForSeal = 0 WHERE id = :folderId"
    )
    suspend fun placeOpenedFolderAt(folderId: Long, containerId: Long?, position: Int, name: String, created: Long, edited: Long, deletedAt: Long?): Int

    // A plain note to another plain place, nothing else of it changed
    @Query("UPDATE note SET folderId = :folderId, containerId = :containerId, position = :position WHERE id = :noteId AND sealedHead IS NULL")
    suspend fun movePlainNote(noteId: Long, folderId: Long?, containerId: Long?, position: Int): Int

    // Every note of a folder, those of the Corbeille included: they follow it wherever it goes
    @Query("SELECT * FROM note WHERE folderId = :folderId ORDER BY id")
    suspend fun everyNoteOf(folderId: Long): List<NoteEntity>

    // ---- WHAT DRIVE KEPT OF ONE ROW ----

    @Query("SELECT * FROM noteSync WHERE uuid = :uuid")
    suspend fun noteSyncRow(uuid: String): NoteSyncEntity?

    @Query("DELETE FROM noteSync WHERE uuid = :uuid")
    suspend fun deleteNoteSyncRow(uuid: String)

    @Upsert
    suspend fun upsertNoteSyncRow(row: NoteSyncEntity)

    @Query("SELECT * FROM folderSync WHERE uuid = :uuid")
    suspend fun folderSyncRow(uuid: String): FolderSyncEntity?

    @Query("DELETE FROM folderSync WHERE uuid = :uuid")
    suspend fun deleteFolderSyncRow(uuid: String)

    @Upsert
    suspend fun upsertFolderSyncRow(row: FolderSyncEntity)

    @Query("SELECT * FROM sealedSync WHERE uuid = :uuid")
    suspend fun sealedSyncRow(uuid: String): SealedSyncEntity?

    @Query("DELETE FROM sealedSync WHERE uuid = :uuid")
    suspend fun deleteSealedSyncRow(uuid: String)

    @Query("DELETE FROM sealedConflict WHERE noteUuid = :uuid")
    suspend fun deleteSealedConflict(uuid: String)
}
