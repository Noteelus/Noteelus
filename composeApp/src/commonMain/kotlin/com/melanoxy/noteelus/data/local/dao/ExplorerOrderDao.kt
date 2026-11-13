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
import com.melanoxy.noteelus.data.local.domain.model.ExplorerNeighbour
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.withPlacedBeside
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

    // Unlike the position, the place goes to Drive, so updatedInstant tells sync the note changed.
    // A sealed row's dates are in its head and stay 0 here
    @Query(
        "UPDATE $NOTE_TABLE_NAME SET folderId = :folderId, containerId = :containerId, position = :position, " +
            "updatedInstant = CASE WHEN sealedHead IS NULL THEN :movedInstant ELSE 0 END WHERE id = :noteId"
    )
    suspend fun writeNotePlace(noteId: Long, folderId: Long?, containerId: Long?, position: Int, movedInstant: Long)

    // A folder's notes follow it without a write of their own: they name the folder, not its level
    @Query("UPDATE $FOLDER_TABLE_NAME SET containerId = :containerId, position = :position, updatedInstant = CASE WHEN sealedHead IS NULL THEN :movedInstant ELSE 0 END WHERE id = :folderId")
    suspend fun writeFolderContainer(folderId: Long, containerId: Long?, position: Int, movedInstant: Long)

    // A new note, last at the place, named « <titre> <copySuffix> ». It is not a favourite
    @Transaction
    suspend fun copyNote(noteId: Long, target: NotePlace, copySuffix: String, now: Instant): PasteOutcome {
        val source = liveNote(noteId) ?: return PasteOutcome.SourceGone
        if (!isLive(target)) return PasteOutcome.TargetGone
        insertNote(copyOf(source, target, copyTitleOf(source.title, copySuffix), nextNotePosition(target), now))
        return PasteOutcome.Pasted
    }

    // Dupliquer: the copy Coller would make of the note in its own folder or container, last there.
    // Its id, null when the note or its place is gone
    @Transaction
    suspend fun duplicateNote(noteId: Long, copySuffix: String, now: Instant): Long? {
        val source = liveNote(noteId) ?: return null
        if (!isLive(source.place)) return null
        return insertNote(copyOf(source, source.place, copyTitleOf(source.title, copySuffix), nextNotePosition(source.place), now))
    }

    // The same row, last at the place: its id, uuid and favourite flag stay
    // With a neighbour, a drag of the explorer, it goes beside it instead, in the order shown;
    // under Nom or Date that order is frozen and the sort turns to manual, as Monter does. Only a
    // new place goes to Drive: the order stays on this device
    @Transaction
    suspend fun moveNoteTo(noteId: Long, target: NotePlace, now: Instant, beside: ExplorerNeighbour? = null): PasteOutcome {
        val note = liveNote(noteId) ?: return PasteOutcome.SourceGone
        if (!isLive(target)) return PasteOutcome.TargetGone
        val isNewPlace = note.place != target
        if (beside == null) {
            if (!isNewPlace) return PasteOutcome.AlreadyThere
            writeNotePlace(noteId, target.folderId, target.containerId, nextNotePosition(target), now.toEpochMilliseconds())
            return PasteOutcome.Pasted
        }
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = notesAt(target).inExplorerOrder(sortMode).map { it.id }
        val order = shown.withPlacedBeside(noteId, beside) ?: return PasteOutcome.TargetGone
        if (!isNewPlace && order == shown) return PasteOutcome.AlreadyThere
        freezeTheOrderShown(sortMode)
        if (isNewPlace) writeNotePlace(noteId, target.folderId, target.containerId, order.indexOf(noteId), now.toEpochMilliseconds())
        order.forEachIndexed { position, id -> writeNotePosition(id, position) }
        return PasteOutcome.Pasted
    }

    // Into a container, or to the root for null. The folder goes last there, its notes with it, or
    // beside a neighbour as a note does
    @Transaction
    suspend fun moveFolderTo(folderId: Long, containerId: Long?, now: Instant, beside: ExplorerNeighbour? = null): PasteOutcome {
        val folder = liveFolder(folderId) ?: return PasteOutcome.SourceGone
        if (containerId != null && liveContainer(containerId) == null) return PasteOutcome.TargetGone
        val isNewPlace = folder.containerId != containerId
        if (beside == null) {
            if (!isNewPlace) return PasteOutcome.AlreadyThere
            writeFolderContainer(folderId, containerId, nextFolderPosition(containerId), now.toEpochMilliseconds())
            return PasteOutcome.Pasted
        }
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = foldersIn(containerId).inExplorerOrder(sortMode).map { it.id }
        val order = shown.withPlacedBeside(folderId, beside) ?: return PasteOutcome.TargetGone
        if (!isNewPlace && order == shown) return PasteOutcome.AlreadyThere
        freezeTheOrderShown(sortMode)
        if (isNewPlace) writeFolderContainer(folderId, containerId, order.indexOf(folderId), now.toEpochMilliseconds())
        order.forEachIndexed { position, id -> writeFolderPosition(id, position) }
        return PasteOutcome.Pasted
    }

    // A container goes beside another one: containers have one level, so only their order changes
    @Transaction
    suspend fun moveContainerBeside(containerId: Long, beside: ExplorerNeighbour): PasteOutcome {
        if (liveContainer(containerId) == null) return PasteOutcome.SourceGone
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = containers().inExplorerOrder(sortMode).map { it.id }
        val order = shown.withPlacedBeside(containerId, beside) ?: return PasteOutcome.TargetGone
        if (order == shown) return PasteOutcome.AlreadyThere
        freezeTheOrderShown(sortMode)
        order.forEachIndexed { position, id -> writeContainerPosition(id, position) }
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

// « Courses (copie) »; the copy of a note with no title is « (copie) », with no space before it
internal fun copyTitleOf(title: String, copySuffix: String): String = if (title.isBlank()) copySuffix else "$title $copySuffix"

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
