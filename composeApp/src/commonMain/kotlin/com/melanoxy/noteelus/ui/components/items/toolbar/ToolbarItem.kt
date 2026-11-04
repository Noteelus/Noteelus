package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.StringResource

data class ToolbarItem(
    val isSpacer: Boolean = false,
    val icon: ImageVector?= null,
    val labelResourceId: StringResource? = null,
    val action: (() -> Unit)? = null,
    val dropdownItems: List<DropDownItem>? = null,
    val isEnabled: Boolean = true,
)