package com.melanoxy.noteelus.ui.components.fileTree

import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.place
import kotlin.time.Instant

// A row of the explorer. Containers, folders and notes have ids of their own sequences, so a row
// is told by its key, which names its kind too
sealed class ExplorerElement {
    abstract val id: Long
    abstract val name: String
    open val children: List<ExplorerElement>? = null
    abstract val key: String
    abstract val created: Instant
    // The container it is in, whose colour runs down its left; null at the root
    abstract val container: ContainerEntity?
}

data class ContainerElement(
    override val id: Long,
    override val name: String,
    override val children: List<ExplorerElement>, // its folders, then its own notes
    val containerEntity: ContainerEntity,
    // An encrypted container whose password has not been typed: its padlock and its name alone
    val isLocked: Boolean = false,
) : ExplorerElement() {
    override val key get() = containerKey(id)
    override val created get() = containerEntity.creationInstant
    override val container: ContainerEntity? get() = null
    val isEncrypted: Boolean get() = containerEntity.isEncrypted
    val isKeychain: Boolean get() = containerEntity.isKeychain
}

data class FolderElement(
    override val id: Long,
    override val name: String,
    override val children: List<NoteElement>,
    val folderEntity: FolderEntity,
    override val container: ContainerEntity? = null,
) : ExplorerElement() {
    override val key get() = folderKey(id)
    override val created get() = folderEntity.creationInstant
}

// A leaf: nothing is listed under a note. folderEntity is null for a note directly in a container
data class NoteElement(
    override val id: Long,
    override val name: String,
    val folderEntity: FolderEntity?,
    val noteEntity: NoteEntity,
    val isFavorite: Boolean = noteEntity.isFavorite,
    override val container: ContainerEntity? = null,
) : ExplorerElement() {
    override val key get() = noteKey(id)
    override val created get() = noteEntity.creationInstant
}

fun ExplorerElement.isLockedContainer(): Boolean = (this as? ContainerElement)?.isLocked == true

fun ExplorerElement.sharedOutKey(): Pair<String, String> = when (this) {
    is NoteElement -> SHARED_KIND_NOTE to noteEntity.uuid
    is FolderElement -> SHARED_KIND_FOLDER to folderEntity.uuid
    is ContainerElement -> SHARED_KIND_CONTAINER to containerEntity.uuid
}

fun ContainerElement.noteCount(): Int =
    if (isLocked) 0 else children.sumOf { child ->
        when (child) {
            is NoteElement -> 1
            is FolderElement -> child.children.size
            is ContainerElement -> child.noteCount()
        }
    }

// Folders keep their bare id, as the stored open set has them; a container's id gets a « c »
fun containerKey(id: Long) = "c$id"
fun folderKey(id: Long) = "$id"
fun noteKey(id: Long) = "n$id"

// Where a note pasted or made on this row goes: the container itself, the folder itself, the
// place of the note
val ExplorerElement.notePlace: NotePlace
    get() = when (this) {
        is ContainerElement -> NotePlace.Container(id)
        is FolderElement -> NotePlace.Folder(id)
        is NoteElement -> noteEntity.place
    }

// The level a folder pasted or made on this row goes to: the container, or the root (null)
val ExplorerElement.folderLevel: Long?
    get() = if (this is ContainerElement) id else container?.id

// A note's row, wherever it is in the tree
fun List<ExplorerElement>.noteElement(noteId: Long): NoteElement? = firstNotNullOfOrNull { element ->
    if (element is NoteElement) element.takeIf { it.id == noteId } else element.children.orEmpty().noteElement(noteId)
}

// The keys of the rows from the root down to this note, as the explorer opens them
val NoteElement.keysFromTheRoot: List<String>
    get() = listOfNotNull(container?.id?.let(::containerKey), folderEntity?.id?.let(::folderKey), key)

// The rows of the tree as the explorer shows them: the containers, then the folders of the root
fun explorerElementsOf(tree: NotesTree): List<ExplorerElement> {
    fun FolderBranch.element(container: ContainerEntity?) = FolderElement(
        id = folder.id,
        name = folder.name,
        children = notes.map { NoteElement(it.id, it.title, folder, it, container = container) },
        folderEntity = folder,
        container = container,
    )
    return tree.containers.map { branch ->
        val container = branch.container
        ContainerElement(
            id = container.id,
            name = container.name,
            children = branch.folders.map { it.element(container) } +
                branch.notes.map { NoteElement(it.id, it.title, null, it, container = container) },
            containerEntity = container,
            isLocked = branch.isLocked,
        )
    } + tree.folders.map { it.element(null) }
}
