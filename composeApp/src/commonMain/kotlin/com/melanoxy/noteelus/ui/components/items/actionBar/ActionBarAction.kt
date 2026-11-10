package com.melanoxy.noteelus.ui.components.items.actionBar

import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement

sealed class ActionBarAction {
    object OnToggleDrawerButtonClicked : ActionBarAction()
    object OnToggleSwitchViewButtonClicked : ActionBarAction()
    object OpenNoteeSettings : ActionBarAction()
    object CreateNewNote : ActionBarAction()
    object BookmarkCurrentNote : ActionBarAction()
    object DownloadCurrentFolder : ActionBarAction()
    object DownloadCurrentNote : ActionBarAction()
    object ImportNote : ActionBarAction()
    object ExportCurrentNoteAsImage : ActionBarAction()
    object ExportCurrentNoteAsPdf : ActionBarAction()
    object ShareCurrentNote : ActionBarAction()
    object EditExplorerSelectedItem : ActionBarAction()
    object DeleteExplorerSelectedItem : ActionBarAction()
    object CreateNewFolder : ActionBarAction()
    object CopyExplorerSelectedItem : ActionBarAction()
    object CutExplorerSelectedItem : ActionBarAction()
    object PasteExplorerSelectedItem : ActionBarAction()
    object MoveExplorerSelectedItemUp : ActionBarAction()
    object MoveExplorerSelectedItemDown : ActionBarAction()
    object FocusSelectedExplorerElementOnExplorer : ActionBarAction()
    object ExpandAllExplorerItems : ActionBarAction()
    object CollapseAllExplorerItems : ActionBarAction()
    // withItsCaret: a note opens with the cursor where the user left it, see NoteEditorSession.openNote
    data class SelectExplorerItem(val explorerElement: ExplorerElement, val withItsCaret: Boolean = false) : ActionBarAction()
    data class ExplorerHighlightChanged(val explorerElement: ExplorerElement?) : ActionBarAction()
}