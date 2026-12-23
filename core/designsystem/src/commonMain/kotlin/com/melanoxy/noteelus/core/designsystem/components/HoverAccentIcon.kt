package com.melanoxy.noteelus.core.designsystem.components

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import com.melanoxy.noteelus.core.designsystem.utils.clickable

@Composable
fun HoverAccentIcon(
    modifier: Modifier = Modifier,
    imageVector: ImageVector,
    tint: Color,
    accentColor: Color,
    onClick: (() -> Unit)?,
    contentDescription: String? = null,
) {

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Icon(
        imageVector = imageVector, contentDescription = contentDescription, modifier = modifier.let {
            if (onClick != null) {
                it
                    .pointerHoverIcon(PointerIcon.Hand)
                    .hoverable(interactionSource)
                    .clickable { onClick() }
            } else {
                it
            }
        }, tint = if (isHovered) accentColor else tint
    )


}