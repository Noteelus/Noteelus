package com.melanoxy.noteelus.data.repository.documentFileRepository

import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import kotlinx.coroutines.flow.Flow

class DocumentFileRepositoryImp(
    private val documentFileDao: DocumentFileDao,
) : DocumentFileRepository {

    override suspend fun createDocumentFileEntry(documentFileEntity: DocumentFileEntity): Long {
        return documentFileDao.upsert(documentFileEntity)
    }

    override suspend fun deleteDocumentFileEntry(id: Long) {
        documentFileDao.delete(id)
    }

    override fun getAllDocumentFilesFlow(): Flow<List<DocumentFileEntity>> {
        return documentFileDao.getAllDocumentFilesFlow()
    }

    override suspend fun getDocumentFileById(id: Long): DocumentFileEntity? {
        return documentFileDao.getDocumentFileById(id)
    }

}