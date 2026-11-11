package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.notee.NoteeDefinedName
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
    // The names a note defines, read off the main thread, for the choices of a formula
    val suggestionNamesOf: suspend (String) -> List<NoteeDefinedName> = { emptyList() },
    // A choice taken: the change it makes to the note of that buffer, one step to Annuler
    val onSuggestionTaken: (Long, (TextFieldValue) -> TextFieldValue) -> Unit = { _, _ -> },
)

// A hint the editor shows under the text, about the lines its cursor is on, with what it names
data class EditorHintUiState(
    val text: StringResource,
    val args: List<String> = emptyList(),
)
