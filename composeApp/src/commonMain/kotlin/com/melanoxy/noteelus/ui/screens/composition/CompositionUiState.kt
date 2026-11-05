package com.melanoxy.noteelus.ui.screens.composition

import kotlinx.coroutines.flow.MutableStateFlow
import com.melanoxy.noteelus.ui.components.items.trafficLightControls.WindowControlButtonStateItem
import kotlinx.coroutines.flow.StateFlow

data class CompositionUiState(
    val windowControlButtonsStateFlow: StateFlow<List<WindowControlButtonStateItem>>,
    val compositionItemListStateFlow: StateFlow<List<CompositionItem>>,
    val isFullScreenStateFlow: StateFlow<Boolean>,
    val onLeaveFullScreen: () -> Unit,
    // The Mac's pin: whether the window stays above the others, and the click that switches it
    val isAlwaysOnTopStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val onToggleAlwaysOnTop: () -> Unit = {},
)