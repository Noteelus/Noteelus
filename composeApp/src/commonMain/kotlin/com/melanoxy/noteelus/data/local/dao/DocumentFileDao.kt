package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DOCUMENT_FILE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentFileDao {

    @Upsert // update or insert
    suspend fun upsert(documentFileEntity : DocumentFileEntity) : Long

    @Query("SELECT * FROM $DOCUMENT_FILE_TABLE_NAME")
    fun getAllDocumentFilesFlow(): Flow<List<DocumentFileEntity>>

    @Query("SELECT * FROM $DOCUMENT_FILE_TABLE_NAME WHERE id = :id")
    suspend fun getDocumentFileById(id : Long) : DocumentFileEntity?

    @Query("DELETE FROM $DOCUMENT_FILE_TABLE_NAME WHERE id=:id")
    suspend fun delete(id: Long)

}