package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.USER_PREFERENCES_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.containerId
import com.melanoxy.noteelus.data.local.domain.model.folderId
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.local.domain.model.place
import com.melanoxy.noteelus.data.local.domain.model.withNeighbourSwapped
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant
import kotlin.uuid.Uuid

// Monter and Descendre: a row swaps with its neighbour in the order shown, among the rows of its
// level (the containers, the folders of the root or of one container, the notes of one folder or
// those directly in one container). Each move reads and writes in one transaction, so a second
// click waits for the first one's order
@Dao
interface ExplorerOrderDao {

    // No row yet is a fresh install, which starts in manual order
    @Query("SELECT sortMode FROM $USER_PREFERENCES_TABLE_NAME ORDER BY id LIMIT 1")
    suspend fun sortMode(): SortMode?

    @Query("SELECT sortMode FROM $USER_PREFERENCES_TABLE_NAME ORDER BY id LIMIT 1")
    fun sortModeFlow(): Flow<SortMode?>

    @Query("UPDATE $USER_PREFERENCES_TABLE_NAME SET sortMode = :sortMode")
    suspend fun writeSortMode(sortMode: SortMode)

    @Query("SELECT * FROM $CONTAINER_TABLE_NAME WHERE deletedAt IS NULL")
    suspend fun containers(): List<ContainerEntity>

    // The folders of one level: the root for null
    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NULL AND containerId IS :containerId")
    suspend fun foldersIn(containerId: Long?): List<FolderEntity>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL")
    suspend fun notesOf(folderId: Long): List<NoteEntity>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId AND deletedAt IS NULL")
    suspend fun notesDirectlyIn(containerId: Long): List<NoteEntity>

    suspend fun notesAt(place: NotePlace): List<NoteEntity> = when (place) {
        is NotePlace.Folder -> notesOf(place.folderId)
        is NotePlace.Container -> notesDirectlyIn(place.containerId)
    }

    // The position alone. Order stays on this device, so updatedInstant, which sync reads as an
    // edit, does not change
    @Query("UPDATE $CONTAINER_TABLE_NAME SET position = :position WHERE id = :containerId")
    suspend fun writeContainerPosition(containerId: Long, position: Int)

    @Query("UPDATE $FOLDER_TABLE_NAME SET position = :position WHERE id = :folderId")
    suspend fun writeFolderPosition(folderId: Long, position: Int)

    @Query("UPDATE $NOTE_TABLE_NAME SET position = :position WHERE id = :noteId")
    suspend fun writeNotePosition(noteId: Long, position: Int)

