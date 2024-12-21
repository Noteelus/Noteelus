package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.StringResource

data class ActionStateItem(
    val imageVector: ImageVector,
    val labelResourceId: StringResource? = null,
    val iconTint: Color? = null,
    val onClick: (() -> Unit)? = null
)
