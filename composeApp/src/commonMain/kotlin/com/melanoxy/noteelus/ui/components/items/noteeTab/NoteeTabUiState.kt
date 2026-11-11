package com.melanoxy.noteelus.ui.components.items.noteeTab

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NoteeTabUiState (
    val tabListStateFlow: StateFlow<List<NoteTabStateItem>>,
    val onTabClick: (Int) -> Unit,
    val onAdditionalTabAction: (AdditionalTabAction) -> Unit,
    // The compact layout is on: the new note button shows and the two arrows are pressed
    val isMinimalStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
)