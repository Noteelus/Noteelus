package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Upsert // update or insert
    suspend fun upsert(noteEntity : NoteEntity) : Long

    // Deleted rows count too, which only leaves a gap
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $NOTE_TABLE_NAME WHERE folderId = :folderId")
    suspend fun nextPosition(folderId: Long): Int

    // A new note goes last in its folder, whatever order the moves left
    @Transaction
    suspend fun insertLast(noteEntity: NoteEntity): Long {
        return upsert(noteEntity.copy(position = nextPosition(noteEntity.folderId)))
    }

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE id = :id AND deletedAt IS NULL")
    fun getNoteById(id : Long) : Flow<NoteEntity?>

    // The row stays so that sync can pass the deletion on to the other devices
    @Query("UPDATE $NOTE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = :deletedInstant WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun softDelete(noteId: Long, deletedInstant: Long)

    // In their manual order. The id parts rows that share a position, as rows written by hand can
    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL ORDER BY position, id")
    fun getNotesAssociatedWithAFolderFlow(folderId : Long) : Flow<List<NoteEntity>>

    // A late autosave must not touch a deleted note, sync would read it as an edit
    @Query("UPDATE $NOTE_TABLE_NAME SET content = :content, updatedInstant = :updatedInstant WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun updateContentNote(noteId: Long, content: String, updatedInstant: Long)

    // The title alone: a row read earlier and written back whole would undo a save or a delete made since
    @Query("UPDATE $NOTE_TABLE_NAME SET title = :title, updatedInstant = :updatedInstant WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun rename(noteId: Long, title: String, updatedInstant: Long)


}