package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.components.items.trafficLightControls.WindowControlButtonStateItem
import kotlinx.coroutines.flow.StateFlow

data class CompositionUiState(
    val windowControlButtonsStateFlow: StateFlow<List<WindowControlButtonStateItem>>,
    val compositionItemListStateFlow: StateFlow<List<CompositionItem>>,
    val isFullScreenStateFlow: StateFlow<Boolean>,
    val onLeaveFullScreen: () -> Unit
)