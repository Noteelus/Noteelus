package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import com.melanoxy.noteelus.ui.screens.composition.PaneInsertKind
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel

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