    @Transaction
    suspend fun moveContainer(containerId: Long, direction: MoveDirection): Boolean {
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = containers().inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == containerId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, container -> writeContainerPosition(container.id, position) }
        return true
    }

    @Transaction
    suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean {
        val folder = liveFolder(folderId) ?: return false
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = foldersIn(folder.containerId).inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == folderId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, sibling -> writeFolderPosition(sibling.id, position) }
        return true
    }

    @Transaction
    suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean {
        // A deleted note is not among the notes shown, so it does not move
        val note = liveNote(noteId) ?: return false
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = notesAt(note.place).inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == noteId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, movedNote -> writeNotePosition(movedNote.id, position) }
        return true
    }

    // ---- COLLER ----

    // Insert, not Upsert: a row that met another one's id or uuid would overwrite it, and a copy
    // must never share a row with its source
    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    @Insert
    suspend fun insertContainer(container: ContainerEntity): Long

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE id = :noteId AND deletedAt IS NULL")
    suspend fun liveNote(noteId: Long): NoteEntity?

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE id = :folderId AND deletedAt IS NULL")
    suspend fun liveFolder(folderId: Long): FolderEntity?

    @Query("SELECT * FROM $CONTAINER_TABLE_NAME WHERE id = :containerId AND deletedAt IS NULL")
    suspend fun liveContainer(containerId: Long): ContainerEntity?

    // See NoteDao.nextPosition
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $NOTE_TABLE_NAME WHERE folderId = :folderId")
    suspend fun nextNotePosition(folderId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId")
    suspend fun nextNotePositionInContainer(containerId: Long): Int

    suspend fun nextNotePosition(place: NotePlace): Int = when (place) {
        is NotePlace.Folder -> nextNotePosition(place.folderId)
        is NotePlace.Container -> nextNotePositionInContainer(place.containerId)
    }

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $FOLDER_TABLE_NAME WHERE containerId IS :containerId")
    suspend fun nextFolderPosition(containerId: Long?): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $CONTAINER_TABLE_NAME")
    suspend fun nextContainerPosition(): Int

    suspend fun isLive(place: NotePlace): Boolean = when (place) {
        is NotePlace.Folder -> liveFolder(place.folderId) != null
        is NotePlace.Container -> liveContainer(place.containerId) != null
    }

    // Unlike the position, the place goes to Drive, so updatedInstant tells sync the note changed
    @Query(
        "UPDATE $NOTE_TABLE_NAME SET folderId = :folderId, containerId = :containerId, position = :position, " +
            "updatedInstant = :movedInstant WHERE id = :noteId"
    )
    suspend fun writeNotePlace(noteId: Long, folderId: Long?, containerId: Long?, position: Int, movedInstant: Long)

    // A folder's notes follow it without a write of their own: they name the folder, not its level
    @Query("UPDATE $FOLDER_TABLE_NAME SET containerId = :containerId, position = :position, updatedInstant = :movedInstant WHERE id = :folderId")
    suspend fun writeFolderContainer(folderId: Long, containerId: Long?, position: Int, movedInstant: Long)

    // A new note, last at the place, named « <titre> <copySuffix> ». It is not a favourite
    @Transaction
    suspend fun copyNote(noteId: Long, target: NotePlace, copySuffix: String, now: Instant): PasteOutcome {
        val source = liveNote(noteId) ?: return PasteOutcome.SourceGone
        if (!isLive(target)) return PasteOutcome.TargetGone
        insertNote(copyOf(source, target, "${source.title} $copySuffix", nextNotePosition(target), now))
        return PasteOutcome.Pasted
    }

    // The same row, last at the place: its id, uuid and favourite flag stay
    @Transaction
    suspend fun moveNoteTo(noteId: Long, target: NotePlace, now: Instant): PasteOutcome {
        val note = liveNote(noteId) ?: return PasteOutcome.SourceGone
        if (!isLive(target)) return PasteOutcome.TargetGone
        if (note.place == target) return PasteOutcome.AlreadyThere
        writeNotePlace(noteId, target.folderId, target.containerId, nextNotePosition(target), now.toEpochMilliseconds())
        return PasteOutcome.Pasted
    }

    // Into a container, or to the root for null. The folder goes last there, its notes with it
    @Transaction
    suspend fun moveFolderTo(folderId: Long, containerId: Long?, now: Instant): PasteOutcome {
        val folder = liveFolder(folderId) ?: return PasteOutcome.SourceGone
        if (containerId != null && liveContainer(containerId) == null) return PasteOutcome.TargetGone
        if (folder.containerId == containerId) return PasteOutcome.AlreadyThere
        writeFolderContainer(folderId, containerId, nextFolderPosition(containerId), now.toEpochMilliseconds())
        return PasteOutcome.Pasted
    }

    // A new folder, last in the container or at the root for null, named « <nom> <copySuffix> »,
    // with a copy of each of its notes not in the Corbeille, in their manual order and with their
    // own titles
    @Transaction
    suspend fun copyFolder(folderId: Long, containerId: Long?, copySuffix: String, now: Instant): PasteOutcome {
        val source = liveFolder(folderId) ?: return PasteOutcome.SourceGone
        if (containerId != null && liveContainer(containerId) == null) return PasteOutcome.TargetGone
        copyFolderInto(source, containerId, "${source.name} $copySuffix", nextFolderPosition(containerId), now)
        return PasteOutcome.Pasted
    }

    // A new container, last, named « <nom> <copySuffix> » in the same colour, with a copy of each
    // of its folders and of its own notes, in their manual order and with their own names
    @Transaction
    suspend fun copyContainer(containerId: Long, copySuffix: String, now: Instant): PasteOutcome {
        val source = liveContainer(containerId) ?: return PasteOutcome.SourceGone
        val copyId = insertContainer(
            ContainerEntity(
                name = "${source.name} $copySuffix",
                color = source.color,
                updatedInstant = now,
                creationInstant = now,
                position = nextContainerPosition(),
            )
        )
        foldersIn(containerId).inExplorerOrder(SortMode.Manual).forEachIndexed { position, folder ->
            copyFolderInto(folder, copyId, folder.name, position, now)
        }
        val target = NotePlace.Container(copyId)
        notesDirectlyIn(containerId).inExplorerOrder(SortMode.Manual).forEachIndexed { position, note ->
            insertNote(copyOf(note, target, note.title, position, now))
        }
        return PasteOutcome.Pasted
    }

    suspend fun copyFolderInto(source: FolderEntity, containerId: Long?, name: String, position: Int, now: Instant) {
        val copyId = insertFolder(
            FolderEntity(
                name = name,
                updatedInstant = now,
                creationInstant = now,
                position = position,
                containerId = containerId,
            )
        )
        val target = NotePlace.Folder(copyId)
        notesOf(source.id).inExplorerOrder(SortMode.Manual).forEachIndexed { notePosition, note ->
            insertNote(copyOf(note, target, note.title, notePosition, now))
        }
    }

    // Decision 5A: a move under Nom or Date first writes the whole tree as it is shown, then
    // turns to manual. Otherwise the rows the move did not touch would jump back to the positions
    // they had before the sort
    suspend fun freezeTheOrderShown(sortMode: SortMode) {
        if (sortMode == SortMode.Manual) return
        val containers = containers().inExplorerOrder(sortMode)
        containers.forEachIndexed { position, container ->
            writeContainerPosition(container.id, position)
            notesDirectlyIn(container.id).inExplorerOrder(sortMode).forEachIndexed { notePosition, note ->
                writeNotePosition(note.id, notePosition)
            }
        }
        (listOf(null) + containers.map { it.id }).forEach { containerId ->
            foldersIn(containerId).inExplorerOrder(sortMode).forEachIndexed { position, folder ->
                writeFolderPosition(folder.id, position)
                notesOf(folder.id).inExplorerOrder(sortMode).forEachIndexed { notePosition, note ->
                    writeNotePosition(note.id, notePosition)
                }
            }
        }
        writeSortMode(SortMode.Manual)
    }
}

// A row of its own: a new id and uuid, so that sync sees a new note, and none of the source's
// favourite flag or Corbeille date
private fun copyOf(note: NoteEntity, place: NotePlace, title: String, position: Int, now: Instant) = NoteEntity(
    folderId = place.folderId,
    containerId = place.containerId,
    title = title,
    content = note.content,
    creationInstant = now,
    updatedInstant = now,
    uuid = Uuid.random().toString(),
    position = position,
)
