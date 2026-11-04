package com.melanoxy.noteelus.ui.components.fileTree

sealed class ExplorerEvent {
    object ExpandAllExplorerItems : ExplorerEvent()
    object CollapseAllExplorerItems : ExplorerEvent()
    object UnselectNode : ExplorerEvent()
    data class FocusElement(val folderId: Long, val noteId: Long?) : ExplorerEvent()
    //data class createNewFolder(val noteeManager: NoteeManager) : ExplorerEvent()
}