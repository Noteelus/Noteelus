package com.melanoxy.noteelus.data.local.dao

import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import kotlinx.coroutines.flow.Flow

// The containers themselves. Moving things in and out, copying and the order are in
// ExplorerOrderDao with the folders'; deleting is in FolderDao, for the editor's session
@Dao
@ColumnTypeConverters(InstantConverter::class)
interface ContainerDao {

    @Insert
    suspend fun insert(container: ContainerEntity): Long

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $CONTAINER_TABLE_NAME WHERE spaceId IS :spaceId")
    suspend fun nextPosition(spaceId: Long?): Int

    suspend fun nextPosition(): Int = nextPosition(null)

    // A new container goes last among the containers of its Space
    @Transaction
    suspend fun insertLast(container: ContainerEntity): Long {
        return insert(container.copy(position = nextPosition(container.spaceId)))
    }

    // In their manual order, see NoteDao.getNotesAssociatedWithAFolderFlow
    @Query("SELECT * FROM $CONTAINER_TABLE_NAME WHERE deletedAt IS NULL ORDER BY position, id")
    fun getAllContainersFlow(): Flow<List<ContainerEntity>>

    @Query("SELECT * FROM $CONTAINER_TABLE_NAME WHERE id = :id AND deletedAt IS NULL")
    fun getContainerById(id: Long): Flow<ContainerEntity?>

    // The name alone, see NoteDao.rename. Name and colour go to Drive: updatedInstant moves
    @Query("UPDATE $CONTAINER_TABLE_NAME SET name = :name, updatedInstant = :updatedInstant WHERE id = :containerId AND deletedAt IS NULL")
    suspend fun rename(containerId: Long, name: String, updatedInstant: Long)

    @Query("UPDATE $CONTAINER_TABLE_NAME SET color = :color, updatedInstant = :updatedInstant WHERE id = :containerId AND deletedAt IS NULL")
    suspend fun setColor(containerId: Long, color: ContainerColor, updatedInstant: Long)

    // What Supprimer sends to the Corbeille: its own notes and those of its folders not in it yet
    @Query(
        "SELECT COUNT(*) FROM $NOTE_TABLE_NAME WHERE deletedAt IS NULL AND (containerId = :containerId OR folderId IN " +
            "(SELECT id FROM $FOLDER_TABLE_NAME WHERE containerId = :containerId AND deletedAt IS NULL))"
    )
    fun liveNoteCountFlow(containerId: Long): Flow<Int>

    // Every note not in the Corbeille, for the explorer's tree: one query rather than one per folder
    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE deletedAt IS NULL")
    fun liveNotesFlow(): Flow<List<NoteEntity>>

    // Metadata-only projection of every live note (omits content and sealedBody BLOBs) for Explorer tree & tabs
    @Query("SELECT $NOTE_METADATA_COLUMNS FROM $NOTE_TABLE_NAME WHERE deletedAt IS NULL")
    fun liveNoteMetadataFlow(): Flow<List<NoteMetadata>>
}
