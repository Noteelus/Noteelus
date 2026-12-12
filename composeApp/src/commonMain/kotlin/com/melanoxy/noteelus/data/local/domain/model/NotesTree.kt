package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity

// Every live row as the explorer shows it, each level in the order of the sort: the containers
// first, each with its folders then its own notes, then the folders of the root
data class NotesTree(
    val containers: List<ContainerBranch> = emptyList(),
    val folders: List<FolderBranch> = emptyList(),
) {
    // In the order shown, those directly in a container included
    val allNotes: List<NoteEntity>
        get() = containers.flatMap { container -> container.folders.flatMap { it.notes } + container.notes } +
            folders.flatMap { it.notes }
}

data class ContainerBranch(
    val container: ContainerEntity,
    val folders: List<FolderBranch>,
    val notes: List<NoteEntity>, // those directly in it
    // An encrypted container whose key is not in memory: its name alone shows, nothing under it
    val isLocked: Boolean = false,
)

data class FolderBranch(val folder: FolderEntity, val notes: List<NoteEntity>)

// A folder or a note whose parent is not among the live rows given is left out: it is on its way
// to the Corbeille, or out of it, in a write the next emission shows whole
fun notesTreeOf(
    containers: List<ContainerEntity>,
    folders: List<FolderEntity>,
    notes: List<NoteEntity>,
    sortMode: SortMode,
    // The uuids of the encrypted containers that are open; the others are locked
    openContainers: Set<String> = emptySet(),
): NotesTree {
    val liveNotes = notes.filter { it.deletedAt == null }
    val notesOfFolder = liveNotes.filter { it.folderId != null }.groupBy { it.folderId }
    val notesOfContainer = liveNotes.filter { it.folderId == null }.groupBy { it.containerId }
    val foldersOfLevel = folders.filter { it.deletedAt == null }.groupBy { it.containerId }
    fun branchesOf(containerId: Long?) = foldersOfLevel[containerId].orEmpty().inExplorerOrder(sortMode).map { folder ->
        FolderBranch(folder, notesOfFolder[folder.id].orEmpty().inExplorerOrder(sortMode))
    }
    return NotesTree(
        containers = containers.filter { it.deletedAt == null }.inExplorerOrder(sortMode).map { container ->
            ContainerBranch(
                container = container,
                folders = branchesOf(container.id),
                notes = notesOfContainer[container.id].orEmpty().inExplorerOrder(sortMode),
                isLocked = container.isEncrypted && container.uuid !in openContainers,
            )
        },
        folders = branchesOf(null),
    )
}

// The explorer's search: a container or a folder whose name matches keeps all it holds, one that
// holds a matching note keeps that note under it, so a note found shows with its container and
// folder. matches is told a name and the query
fun NotesTree.matching(query: String, matches: (String, String) -> Boolean): NotesTree =
    matching(query = query, matches = matches, matchingNoteIds = emptySet())

fun NotesTree.matching(
    query: String,
    matches: (String, String) -> Boolean,
    matchingNoteIds: Set<Long>,
): NotesTree {
    if (query.isEmpty()) return this
    fun NoteEntity.matchesNote() = matches(title, query) || id in matchingNoteIds
    fun FolderBranch.found(): FolderBranch? =
        if (matches(folder.name, query)) this else copy(notes = notes.filter { it.matchesNote() }).takeIf { it.notes.isNotEmpty() }
    return NotesTree(
        containers = containers.mapNotNull { branch ->
            if (matches(branch.container.name, query)) return@mapNotNull branch
            val found = branch.copy(folders = branch.folders.mapNotNull { it.found() }, notes = branch.notes.filter { it.matchesNote() })
            found.takeIf { it.folders.isNotEmpty() || it.notes.isNotEmpty() }
        },
        folders = folders.mapNotNull { it.found() },
    )
}

// The favourites filter: only the favourite notes, under the containers and folders that hold one
fun NotesTree.favouritesOnly(): NotesTree {
    fun FolderBranch.favourites() = copy(notes = notes.filter { it.isFavorite }).takeIf { it.notes.isNotEmpty() }
    return NotesTree(
        containers = containers.mapNotNull { branch ->
            branch.copy(folders = branch.folders.mapNotNull { it.favourites() }, notes = branch.notes.filter { it.isFavorite })
                .takeIf { it.folders.isNotEmpty() || it.notes.isNotEmpty() }
        },
        folders = folders.mapNotNull { it.favourites() },
    )
}
