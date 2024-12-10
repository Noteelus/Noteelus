package com.melanoxy.noteelus.ui.components.items.actionBar

sealed class ActionBarAction {
    object OnToggleDrawerButtonClicked : ActionBarAction()
    object OnToggleSwitchViewButtonClicked : ActionBarAction()
    object OpenNoteeSettings : ActionBarAction()
    object SaveCurrentNote : ActionBarAction()
    object BookmarkCurrentNote : ActionBarAction()
    object DeleteCurrentNote : ActionBarAction()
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
    object SelectOpenedNote : ActionBarAction()
    object ExpandAllExplorerItems : ActionBarAction()
    object CollapseAllExplorerItems : ActionBarAction()
}