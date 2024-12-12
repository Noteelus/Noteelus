package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem

data class ActionBarUiState(
    val actionItems: List<ActionItem>,
    val explorerToolItem: List<ToolbarItem>,
    val onActionClick: (ActionBarAction) -> Unit,
    val explorerContent: @Composable ((ActionBarUiState) -> Unit)? = null
)
