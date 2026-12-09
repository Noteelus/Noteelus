package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {


    @Upsert // update or insert
    suspend fun upsert(folderEntity : FolderEntity) : Long

    // See NoteDao.insertLast. Among the folders of its level: the Space root, or one container
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $FOLDER_TABLE_NAME WHERE containerId = :containerId")
    suspend fun nextPositionInContainer(containerId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $FOLDER_TABLE_NAME WHERE containerId IS NULL AND spaceId IS :spaceId")
    suspend fun nextPositionAtSpaceRoot(spaceId: Long?): Int

    suspend fun nextPosition(containerId: Long?, spaceId: Long? = null): Int =
        if (containerId != null) nextPositionInContainer(containerId) else nextPositionAtSpaceRoot(spaceId)

    @Transaction
    suspend fun insertLast(folderEntity: FolderEntity): Long {
        return upsert(folderEntity.copy(position = nextPosition(folderEntity.containerId, folderEntity.spaceId)))
    }

    // Those of every level, each level in its manual order, see NoteDao.getNotesAssociatedWithAFolderFlow
    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NULL ORDER BY containerId IS NOT NULL, containerId, position, id")
    fun getAllFoldersFlow(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE id = :id AND deletedAt IS NULL")
    fun getFolderById(id : Long) : Flow<FolderEntity?>

    @Query("SELECT EXISTS(SELECT 1 FROM $FOLDER_TABLE_NAME WHERE id = :folderId AND deletedAt IS NULL)")
    suspend fun isFolderLive(folderId: Long): Boolean

    // The name alone, see NoteDao.rename
    @Query("UPDATE $FOLDER_TABLE_NAME SET name = :name, updatedInstant = :updatedInstant WHERE id = :folderId AND deletedAt IS NULL AND sealedHead IS NULL")
    suspend fun rename(folderId: Long, name: String, updatedInstant: Long)

    // A sealed row's dates are in its head and stay 0 here, as in every deletion below
    @Query("UPDATE $FOLDER_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = CASE WHEN sealedHead IS NULL THEN :deletedInstant ELSE 0 END WHERE id = :folderId AND deletedAt IS NULL")
    suspend fun softDeleteFolder(folderId: Long, deletedInstant: Long)

    // Notes deleted earlier keep their own deletedAt
    @Query("UPDATE $NOTE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = CASE WHEN sealedHead IS NULL THEN :deletedInstant ELSE 0 END WHERE folderId = :folderId AND deletedAt IS NULL")
    suspend fun softDeleteNotesOfFolder(folderId: Long, deletedInstant: Long)

    // The rows stay so that sync can pass the deletion on to the other devices. Without a real
    // DELETE the foreign key CASCADE does not fire, so the notes are marked here
    @Transaction
    suspend fun softDelete(folderId: Long, deletedInstant: Long) {
        softDeleteNotesOfFolder(folderId, deletedInstant)
        softDeleteFolder(folderId, deletedInstant)
    }

    // ---- CONTAINER ----

    // Here rather than in ContainerDao: the editor's session deletes and fills containers as it
    // does folders, and it works with these two DAOs alone
    @Query("SELECT EXISTS(SELECT 1 FROM $CONTAINER_TABLE_NAME WHERE id = :containerId AND deletedAt IS NULL)")
    suspend fun isContainerLive(containerId: Long): Boolean

    @Query(
        "UPDATE $NOTE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = CASE WHEN sealedHead IS NULL THEN :deletedInstant ELSE 0 END WHERE deletedAt IS NULL AND " +
            "(containerId = :containerId OR folderId IN (SELECT id FROM $FOLDER_TABLE_NAME WHERE containerId = :containerId))"
    )
    suspend fun softDeleteNotesOfContainer(containerId: Long, deletedInstant: Long)

    @Query("UPDATE $FOLDER_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = CASE WHEN sealedHead IS NULL THEN :deletedInstant ELSE 0 END WHERE containerId = :containerId AND deletedAt IS NULL")
    suspend fun softDeleteFoldersOfContainer(containerId: Long, deletedInstant: Long)

    @Query("UPDATE $CONTAINER_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = :deletedInstant WHERE id = :containerId AND deletedAt IS NULL")
    suspend fun softDeleteContainerRow(containerId: Long, deletedInstant: Long)

    // Its notes go to the Corbeille, each still naming its folder or its container, so that a
    // restore puts it back; its folders and itself are marked with them, as a folder deleted is
    @Transaction
    suspend fun softDeleteContainer(containerId: Long, deletedInstant: Long) {
        softDeleteNotesOfContainer(containerId, deletedInstant)
        softDeleteFoldersOfContainer(containerId, deletedInstant)
        softDeleteContainerRow(containerId, deletedInstant)
    }


}
