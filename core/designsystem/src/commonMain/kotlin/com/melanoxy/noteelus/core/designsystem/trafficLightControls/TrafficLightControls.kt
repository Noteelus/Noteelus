package com.melanoxy.noteelus.core.designsystem.trafficLightControls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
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
                key(button.contentDescriptionResourceId) {
                    NoteeTooltip(
                        modifier = Modifier.fillMaxHeight(),
                        labelResourceId = button.contentDescriptionResourceId,
                    ) {
                        WindowControlButton(
                            color = button.color,
                            colorHover = button.colorHover,
                            iconImageVector = button.iconImageVector,
                            contentDescription = stringResource(button.contentDescriptionResourceId),
                            onClick = button.onClick,
                        )
                    }
                }
            }
        }
    }
}
