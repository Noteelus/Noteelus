package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.ContainerKeyEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedSyncEntity
import kotlinx.coroutines.flow.Flow

// The encrypted container of a row, found through its folder for a note in one
private const val CONTAINER_OF_NOTE =
    "SELECT container.* FROM note LEFT JOIN folder ON folder.id = note.folderId " +
        "JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
        "WHERE note.id = :noteId AND container.isEncrypted = 1"

// A note of a sealed container and the container's uuid, for a list read at once
data class SealedNotePlace(val noteId: Long, val containerUuid: String)

// The reads and writes of encrypted containers' rows (docs/design/encrypted-containers.md, §3), for
// the vault alone: it is the only one that seals and opens them. Every write of a sealed row keeps
// its clear columns empty and its dates 0, as the database's triggers demand
@Dao
interface SealedDao {

    // ---- CONTAINERS ----

    @Query("SELECT * FROM container WHERE id = :containerId")
    suspend fun container(containerId: Long): ContainerEntity?

    @Query("SELECT * FROM container WHERE uuid = :uuid")
    suspend fun containerByUuid(uuid: String): ContainerEntity?

    // Deleted ones too: a container in the Corbeille is still sealed and still locks
    @Query("SELECT * FROM container WHERE isEncrypted = 1")
    suspend fun encryptedContainers(): List<ContainerEntity>

    @Query("SELECT * FROM container WHERE isEncrypted = 1")
    fun encryptedContainersFlow(): Flow<List<ContainerEntity>>

    @Query("UPDATE container SET isEncrypted = :isEncrypted WHERE id = :containerId")
    suspend fun setEncrypted(containerId: Long, isEncrypted: Boolean)

    @Query(CONTAINER_OF_NOTE)
    suspend fun encryptedContainerOfNote(noteId: Long): ContainerEntity?

    @Query("SELECT container.* FROM folder JOIN container ON container.id = folder.containerId WHERE folder.id = :folderId AND container.isEncrypted = 1")
    suspend fun encryptedContainerOfFolder(folderId: Long): ContainerEntity?

    @Query(
        "SELECT note.id AS noteId, container.uuid AS containerUuid FROM note LEFT JOIN folder ON folder.id = note.folderId " +
            "JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "WHERE note.id IN (:noteIds) AND container.isEncrypted = 1"
    )
    suspend fun sealedPlaces(noteIds: List<Long>): List<SealedNotePlace>

    // ---- THE KEY FILE ----

    @Query("SELECT keyFile FROM containerKey WHERE containerUuid = :containerUuid")
    suspend fun keyFile(containerUuid: String): String?

    @Upsert
    suspend fun upsertKey(key: ContainerKeyEntity)

    @Query("DELETE FROM containerKey WHERE containerUuid = :containerUuid")
    suspend fun deleteKey(containerUuid: String)

    // ---- ROWS ----

    // Every note of the container, its folders' too, those of the Corbeille included
    @Query(
        "SELECT * FROM note WHERE containerId = :containerId OR folderId IN (SELECT id FROM folder WHERE containerId = :containerId) " +
            "ORDER BY id"
    )
    suspend fun notesOfContainer(containerId: Long): List<NoteEntity>

    @Query("SELECT * FROM folder WHERE containerId = :containerId ORDER BY id")
    suspend fun foldersOfContainer(containerId: Long): List<FolderEntity>

    @Query("SELECT * FROM note WHERE id = :noteId")
    suspend fun note(noteId: Long): NoteEntity?

    @Query("SELECT * FROM folder WHERE id = :folderId")
    suspend fun folder(folderId: Long): FolderEntity?

    // The whole row sealed, its clear columns emptied. Rows of the Corbeille too
    @Query(
        "UPDATE note SET title = '', content = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head, sealedBody = :body " +
            "WHERE id = :noteId"
    )
    suspend fun sealNote(noteId: Long, head: ByteArray, body: ByteArray): Int

    // An edit of a live note: a late autosave never touches a note in the Corbeille, as in plain
    @Query("UPDATE note SET sealedHead = :head, sealedBody = :body WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NOT NULL")
    suspend fun writeSealedText(noteId: Long, head: ByteArray, body: ByteArray): Int

