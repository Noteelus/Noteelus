package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.notee.format.LinkEdit
import kotlinx.coroutines.flow.MutableStateFlow
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.notee.NoteeDefinedName
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFiles
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditorUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkChoice
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardPickableNote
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
    val onSelectedMediaToEdit: (PlatformFile?) -> Unit = {},
    // The names a note defines, read off the main thread, for the choices of a formula
    val suggestionNamesOf: suspend (String) -> List<NoteeDefinedName> = { emptyList() },
    // A choice taken: the change it makes to the note of that buffer, one step to Annuler
    val onSuggestionTaken: (Long, (TextFieldValue) -> TextFieldValue) -> Unit = { _, _ -> },
    // The notes a ::note line typed by hand can link to, as « Lier une note » lists them, read off the
    // main thread and anew when the notes change (a container locks): collected only while the caret
    // is in such a line's label
    val noteLinkChoices: Flow<List<NoteLinkChoice>> = emptyFlow(),
    // The link field open on the editor's selection, and what Enter and Esc do in it
    val linkFieldStateFlow: StateFlow<EditorLinkField?> = MutableStateFlow(null),
    val onLinkFieldConfirm: (label: String, address: String) -> Unit = { _, _ -> },
    val onLinkFieldDismiss: () -> Unit = {},
    // Files dragged from the system: whether the open note takes them now, and the drop at a line
    val acceptsFiles: () -> Boolean = { false },
    val onDropFiles: (List<PlatformFile>, FileDropPlace) -> Unit = { _, _ -> },
    // Cmd+V or Ctrl+V with files or a picture copied: true when it took them, and the field pastes nothing
    val onPasteFiles: () -> Boolean = { false },
    val onSyncCursorFromPaneEdit: (() -> Pair<Long, Int>?)? = null,
    val isReadOnlyStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val onCopyReadOnlyToSpace: () -> Unit = {},
    val onSyncReadOnly: () -> Unit = {},
    val onFieldValueChange: ((bufferId: Long, baseText: String, value: TextFieldValue) -> Unit)? = null,
    val remoteCursorsStateFlow: StateFlow<List<LanRemoteCursor>> = MutableStateFlow(emptyList()),
    val whiteboardPickerRequestFlow: StateFlow<WhiteboardEmbedPickerRequest?> = MutableStateFlow(null),
    val pendingWhiteboardFocusFlow: StateFlow<Pair<Long, String>?> = MutableStateFlow(null),
    val onConsumeWhiteboardFocus: () -> Unit = {},
)

data class WhiteboardEmbedPickerRequest(
    val candidates: List<WhiteboardPickableNote>,
    val onPick: (WhiteboardPickableNote) -> Unit,
    val onDismiss: () -> Unit,
)

// Where files dropped go: a line boundary at offset, in this text of this note. Once their copies
// are made, a note that has moved on since takes them at its cursor. Dropped on a picture or a
// gallery of the pane, intoPictures writes their pictures into it, in the note as it is then, and
// gives where the block that holds it ends, the other files going under it; null when the note no
// longer holds it there
data class FileDropPlace(
    val bufferId: Long,
    val text: String,
    val offset: Int,
    val intoPictures: ((note: String, embeds: List<String>) -> Pair<String, Int>?)? = null,
)

// The link field of the editor: the note and its text it was opened on, the selection, and what it
// edits there
data class EditorLinkField(val bufferId: Long, val text: String, val selection: TextRange, val edit: LinkEdit)

// A hint the editor shows under the text, about the lines its cursor is on, with what it names
data class EditorHintUiState(
    val text: StringResource,
    val args: List<String> = emptyList(),
)
