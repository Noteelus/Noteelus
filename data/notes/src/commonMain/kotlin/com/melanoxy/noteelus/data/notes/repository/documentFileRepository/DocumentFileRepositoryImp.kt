package com.melanoxy.noteelus.data.notes.repository.documentFileRepository

import com.melanoxy.noteelus.core.database.dao.DocumentFileDao
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import kotlinx.coroutines.flow.Flow

class DocumentFileRepositoryImp(
    private val documentFileDao: DocumentFileDao,
) : DocumentFileRepository {

    override suspend fun createDocumentFileEntry(documentFileEntity: DocumentFileEntity): Long {
        return documentFileDao.upsert(documentFileEntity)
    }

    override fun getAllDocumentFilesFlow(): Flow<List<DocumentFileEntity>> {
        return documentFileDao.getAllDocumentFilesFlow()
    }

    override suspend fun getDocumentFileById(id: Long): DocumentFileEntity? {
        return documentFileDao.getDocumentFileById(id)
    }

}
