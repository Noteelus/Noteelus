package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorState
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
    val editorStateFlow: StateFlow<NoteEditorState>,
    val toolbarItemList: StateFlow<List<ToolbarItem>>,
    val onSelectedNewFilesToJoin: (PlatformFiles?) -> Unit,
)