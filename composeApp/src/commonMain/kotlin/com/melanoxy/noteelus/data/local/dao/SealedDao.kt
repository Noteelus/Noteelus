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

private const val CONTAINER_OF_NOTE =
    "SELECT container.* FROM note LEFT JOIN folder ON folder.id = note.folderId " +
        "JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
        "WHERE note.id = :noteId AND container.isEncrypted = 1"

data class SealedNotePlace(val noteId: Long, val containerUuid: String)

@Dao
interface SealedDao {

    // ---- CONTAINERS ----

    @Query("SELECT * FROM container WHERE id = :containerId")
    suspend fun container(containerId: Long): ContainerEntity?

    @Query("SELECT * FROM container WHERE uuid = :uuid")
    suspend fun containerByUuid(uuid: String): ContainerEntity?

    @Query("SELECT * FROM container WHERE isEncrypted = 1")
    suspend fun encryptedContainers(): List<ContainerEntity>

    @Query("SELECT * FROM container WHERE isEncrypted = 1")
    fun encryptedContainersFlow(): Flow<List<ContainerEntity>>

    @Query("SELECT * FROM container WHERE isKeychain = 1 AND deletedAt IS NULL ORDER BY position, id")
    suspend fun keychainContainers(): List<ContainerEntity>

    @Query("SELECT * FROM container WHERE isKeychain = 1 AND deletedAt IS NULL ORDER BY position, id")
    fun keychainContainersFlow(): Flow<List<ContainerEntity>>

    @Query("SELECT LOWER(COALESCE(space.driveAccountEmail, '')) FROM container LEFT JOIN space ON space.id = container.spaceId WHERE container.id = :containerId")
    suspend fun accountKeyOfContainer(containerId: Long): String?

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

    @Query(
        "UPDATE note SET title = '', content = '', creationInstant = 0, updatedInstant = 0, icon = NULL, iconColor = NULL, sealedHead = :head, sealedBody = :body " +
            "WHERE id = :noteId"
    )
    suspend fun sealNote(noteId: Long, head: ByteArray, body: ByteArray): Int

    @Query("UPDATE note SET sealedHead = :head, sealedBody = :body WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NOT NULL")
    suspend fun writeSealedText(noteId: Long, head: ByteArray, body: ByteArray): Int

    @Query("UPDATE note SET sealedHead = :head WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NOT NULL")
    suspend fun writeSealedHead(noteId: Long, head: ByteArray): Int

    @Query("UPDATE folder SET name = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head WHERE id = :folderId")
    suspend fun sealFolder(folderId: Long, head: ByteArray): Int

    @Query("UPDATE folder SET sealedHead = :head WHERE id = :folderId AND deletedAt IS NULL AND sealedHead IS NOT NULL")
    suspend fun writeSealedFolderHead(folderId: Long, head: ByteArray): Int

    @Query(
        "UPDATE note SET title = :title, content = :content, creationInstant = :created, updatedInstant = :edited, " +
            "mediaStorage = :mediaStorage, icon = :icon, iconColor = :iconColor, sealedHead = NULL, sealedBody = NULL WHERE id = :noteId"
    )
    suspend fun openNote(
        noteId: Long,
        title: String,
        content: String,
        created: Long,
        edited: Long,
        mediaStorage: String = com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_LOCAL,
        icon: String? = null,
        iconColor: String? = null,
    ): Int