    // A rename, its text left as it is
    @Query("UPDATE note SET sealedHead = :head WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NOT NULL")
    suspend fun writeSealedHead(noteId: Long, head: ByteArray): Int

    @Query("UPDATE folder SET name = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head WHERE id = :folderId")
    suspend fun sealFolder(folderId: Long, head: ByteArray): Int

    @Query("UPDATE folder SET sealedHead = :head WHERE id = :folderId AND deletedAt IS NULL AND sealedHead IS NOT NULL")
    suspend fun writeSealedFolderHead(folderId: Long, head: ByteArray): Int

    // The mirror, when the encryption is removed
    @Query(
        "UPDATE note SET title = :title, content = :content, creationInstant = :created, updatedInstant = :edited, " +
            "sealedHead = NULL, sealedBody = NULL WHERE id = :noteId"
    )
    suspend fun openNote(noteId: Long, title: String, content: String, created: Long, edited: Long): Int

    @Query("UPDATE folder SET name = :name, creationInstant = :created, updatedInstant = :edited, sealedHead = NULL WHERE id = :folderId")
    suspend fun openFolder(folderId: Long, name: String, created: Long, edited: Long): Int

    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    // Whether a plain note still names a stored file: then its plain copy stays. A name inside a
    // longer word only keeps a file that could go. In any case: a disk that ignores case (the Mac's,
    // Windows') serves « ABC….PNG » from the file « abc….png », and the names are ASCII
    @Query("SELECT EXISTS(SELECT 1 FROM note WHERE sealedHead IS NULL AND instr(lower(content), lower(:storedName)) > 0)")
    suspend fun aPlainNoteNames(storedName: String): Boolean

    // ---- WHAT THE ENCRYPTION DROPS ----

    @Query("SELECT * FROM noteSync WHERE uuid IN (:uuids)")
    suspend fun noteSyncRowsOf(uuids: List<String>): List<NoteSyncEntity>

    @Query("SELECT * FROM folderSync WHERE uuid IN (:uuids)")
    suspend fun folderSyncRowsOf(uuids: List<String>): List<FolderSyncEntity>

    @Query("SELECT fileId FROM containerSync WHERE uuid = :uuid")
    suspend fun containerSyncFileId(uuid: String): String?

    @Query("DELETE FROM noteSync WHERE uuid IN (:uuids)")
    suspend fun deleteNoteSyncRows(uuids: List<String>)

    @Query("DELETE FROM folderSync WHERE uuid IN (:uuids)")
    suspend fun deleteFolderSyncRows(uuids: List<String>)

    @Query("DELETE FROM containerSync WHERE uuid = :uuid")
    suspend fun deleteContainerSyncRow(uuid: String)

    // The conflicts hold both texts in clear
    @Query("SELECT COUNT(*) FROM driveConflict WHERE noteUuid IN (:uuids)")
    suspend fun conflictCount(uuids: List<String>): Int

    @Query("DELETE FROM driveConflict WHERE noteUuid IN (:uuids)")
    suspend fun deleteConflicts(uuids: List<String>)

    // The original name, extension and legend of a file, kept in clear when it was added
    @Query("DELETE FROM documentFile WHERE filePath LIKE '%' || :storedName")
    suspend fun deleteDocumentFileRows(storedName: String)

    @Upsert
    suspend fun upsertSealedSync(row: SealedSyncEntity)

    @Query("SELECT * FROM sealedSync WHERE containerUuid = :containerUuid")
    suspend fun sealedSyncRows(containerUuid: String): List<SealedSyncEntity>

    @Query("DELETE FROM sealedSync WHERE containerUuid = :containerUuid")
    suspend fun deleteSealedSyncRows(containerUuid: String)

    @Upsert
    suspend fun upsertDeleteForGood(row: DriveDeleteForGoodEntity)

    @Query("DELETE FROM sealedConflict WHERE noteUuid IN (:uuids)")
    suspend fun deleteSealedConflicts(uuids: List<String>)

    // ---- THE UUIDS DRIVE'S PLAIN PASS LEAVES OUT ----

    @Query("SELECT uuid FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1)")
    suspend fun sealedFolderUuids(): List<String>

    @Query(
        "SELECT uuid FROM note WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1) " +
            "OR folderId IN (SELECT id FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1))"
    )
    suspend fun sealedNoteUuids(): List<String>
}
