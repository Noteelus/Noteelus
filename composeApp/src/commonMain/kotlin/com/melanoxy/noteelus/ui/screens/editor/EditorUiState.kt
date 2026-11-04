package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFiles
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditorUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.StringResource

data class EditorUiState(
    val editorEventSharedFlow: SharedFlow<EditorEvent>,
    val noteeTabUiState: NoteeTabUiState,
    val searchBarEditorUiState: SearchBarEditorUiState,
    val editorStateFlow: StateFlow<NoteEditorState>,
    val editorHintStateFlow: StateFlow<EditorHintUiState?>, // what the editor says about the lines of its cursor
    val toolbarItemList: StateFlow<List<ToolbarItem>>,
    val onSelectedNewFilesToJoin: (PlatformFiles?) -> Unit,
)

// A hint the editor shows under the text, about the lines its cursor is on, with what it names
data class EditorHintUiState(
    val text: StringResource,
    val args: List<String> = emptyList(),
)
