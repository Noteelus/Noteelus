package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.ContainerSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.ContainerKeyEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedConflictEntity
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
// the vault, the only one that seals and opens them, and for Google Drive's sealed pass, which
// moves their sealed bytes as they are (§6). Every write of a sealed row keeps its clear columns
// empty and its dates 0, as the database's triggers demand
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

    // ---- THE FILES THE NOTES NAME (docs/design/note-files.md) ----

    // Whether a note of a plain container names a stored file, the Corbeille's too: the one kind of
    // note whose file a file added to a plain note may take. A row Drive keeps aside in an encrypted
    // container (waitsForSeal) is in clear but on the other side of the border, and is left out
    @Query(
        "SELECT EXISTS(SELECT 1 FROM note LEFT JOIN folder ON folder.id = note.folderId " +
            "JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "WHERE container.isEncrypted = 0 AND note.sealedHead IS NULL AND instr(lower(note.content), lower(:storedName)) > 0)"
    )
    suspend fun aNoteOfAPlainContainerNames(storedName: String): Boolean

    // Every text in clear that may name a plain file: the notes not sealed, the Corbeille's and
    // those Drive keeps aside included, and both sides of Drive's conflicts
    @Query("SELECT content FROM note WHERE sealedHead IS NULL")
    suspend fun clearNoteTexts(): List<String>

    // The live notes on the plain side of the border, in a plain container or in no container, those
    // of the Corbeille left out: the notes whose files the gallery of « Utiliser d'anciens fichiers »
    // offers to a plain note (docs/design/files-gallery.md). Never a row Drive keeps aside in an
    // encrypted container, which is in clear but on the other side
    @Query(
        "SELECT note.* FROM note LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "WHERE note.deletedAt IS NULL AND note.sealedHead IS NULL AND note.waitsForSeal = 0 " +
            "AND (container.id IS NULL OR container.isEncrypted = 0)"
    )
    suspend fun livePlainNotes(): List<NoteEntity>

    @Query("SELECT localText || char(10) || driveText FROM driveConflict")
    suspend fun conflictTexts(): List<String>

    // Whether the database holds a note at all, sealed or not, the Corbeille's too
    @Query("SELECT EXISTS(SELECT 1 FROM note)")
    suspend fun holdsANote(): Boolean

    // ---- WHAT THE ENCRYPTION DROPS ----

    @Query("SELECT * FROM noteSync WHERE uuid IN (:uuids)")
    suspend fun noteSyncRowsOf(uuids: List<String>): List<NoteSyncEntity>

    @Query("SELECT * FROM folderSync WHERE uuid IN (:uuids)")
    suspend fun folderSyncRowsOf(uuids: List<String>): List<FolderSyncEntity>

    @Query("SELECT * FROM containerSync WHERE uuid = :uuid")
    suspend fun containerSyncRow(uuid: String): ContainerSyncEntity?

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

    @Query("SELECT * FROM sealedSync WHERE kind = :kind")
    suspend fun sealedSyncRowsOfKind(kind: String): List<SealedSyncEntity>

    @Query("SELECT * FROM sealedSync WHERE kind = :kind AND uuid = :uuid")
    suspend fun sealedSyncRow(kind: String, uuid: String): SealedSyncEntity?

    @Query("DELETE FROM sealedSync WHERE kind = :kind AND uuid = :uuid")
    suspend fun deleteSealedSyncRow(kind: String, uuid: String)

    @Query("DELETE FROM sealedSync WHERE containerUuid = :containerUuid")
    suspend fun deleteSealedSyncRows(containerUuid: String)

    @Query("DELETE FROM sealedSync WHERE containerUuid = :containerUuid AND kind != 'container'")
    suspend fun deleteSealedItemRows(containerUuid: String)

    // The key file's row: a key file Drive brought and that opened here is the same text on both
    // sides, nothing to send
    @Query("UPDATE sealedSync SET bytesSha256 = :sha WHERE kind = 'key' AND uuid = :containerUuid")
    suspend fun setKeyRowSha(containerUuid: String, sha: String)

    @Upsert
    suspend fun upsertDeleteForGood(row: DriveDeleteForGoodEntity)

    @Query("SELECT * FROM driveDeleteForGood")
    suspend fun deleteForGoodRows(): List<DriveDeleteForGoodEntity>

    @Query("DELETE FROM driveDeleteForGood WHERE fileId = :fileId")
    suspend fun deleteDeleteForGood(fileId: String)

    @Query("DELETE FROM driveDeleteForGood WHERE containerUuid = :containerUuid AND kind IN ('note', 'folder')")
    suspend fun deleteOldPlainDeletions(containerUuid: String)

    @Query("DELETE FROM sealedConflict WHERE noteUuid IN (:uuids)")
    suspend fun deleteSealedConflicts(uuids: List<String>)

    @Query("SELECT COUNT(*) FROM sealedConflict WHERE noteUuid IN (:uuids)")
    suspend fun sealedConflictCount(uuids: List<String>): Int

    @Query("SELECT * FROM driveDeleteForGood WHERE uuid = :uuid")
    suspend fun deleteForGoodRowsOf(uuid: String): List<DriveDeleteForGoodEntity>

    // ---- GOOGLE DRIVE'S SEALED PASS (lot K5) ----

    @Query("SELECT * FROM containerKey WHERE containerUuid = :containerUuid")
    suspend fun key(containerUuid: String): ContainerKeyEntity?

    @Query("UPDATE containerKey SET driveKeyFile = :driveKeyFile WHERE containerUuid = :containerUuid")
    suspend fun setDriveKeyFile(containerUuid: String, driveKeyFile: String?)

    @Query("SELECT * FROM sealedConflict")
    suspend fun sealedConflicts(): List<SealedConflictEntity>

    @Query("SELECT * FROM sealedConflict")
    fun sealedConflictsFlow(): Flow<List<SealedConflictEntity>>

    @Query("SELECT * FROM sealedConflict WHERE noteUuid = :uuid")
    suspend fun sealedConflict(uuid: String): SealedConflictEntity?

    @Upsert
    suspend fun upsertSealedConflict(conflict: SealedConflictEntity)

    @Query("DELETE FROM sealedConflict WHERE noteUuid = :uuid")
    suspend fun deleteSealedConflict(uuid: String)

    @Query("SELECT * FROM note WHERE uuid = :uuid")
    suspend fun noteByUuid(uuid: String): NoteEntity?

    @Query("SELECT * FROM folder WHERE uuid = :uuid")
    suspend fun folderByUuid(uuid: String): FolderEntity?

    // Drive's side into a sealed note, only over what sync read: an edit sealed since writes nothing,
    // and the next sync sees both changes. The bytes as Drive holds them, never sealed again: equal
    // bytes mean nothing changed (§6)
    @Query(
        "UPDATE note SET sealedHead = :head, sealedBody = :body, folderId = :folderId, containerId = :containerId, deletedAt = :deletedAt " +
            "WHERE id = :id AND sealedHead = :readHead AND sealedBody = :readBody AND folderId IS :readFolderId " +
            "AND containerId IS :readContainerId AND deletedAt IS :readDeletedAt"
    )
    suspend fun writeSealedNoteIfUnchanged(
        id: Long,
        head: ByteArray,
        body: ByteArray,
        folderId: Long?,
        containerId: Long?,
        deletedAt: Long?,
        readHead: ByteArray,
        readBody: ByteArray,
        readFolderId: Long?,
        readContainerId: Long?,
        readDeletedAt: Long?,
    ): Int

    @Query(
        "UPDATE folder SET sealedHead = :head, deletedAt = :deletedAt WHERE id = :id AND sealedHead = :readHead AND deletedAt IS :readDeletedAt"
    )
    suspend fun writeSealedFolderIfUnchanged(id: Long, head: ByteArray, deletedAt: Long?, readHead: ByteArray, readDeletedAt: Long?): Int

    // A sealed note deleted for good, only as sync read it
    @Query("DELETE FROM note WHERE id = :id AND sealedHead = :readHead AND sealedBody = :readBody")
    suspend fun deleteSealedNoteIfUnchanged(id: Long, readHead: ByteArray, readBody: ByteArray): Int

    // ---- KEPT ASIDE BY DRIVE (waitsForSeal) ----

    @Query("UPDATE note SET waitsForSeal = 1 WHERE id = :noteId")
    suspend fun setNoteWaiting(noteId: Long)

    @Query("UPDATE folder SET waitsForSeal = 1 WHERE id = :folderId")
    suspend fun setFolderWaiting(folderId: Long)

    // A row kept aside sealed at the first unlock: its clear columns emptied
    @Query(
        "UPDATE note SET title = '', content = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head, sealedBody = :body, " +
            "waitsForSeal = 0 WHERE id = :noteId AND waitsForSeal = 1"
    )
    suspend fun sealWaitingNote(noteId: Long, head: ByteArray, body: ByteArray): Int

    @Query(
        "UPDATE folder SET name = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head, waitsForSeal = 0 WHERE id = :folderId AND waitsForSeal = 1"
    )
    suspend fun sealWaitingFolder(folderId: Long, head: ByteArray): Int

    // A plain row replaced by Drive's sealed twin at the hand-off, its clear columns emptied
    @Query(
        "UPDATE note SET title = '', content = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head, sealedBody = :body, " +
            "deletedAt = :deletedAt WHERE id = :noteId"
    )
    suspend fun putSealedTwin(noteId: Long, head: ByteArray, body: ByteArray, deletedAt: Long?): Int

    @Query("UPDATE folder SET name = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head, deletedAt = :deletedAt WHERE id = :folderId")
    suspend fun putSealedFolderTwin(folderId: Long, head: ByteArray, deletedAt: Long?): Int

    // Deleted on Drive while kept aside here unchanged: to the Corbeille, as the plain pass does
    @Query("UPDATE note SET deletedAt = :at WHERE id = :noteId AND waitsForSeal = 1")
    suspend fun trashWaitingNote(noteId: Long, at: Long)

    // ---- A WHOLE CONTAINER ----

    // Every row it holds, its folders and their notes; the container's own row stays
    @Query(
        "DELETE FROM note WHERE containerId = :containerId OR folderId IN (SELECT id FROM folder WHERE containerId = :containerId)"
    )
    suspend fun deleteNotesOfContainer(containerId: Long)

    @Query("DELETE FROM folder WHERE containerId = :containerId")
    suspend fun deleteFoldersOfContainer(containerId: Long)

    @Transaction
    suspend fun deleteContainerRows(containerId: Long) {
        deleteNotesOfContainer(containerId)
        deleteFoldersOfContainer(containerId)
    }

    // Its rows and its key file go with it (their foreign keys)
    @Query("DELETE FROM container WHERE id = :containerId")
    suspend fun deleteContainerForGood(containerId: Long)

    @Query("DELETE FROM sealedConflict WHERE containerUuid = :containerUuid")
    suspend fun deleteSealedConflictsOf(containerUuid: String)

    // Another « Noteelus » folder on Drive: the sealed items are matched again by uuid
    @Query("DELETE FROM sealedSync WHERE isOldPlainFile = 0")
    suspend fun deleteSealedRowsButOldPlainFiles()

    // ---- AN IMPORT (lot K6) ----

    // Which of these uuids are rows here already, a note or a folder of any container, deleted or
    // not: the unique indexes would refuse the import in the middle of its transaction
    @Query("SELECT uuid FROM note WHERE uuid IN (:uuids)")
    suspend fun noteUuidsAmong(uuids: List<String>): List<String>

    @Query("SELECT uuid FROM folder WHERE uuid IN (:uuids)")
    suspend fun folderUuidsAmong(uuids: List<String>): List<String>

    // What Drive's pass still remembered of a container that was deleted for good here and that its zip
    // now brings back: the sealed items it had in sync (not the old plain files of before its
    // encryption, which are the only way those files, readable on Drive, are deleted for good) and its
    // folder to delete for good. It is then compared with Drive's copy as a container this device
    // never knew
    @Query("DELETE FROM sealedSync WHERE containerUuid = :containerUuid AND isOldPlainFile = 0")
    suspend fun deleteSealedSyncRowsButOldPlainFiles(containerUuid: String)

    @Query("DELETE FROM driveDeleteForGood WHERE containerUuid = :containerUuid AND kind IN ('container', 'sealed')")
    suspend fun deleteStaleDeletionsOf(containerUuid: String)

    // ---- THE UUIDS DRIVE'S PLAIN PASS LEAVES OUT ----

    @Query("SELECT uuid FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1)")
    suspend fun sealedFolderUuids(): List<String>

    @Query(
        "SELECT uuid FROM note WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1) " +
            "OR folderId IN (SELECT id FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1))"
    )
    suspend fun sealedNoteUuids(): List<String>
}
