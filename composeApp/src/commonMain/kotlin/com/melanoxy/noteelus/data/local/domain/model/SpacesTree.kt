package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity

// Top-level hierarchy tree grouping Explorer rows by Space in display order (docs/design/spaces.md).
data class SpaceBranch(
    val space: SpaceEntity,
    val tree: NotesTree = NotesTree(),
)

data class SpacesTree(
    val spaces: List<SpaceBranch> = emptyList(),
    val activeSpaceId: Long? = null,
) {
    fun activeBranch(): SpaceBranch? =
        spaces.firstOrNull { it.space.id == activeSpaceId } ?: spaces.firstOrNull()

    fun nonEmptyBranches(): List<SpaceBranch> =
        spaces.filterNot { it.tree.isEmpty() }

    fun matching(query: String, matches: (String, String) -> Boolean): SpacesTree =
        copy(spaces = spaces.map { it.copy(tree = it.tree.matching(query, matches)) })

    fun favouritesOnly(): SpacesTree =
        copy(spaces = spaces.map { it.copy(tree = it.tree.favouritesOnly()) })
}

fun NotesTree.isEmpty(): Boolean = containers.isEmpty() && folders.isEmpty()

fun NotesTree.allNotes(): List<NoteEntity> = buildList {
    containers.forEach { container ->
        container.folders.forEach { addAll(it.notes) }
        addAll(container.notes)
    }
    folders.forEach { addAll(it.notes) }
}

fun spacesTreeOf(
    spaces: List<SpaceEntity>,
    containers: List<ContainerEntity>,
    folders: List<FolderEntity>,
    notes: List<NoteEntity>,
    sortMode: SortMode = SortMode.Manual,
    openContainers: Set<String> = emptySet(),
    activeSpaceId: Long? = spaces.firstOrNull()?.id,
): SpacesTree {
    if (spaces.isEmpty()) return SpacesTree(emptyList(), activeSpaceId = null)
    val sortedSpaces = spaces.sortedWith(compareBy<SpaceEntity> { it.position }.thenBy { it.id })
    val fallbackSpaceId = sortedSpaces.first().id
    val knownSpaceIds = sortedSpaces.mapTo(HashSet()) { it.id }
    val branches = sortedSpaces.map { space ->
        val spaceContainers = containers.filter { container ->
            val ownerId = container.spaceId?.takeIf { it in knownSpaceIds } ?: fallbackSpaceId
            ownerId == space.id
        }
        val spaceContainerIds = spaceContainers.mapTo(HashSet()) { it.id }
        val spaceFolders = folders.filter { folder ->
            val containerId = folder.containerId
            if (containerId != null) {
                containerId in spaceContainerIds
            } else {
                val ownerId = folder.spaceId?.takeIf { it in knownSpaceIds } ?: fallbackSpaceId
                ownerId == space.id
            }
        }
        SpaceBranch(
            space = space,
            tree = notesTreeOf(spaceContainers, spaceFolders, notes, sortMode, openContainers),
        )
    }
    val resolvedActiveId = activeSpaceId?.takeIf { it in knownSpaceIds } ?: fallbackSpaceId
    return SpacesTree(spaces = branches, activeSpaceId = resolvedActiveId)
}
