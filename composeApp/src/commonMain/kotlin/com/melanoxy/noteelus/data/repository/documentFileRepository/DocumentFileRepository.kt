package com.melanoxy.noteelus.data.repository.documentFileRepository

import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import kotlinx.coroutines.flow.Flow

interface DocumentFileRepository {
    suspend fun createDocumentFileEntry(documentFileEntity: DocumentFileEntity):Long
    suspend fun deleteDocumentFileEntry(id: Long)
    fun getAllDocumentFilesFlow(): Flow<List<DocumentFileEntity>>
    suspend fun getDocumentFileById(id : Long) : DocumentFileEntity?
}