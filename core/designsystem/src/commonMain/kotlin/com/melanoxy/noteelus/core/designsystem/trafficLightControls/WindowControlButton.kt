package com.melanoxy.noteelus.core.designsystem.trafficLightControls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.DustyGrayColor
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding

@Composable
fun WindowControlButton(
    color: Color,
    colorHover: Color,
    //isHovered: Boolean,
    iconImageVector: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = DefaultPadding,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val iconAlpha by animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        label = "Icon Alpha Animation"
    )

    val colorBackgroundAnimated by animateColorAsState(
        targetValue = if (isHovered) colorHover else color,
        label = "Color Animation"
    )

    val sizeAnimated by animateDpAsState(
        targetValue = if (isHovered) SmallIconSize * 0.9f else SmallIconSize * 0.6f,
        label = "Size Animation"
    )

    val slotWidth = SmallIconSize + horizontalPadding

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(slotWidth)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(sizeAnimated)
                .padding(SmallPadding)
                .background(colorBackgroundAnimated, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = iconImageVector,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(iconAlpha),
                tint = DustyGrayColor,
            )
        }
    }
}
