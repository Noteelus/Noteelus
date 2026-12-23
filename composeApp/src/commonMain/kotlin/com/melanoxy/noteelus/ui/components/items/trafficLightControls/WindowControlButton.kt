package com.melanoxy.noteelus.ui.components.items.trafficLightControls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.core.designsystem.utils.clickable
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

    Box(
        modifier = modifier
            .fillMaxHeight()
            .wrapContentHeight()
            .hoverable(interactionSource)
            .padding(
                horizontal = horizontalPadding,
            ),
        contentAlignment = Alignment.Center,
    ) {


        Icon(
            imageVector = iconImageVector,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(sizeAnimated)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable{ onClick() }
                .padding(SmallPadding)
                .background(colorBackgroundAnimated, CircleShape)
                .aspectRatio(1f)
                //.size(sizeAnimated)
                .alpha(iconAlpha)
                .align(Alignment.Center),
            tint = DustyGrayColor
        )

    }
}
