package com.melanoxy.noteelus.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderWithNotesEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {


    @Upsert // update or insert
    suspend fun upsert(folderEntity : FolderEntity) : Long

    @Transaction
    @Query("SELECT * FROM $FOLDER_TABLE_NAME")
    suspend fun getFoldersWithNotesAndHooks(): List<FolderWithNotesEntity>

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE id = :id")
    fun getById(id : Long) : Flow<FolderEntity?>

    @Query("DELETE FROM $FOLDER_TABLE_NAME WHERE id=:folderId")
    suspend fun delete(folderId: Long)


}