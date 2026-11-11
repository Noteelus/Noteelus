package com.melanoxy.noteelus.ui.components.fileTree

sealed class ExplorerEvent {
    object ExpandAllExplorerItems : ExplorerEvent()
    object CollapseAllExplorerItems : ExplorerEvent()
    object UnselectNode : ExplorerEvent()
    // The open note, or its folder or container: the rows from the root to it, by their keys
    data class FocusElement(val keys: List<String>) : ExplorerEvent()
    //data class createNewFolder(val noteeManager: NoteeManager) : ExplorerEvent()
}