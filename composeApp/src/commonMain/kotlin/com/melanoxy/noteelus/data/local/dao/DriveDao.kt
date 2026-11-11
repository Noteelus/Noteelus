package com.melanoxy.noteelus.data.local.dao

import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveStateEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.flow.Flow

// A note as sync reads it: deleted ones too, with its folder's uuid. Times are epoch milliseconds
data class SyncedNoteRow(
    val id: Long,
    val uuid: String,
    val title: String,
    val content: String,
    val folderId: Long,
    val folderUuid: String,
    val deletedAt: Long?,
    val updatedInstant: Long,
)

// Google Drive sync's reads and writes. Every write to a note or a folder is conditional on the
// row sync read: an edit made meanwhile makes it write nothing, and the change waits for the next sync
@Dao
@ColumnTypeConverters(InstantConverter::class)
interface DriveDao {

    // ---- LOCAL ----

    @Query(
        "SELECT note.id, note.uuid, note.title, note.content, note.folderId, folder.uuid AS folderUuid, " +
            "note.deletedAt, note.updatedInstant FROM note JOIN folder ON folder.id = note.folderId"
    )
    suspend fun allNotes(): List<SyncedNoteRow>

    @Query(
        "SELECT note.id, note.uuid, note.title, note.content, note.folderId, folder.uuid AS folderUuid, " +
            "note.deletedAt, note.updatedInstant FROM note JOIN folder ON folder.id = note.folderId WHERE note.uuid = :uuid"
    )
    suspend fun note(uuid: String): SyncedNoteRow?

    @Query("SELECT * FROM folder")
    suspend fun allFolders(): List<FolderEntity>

    // Something a sync would send changed: a note or a folder written, added or removed. Favourites
    // and the order stay on this device and change nothing here
    @Query(
        "SELECT (SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) FROM note) + " +
            "(SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) FROM folder)"
    )
    fun changes(): Flow<Long>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM note WHERE folderId = :folderId")
    suspend fun nextNotePosition(folderId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM folder")
    suspend fun nextFolderPosition(): Int

    // Insert, not Upsert: a uuid already here must fail, never overwrite a note
    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    // 1 when written, 0 when the note is no longer as sync read it
    @Query(
        "UPDATE note SET title = :title, content = :content, folderId = :folderId, deletedAt = :deletedAt, " +
            "updatedInstant = :updatedAt WHERE id = :id AND title = :readTitle AND content = :readContent " +
            "AND folderId = :readFolderId AND deletedAt IS :readDeletedAt"
    )
    suspend fun updateNoteIfUnchanged(
        id: Long,
        title: String,
        content: String,
        folderId: Long,
        deletedAt: Long?,
        updatedAt: Long,
        readTitle: String,
        readContent: String,
        readFolderId: Long,
        readDeletedAt: Long?,
    ): Int

    // A note of the Corbeille only, as sync read it
    @Query("DELETE FROM note WHERE id = :id AND deletedAt IS NOT NULL AND content = :readContent AND title = :readTitle")
    suspend fun deleteTrashedNoteIfUnchanged(id: Long, readTitle: String, readContent: String): Int

    @Query(
        "UPDATE folder SET name = :name, deletedAt = :deletedAt, updatedInstant = :updatedAt " +
            "WHERE id = :id AND name = :readName AND deletedAt IS :readDeletedAt"
    )
    suspend fun updateFolderIfUnchanged(id: Long, name: String, deletedAt: Long?, updatedAt: Long, readName: String, readDeletedAt: Long?): Int

    // Never a folder that still holds a note, deleted or not: the foreign key would delete the note with it
    @Query("DELETE FROM folder WHERE id = :id AND NOT EXISTS (SELECT 1 FROM note WHERE note.folderId = :id)")
    suspend fun deleteFolderIfEmpty(id: Long): Int

    // A live note needs its folder: one that Drive deleted while this device kept a note in it comes back
    @Query(
        "UPDATE folder SET deletedAt = NULL, updatedInstant = :updatedAt WHERE deletedAt IS NOT NULL " +
            "AND EXISTS (SELECT 1 FROM note WHERE note.folderId = folder.id AND note.deletedAt IS NULL)"
    )
    suspend fun restoreFoldersOfLiveNotes(updatedAt: Long)

    // ---- SYNC ROWS ----

    @Query("SELECT * FROM noteSync")
    suspend fun noteSyncRows(): List<NoteSyncEntity>

    @Query("SELECT * FROM noteSync WHERE uuid = :uuid")
    suspend fun noteSyncRow(uuid: String): NoteSyncEntity?

    @Upsert
    suspend fun upsertNoteSyncRow(row: NoteSyncEntity)

    @Query("DELETE FROM noteSync WHERE uuid = :uuid")
    suspend fun deleteNoteSyncRow(uuid: String)

    @Query("SELECT * FROM folderSync")
    suspend fun folderSyncRows(): List<FolderSyncEntity>

    @Upsert
    suspend fun upsertFolderSyncRow(row: FolderSyncEntity)

    @Query("DELETE FROM folderSync WHERE uuid = :uuid")
    suspend fun deleteFolderSyncRow(uuid: String)

    @Query("DELETE FROM noteSync")
    suspend fun deleteAllNoteSyncRows()

    @Query("DELETE FROM folderSync")
    suspend fun deleteAllFolderSyncRows()

    // The conflicts keep both texts, only their file goes
    @Query("UPDATE driveConflict SET driveFileId = NULL")
    suspend fun detachConflictsFromTheirFiles()

    // Another « Noteelus » folder: no file of the old one is a reason to delete anything here, every
    // note and folder is matched again by uuid as on a first sync
    @Transaction
    suspend fun startOverWithRoot(rootFolderId: String) {
        deleteAllNoteSyncRows()
        deleteAllFolderSyncRows()
        detachConflictsFromTheirFiles()
        setState(DriveStateEntity(rootFolderId = rootFolderId))
    }

    @Query("SELECT rootFolderId FROM driveState WHERE id = 1")
    suspend fun rootFolderId(): String?

    @Upsert
    suspend fun setState(state: DriveStateEntity)

    // ---- CONFLICTS ----

    @Query("SELECT * FROM driveConflict ORDER BY localMillis DESC")
    fun conflictsFlow(): Flow<List<DriveConflictEntity>>

    @Query("SELECT * FROM driveConflict")
    suspend fun conflicts(): List<DriveConflictEntity>

    @Query("SELECT * FROM driveConflict WHERE noteUuid = :uuid")
    suspend fun conflict(uuid: String): DriveConflictEntity?

    @Upsert
    suspend fun upsertConflict(conflict: DriveConflictEntity)

    @Query("DELETE FROM driveConflict WHERE noteUuid = :uuid")
    suspend fun deleteConflict(uuid: String)
}
