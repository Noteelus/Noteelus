package com.melanoxy.noteelus.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import kotlinx.coroutines.flow.first

internal data class ExternalImportDestination(
    val spaceId: Long,
    val spaceName: String,
    val place: NotePlace,
    val label: String,
    val isContainer: Boolean,
    val isIndented: Boolean,
)

internal data class ExternalImportChoices(
    val destinations: List<ExternalImportDestination>,
    val hasLockedContainers: Boolean,
    val showSpaceHeaders: Boolean,
)

internal fun buildExternalImportChoices(spacesTree: SpacesTree): ExternalImportChoices {
    val activeBranch = spacesTree.activeBranch()
    val orderedBranches = if (activeBranch == null) {
        spacesTree.spaces
    } else {
        listOf(activeBranch) + spacesTree.spaces.filter { it.space.id != activeBranch.space.id }
    }

    var hasLockedContainers = false
    val destinations = mutableListOf<ExternalImportDestination>()
    val spacesWithDestinations = HashSet<Long>()

    for (spaceBranch in orderedBranches) {
        val spaceId = spaceBranch.space.id
        val spaceName = spaceBranch.space.name
        val tree = spaceBranch.tree

        for (containerBranch in tree.containers) {
            if (containerBranch.container.isKeychain) continue
            if (containerBranch.isLocked) {
                hasLockedContainers = true
                continue
            }
            spacesWithDestinations += spaceId
            destinations += ExternalImportDestination(
                spaceId = spaceId,
                spaceName = spaceName,
                place = NotePlace.Container(containerBranch.container.id),
                label = containerBranch.container.name,
                isContainer = true,
                isIndented = false,
            )
            for (folderBranch in containerBranch.folders) {
                destinations += ExternalImportDestination(
                    spaceId = spaceId,
                    spaceName = spaceName,
                    place = NotePlace.Folder(folderBranch.folder.id),
                    label = folderBranch.folder.name,
                    isContainer = false,
                    isIndented = true,
                )
            }
        }

        for (folderBranch in tree.folders) {
            spacesWithDestinations += spaceId
            destinations += ExternalImportDestination(
                spaceId = spaceId,
                spaceName = spaceName,
                place = NotePlace.Folder(folderBranch.folder.id),
                label = folderBranch.folder.name,
                isContainer = false,
                isIndented = false,
            )
        }
    }

    return ExternalImportChoices(
        destinations = destinations,
        hasLockedContainers = hasLockedContainers,
        showSpaceHeaders = spacesWithDestinations.size > 1,
    )
}

internal fun defaultExternalImportDestination(
    choices: ExternalImportChoices,
    activePlace: NotePlace?,
    activeSpaceId: Long?,
): ExternalImportDestination? {
    if (choices.destinations.isEmpty()) return null
    if (activePlace != null) {
        choices.destinations.firstOrNull { it.place == activePlace }?.let { return it }
    }
    if (activeSpaceId != null) {
        choices.destinations.firstOrNull { it.spaceId == activeSpaceId }?.let { return it }
    }
    return choices.destinations.firstOrNull()
}

internal suspend fun resolveAutoImportDestination(noteRepository: NoteRepository): Pair<Long?, NotePlace?> {
    val spacesTree = noteRepository.getSpacesTreeFlow().first()
    val activePlace = noteRepository.noteEditorSession.editorStateFlow.value.place
    val choices = buildExternalImportChoices(spacesTree)
    val chosen = defaultExternalImportDestination(choices, activePlace, spacesTree.activeSpaceId)
    return if (chosen != null) {
        chosen.spaceId to chosen.place
    } else {
        null to noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
    }
}
