package com.melanoxy.noteelus.data.repository.noteRepository

import com.melanoxy.noteelus.core.database.dao.FolderDao
import com.melanoxy.noteelus.core.database.dao.NoteDao
import com.melanoxy.noteelus.core.database.dao.NoteMetadata
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Instant

// Rows in memory, slow on demand, in virtual time. Room answers on Dispatchers.IO, which virtual
// time cannot drive. A write lands at the end of its delay, like a real one: two writes that
// overlap can finish in the wrong order.
class FakeNoteDao : NoteDao {

    val notes = mutableListOf<NoteEntity>()
    val loads = mutableListOf<Long>()
    val writes = mutableListOf<Pair<Long, String>>()
    val loadMillis = mutableMapOf<Long, Long>()
    val writeMillis = ArrayDeque<Long>()
    var insertMillis = 0L
    var writesToFail = 0

    fun note(id: Long): NoteEntity = notes.single { it.id == id }

    override suspend fun upsert(noteEntity: NoteEntity): Long {
        delay(insertMillis)
        val id = (notes.maxOfOrNull { it.id } ?: 0) + 1
        notes += noteEntity.copy(id = id)
        return id
    }

    override suspend fun nextPosition(folderId: Long): Int {
        return notes.filter { it.folderId == folderId }.maxOfOrNull { it.position + 1 } ?: 0
    }

    override fun getNoteById(id: Long): Flow<NoteEntity?> = flow {
        loads += id
        delay(loadMillis[id] ?: 0)
        emit(notes.singleOrNull { it.id == id && it.deletedAt == null })
    }

    override suspend fun softDelete(noteId: Long, deletedInstant: Long) {
        replace(noteId) { it.copy(deletedAt = Instant.fromEpochMilliseconds(deletedInstant)) }
    }

    override fun getNotesByUuidsFlow(uuids: List<String>): Flow<List<NoteEntity>> = flow {
        emit(notes.filter { it.uuid in uuids })
    }

    override fun getNotesAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteEntity>> = flow {
        emit(notes.filter { it.folderId == folderId && it.deletedAt == null })
    }

    override fun getNotesMetadataAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteMetadata>> = flow {
        emit(notes.filter { it.folderId == folderId && it.deletedAt == null }.map { it.toMetadata() })
    }

    override suspend fun nextPositionInContainer(containerId: Long): Int {
        return notes.filter { it.folderId == null && it.containerId == containerId }.maxOfOrNull { it.position + 1 } ?: 0
    }

    override fun getNotesDirectlyInContainerFlow(containerId: Long): Flow<List<NoteEntity>> = flow {
        emit(notes.filter { it.folderId == null && it.containerId == containerId && it.deletedAt == null })
    }

    override fun getNotesMetadataDirectlyInContainerFlow(containerId: Long): Flow<List<NoteMetadata>> = flow {
        emit(notes.filter { it.folderId == null && it.containerId == containerId && it.deletedAt == null }.map { it.toMetadata() })
    }

    private fun NoteEntity.toMetadata(): NoteMetadata = NoteMetadata(
        id = id,
        folderId = folderId,
        title = title,
        creationInstant = creationInstant,
        updatedInstant = updatedInstant,
        uuid = uuid,
        deletedAt = deletedAt,
        position = position,
        isFavorite = isFavorite,
        containerId = containerId,
        sealedHead = sealedHead,
        hasSealedBody = sealedBody != null,
        waitsForSeal = waitsForSeal,
        mediaStorage = mediaStorage,
        icon = icon,
        iconColor = iconColor,
    )

    override suspend fun updateContentNote(noteId: Long, content: String, updatedInstant: Long) {
        delay(writeMillis.removeFirstOrNull() ?: 0)
        if (writesToFail > 0) {
            writesToFail--
            throw IllegalStateException("disk full")
        }
        writes += noteId to content
        replace(noteId) {
            if (it.deletedAt == null) {
                it.copy(content = content, updatedInstant = Instant.fromEpochMilliseconds(updatedInstant))
            } else {
                it
            }
        }
    }

