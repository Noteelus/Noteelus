package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.splitpane.ExperimentalSplitPaneApi
import org.jetbrains.compose.splitpane.HorizontalSplitPane
import org.jetbrains.compose.splitpane.SplitterHandleAlignment
import org.jetbrains.compose.splitpane.rememberSplitPaneState

@OptIn(ExperimentalSplitPaneApi::class)
@Composable
actual fun TwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable () -> Unit,
) {
    val splitPaneState =
        rememberSplitPaneState(initialPositionPercentage = twoPaneLayoutUiState.splitPosition)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    HorizontalSplitPane(
        modifier = modifier,
        splitPaneState = splitPaneState
    ) {
        first(twoPaneLayoutUiState.paneMinSize) {
            firstContent()
        }
        second(twoPaneLayoutUiState.paneMinSize) {
            secondContent()
        }
        splitter {
            visiblePart {
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .fillMaxHeight()
                        .background(if (isHovered) Color.Red else Color.Blue)
                    //.background(Color(0xFFE0E0E0))
                    //.hoverable(interactionSource)
                )
            }
            handle(alignment = SplitterHandleAlignment.ABOVE) {
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .fillMaxHeight()
                        .background(if (isHovered) Color.Red else Color.Blue)
                        //.background(Color(0xFFE0E0E0))
                        .hoverable(interactionSource)
                        .markAsHandle() // Important: This makes the handle draggable
                ) {
                    // Drag indicators
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(12.dp)
                                    .background(Color(0xFFBDBDBD))
                            )
                        }
                    }
                }
            }
        }
    }

}