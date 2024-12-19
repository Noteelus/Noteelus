package com.melanoxy.noteelus.ui.screens.composition

import kotlinx.coroutines.flow.StateFlow

data class CompositionUiState(
    val compositionItemList: StateFlow<List<CompositionItem>>,
)