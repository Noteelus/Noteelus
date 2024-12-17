package com.melanoxy.noteelus.ui.components.explorer

sealed class ExplorerEvent {
    object ExpandAllExplorerItems : ExplorerEvent()
    object CollapseAllExplorerItems : ExplorerEvent()
    object UnselectNode : ExplorerEvent()
    //data class createNewFolder(val noteeManager: NoteeManager) : ExplorerEvent()
}