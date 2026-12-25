package com.melanoxy.noteelus.app.mainScreen

import com.melanoxy.noteelus.feature.editor.composition.CompositionViewModel
import com.melanoxy.noteelus.feature.pane.PaneInsertKind
import com.melanoxy.noteelus.feature.pane.PanePlace
import com.melanoxy.noteelus.feature.editor.EditorViewModel

// « Insérer » of the pane, from the + under a block or from the block's menu: who writes the kind
// under the block with this key, or as the first block of a note that has none for null, and where
// the keys go once it is written. isThePaneAlone says the pane is the only view on the screen: a
// phone's, or the desktop's mode Rendu
internal fun insertFromThePane(
    itemKey: String?,
    kind: PaneInsertKind,
    isThePaneAlone: Boolean,
    pane: CompositionViewModel,
    editor: EditorViewModel,
    showTheEditor: () -> Unit,
    focusTheEditor: () -> Unit,
) {
    when {
        // The toolbar's file dialog and its picker, which stay on the view the user is in
        kind == PaneInsertKind.Picture -> pane.placeAfter(itemKey)?.let(editor::joinFilesAsABlock)
        // « Fichier joint » and « Lier une note », as the toolbar's buttons: the picker, then the
        // line written under the block
        kind == PaneInsertKind.File -> pane.placeAfter(itemKey)?.let(editor::joinAnyFilesAsABlock)
        kind == PaneInsertKind.NoteLink -> pane.placeAfter(itemKey)?.let(editor::linkNoteAsABlock)
        kind == PaneInsertKind.Whiteboard -> pane.placeAfter(itemKey)?.let(editor::insertWhiteboardAsABlock)
        // The pane alone stays as it is: the new block's text takes the caret there, a phone's
        // keyboard up, as the editor out of sight could not show it
        kind.startsWithText && isThePaneAlone -> pane.insertInPane(itemKey, kind)
        // Beside the editor, a text is typed there
        kind == PaneInsertKind.Text -> {
            pane.compositionUiState.onInsertBlock(itemKey, kind)
            showTheEditor()
            focusTheEditor()
        }
        // The new block shows in the pane, and the editor beside it selects what the toolbar
        // would, ready to be typed over. The pane alone keeps the keys where they were
        else -> {
            pane.compositionUiState.onInsertBlock(itemKey, kind)
            if (!isThePaneAlone) focusTheEditor()
        }
    }
}

// « Insérer » from the floating island or keyboard docked bar: writes at the active pane cursor
// when a text in the pane has focus, and falls back to fallbackItemKey / openEndParagraph otherwise
internal fun insertFromThePaneAtCursor(
    fallbackItemKey: String?,
    kind: PaneInsertKind,
    isThePaneAlone: Boolean,
    pane: CompositionViewModel,
    editor: EditorViewModel,
    showTheEditor: () -> Unit,
    focusTheEditor: () -> Unit,
    openEndParagraph: () -> Unit,
) {
    val place = pane.focusedInsertionPlace()
    if (place == null) {
        if (kind == PaneInsertKind.Text) openEndParagraph()
        else insertFromThePane(
            itemKey = fallbackItemKey,
            kind = kind,
            isThePaneAlone = isThePaneAlone,
            pane = pane,
            editor = editor,
            showTheEditor = showTheEditor,
            focusTheEditor = focusTheEditor,
        )
        return
    }
    insertAtPanePlace(
        place = place,
        kind = kind,
        isThePaneAlone = isThePaneAlone,
        pane = pane,
        editor = editor,
        showTheEditor = showTheEditor,
        focusTheEditor = focusTheEditor,
    )
}

private fun insertAtPanePlace(
    place: PanePlace,
    kind: PaneInsertKind,
    isThePaneAlone: Boolean,
    pane: CompositionViewModel,
    editor: EditorViewModel,
    showTheEditor: () -> Unit,
    focusTheEditor: () -> Unit,
) {
    when {
        kind == PaneInsertKind.Picture -> editor.joinFilesAsABlock(place)
        kind == PaneInsertKind.File -> editor.joinAnyFilesAsABlock(place)
        kind == PaneInsertKind.NoteLink -> editor.linkNoteAsABlock(place)
        kind == PaneInsertKind.Whiteboard -> editor.insertWhiteboardAsABlock(place)
        kind.startsWithText && isThePaneAlone -> pane.insertInPaneAt(place, kind)
        kind == PaneInsertKind.Text -> {
            pane.insertAtPlace(place, kind, focusInPane = false)
            showTheEditor()
            focusTheEditor()
        }
        else -> {
            pane.insertAtPlace(place, kind, focusInPane = false)
            if (!isThePaneAlone) focusTheEditor()
        }
    }
}
