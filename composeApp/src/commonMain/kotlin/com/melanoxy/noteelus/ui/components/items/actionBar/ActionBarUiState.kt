package com.melanoxy.noteelus.ui.components.items.actionBar

import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem

data class ActionBarUiState(
    val actionItems: List<ActionItem>,
    val explorerToolItem: List<ToolbarItem>,
    val onActionClick: (ActionBarAction) -> Unit
)