    @Query("UPDATE folder SET name = :name, creationInstant = :created, updatedInstant = :edited, sealedHead = NULL WHERE id = :folderId")
    suspend fun openFolder(folderId: Long, name: String, created: Long, edited: Long): Int

    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM note WHERE sealedHead IS NULL AND instr(lower(content), lower(:storedName)) > 0)")
    suspend fun aPlainNoteNames(storedName: String): Boolean

    @Query(
        "SELECT EXISTS(SELECT 1 FROM note LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "WHERE (container.id IS NULL OR container.isEncrypted = 0) AND note.sealedHead IS NULL " +
            "AND note.waitsForSeal = 0 AND instr(lower(note.content), lower(:storedName)) > 0)"
    )
    suspend fun aNoteOfAPlainContainerNames(storedName: String): Boolean

    @Query("SELECT content FROM note WHERE sealedHead IS NULL")
    suspend fun clearNoteTexts(): List<String>

    @Query(
        "SELECT note.* FROM note LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "WHERE note.deletedAt IS NULL AND note.sealedHead IS NULL AND note.waitsForSeal = 0 " +
            "AND (container.id IS NULL OR container.isEncrypted = 0)"
    )
    suspend fun livePlainNotes(): List<NoteEntity>

    @Query(
        "SELECT note.* FROM note LEFT JOIN folder ON folder.id = note.folderId " +
            "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
            "WHERE note.deletedAt IS NOT NULL AND note.sealedHead IS NULL AND note.waitsForSeal = 0 " +
            "AND (container.id IS NULL OR container.isEncrypted = 0)"
    )
    suspend fun trashedPlainNotes(): List<NoteEntity>

    @Query("SELECT localText || char(10) || driveText FROM driveConflict")
    suspend fun conflictTexts(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM note)")
    suspend fun holdsANote(): Boolean

    // ---- WHAT THE ENCRYPTION DROPS ----

    @Query("SELECT * FROM noteSync WHERE accountKey = :accountKey AND uuid IN (:uuids)")
    suspend fun noteSyncRowsOf(uuids: List<String>, accountKey: String): List<NoteSyncEntity>
    suspend fun noteSyncRowsOf(uuids: List<String>): List<NoteSyncEntity> = noteSyncRowsOf(uuids, "")

    @Query("SELECT * FROM folderSync WHERE accountKey = :accountKey AND uuid IN (:uuids)")
    suspend fun folderSyncRowsOf(uuids: List<String>, accountKey: String): List<FolderSyncEntity>
    suspend fun folderSyncRowsOf(uuids: List<String>): List<FolderSyncEntity> = folderSyncRowsOf(uuids, "")

    @Query("SELECT * FROM containerSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun containerSyncRow(uuid: String, accountKey: String): ContainerSyncEntity?
    suspend fun containerSyncRow(uuid: String): ContainerSyncEntity? = containerSyncRow(uuid, "")

    @Query("DELETE FROM noteSync WHERE accountKey = :accountKey AND uuid IN (:uuids)")
    suspend fun deleteNoteSyncRows(uuids: List<String>, accountKey: String)
    suspend fun deleteNoteSyncRows(uuids: List<String>) = deleteNoteSyncRows(uuids, "")

    @Query("DELETE FROM folderSync WHERE accountKey = :accountKey AND uuid IN (:uuids)")
    suspend fun deleteFolderSyncRows(uuids: List<String>, accountKey: String)
    suspend fun deleteFolderSyncRows(uuids: List<String>) = deleteFolderSyncRows(uuids, "")

    @Query("DELETE FROM containerSync WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteContainerSyncRow(uuid: String, accountKey: String)
    suspend fun deleteContainerSyncRow(uuid: String) = deleteContainerSyncRow(uuid, "")

    @Query("SELECT COUNT(*) FROM driveConflict WHERE noteUuid IN (:uuids)")
    suspend fun conflictCount(uuids: List<String>): Int

    @Query("DELETE FROM driveConflict WHERE noteUuid IN (:uuids)")
    suspend fun deleteConflicts(uuids: List<String>)

    @Query("SELECT filePath FROM documentFile")
    suspend fun allDocumentFilePaths(): List<String>

    @Query("DELETE FROM documentFile WHERE filePath LIKE '%' || :storedName")
    suspend fun deleteDocumentFileRows(storedName: String)

    @Upsert
    suspend fun upsertSealedSync(row: SealedSyncEntity)

    @Query("SELECT * FROM sealedSync WHERE accountKey = :accountKey AND containerUuid = :containerUuid")
    suspend fun sealedSyncRows(containerUuid: String, accountKey: String): List<SealedSyncEntity>
    suspend fun sealedSyncRows(containerUuid: String): List<SealedSyncEntity> = sealedSyncRows(containerUuid, "")

    @Query("SELECT * FROM sealedSync WHERE accountKey = :accountKey AND kind = :kind")
    suspend fun sealedSyncRowsOfKind(kind: String, accountKey: String): List<SealedSyncEntity>
    suspend fun sealedSyncRowsOfKind(kind: String): List<SealedSyncEntity> = sealedSyncRowsOfKind(kind, "")

    @Query("SELECT * FROM sealedSync WHERE kind = :kind")
    suspend fun allSealedSyncRowsOfKind(kind: String): List<SealedSyncEntity>

    @Query("SELECT * FROM sealedSync WHERE accountKey = :accountKey AND kind = :kind AND uuid = :uuid")
    suspend fun sealedSyncRow(kind: String, uuid: String, accountKey: String): SealedSyncEntity?
    suspend fun sealedSyncRow(kind: String, uuid: String): SealedSyncEntity? = sealedSyncRow(kind, uuid, "")

    @Query("DELETE FROM sealedSync WHERE accountKey = :accountKey AND kind = :kind AND uuid = :uuid")
    suspend fun deleteSealedSyncRow(kind: String, uuid: String, accountKey: String)
    suspend fun deleteSealedSyncRow(kind: String, uuid: String) = deleteSealedSyncRow(kind, uuid, "")

    @Query("DELETE FROM sealedSync WHERE accountKey = :accountKey AND containerUuid = :containerUuid")
    suspend fun deleteSealedSyncRows(containerUuid: String, accountKey: String)
    suspend fun deleteSealedSyncRows(containerUuid: String) = deleteSealedSyncRows(containerUuid, "")

    @Query("DELETE FROM sealedSync WHERE accountKey = :accountKey AND containerUuid = :containerUuid AND kind != 'container'")
    suspend fun deleteSealedItemRows(containerUuid: String, accountKey: String)
    suspend fun deleteSealedItemRows(containerUuid: String) = deleteSealedItemRows(containerUuid, "")

    @Query("UPDATE sealedSync SET bytesSha256 = :sha WHERE accountKey = :accountKey AND kind = 'key' AND uuid = :containerUuid")
    suspend fun setKeyRowSha(containerUuid: String, sha: String, accountKey: String)
    suspend fun setKeyRowSha(containerUuid: String, sha: String) = setKeyRowSha(containerUuid, sha, "")

    @Upsert
    suspend fun upsertDeleteForGood(row: DriveDeleteForGoodEntity)

    @Query("SELECT * FROM driveDeleteForGood WHERE accountKey = :accountKey")
    suspend fun deleteForGoodRows(accountKey: String): List<DriveDeleteForGoodEntity>
    suspend fun deleteForGoodRows(): List<DriveDeleteForGoodEntity> = deleteForGoodRows("")

    @Query("DELETE FROM driveDeleteForGood WHERE accountKey = :accountKey AND fileId = :fileId")
    suspend fun deleteDeleteForGood(fileId: String, accountKey: String)
    suspend fun deleteDeleteForGood(fileId: String) = deleteDeleteForGood(fileId, "")

    @Query("DELETE FROM driveDeleteForGood WHERE accountKey = :accountKey AND containerUuid = :containerUuid AND kind IN ('note', 'folder')")
    suspend fun deleteOldPlainDeletions(containerUuid: String, accountKey: String)
    suspend fun deleteOldPlainDeletions(containerUuid: String) = deleteOldPlainDeletions(containerUuid, "")

    @Query("DELETE FROM sealedConflict WHERE noteUuid IN (:uuids)")
    suspend fun deleteSealedConflicts(uuids: List<String>)

    @Query("SELECT COUNT(*) FROM sealedConflict WHERE noteUuid IN (:uuids)")
    suspend fun sealedConflictCount(uuids: List<String>): Int

    @Query("SELECT * FROM driveDeleteForGood WHERE accountKey = :accountKey AND uuid = :uuid")
    suspend fun deleteForGoodRowsOf(uuid: String, accountKey: String): List<DriveDeleteForGoodEntity>
    suspend fun deleteForGoodRowsOf(uuid: String): List<DriveDeleteForGoodEntity> = deleteForGoodRowsOf(uuid, "")

    // ---- GOOGLE DRIVE'S SEALED PASS (lot K5) ----

    @Query("SELECT * FROM containerKey WHERE containerUuid = :containerUuid")
    suspend fun key(containerUuid: String): ContainerKeyEntity?

    @Query("UPDATE containerKey SET driveKeyFile = :driveKeyFile WHERE containerUuid = :containerUuid")
    suspend fun setDriveKeyFile(containerUuid: String, driveKeyFile: String?)

    @Query("SELECT * FROM sealedConflict WHERE accountKey = :accountKey")
    suspend fun sealedConflicts(accountKey: String): List<SealedConflictEntity>
    suspend fun sealedConflicts(): List<SealedConflictEntity> = sealedConflicts("")

    @Query("SELECT * FROM sealedConflict")
    fun sealedConflictsFlow(): Flow<List<SealedConflictEntity>>

    @Query("SELECT * FROM sealedConflict WHERE accountKey = :accountKey ORDER BY noteUuid")
    fun sealedConflictsFlow(accountKey: String): Flow<List<SealedConflictEntity>>

    @Query("SELECT * FROM sealedConflict WHERE accountKey = :accountKey AND noteUuid = :uuid")
    suspend fun sealedConflict(uuid: String, accountKey: String): SealedConflictEntity?
    suspend fun sealedConflict(uuid: String): SealedConflictEntity? = sealedConflict(uuid, "")

    @Upsert
    suspend fun upsertSealedConflict(conflict: SealedConflictEntity)

    @Query("DELETE FROM sealedConflict WHERE accountKey = :accountKey AND noteUuid = :uuid")
    suspend fun deleteSealedConflict(uuid: String, accountKey: String)
    suspend fun deleteSealedConflict(uuid: String) = deleteSealedConflict(uuid, "")

    @Query("SELECT * FROM note WHERE uuid = :uuid")
    suspend fun noteByUuid(uuid: String): NoteEntity?

    @Query("SELECT * FROM folder WHERE uuid = :uuid")
    suspend fun folderByUuid(uuid: String): FolderEntity?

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

    @Query("DELETE FROM note WHERE id = :id AND sealedHead = :readHead AND sealedBody = :readBody")
    suspend fun deleteSealedNoteIfUnchanged(id: Long, readHead: ByteArray, readBody: ByteArray): Int

    // ---- KEPT ASIDE BY DRIVE (waitsForSeal) ----

    @Query("UPDATE note SET waitsForSeal = 1 WHERE id = :noteId")
    suspend fun setNoteWaiting(noteId: Long)

    @Query("UPDATE folder SET waitsForSeal = 1 WHERE id = :folderId")
    suspend fun setFolderWaiting(folderId: Long)

    @Query(
        "UPDATE note SET title = '', content = '', creationInstant = 0, updatedInstant = 0, icon = NULL, iconColor = NULL, sealedHead = :head, sealedBody = :body, " +
            "waitsForSeal = 0 WHERE id = :noteId AND waitsForSeal = 1"
    )
    suspend fun sealWaitingNote(noteId: Long, head: ByteArray, body: ByteArray): Int

    @Query(
        "UPDATE folder SET name = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head, waitsForSeal = 0 WHERE id = :folderId AND waitsForSeal = 1"
    )
    suspend fun sealWaitingFolder(folderId: Long, head: ByteArray): Int

    @Query(
        "UPDATE note SET title = '', content = '', creationInstant = 0, updatedInstant = 0, icon = NULL, iconColor = NULL, sealedHead = :head, sealedBody = :body, " +
            "deletedAt = :deletedAt WHERE id = :noteId"
    )
    suspend fun putSealedTwin(noteId: Long, head: ByteArray, body: ByteArray, deletedAt: Long?): Int

    @Query("UPDATE folder SET name = '', creationInstant = 0, updatedInstant = 0, sealedHead = :head, deletedAt = :deletedAt WHERE id = :folderId")
    suspend fun putSealedFolderTwin(folderId: Long, head: ByteArray, deletedAt: Long?): Int

    @Query("UPDATE note SET deletedAt = :at WHERE id = :noteId AND waitsForSeal = 1")
    suspend fun trashWaitingNote(noteId: Long, at: Long)

    // ---- A WHOLE CONTAINER ----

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

    @Query("DELETE FROM container WHERE id = :containerId")
    suspend fun deleteContainerForGood(containerId: Long)

    @Query("DELETE FROM sealedConflict WHERE accountKey = :accountKey AND containerUuid = :containerUuid")
    suspend fun deleteSealedConflictsOf(containerUuid: String, accountKey: String)
    suspend fun deleteSealedConflictsOf(containerUuid: String) = deleteSealedConflictsOf(containerUuid, "")

    @Query("DELETE FROM sealedSync WHERE accountKey = :accountKey AND isOldPlainFile = 0")
    suspend fun deleteSealedRowsButOldPlainFiles(accountKey: String)
    suspend fun deleteSealedRowsButOldPlainFiles() = deleteSealedRowsButOldPlainFiles("")

    // ---- AN IMPORT (lot K6) ----

    @Query("SELECT uuid FROM note WHERE uuid IN (:uuids)")
    suspend fun noteUuidsAmong(uuids: List<String>): List<String>

    @Query("SELECT uuid FROM folder WHERE uuid IN (:uuids)")
    suspend fun folderUuidsAmong(uuids: List<String>): List<String>

    @Query("DELETE FROM sealedSync WHERE accountKey = :accountKey AND containerUuid = :containerUuid AND isOldPlainFile = 0")
    suspend fun deleteSealedSyncRowsButOldPlainFiles(containerUuid: String, accountKey: String)
    suspend fun deleteSealedSyncRowsButOldPlainFiles(containerUuid: String) = deleteSealedSyncRowsButOldPlainFiles(containerUuid, "")

    @Query("DELETE FROM driveDeleteForGood WHERE accountKey = :accountKey AND containerUuid = :containerUuid AND kind IN ('container', 'sealed')")
    suspend fun deleteStaleDeletionsOf(containerUuid: String, accountKey: String)
    suspend fun deleteStaleDeletionsOf(containerUuid: String) = deleteStaleDeletionsOf(containerUuid, "")

    // ---- THE UUIDS DRIVE'S PLAIN PASS LEAVES OUT ----

    @Query("SELECT uuid FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1)")
    suspend fun sealedFolderUuids(): List<String>

    @Query(
        "SELECT uuid FROM note WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1) " +
            "OR folderId IN (SELECT id FROM folder WHERE containerId IN (SELECT id FROM container WHERE isEncrypted = 1))"
    )
    suspend fun sealedNoteUuids(): List<String>
}
