package com.melanoxy.noteelus.ui.components.items.searchBar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.code.theme.CodeTheme
import com.melanoxy.noteelus.core.notee.code.utils.SearchOption
import kotlinx.coroutines.flow.StateFlow

data class ActiveNoteSearch(
    val bufferId: Long,
    val text: String,
    val searchText: String,
    val searchOptions: List<SearchOption>,
    val theme: CodeTheme,
    val selectedMatch: TextRange?,
)

data class SearchBarEditorUiState(
    val isSearchBarEditorVisible: StateFlow<Boolean>,
    val searchBarUiState:NoteeSearchBarUiState,
    val replaceBarUiState:NoteeSearchBarUiState,
    val onNavigateToNextOrPreviousFoundItemClicked:(Int) -> Unit,
    val onReplaceClicked:() -> Unit,
    val onReplaceAllClicked:() -> Unit,
    val onToggleSearchBar: () -> Unit = {},
) {
    var activeSearch by mutableStateOf<ActiveNoteSearch?>(null)
    var editorHasFocus: Boolean = false
}