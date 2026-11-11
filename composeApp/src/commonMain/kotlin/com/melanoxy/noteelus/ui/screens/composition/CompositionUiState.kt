package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.components.items.trafficLightControls.WindowControlButtonStateItem
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeKeys.NoteeKeysUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CompositionUiState(
    val windowControlButtonsStateFlow: StateFlow<List<WindowControlButtonStateItem>>,
    val compositionItemListStateFlow: StateFlow<List<CompositionItem>>,
    val isFullScreenStateFlow: StateFlow<Boolean>,
    val onLeaveFullScreen: () -> Unit,
    // The dialog of the keys of this device, while it is open
    val keysStateFlow: StateFlow<NoteeKeysUiState?> = MutableStateFlow(null),
    // « Modifier dans l'éditeur » on the item with this key: the editor's cursor goes to the start of
    // the item's text, the editor is shown and takes the focus
    val onEditInEditor: (itemKey: String) -> Unit = {},
    // A click below the last block: an empty paragraph there, that onLeave closes when it loses the
    // focus. Null in a note that is read-only
    val newParagraphAtTheEnd: (onLeave: () -> Unit) -> CompositionItem.Text? = { null },
)