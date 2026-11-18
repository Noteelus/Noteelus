package com.melanoxy.noteelus.data.local.dao

import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.ContainerSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveStateEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import kotlinx.coroutines.flow.Flow

// A note as sync reads it: deleted ones too, with the uuid of the Drive folder it is in, its
// folder's or, for a note directly in a container, its container's. Times are epoch milliseconds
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
) {
    val place: NotePlace get() = folderId?.let { NotePlace.Folder(it) } ?: NotePlace.Container(checkNotNull(containerId))
}

private const val SYNCED_NOTE_ROWS =
    "SELECT note.id, note.uuid, note.title, note.content, note.folderId, note.containerId, " +
        "COALESCE(folder.uuid, container.uuid) AS folderUuid, note.deletedAt, note.updatedInstant FROM note " +
        "LEFT JOIN folder ON folder.id = note.folderId LEFT JOIN container ON container.id = note.containerId"

// Google Drive sync's reads and writes. Every write to a note or a folder is conditional on the
// row sync read: an edit made meanwhile makes it write nothing, and the change waits for the next sync
@Dao
@ColumnTypeConverters(InstantConverter::class)
interface DriveDao {

    // ---- LOCAL ----

    // Every note has its folder or its container: the foreign keys keep them while it is there
    @Query(SYNCED_NOTE_ROWS)
    suspend fun allNotes(): List<SyncedNoteRow>

    @Query("$SYNCED_NOTE_ROWS WHERE note.uuid = :uuid")
    suspend fun note(uuid: String): SyncedNoteRow?

    @Query("SELECT * FROM folder")
    suspend fun allFolders(): List<FolderEntity>

    @Query("SELECT * FROM container")
    suspend fun allContainers(): List<ContainerEntity>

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

    // What an encryption here remembered of Drive's plain files of before it (note, folder,
    // container): they are lot K5's to delete for good, and stay out of the plain pass even once
    // their rows here are gone for good, so that Drive's old copy never comes back down in clear
    @Query("SELECT uuid FROM sealedSync WHERE isOldPlainFile = 1 AND kind = :kind")
    suspend fun oldPlainUuids(kind: String): List<String>

    // Something a sync would send changed: a note, a folder or a container written, added or
    // removed. Favourites and the order stay on this device and change nothing here
    @Query(
        "SELECT (SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) + COALESCE(SUM(deletedAt), 0) FROM note) + " +
            "(SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) + COALESCE(SUM(deletedAt), 0) FROM folder) + " +
            "(SELECT COUNT(*) + COALESCE(SUM(updatedInstant), 0) + COALESCE(SUM(deletedAt), 0) FROM container)"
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

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM folder WHERE containerId IS :containerId")
    suspend fun nextFolderPosition(containerId: Long?): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM container")
    suspend fun nextContainerPosition(): Int

    // Insert, not Upsert: a uuid already here must fail, never overwrite a note
    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    @Insert
    suspend fun insertContainer(container: ContainerEntity): Long

    // 1 when written, 0 when the note is no longer as sync read it. IS, not =: one of the two
    // parents is always null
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

    // A note of the Corbeille only, as sync read it
    @Query("DELETE FROM note WHERE id = :id AND deletedAt IS NOT NULL AND content = :readContent AND title = :readTitle AND sealedHead IS NULL")
    suspend fun deleteTrashedNoteIfUnchanged(id: Long, readTitle: String, readContent: String): Int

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

    // Never a folder that still holds a note, deleted or not: the foreign key would delete the note with it
    @Query("DELETE FROM folder WHERE id = :id AND NOT EXISTS (SELECT 1 FROM note WHERE note.folderId = :id)")
    suspend fun deleteFolderIfEmpty(id: Long): Int

    // Nor a container that still holds a folder or a note
    @Query(
        "DELETE FROM container WHERE id = :id AND NOT EXISTS (SELECT 1 FROM folder WHERE folder.containerId = :id) " +
            "AND NOT EXISTS (SELECT 1 FROM note WHERE note.containerId = :id)"
    )
    suspend fun deleteContainerIfEmpty(id: Long): Int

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

    // A live note needs its folder and its container: one that Drive deleted while this device
    // kept a note in it comes back, the folders first so that their containers see them live
    @Transaction
    suspend fun restoreFoldersOfLiveNotes(updatedAt: Long) {
        restoreFoldersOfLiveNotesOnly(updatedAt)
        restoreContainersOfLiveRows(updatedAt)
    }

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

    @Query("SELECT * FROM containerSync")
    suspend fun containerSyncRows(): List<ContainerSyncEntity>

    @Upsert
    suspend fun upsertContainerSyncRow(row: ContainerSyncEntity)

    @Query("DELETE FROM containerSync WHERE uuid = :uuid")
    suspend fun deleteContainerSyncRow(uuid: String)

    @Query("DELETE FROM containerSync")
    suspend fun deleteAllContainerSyncRows()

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
        deleteAllContainerSyncRows()
        detachConflictsFromTheirFiles()
        setState(DriveStateEntity(rootFolderId = rootFolderId))
    }

    @Query("SELECT rootFolderId FROM driveState WHERE id = 1")
    suspend fun rootFolderId(): String?

    @Query("SELECT rootFolderId FROM driveState WHERE id = 1")
    fun rootFolderIdFlow(): Flow<String?>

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
