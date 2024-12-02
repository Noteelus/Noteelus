package com.melanoxy.noteelus.ui.components.items.searchBar

import kotlinx.coroutines.flow.StateFlow

data class SearchBarEditorUiState(
    val isSearchBarEditorVisible: StateFlow<Boolean>,
    val searchBarUiState:NoteeSearchBarUiState,
    val replaceBarUiState:NoteeSearchBarUiState,
    val onNavigateToNextOrPreviousFoundItemClicked:(Int) -> Unit,
    val onReplaceClicked:() -> Unit,
    val onReplaceAllClicked:() -> Unit,
)