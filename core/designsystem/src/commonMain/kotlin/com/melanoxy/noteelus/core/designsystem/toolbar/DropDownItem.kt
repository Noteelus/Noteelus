package com.melanoxy.noteelus.core.designsystem.toolbar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.StringResource

data class DropDownItem(
    val icon: ImageVector? = null,
    val iconTint: Color? = null,
    val labelResourceId: StringResource,
    val action: () -> Unit
)