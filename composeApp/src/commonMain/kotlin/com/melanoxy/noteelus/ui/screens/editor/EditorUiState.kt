package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFiles
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditorUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

data class EditorUiState(
    val editorEventSharedFlow: SharedFlow<EditorEvent>,
    val noteeTabUiState: NoteeTabUiState,
    val searchBarEditorUiState: SearchBarEditorUiState,
    val editorTextFieldValueStateFlow: StateFlow<TextFieldValue>,
    val toolbarItemList: StateFlow<List<ToolbarItem>>,
    val onSelectedNewFilesToJoin: (PlatformFiles?) -> Unit,
)