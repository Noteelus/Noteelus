package com.melanoxy.noteelus.data.local.dao

import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SPACE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
import kotlinx.coroutines.flow.Flow

// The container a note is in, -1 for one of a folder of the root: never NULL, which NOT IN reads as unknown
private const val CONTAINER_OF_A_NOTE =
    "COALESCE((SELECT containerId FROM $FOLDER_TABLE_NAME WHERE $FOLDER_TABLE_NAME.id = $NOTE_TABLE_NAME.folderId), $NOTE_TABLE_NAME.containerId, -1)"

// The Corbeille: the notes deleted, whose rows the soft delete keeps. Restoring one is a change
// that sync must pass on, as the deletion was, so updatedInstant moves. Deleting for good is what
// the owner asks for there: the rows go
@Dao
@ColumnTypeConverters(InstantConverter::class)
interface TrashDao {

    // Newest deletion first. A folder or a container deleted gives all its notes one instant: the
    // id parts them. A note directly in a container has no folder name
    @Query(
        "SELECT $NOTE_TABLE_NAME.id AS noteId, $NOTE_TABLE_NAME.title AS title, $FOLDER_TABLE_NAME.name AS folderName, " +
            "$CONTAINER_TABLE_NAME.name AS containerName, $NOTE_TABLE_NAME.deletedAt AS deletedAt, " +
            "$SPACE_TABLE_NAME.id AS spaceId, $SPACE_TABLE_NAME.name AS spaceName " +
            "FROM $NOTE_TABLE_NAME LEFT JOIN $FOLDER_TABLE_NAME ON $FOLDER_TABLE_NAME.id = $NOTE_TABLE_NAME.folderId " +
            "LEFT JOIN $CONTAINER_TABLE_NAME ON $CONTAINER_TABLE_NAME.id = COALESCE($FOLDER_TABLE_NAME.containerId, $NOTE_TABLE_NAME.containerId) " +
            "LEFT JOIN $SPACE_TABLE_NAME ON $SPACE_TABLE_NAME.id = COALESCE($CONTAINER_TABLE_NAME.spaceId, $FOLDER_TABLE_NAME.spaceId) " +
            "WHERE $NOTE_TABLE_NAME.deletedAt IS NOT NULL " +
            "ORDER BY $NOTE_TABLE_NAME.deletedAt DESC, $NOTE_TABLE_NAME.id DESC"
    )
    fun getTrashedNotesFlow(): Flow<List<TrashedNote>>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE id = :noteId AND deletedAt IS NOT NULL")
    suspend fun trashedNote(noteId: Long): NoteEntity?

    // Deleted or not, as its note is
    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE id = :folderId")
    suspend fun folderRow(folderId: Long): com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity?

    @Query("SELECT containerId FROM $FOLDER_TABLE_NAME WHERE id = :folderId")
    suspend fun containerIdOfFolder(folderId: Long): Long?

    @Query("SELECT spaceId FROM $CONTAINER_TABLE_NAME WHERE id = :containerId")
    suspend fun spaceIdOfContainer(containerId: Long): Long?

    // A sealed row's dates are in its head and stay 0 here
    @Query("UPDATE $FOLDER_TABLE_NAME SET deletedAt = NULL, updatedInstant = CASE WHEN sealedHead IS NULL THEN :restoredInstant ELSE 0 END WHERE id = :folderId AND deletedAt IS NOT NULL")
    suspend fun restoreFolder(folderId: Long, restoredInstant: Long)

    @Query("UPDATE $CONTAINER_TABLE_NAME SET deletedAt = NULL, updatedInstant = :restoredInstant WHERE id = :containerId AND deletedAt IS NOT NULL")
    suspend fun restoreContainer(containerId: Long, restoredInstant: Long)

    @Query("UPDATE $SPACE_TABLE_NAME SET deletedAt = NULL, updatedInstant = :restoredInstant WHERE id = :spaceId AND deletedAt IS NOT NULL")
    suspend fun restoreSpace(spaceId: Long, restoredInstant: Long)

    @Query("UPDATE $NOTE_TABLE_NAME SET deletedAt = NULL, updatedInstant = CASE WHEN sealedHead IS NULL THEN :restoredInstant ELSE 0 END WHERE id = :noteId AND deletedAt IS NOT NULL")
    suspend fun restoreNote(noteId: Long, restoredInstant: Long)

    // A note of a folder, container, or space deleted brings them back, holding that note alone: their
    // other notes stay in the Corbeille. false for a note no longer in it
    @Transaction
    suspend fun restore(noteId: Long, restoredInstant: Long): Boolean {
        val note = trashedNote(noteId) ?: return false
        val folderId = note.folderId
        val folder = folderId?.let { folderRow(it) }
        val containerId = if (folderId != null) folder?.containerId else note.containerId
        val spaceId = containerId?.let { spaceIdOfContainer(it) } ?: folder?.spaceId
        spaceId?.let { restoreSpace(it, restoredInstant) }
        containerId?.let { restoreContainer(it, restoredInstant) }
        folderId?.let { restoreFolder(it, restoredInstant) }
        restoreNote(noteId, restoredInstant)
        return true
    }

