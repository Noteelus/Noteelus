package com.melanoxy.noteelus.ui.components.fileTree

sealed class ExplorerEvent {
    object ExpandAllExplorerItems : ExplorerEvent()
    object CollapseAllExplorerItems : ExplorerEvent()
    object UnselectNode : ExplorerEvent()
    // The open note, or its folder or container: the rows from the root to it, by their keys
    // A row that has just moved waits for the explorer to show it at its new place first
    data class FocusElement(val keys: List<String>, val waitsForThePlace: Boolean = false) : ExplorerEvent()
    //data class createNewFolder(val noteeManager: NoteeManager) : ExplorerEvent()
}