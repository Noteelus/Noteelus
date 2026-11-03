package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteWithHooksEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Upsert // update or insert
    suspend fun upsert(noteEntity : NoteEntity) : Long

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE id = :id AND deletedAt IS NULL")
    fun getNoteById(id : Long) : Flow<NoteEntity?>

    // The row stays so that sync can pass the deletion on to the other devices
    @Query("UPDATE $NOTE_TABLE_NAME SET deletedAt = :deletedInstant, updatedInstant = :deletedInstant WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun softDelete(noteId: Long, deletedInstant: Long)

    @Transaction
    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL")
    fun getNotesAssociatedWithAFolderFlow(folderId : Long) : Flow<List<NoteWithHooksEntity>>

    // A late autosave must not touch a deleted note, sync would read it as an edit
    @Query("UPDATE $NOTE_TABLE_NAME SET content = :content, updatedInstant = :updatedInstant WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun updateContentNote(noteId: Long, content: String, updatedInstant: Long)

    // The title alone: a row read earlier and written back whole would undo a save or a delete made since
    @Query("UPDATE $NOTE_TABLE_NAME SET title = :title, updatedInstant = :updatedInstant WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun rename(noteId: Long, title: String, updatedInstant: Long)


}