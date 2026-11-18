package com.melanoxy.noteelus.ui.components.items.trafficLightControls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource

@Composable
fun TrafficLightControls(
    windowControlButtonsStateFlow: StateFlow<List<WindowControlButtonStateItem>>,
    modifier: Modifier = Modifier
) {
    val buttons by windowControlButtonsStateFlow.collectAsState()

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .wrapContentWidth(),
        ) {
            buttons.forEach { button ->
                WindowControlButton(
                    color = button.color,
                    colorHover = button.colorHover,
                    iconImageVector = button.iconImageVector,
                    contentDescription = stringResource(button.contentDescriptionResourceId),
                    onClick = button.onClick
                )
            }
        }
    }
}
