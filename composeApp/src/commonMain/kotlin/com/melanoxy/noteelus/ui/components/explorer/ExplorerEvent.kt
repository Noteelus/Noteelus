package com.melanoxy.noteelus.ui.components.explorer

import com.melanoxy.noteelus.data.services.NoteeManager

sealed class ExplorerEvent {
    object expandAll : ExplorerEvent()
    object collapseAll : ExplorerEvent()
    //data class createNewFolder(val noteeManager: NoteeManager) : ExplorerEvent()
}