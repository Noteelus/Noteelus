package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class ActionItem(
    val imageVector: ImageVector,
    val iconTint: Color? = null,
    val onClick: (() -> Unit)? = null
)
