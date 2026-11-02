package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {


    @Upsert // update or insert
    suspend fun upsert(folderEntity : FolderEntity) : Long

    @Query("SELECT * FROM $FOLDER_TABLE_NAME")
    fun getAllFoldersFlow(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE id = :id")
    fun getFolderById(id : Long) : Flow<FolderEntity?>

    @Query("DELETE FROM $FOLDER_TABLE_NAME WHERE id=:folderId")
    suspend fun delete(folderId: Long)


}