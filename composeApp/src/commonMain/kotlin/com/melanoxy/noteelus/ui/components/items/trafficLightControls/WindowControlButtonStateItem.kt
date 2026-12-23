package com.melanoxy.noteelus.ui.components.items.trafficLightControls

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.core.designsystem.theme.TitaniumGrayColor
import org.jetbrains.compose.resources.StringResource

data class WindowControlButtonStateItem(
    val color : Color = TitaniumGrayColor,
    val colorHover : Color,
    val iconImageVector : ImageVector,
    val contentDescriptionResourceId: StringResource,
    val onClick : () -> Unit
)