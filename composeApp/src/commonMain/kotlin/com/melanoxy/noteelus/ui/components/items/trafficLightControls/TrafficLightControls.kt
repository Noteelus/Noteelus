package com.melanoxy.noteelus.ui.components.items.trafficLightControls

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource

@Composable
fun TrafficLightControls(
    windowControlButtonsStateFlow: StateFlow<List<WindowControlButtonStateItem>>,
    modifier: Modifier = Modifier
) {

    val buttons by windowControlButtonsStateFlow.collectAsState()

    Box(
        modifier = modifier//.hoverable(interactionSource)
    ){
/*
        val sizeAnimated by animateDpAsState(
            targetValue = if (isHovered) SmallPadding else DefaultPadding,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            ),
            label = "Size Animation"
        )*/


        Row(
            modifier = Modifier
                .fillMaxHeight()
                .wrapContentWidth(),
                //.padding(SmallPadding),
        ) {

            buttons.forEach { button ->

                WindowControlButton(
                    color = button.color,
                    colorHover = button.colorHover,
                    //isHovered = isHovered,
                    iconImageVector = button.iconImageVector,
                    contentDescription = stringResource(button.contentDescriptionResourceId),
                    onClick = button.onClick
                )

            }



            /*WindowControlButton(
                color = Color(0xFFFF5F57),
                iconImageVector = NoteeIconPack.CaretLeft,
                contentDescription = "Close",
                onClick = onCloseClick
            )*/

            /*WindowControlButton(
                color = TitaniumGrayColor,
                colorHover = MaterialTheme.colorScheme.tertiary,
                isHovered = isHovered,
                iconImageVector = NoteeIconPack.ExpandTraffic,
                contentDescription = "ExpandCompositionScreen",
                onClick = onMinimizeClick
            )

            WindowControlButton(
                color = TitaniumGrayColor,
                colorHover = MaterialTheme.colorScheme.primary,
                isHovered = isHovered,
                iconImageVector = NoteeIconPack.CaretRight,
                contentDescription = "ToggleCompositionScreen",
                onClick = onExpandClick
            )*/

        }


    }


}