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
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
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

@Dao
interface ExplorerOrderDao {

    @Query("SELECT sortMode FROM $USER_PREFERENCES_TABLE_NAME ORDER BY id LIMIT 1")
    suspend fun sortMode(): SortMode?

    @Query("SELECT sortMode FROM $USER_PREFERENCES_TABLE_NAME ORDER BY id LIMIT 1")
    fun sortModeFlow(): Flow<SortMode?>

    @Query("UPDATE $USER_PREFERENCES_TABLE_NAME SET sortMode = :sortMode")
    suspend fun writeSortMode(sortMode: SortMode)

    @Query("SELECT * FROM $CONTAINER_TABLE_NAME WHERE deletedAt IS NULL")
    suspend fun containers(): List<ContainerEntity>

    @Query("SELECT * FROM $CONTAINER_TABLE_NAME WHERE deletedAt IS NULL AND spaceId IS :spaceId")
    suspend fun containersInSpace(spaceId: Long?): List<ContainerEntity>

    // The folders of one level: the root of a Space for containerId == null, or inside a container
    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NULL AND containerId IS :containerId")
    suspend fun foldersIn(containerId: Long?): List<FolderEntity>

    @Query("SELECT * FROM $FOLDER_TABLE_NAME WHERE deletedAt IS NULL AND containerId IS NULL AND spaceId IS :spaceId")
    suspend fun rootFoldersInSpace(spaceId: Long?): List<FolderEntity>

    suspend fun foldersAt(containerId: Long?, spaceId: Long?): List<FolderEntity> =
        if (containerId != null) foldersIn(containerId) else rootFoldersInSpace(spaceId)

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId = :folderId AND deletedAt IS NULL")
    suspend fun notesOf(folderId: Long): List<NoteEntity>

    @Query("SELECT * FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId AND deletedAt IS NULL")
    suspend fun notesDirectlyIn(containerId: Long): List<NoteEntity>

    suspend fun notesAt(place: NotePlace): List<NoteEntity> = when (place) {
        is NotePlace.Folder -> notesOf(place.folderId)
        is NotePlace.Container -> notesDirectlyIn(place.containerId)
    }

    @Query("UPDATE $CONTAINER_TABLE_NAME SET position = :position WHERE id = :containerId")
    suspend fun writeContainerPosition(containerId: Long, position: Int)

    @Query("UPDATE $FOLDER_TABLE_NAME SET position = :position WHERE id = :folderId")
    suspend fun writeFolderPosition(folderId: Long, position: Int)

    @Query("UPDATE $NOTE_TABLE_NAME SET position = :position WHERE id = :noteId")
    suspend fun writeNotePosition(noteId: Long, position: Int)

