package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.drive.SharedWithMeTreeItem
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerClipboard
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerEvent
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

data class ActionBarUiState(
    val actionStateItems: List<ActionStateItem>,
    val explorerToolItem: List<ToolbarItem>,
    val onActionClick: (ActionBarAction) -> Unit,
    val explorerEventSharedFlow: SharedFlow<ExplorerEvent>,
    // Every container, folder and note, each level in the order of the sort
    val explorerTreeStateFlow: StateFlow<NotesTree>,
    // Multi-Space hierarchy (all Spaces + active Space ID)
    val spacesTreeStateFlow: StateFlow<SpacesTree> = MutableStateFlow(SpacesTree()),
    val defaultAccentStateFlow: StateFlow<AccentColor> = MutableStateFlow(AccentColor.Coral),
    val primaryDriveEmailStateFlow: StateFlow<String?> = MutableStateFlow(null),
    val secondaryDriveEmailsStateFlow: StateFlow<List<String>> = MutableStateFlow(emptyList()),
    // The explorer shows only the favourite notes while this is on
    val favouritesOnlyStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val onToggleFavouritesOnly: () -> Unit = {},
    // What Copier or Couper remembered, a cut item showing faded
    val explorerClipboardStateFlow: StateFlow<ExplorerClipboard?> = MutableStateFlow(null),
    // The keys of the rows selected together; empty while the explorer acts on the highlighted row
    val explorerSelectionStateFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    // A phone's selection mode, with its bar
    val explorerPickingStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val explorerContent: @Composable (ActionBarUiState) -> Unit = { }, // need to be implemented in the screen composable with .copy(...)
    // Réglages, which the Mac's left panel shows in the explorer's place while they are open
    val isSettingsOpenStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    // The keys down to a note the explorer is asked to show, from a tab's menu: the panel opens,
    // the rows open, the note is highlighted, then onNoteRevealed
    val noteToRevealStateFlow: StateFlow<List<String>?> = MutableStateFlow(null),
    val onNoteRevealed: () -> Unit = {},
    val onCloseSettings: () -> Unit = {},
    // The desktop's panel of the explorer, open or not: kept from one launch to the next
    val isExplorerOpenStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val onExplorerOpenChange: (Boolean) -> Unit = {},
    val openNoteIdStateFlow: StateFlow<Long?> = MutableStateFlow(null),
    val settingsContent: @Composable () -> Unit = { },
    val sharedOutStateFlow: StateFlow<List<SharedOutEntity>> = MutableStateFlow(emptyList()),
    val sharedWithMeStateFlow: StateFlow<List<SharedWithMeTreeItem>> = MutableStateFlow(emptyList()),
    val isSyncingSharedStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val isDriveConnectedStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val openNoteEncryptedStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val openNoteSharedOutStateFlow: StateFlow<SharedOutEntity?> = MutableStateFlow(null),
    val openNoteReadOnlyLinkStateFlow: StateFlow<SharedLinkEntity?> = MutableStateFlow(null),
)
