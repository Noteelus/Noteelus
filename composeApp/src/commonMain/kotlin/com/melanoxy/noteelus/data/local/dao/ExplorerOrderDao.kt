package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.USER_PREFERENCES_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.local.domain.model.withNeighbourSwapped

// Monter and Descendre: a row swaps with its neighbour in the order shown. Each move reads and
// writes in one transaction, so a second click waits for the first one's order
@Dao
interface ExplorerOrderDao {

    // No row yet is a fresh install, which starts in manual order
    @Query("SELECT sortMode FROM $USER_PREFERENCES_TABLE_NAME ORDER BY id LIMIT 1")
    suspend fun sortMode(): SortMode?

    @Query("UPDATE $USER_PREFERENCES_TABLE_NAME SET sortMode = :sortMode")
    suspend fun writeSortMode(sortMode: SortMode)

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NULL")
    suspend fun folders(): List<FolderEntity>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL")
    suspend fun notesOf(folderId: Long): List<NoteEntity>

    @Query("SELECT folderId FROM $NOTE_TABLE_NAME WHERE id = :noteId")
    suspend fun folderIdOf(noteId: Long): Long?

    // The position alone. Order stays on this device, so updatedInstant, which sync reads as an
    // edit, does not change
    @Query("UPDATE $FOLDER_TABLE_NAME SET position = :position WHERE id = :folderId")
    suspend fun writeFolderPosition(folderId: Long, position: Int)

    @Query("UPDATE $NOTE_TABLE_NAME SET position = :position WHERE id = :noteId")
    suspend fun writeNotePosition(noteId: Long, position: Int)

    @Transaction
    suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean {
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = folders().inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == folderId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, folder -> writeFolderPosition(folder.id, position) }
        return true
    }

    @Transaction
    suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean {
        val folderId = folderIdOf(noteId) ?: return false
        val sortMode = sortMode() ?: SortMode.Manual
        // A deleted note is not among the notes shown, so it does not move
        val shown = notesOf(folderId).inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == noteId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, movedNote -> writeNotePosition(movedNote.id, position) }
        return true
    }

    // Decision 5A: a move under Nom or Date first writes the whole tree as it is shown, then
    // turns to manual. Otherwise the folders and notes the move did not touch would jump back to
    // the positions they had before the sort
    suspend fun freezeTheOrderShown(sortMode: SortMode) {
        if (sortMode == SortMode.Manual) return
        folders().inExplorerOrder(sortMode).forEachIndexed { position, folder ->
            writeFolderPosition(folder.id, position)
            notesOf(folder.id).inExplorerOrder(sortMode).forEachIndexed { notePosition, note ->
                writeNotePosition(note.id, notePosition)
            }
        }
        writeSortMode(SortMode.Manual)
    }
}