    override suspend fun rename(noteId: Long, title: String, updatedInstant: Long) {
        replace(noteId) {
            if (it.deletedAt == null) {
                it.copy(title = title, updatedInstant = Instant.fromEpochMilliseconds(updatedInstant))
            } else {
                it
            }
        }
    }

    override suspend fun setMediaStorage(noteId: Long, mediaStorage: String) {
        replace(noteId) {
            if (it.deletedAt == null && it.sealedHead == null) it.copy(mediaStorage = mediaStorage) else it
        }
    }

    override suspend fun setIcon(noteId: Long, icon: String?, iconColor: String?) {
        replace(noteId) {
            if (it.deletedAt == null && it.sealedHead == null) it.copy(icon = icon, iconColor = iconColor) else it
        }
    }

    override suspend fun setFavorite(noteId: Long, isFavorite: Boolean) {
        replace(noteId) { if (it.deletedAt == null) it.copy(isFavorite = isFavorite) else it }
    }

    override fun getFavoriteNotesFlow(): Flow<List<NoteEntity>> = flow {
        emit(notes.filter { it.isFavorite && it.deletedAt == null })
    }

    private fun replace(noteId: Long, change: (NoteEntity) -> NoteEntity) {
        val index = notes.indexOfFirst { it.id == noteId }
        notes[index] = change(notes[index])
    }
}

class FakeFolderDao(private val noteDao: FakeNoteDao) : FolderDao {

    val folders = mutableListOf<FolderEntity>()

    override suspend fun upsert(folderEntity: FolderEntity): Long {
        val id = (folders.maxOfOrNull { it.id } ?: 0) + 1
        folders += folderEntity.copy(id = id)
        return id
    }

    override suspend fun nextPositionInContainer(containerId: Long): Int =
        folders.filter { it.containerId == containerId }.maxOfOrNull { it.position + 1 } ?: 0

    override suspend fun nextPositionAtSpaceRoot(spaceId: Long?): Int =
        folders.filter { it.containerId == null && (spaceId == null || it.spaceId == spaceId || it.spaceId == null) }
            .maxOfOrNull { it.position + 1 } ?: 0

    // The sessions tested here hold no container: none is ever live
    override suspend fun isContainerLive(containerId: Long): Boolean = false

    override suspend fun softDeleteNotesOfContainer(containerId: Long, deletedInstant: Long) = Unit

    override suspend fun softDeleteFoldersOfContainer(containerId: Long, deletedInstant: Long) = Unit

    override suspend fun softDeleteContainerRow(containerId: Long, deletedInstant: Long) = Unit

    override fun getAllFoldersFlow(): Flow<List<FolderEntity>> = flow {
        emit(folders.filter { it.deletedAt == null })
    }

    override fun getFolderById(id: Long): Flow<FolderEntity?> = flow {
        emit(folders.singleOrNull { it.id == id && it.deletedAt == null })
    }

    override suspend fun isFolderLive(folderId: Long): Boolean = folders.any { it.id == folderId && it.deletedAt == null }

    override suspend fun rename(folderId: Long, name: String, updatedInstant: Long) {
        val index = folders.indexOfFirst { it.id == folderId && it.deletedAt == null }
        if (index >= 0) {
            folders[index] = folders[index].copy(name = name, updatedInstant = Instant.fromEpochMilliseconds(updatedInstant))
        }
    }

    override suspend fun softDeleteFolder(folderId: Long, deletedInstant: Long) {
        val index = folders.indexOfFirst { it.id == folderId }
        folders[index] = folders[index].copy(deletedAt = Instant.fromEpochMilliseconds(deletedInstant))
    }

    override suspend fun softDeleteNotesOfFolder(folderId: Long, deletedInstant: Long) {
        noteDao.notes.filter { it.folderId == folderId && it.deletedAt == null }
            .forEach { noteDao.softDelete(it.id, deletedInstant) }
    }
}