    @Transaction
    suspend fun moveContainer(containerId: Long, direction: MoveDirection): Boolean {
        val container = liveContainer(containerId) ?: return false
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = containersInSpace(container.spaceId).inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == containerId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, item -> writeContainerPosition(item.id, position) }
        return true
    }

    @Transaction
    suspend fun moveFolder(folderId: Long, direction: MoveDirection): Boolean {
        val folder = liveFolder(folderId) ?: return false
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = foldersAt(folder.containerId, folder.spaceId).inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == folderId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, sibling -> writeFolderPosition(sibling.id, position) }
        return true
    }

    @Transaction
    suspend fun moveNote(noteId: Long, direction: MoveDirection): Boolean {
        val note = liveNote(noteId) ?: return false
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = notesAt(note.place).inExplorerOrder(sortMode)
        val moved = shown.withNeighbourSwapped(shown.indexOfFirst { it.id == noteId }, direction) ?: return false
        freezeTheOrderShown(sortMode)
        moved.forEachIndexed { position, movedNote -> writeNotePosition(movedNote.id, position) }
        return true
    }

    // ---- COLLER ----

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

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $NOTE_TABLE_NAME WHERE folderId = :folderId")
    suspend fun nextNotePosition(folderId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $NOTE_TABLE_NAME WHERE folderId IS NULL AND containerId = :containerId")
    suspend fun nextNotePositionInContainer(containerId: Long): Int

    suspend fun nextNotePosition(place: NotePlace): Int = when (place) {
        is NotePlace.Folder -> nextNotePosition(place.folderId)
        is NotePlace.Container -> nextNotePositionInContainer(place.containerId)
    }

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $FOLDER_TABLE_NAME WHERE containerId = :containerId")
    suspend fun nextFolderPositionInContainer(containerId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $FOLDER_TABLE_NAME WHERE containerId IS NULL AND spaceId IS :spaceId")
    suspend fun nextRootFolderPosition(spaceId: Long?): Int

    suspend fun nextFolderPosition(containerId: Long?, spaceId: Long? = null): Int =
        if (containerId != null) nextFolderPositionInContainer(containerId) else nextRootFolderPosition(spaceId)

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $CONTAINER_TABLE_NAME WHERE spaceId IS :spaceId")
    suspend fun nextContainerPosition(spaceId: Long?): Int

    suspend fun nextContainerPosition(): Int = nextContainerPosition(null)

    suspend fun isLive(place: NotePlace): Boolean = when (place) {
        is NotePlace.Folder -> liveFolder(place.folderId) != null
        is NotePlace.Container -> liveContainer(place.containerId) != null
    }

    @Query(
        "UPDATE $NOTE_TABLE_NAME SET folderId = :folderId, containerId = :containerId, position = :position, " +
            "updatedInstant = CASE WHEN sealedHead IS NULL THEN :movedInstant ELSE 0 END WHERE id = :noteId"
    )
    suspend fun writeNotePlace(noteId: Long, folderId: Long?, containerId: Long?, position: Int, movedInstant: Long)

    @Query(
        "UPDATE $FOLDER_TABLE_NAME SET containerId = :containerId, spaceId = :spaceId, position = :position, " +
            "updatedInstant = CASE WHEN sealedHead IS NULL THEN :movedInstant ELSE 0 END WHERE id = :folderId"
    )
    suspend fun writeFolderContainer(folderId: Long, containerId: Long?, spaceId: Long?, position: Int, movedInstant: Long)

    @Query("UPDATE $CONTAINER_TABLE_NAME SET spaceId = :spaceId, position = :position, updatedInstant = :movedInstant WHERE id = :containerId")
    suspend fun writeContainerSpace(containerId: Long, spaceId: Long?, position: Int, movedInstant: Long)

    @Transaction
    suspend fun copyNote(noteId: Long, target: NotePlace, copySuffix: String, now: Instant): PasteOutcome {
        val source = liveNote(noteId) ?: return PasteOutcome.SourceGone
        if (!isLive(target)) return PasteOutcome.TargetGone
        insertNote(copyOf(source, target, copyTitleOf(source.title, copySuffix), nextNotePosition(target), now))
        return PasteOutcome.Pasted
    }

    @Transaction
    suspend fun duplicateNote(noteId: Long, copySuffix: String, now: Instant): Long? {
        val source = liveNote(noteId) ?: return null
        if (!isLive(source.place)) return null
        return insertNote(copyOf(source, source.place, copyTitleOf(source.title, copySuffix), nextNotePosition(source.place), now))
    }

    @Query("UPDATE $FOLDER_TABLE_NAME SET spaceId = NULL WHERE containerId = :containerId AND spaceId IS NOT NULL")
    suspend fun clearFolderSpaceIdsInContainer(containerId: Long)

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

    @Transaction
    suspend fun moveFolderTo(
        folderId: Long,
        containerId: Long?,
        now: Instant,
        beside: ExplorerNeighbour? = null,
        spaceId: Long? = null,
    ): PasteOutcome {
        val folder = liveFolder(folderId) ?: return PasteOutcome.SourceGone
        if (containerId != null) liveContainer(containerId) ?: return PasteOutcome.TargetGone
        val sourceSpaceId = folder.containerId?.let { liveContainer(it)?.spaceId } ?: folder.spaceId
        val resolvedSpaceId = if (containerId != null) null else (spaceId ?: sourceSpaceId)
        val isNewPlace = folder.containerId != containerId || (containerId == null && folder.spaceId != resolvedSpaceId)
        if (beside == null) {
            if (!isNewPlace) return PasteOutcome.AlreadyThere
            writeFolderContainer(
                folderId, containerId, resolvedSpaceId,
                nextFolderPosition(containerId, resolvedSpaceId), now.toEpochMilliseconds(),
            )
            return PasteOutcome.Pasted
        }
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = foldersAt(containerId, resolvedSpaceId).inExplorerOrder(sortMode).map { it.id }
        val order = shown.withPlacedBeside(folderId, beside) ?: return PasteOutcome.TargetGone
        if (!isNewPlace && order == shown) return PasteOutcome.AlreadyThere
        freezeTheOrderShown(sortMode)
        if (isNewPlace) {
            writeFolderContainer(folderId, containerId, resolvedSpaceId, order.indexOf(folderId), now.toEpochMilliseconds())
        }
        order.forEachIndexed { position, id -> writeFolderPosition(id, position) }
        return PasteOutcome.Pasted
    }

    @Transaction
    suspend fun moveContainerBeside(containerId: Long, beside: ExplorerNeighbour): PasteOutcome {
        val container = liveContainer(containerId) ?: return PasteOutcome.SourceGone
        val sortMode = sortMode() ?: SortMode.Manual
        val shown = containersInSpace(container.spaceId).inExplorerOrder(sortMode).map { it.id }
        val order = shown.withPlacedBeside(containerId, beside) ?: return PasteOutcome.TargetGone
        if (order == shown) return PasteOutcome.AlreadyThere
        freezeTheOrderShown(sortMode)
        order.forEachIndexed { position, id -> writeContainerPosition(id, position) }
        return PasteOutcome.Pasted
    }

    @Transaction
    suspend fun moveContainerToSpace(containerId: Long, targetSpaceId: Long, now: Instant): PasteOutcome {
        val container = liveContainer(containerId) ?: return PasteOutcome.SourceGone
        if (container.spaceId == targetSpaceId) return PasteOutcome.AlreadyThere
        writeContainerSpace(containerId, targetSpaceId, nextContainerPosition(targetSpaceId), now.toEpochMilliseconds())
        clearFolderSpaceIdsInContainer(containerId)
        return PasteOutcome.Pasted
    }

    @Transaction
    suspend fun copyFolder(folderId: Long, containerId: Long?, copySuffix: String, now: Instant, spaceId: Long? = null): PasteOutcome {
        val source = liveFolder(folderId) ?: return PasteOutcome.SourceGone
        val targetContainer = containerId?.let { liveContainer(it) ?: return PasteOutcome.TargetGone }
        val sourceSpaceId = source.containerId?.let { liveContainer(it)?.spaceId } ?: source.spaceId
        val resolvedSpaceId = if (containerId != null) null else (spaceId ?: sourceSpaceId)
        val destinationSpaceId = if (containerId != null) targetContainer?.spaceId else resolvedSpaceId
        val targetName = if (destinationSpaceId != null && destinationSpaceId != sourceSpaceId) source.name else "${source.name} $copySuffix"
        copyFolderInto(source, containerId, resolvedSpaceId, targetName, nextFolderPosition(containerId, resolvedSpaceId), now)
        return PasteOutcome.Pasted
    }

    @Transaction
    suspend fun copyContainer(containerId: Long, copySuffix: String, now: Instant, targetSpaceId: Long? = null): PasteOutcome {
        val source = liveContainer(containerId) ?: return PasteOutcome.SourceGone
        val resolvedSpaceId = targetSpaceId ?: source.spaceId
        val name = if (targetSpaceId != null && targetSpaceId != source.spaceId) source.name else "${source.name} $copySuffix"
        val copyId = insertContainer(
            ContainerEntity(
                name = name,
                color = source.color,
                updatedInstant = now,
                creationInstant = now,
                position = nextContainerPosition(resolvedSpaceId),
                spaceId = resolvedSpaceId,
            )
        )
        foldersIn(containerId).inExplorerOrder(SortMode.Manual).forEachIndexed { position, folder ->
            copyFolderInto(folder, copyId, null, folder.name, position, now)
        }
        val target = NotePlace.Container(copyId)
        notesDirectlyIn(containerId).inExplorerOrder(SortMode.Manual).forEachIndexed { position, note ->
            insertNote(copyOf(note, target, note.title, position, now))
        }
        return PasteOutcome.Pasted
    }

    suspend fun copyFolderInto(source: FolderEntity, containerId: Long?, spaceId: Long?, name: String, position: Int, now: Instant) {
        val copyId = insertFolder(
            FolderEntity(
                name = name,
                updatedInstant = now,
                creationInstant = now,
                position = position,
                containerId = containerId,
                spaceId = spaceId,
            )
        )
        val target = NotePlace.Folder(copyId)
        notesOf(source.id).inExplorerOrder(SortMode.Manual).forEachIndexed { notePosition, note ->
            insertNote(copyOf(note, target, note.title, notePosition, now))
        }
    }

    // The order of these trees written into the positions, whole or not at all, and the sort turned
    // to manual: for the repository, which alone can sort the sealed rows by their opened heads
    @Transaction
    suspend fun writeOrderShown(trees: List<NotesTree>) {
        trees.forEach { tree ->
            tree.containers.forEachIndexed { position, branch ->
                writeContainerPosition(branch.container.id, position)
                branch.notes.forEachIndexed { notePosition, note -> writeNotePosition(note.id, notePosition) }
                writeFolderPositions(branch.folders)
            }
            writeFolderPositions(tree.folders)
        }
        writeSortMode(SortMode.Manual)
    }

    suspend fun writeFolderPositions(folders: List<FolderBranch>) {
        folders.forEachIndexed { folderPosition, folder ->
            writeFolderPosition(folder.folder.id, folderPosition)
            folder.notes.forEachIndexed { notePosition, note -> writeNotePosition(note.id, notePosition) }
        }
    }

    suspend fun freezeTheOrderShown(sortMode: SortMode) {
        if (sortMode == SortMode.Manual) return
        val allContainers = containers()
        allContainers.groupBy { it.spaceId }.forEach { (_, spaceContainers) ->
            spaceContainers.inExplorerOrder(sortMode).forEachIndexed { position, container ->
                writeContainerPosition(container.id, position)
                notesDirectlyIn(container.id).inExplorerOrder(sortMode).forEachIndexed { notePosition, note ->
                    writeNotePosition(note.id, notePosition)
                }
            }
        }
        allContainers.map { it.id }.forEach { containerId ->
            foldersIn(containerId).inExplorerOrder(sortMode).forEachIndexed { position, folder ->
                writeFolderPosition(folder.id, position)
                notesOf(folder.id).inExplorerOrder(sortMode).forEachIndexed { notePosition, note ->
                    writeNotePosition(note.id, notePosition)
                }
            }
        }
        foldersIn(null).groupBy { it.spaceId }.forEach { (_, rootFolders) ->
            rootFolders.inExplorerOrder(sortMode).forEachIndexed { position, folder ->
                writeFolderPosition(folder.id, position)
                notesOf(folder.id).inExplorerOrder(sortMode).forEachIndexed { notePosition, note ->
                    writeNotePosition(note.id, notePosition)
                }
            }
        }
        writeSortMode(SortMode.Manual)
    }
}

internal fun copyTitleOf(title: String, copySuffix: String): String = if (title.isBlank()) copySuffix else "$title $copySuffix"

private fun copyOf(note: NoteEntity, place: NotePlace, title: String, position: Int, now: Instant) = NoteEntity(
    folderId = place.folderId,
    containerId = place.containerId,
    title = title,
    content = note.content,
    creationInstant = now,
    updatedInstant = now,
    uuid = Uuid.random().toString(),
    position = position,
    mediaStorage = note.mediaStorage,
    icon = note.icon,
    iconColor = note.iconColor,
)
