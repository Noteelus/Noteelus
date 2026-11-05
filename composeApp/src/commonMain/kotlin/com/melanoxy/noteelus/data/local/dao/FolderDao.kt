package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {


    @Upsert // update or insert
    suspend fun upsert(folderEntity : FolderEntity) : Long

    // See NoteDao.insertLast
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $FOLDER_TABLE_NAME")
    suspend fun nextPosition(): Int

    @Transaction
    suspend fun insertLast(folderEntity: FolderEntity): Long {
        return upsert(folderEntity.copy(position = nextPosition()))
    }

    // In their manual order, see NoteDao.getNotesAssociatedWithAFolderFlow
    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NULL ORDER BY position, id")
    fun getAllFoldersFlow(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE id = :id AND deletedAt IS NULL")
    fun getFolderById(id : Long) : Flow<FolderEntity?>

    // The name alone, see NoteDao.rename
    @Query("UPDATE $FOLDER_TABLE_NAME SET name = :name, updatedInstant = :updatedInstant WHERE id = :folderId AND deletedAt IS NULL")
    suspend fun rename(folderId: Long, name: String, updatedInstant: Long)

    @Query("UPDATE $FOLDER_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = :deletedInstant WHERE id = :folderId AND deletedAt IS NULL")
    suspend fun softDeleteFolder(folderId: Long, deletedInstant: Long)

    // Notes deleted earlier keep their own deletedAt
    @Query("UPDATE $NOTE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = :deletedInstant WHERE folderId = :folderId AND deletedAt IS NULL")
    suspend fun softDeleteNotesOfFolder(folderId: Long, deletedInstant: Long)

    // The rows stay so that sync can pass the deletion on to the other devices. Without a real
    // DELETE the foreign key CASCADE does not fire, so the notes are marked here
    @Transaction
    suspend fun softDelete(folderId: Long, deletedInstant: Long) {
        softDeleteNotesOfFolder(folderId, deletedInstant)
        softDeleteFolder(folderId, deletedInstant)
    }


}