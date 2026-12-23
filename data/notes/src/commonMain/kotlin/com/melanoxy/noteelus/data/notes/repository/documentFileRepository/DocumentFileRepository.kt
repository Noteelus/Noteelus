package com.melanoxy.noteelus.data.notes.repository.documentFileRepository

import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import kotlinx.coroutines.flow.Flow

interface DocumentFileRepository {
    suspend fun createDocumentFileEntry(documentFileEntity: DocumentFileEntity): Long
    fun getAllDocumentFilesFlow(): Flow<List<DocumentFileEntity>>
    suspend fun getDocumentFileById(id: Long): DocumentFileEntity?
}
