package com.melanoxy.noteelus.feature.pane

import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneCursorPlacement
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeGalleryPlace
import com.melanoxy.noteelus.core.notee.NoteeRawSlices
import com.melanoxy.noteelus.core.notee.code.utils.SearchBarEditorUiState
import com.melanoxy.noteelus.core.designsystem.trafficLightControls.WindowControlButtonStateItem
import com.melanoxy.noteelus.feature.pane.items.noteeKeys.NoteeKeysUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CompositionUiState(
    val windowControlButtonsStateFlow: StateFlow<List<WindowControlButtonStateItem>>,
    val compositionItemListStateFlow: StateFlow<List<CompositionItem>>,
    val isFullScreenStateFlow: StateFlow<Boolean>,
    val isEditorFoldedStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val noteHeader: PaneNoteHeaderController? = null,
    val onLeaveFullScreen: () -> Unit,
    // The pane left the screen (a phone going back to the explorer): a sound or a video stops
    val onPaneGone: () -> Unit = {},
    // The app moved to background/stopped: video stops while audio continues playing
    val onAppStopped: () -> Unit = onPaneGone,
    // The files the pane shows now: the sound or video of a line that was deleted stops
    val onPaneFiles: (paths: Set<String>) -> Unit = {},
    // The dialog of the keys of this device, while it is open
    val keysStateFlow: StateFlow<NoteeKeysUiState?> = MutableStateFlow(null),
    // The note a ::note chip was followed from, while the note it led to is open: the pane shows
    // the quiet way back to it. Null on any note opened another way
    val linkOriginStateFlow: StateFlow<PaneLinkOrigin?> = MutableStateFlow(null),
    // Précédent, from the pane's arrow
    val onBackToLinkOrigin: () -> Unit = {},
    // « Modifier dans l'éditeur » on the item with this key: the editor's cursor goes to the start of
    // the item's text, the editor is shown and takes the focus
    val onEditInEditor: (itemKey: String) -> Unit = {},
    // The handle, Monter and Descendre: the item's part moves next to the target's, after it or
    // before it, inside the same list of parts. seen is the text the pane was built from when a drag
    // started, null for Monter and Descendre: nothing moves once the pane was built from another
    // text, whose keys may name other parts
    val onMoveBlock: (itemKey: String, targetKey: String, after: Boolean, seen: String?) -> Unit = { _, _, _, _ -> },
    // A line or an item handle: that line of the item's paragraph, or that item of its list with the
    // items under it, moves to the target, inside the same list of parts, unless the pane was built
    // from another text than seen since the drag started
    val onMovePiece: (itemKey: String, piece: PanePiece, target: PanePieceTarget, seen: String?) -> Unit = { _, _, _, _ -> },
    // The text the pane was built from last, which a drag keeps from its start
    val paneBuiltText: () -> String? = { null },
    // The + under an item: a new part of this kind after the item's part. No item is a note with no
    // block yet, where it is the first
    val onInsertBlock: (itemKey: String?, kind: PaneInsertKind) -> Unit = { _, _ -> },
    // The floating/docked bar's Insert chips: inserts at the active pane cursor when one has focus,
    // or falls back to fallbackItemKey / openEndParagraph when no block is focused
    val onInsertBlockAtCursor: (kind: PaneInsertKind, fallbackItemKey: String?, openEndParagraph: () -> Unit) -> Unit = { kind, fallbackItemKey, openEndParagraph ->
        if (kind == PaneInsertKind.Text) openEndParagraph()
        else onInsertBlock(fallbackItemKey, kind)
    },
    val onFormatPaneTool: (PrettyFormatTool) -> Unit = {},
    val onFormatPaneSelection: (noteText: String, minSource: Int, maxSource: Int, tool: PrettyFormatTool) -> Pair<String, Pair<Int, Int>>? = { _, _, _, _ -> null },
    val onDeleteBlock: (itemKey: String) -> Unit = {},
    // « Ajouter une image à côté »: the files chosen in the app's file dialog, written as picture
    // embeds by write, which puts them beside the picture its menu was opened on
    val onAddPicturesBeside: (write: (embeds: List<String>) -> Boolean) -> Unit = {},
    // Whether two items are parts of one block of the note, as the text and the pictures of one
    // paragraph: they move together, and nothing is inserted or dropped between them
    val isOneBlock: (itemKey: String, otherKey: String) -> Boolean = { _, _ -> false },
    // False for a note of a newer version of Notee, which the pane only reads: no handle and no +
    val canMoveBlocksStateFlow: StateFlow<Boolean> = MutableStateFlow(true),
    // A click below the last block: an empty paragraph there, that onLeave closes when it loses the
    // focus. Null in a note that is read-only
    val newParagraphAtTheEnd: (onLeave: () -> Unit) -> CompositionItem.Text? = { null },
    // An empty paragraph opened before or after a picture, until it loses the focus or the note has
    // the paragraph it wrote, on the same key
    val placedParagraphStateFlow: StateFlow<PlacedParagraph?> = MutableStateFlow(null),
    // A click in the gap under the block aboveKey and over the block belowKey, either null at an
    // edge of the note: next to a picture, a line of its own there
    val onGapClicked: (aboveKey: String?, belowKey: String?) -> Unit = { _, _ -> },
    // Clicking the body of an open empty :::details section opens a focused paragraph inside it
    val onOpenEmptyDetails: (detailsKey: String) -> Unit = {},
    // The text the pane was last built from, and where each item of the pane is in it, for the
    // editor and the pane to scroll together
    val builtTextStateFlow: StateFlow<PaneBuiltText?> = MutableStateFlow(null),
    // Files dragged from the system: whether the open note takes them now, and the drop above the
    // item with this key, or under the last one for null
    val acceptsFiles: () -> Boolean = { false },
    val onDropFiles: (files: List<PlatformFile>, beforeKey: String?, afterKey: String?) -> Unit = { _, _, _ -> },
    // Files dropped on a picture or a gallery: its pictures join it at the rank at, the other files
    // go under it
    val onDropFilesOnPictures: (files: List<PlatformFile>, pictures: NoteeGalleryPlace, at: Int) -> Unit = { _, _, _ -> },
    // Cmd+V or Ctrl+V with files or a picture copied: true when it took them, and no field pastes
    val onPasteFiles: () -> Boolean = { false },
    // Hears the lock of any encrypted container, before its key goes: gives what stops hearing it.
    // The large view closes then, so that nothing of a locked container stays on the screen
    val onContainerLock: (listener: suspend () -> Unit) -> (() -> Unit) = { { } },
    // The find and replace bar of the open note, shared with the editor
    val searchBarEditorUiState: () -> SearchBarEditorUiState? = { null },
    // Note-wide selection actions in the rendered pane (Cmd/Ctrl+A, Shift+click, drag across blocks)
    val onCopyPaneSelection: (noteText: String, minSource: Int, maxSource: Int) -> String? = { _, _, _ -> null },
    val onCopyPaneSelectionHtml: (noteText: String, minSource: Int, maxSource: Int) -> String? = { _, _, _ -> null },
    val onCopyPaneSelectionSlices: (noteText: String, minSource: Int, maxSource: Int) -> NoteeRawSlices? = { _, _, _ -> null },
    val onReplacePaneSelection: (
        expectedText: String,
        expectedRemoteRevision: Long,
        minSource: Int,
        maxSource: Int,
        replacement: String,
        isRawNotee: Boolean,
        focusRequest: NoteeFocusRequest?,
    ) -> Boolean = { _, _, _, _, _, _, _ -> false },
    val onPasteTextInPane: (
        text: String,
        isRawNotee: Boolean,
        afterBlockKey: String?,
    ) -> Boolean = { _, _, _ -> false },
    val onUndoPane: () -> Unit = {},
    val onRedoPane: () -> Unit = {},
    val onPaneScrolledVisibleRange: (bufferId: Long, visibleRange: IntRange) -> Unit = { _, _ -> },
    val isReadOnlyStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val onCopyReadOnlyToSpace: () -> Unit = {},
    val onSyncReadOnly: () -> Unit = {},
    val remoteCursorsStateFlow: StateFlow<List<LanRemoteCursor>> = MutableStateFlow(emptyList()),
    val onPaneCursorChange: (bufferId: Long, startSource: Int, endSource: Int) -> Unit = { _, _, _ -> },
    val paneCursorPlacementStateFlow: StateFlow<PaneCursorPlacement?> = MutableStateFlow(null),
    // Opens an http/https link in the browser chosen for the current note (or its folder/container/space).
    // Returns true if launched in a chosen browser, false to fall back to the OS default UriHandler.
    val onOpenLink: ((String) -> Boolean)? = null,
    val openNoteUuidStateFlow: StateFlow<String?> = MutableStateFlow(null),
    val onOpenNoteById: (Long) -> Unit = {},
)

// An empty paragraph shown right after, right before, or inside an item anchorKey, not in the note yet
class PlacedParagraph(val anchorKey: String, val after: Boolean, val item: CompositionItem.Text, val inside: Boolean = false)

// A build of the pane: its note, its text, and the range of the text each item of the pane shows.
// noteId: null for a draft. byHistory: the note was reached by Précédent or Suivant, and is shown where
// it was left
class PaneBuiltText(
    val bufferId: Long,
    val text: String,
    val noteId: Long? = null,
    val byHistory: Boolean = false,
    val rangeOf: (itemKey: String) -> IntRange?,
    val itemRangeOf: (itemKey: String) -> IntRange? = rangeOf,
    val remoteRevision: Long = 0L,
)