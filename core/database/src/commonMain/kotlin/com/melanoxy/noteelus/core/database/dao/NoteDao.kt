package com.melanoxy.noteelus.data.local.dao

import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.HEAD_ONLY
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

internal const val NOTE_METADATA_COLUMNS =
    "id, folderId, title, creationInstant, updatedInstant, uuid, deletedAt, position, isFavorite, containerId, " +
        "sealedHead, (sealedBody IS NOT NULL) AS hasSealedBody, waitsForSeal, mediaStorage, icon, iconColor"

data class NoteMetadata(
    val id: Long,
    val folderId: Long?,
    val title: String,
    val creationInstant: Instant,
    val updatedInstant: Instant,
    val uuid: String,
    val deletedAt: Instant?,
    val position: Int,
    val isFavorite: Boolean,
    val containerId: Long?,
    val sealedHead: ByteArray?,
    val hasSealedBody: Boolean,
    val waitsForSeal: Boolean,
    val mediaStorage: String,
    val icon: String?,
    val iconColor: String?,
) {
    fun toNoteEntity(): NoteEntity = NoteEntity(
        id = id,
        folderId = folderId,
        title = title,
        content = "",
        creationInstant = creationInstant,
        updatedInstant = updatedInstant,
        uuid = uuid,
        deletedAt = deletedAt,
        position = position,
        isFavorite = isFavorite,
        containerId = containerId,
        sealedHead = sealedHead,
        sealedBody = if (hasSealedBody) HEAD_ONLY else null,
        waitsForSeal = waitsForSeal,
        mediaStorage = mediaStorage,
        icon = icon,
        iconColor = iconColor,
    )
}

@Dao
@ColumnTypeConverters(InstantConverter::class)
interface NoteDao {

    @Upsert // update or insert
    suspend fun upsert(noteEntity : NoteEntity) : Long

    // Deleted rows count too, which only leaves a gap
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $NOTE_TABLE_NAME WHERE folderId = :folderId")
    suspend fun nextPosition(folderId: Long): Int

    // Among the notes directly in the container, those of its folders apart
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId")
    suspend fun nextPositionInContainer(containerId: Long): Int

    // A new note goes last in its folder, or among its container's notes, whatever order the moves left
    @Transaction
    suspend fun insertLast(noteEntity: NoteEntity): Long {
        val folderId = noteEntity.folderId
        val position = if (folderId != null) nextPosition(folderId) else nextPositionInContainer(checkNotNull(noteEntity.containerId))
        return upsert(noteEntity.copy(position = position))
    }

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE id = :id AND deletedAt IS NULL")
    fun getNoteById(id : Long) : Flow<NoteEntity?>

    // The row stays so that sync can pass the deletion on to the other devices. A sealed row's
    // dates are in its head and stay 0 here
    @Query("UPDATE $NOTE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = CASE WHEN sealedHead IS NULL THEN :deletedInstant ELSE 0 END WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun softDelete(noteId: Long, deletedInstant: Long)

    // In their manual order. The id parts rows that share a position, as rows written by hand can
    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL ORDER BY position, id")
    fun getNotesAssociatedWithAFolderFlow(folderId : Long) : Flow<List<NoteEntity>>

    @Query("SELECT $NOTE_METADATA_COLUMNS FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL ORDER BY position, id")
    fun getNotesMetadataAssociatedWithAFolderFlow(folderId: Long): Flow<List<NoteMetadata>>

    // The notes directly in a container, those of its folders apart, in their manual order
    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId AND deletedAt IS NULL ORDER BY position, id")
    fun getNotesDirectlyInContainerFlow(containerId: Long): Flow<List<NoteEntity>>

    @Query("SELECT $NOTE_METADATA_COLUMNS FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId AND deletedAt IS NULL ORDER BY position, id")
    fun getNotesMetadataDirectlyInContainerFlow(containerId: Long): Flow<List<NoteMetadata>>

    // A late autosave must not touch a deleted note, sync would read it as an edit. Never a sealed
    // note: its text goes through the vault
    @Query("UPDATE $NOTE_TABLE_NAME SET content = :content, updatedInstant = :updatedInstant WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NULL")
    suspend fun updateContentNote(noteId: Long, content: String, updatedInstant: Long)

    // The flag alone. Favourites stay on this device, so updatedInstant, which sync reads as an
    // edit, does not change
    @Query("UPDATE $NOTE_TABLE_NAME SET isFavorite = :isFavorite WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun setFavorite(noteId: Long, isFavorite: Boolean)

    // Those of every folder and container, in the explorer's manual order: the containers first, in
    // each its folders then its own notes, then the folders of the root
    @Query(
        "SELECT $NOTE_TABLE_NAME.* FROM $NOTE_TABLE_NAME " +
            "LEFT JOIN $FOLDER_TABLE_NAME ON $FOLDER_TABLE_NAME.id = $NOTE_TABLE_NAME.folderId " +
            "LEFT JOIN $CONTAINER_TABLE_NAME ON $CONTAINER_TABLE_NAME.id = COALESCE($FOLDER_TABLE_NAME.containerId, $NOTE_TABLE_NAME.containerId) " +
            "WHERE $NOTE_TABLE_NAME.isFavorite = 1 AND $NOTE_TABLE_NAME.deletedAt IS NULL AND $FOLDER_TABLE_NAME.deletedAt IS NULL " +
            "AND $CONTAINER_TABLE_NAME.deletedAt IS NULL " +
            "ORDER BY $CONTAINER_TABLE_NAME.id IS NULL, $CONTAINER_TABLE_NAME.position, $CONTAINER_TABLE_NAME.id, " +
            "$FOLDER_TABLE_NAME.id IS NULL, $FOLDER_TABLE_NAME.position, $FOLDER_TABLE_NAME.id, $NOTE_TABLE_NAME.position, $NOTE_TABLE_NAME.id"
    )
    fun getFavoriteNotesFlow(): Flow<List<NoteEntity>>

    // The notes ::note lines link to, by uuid, those of the Corbeille too: a linked note in it is
    // still read. Room sends them again each time the table changes
    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE uuid IN (:uuids)")
    fun getNotesByUuidsFlow(uuids: List<String>): Flow<List<NoteEntity>>

    // The title alone: a row read earlier and written back whole would undo a save or a delete made since
    @Query("UPDATE $NOTE_TABLE_NAME SET title = :title, updatedInstant = :updatedInstant WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NULL")
    suspend fun rename(noteId: Long, title: String, updatedInstant: Long)

    // Updates per-note attachment storage policy without altering updatedInstant (the edit timestamp).
    @Query("UPDATE $NOTE_TABLE_NAME SET mediaStorage = :mediaStorage WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NULL")
    suspend fun setMediaStorage(noteId: Long, mediaStorage: String)

    // Updates per-note custom icon & tint without altering updatedInstant (the edit timestamp).
    @Query("UPDATE $NOTE_TABLE_NAME SET icon = :icon, iconColor = :iconColor WHERE id = :noteId AND deletedAt IS NULL AND sealedHead IS NULL")
    suspend fun setIcon(noteId: Long, icon: String?, iconColor: String?)

}