    // A note of the Corbeille only: a click on a list shown before a restore must not take a live note
    @Query("DELETE FROM $NOTE_TABLE_NAME WHERE id = :noteId AND deletedAt IS NOT NULL")
    suspend fun deleteForever(noteId: Long)

    @Query("DELETE FROM $NOTE_TABLE_NAME WHERE deletedAt IS NOT NULL")
    suspend fun deleteTrashedNotes()

    @Query("SELECT id FROM $NOTE_TABLE_NAME WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun trashedNoteIdsBefore(cutoff: Long): List<Long>

    @Query("SELECT id FROM $NOTE_TABLE_NAME WHERE id = :noteId AND deletedAt IS NOT NULL")
    suspend fun trashedNoteId(noteId: Long): Long?

    // A folder with a live note stays, deleted or not: the foreign key would delete the note with it
    @Query(
        "DELETE FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NOT NULL " +
            "AND NOT EXISTS (SELECT 1 FROM $NOTE_TABLE_NAME WHERE $NOTE_TABLE_NAME.folderId = $FOLDER_TABLE_NAME.id)"
    )
    suspend fun deleteEmptyDeletedFolders()

    // A container with a folder or a note left, deleted or not, stays, for the same reason
    @Query(
        "DELETE FROM $CONTAINER_TABLE_NAME WHERE deletedAt IS NOT NULL " +
            "AND NOT EXISTS (SELECT 1 FROM $FOLDER_TABLE_NAME WHERE $FOLDER_TABLE_NAME.containerId = $CONTAINER_TABLE_NAME.id) " +
            "AND NOT EXISTS (SELECT 1 FROM $NOTE_TABLE_NAME WHERE $NOTE_TABLE_NAME.containerId = $CONTAINER_TABLE_NAME.id)"
    )
    suspend fun deleteEmptyDeletedContainers()

    // Every note of the Corbeille, then every folder deleted that is left with no note, then every
    // container deleted left with nothing
    @Transaction
    suspend fun empty() {
        deleteTrashedNotes()
        deleteEmptyDeletedFolders()
        deleteEmptyDeletedContainers()
    }

    // The same, the notes of these containers left where they are: those of a locked encrypted
    // container, whose line only says it is locked (docs/design/encrypted-containers.md, §4)
    @Query("DELETE FROM $NOTE_TABLE_NAME WHERE deletedAt IS NOT NULL AND $CONTAINER_OF_A_NOTE NOT IN (:keptContainerIds)")
    suspend fun deleteTrashedNotesLeaving(keptContainerIds: List<Long>)

    @Query("SELECT id FROM $NOTE_TABLE_NAME WHERE deletedAt IS NOT NULL AND $CONTAINER_OF_A_NOTE NOT IN (:keptContainerIds)")
    suspend fun trashedNoteIdsLeaving(keptContainerIds: List<Long>): List<Long>

    @Transaction
    suspend fun emptyLeaving(keptContainerIds: List<Long>) {
        deleteTrashedNotesLeaving(keptContainerIds)
        deleteEmptyDeletedFolders()
        deleteEmptyDeletedContainers()
    }

    // The automatic emptying of Réglages: what was deleted before the cutoff goes for good, the notes
    // then the folders left empty. What was deleted later stays, a folder too
    @Query("DELETE FROM $NOTE_TABLE_NAME WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun deleteTrashedNotesBefore(cutoff: Long)

    @Query(
        "DELETE FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff " +
            "AND NOT EXISTS (SELECT 1 FROM $NOTE_TABLE_NAME WHERE $NOTE_TABLE_NAME.folderId = $FOLDER_TABLE_NAME.id)"
    )
    suspend fun deleteEmptyDeletedFoldersBefore(cutoff: Long)

    @Query(
        "DELETE FROM $CONTAINER_TABLE_NAME WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff " +
            "AND NOT EXISTS (SELECT 1 FROM $FOLDER_TABLE_NAME WHERE $FOLDER_TABLE_NAME.containerId = $CONTAINER_TABLE_NAME.id) " +
            "AND NOT EXISTS (SELECT 1 FROM $NOTE_TABLE_NAME WHERE $NOTE_TABLE_NAME.containerId = $CONTAINER_TABLE_NAME.id)"
    )
    suspend fun deleteEmptyDeletedContainersBefore(cutoff: Long)

    @Transaction
    suspend fun emptyDeletedBefore(cutoff: Long) {
        deleteTrashedNotesBefore(cutoff)
        deleteEmptyDeletedFoldersBefore(cutoff)
        deleteEmptyDeletedContainersBefore(cutoff)
    }
}
