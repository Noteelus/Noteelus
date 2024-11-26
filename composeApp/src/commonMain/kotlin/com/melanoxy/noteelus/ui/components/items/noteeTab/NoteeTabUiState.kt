package com.melanoxy.noteelus.ui.components.items.noteeTab

import kotlinx.coroutines.flow.StateFlow

data class NoteeTabUiState (
    val tabListStateFlow: StateFlow<List<NoteTabStateItem>>,
    val onTabClick: (Int) -> Unit,
    val onAdditionalTabAction: (AdditionalTabAction) -> Unit,
)