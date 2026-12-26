package com.melanoxy.noteelus.feature.shell.actionBar

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.drive.SharedWithMeTree
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanRoomAuthRequired
import com.melanoxy.noteelus.data.lan.LanRoomStatus
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerClipboard
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerEvent
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.core.platform.InstalledBrowser
import com.melanoxy.noteelus.core.designsystem.toolbar.ToolbarItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

data class ActionBarUiState(
    val actionStateItems: List<ActionStateItem>,
    val explorerToolItem: List<ToolbarItem>,
    val onActionClick: (ActionBarAction) -> Unit,
    val explorerEventSharedFlow: SharedFlow<ExplorerEvent>,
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
    val isAnyDriveConnectedStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val isDriveSyncAvailableStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val isDriveSyncingStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val canShareCurrentNotePubliclyStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val currentNoteSharedOutStateFlow: StateFlow<SharedOutEntity?> = MutableStateFlow(null),
    val sharedOutMapStateFlow: StateFlow<Map<Pair<String, String>, SharedOutEntity>> = MutableStateFlow(emptyMap()),
    val sharedWithMeTreeStateFlow: StateFlow<SharedWithMeTree> = MutableStateFlow(SharedWithMeTree()),
    val isSyncingSharedStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val isSharingPubliclyStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val sharingExplorerKeyStateFlow: StateFlow<String?> = MutableStateFlow(null),
    val lanPeersStateFlow: StateFlow<List<LanPeer>> = MutableStateFlow(emptyList()),
    val lanRoomStatusStateFlow: StateFlow<Map<String, LanRoomStatus>> = MutableStateFlow(emptyMap()),
    val lanProtectedRoomUuidsStateFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    val lanRoomAuthRequiredStateFlow: StateFlow<Map<String, LanRoomAuthRequired>> = MutableStateFlow(emptyMap()),
    val installedBrowsersStateFlow: StateFlow<List<InstalledBrowser>> = MutableStateFlow(emptyList()),
    val linkBrowserOverridesStateFlow: StateFlow<Map<String, String>> = MutableStateFlow(emptyMap()),
    val deepSearchCorpusStateFlow: StateFlow<DeepSearchCorpus> = MutableStateFlow(DeepSearchCorpus()),
)
