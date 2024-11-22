package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.splitpane.ExperimentalSplitPaneApi
import org.jetbrains.compose.splitpane.HorizontalSplitPane
import org.jetbrains.compose.splitpane.SplitterHandleAlignment
import org.jetbrains.compose.splitpane.rememberSplitPaneState
import java.awt.Cursor

private fun Modifier.cursorForHorizontalResize(): Modifier =
    pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))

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

    // TODO Check if api can give a better solution to check dragging state
    val scope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var lastPosition by remember { mutableStateOf(splitPaneState.positionPercentage) }
    var dragTimeout by remember { mutableStateOf<Job?>(null) }

    val scaleInDp by animateDpAsState(
        targetValue = if (isHovered || isDragging) 12.dp else 8.dp,
        animationSpec = tween(durationMillis = 300), label = ""
    )

    val colorAnimated by animateColorAsState(
        targetValue = if (isHovered || isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
        animationSpec = tween(durationMillis = 300), label = ""
    )


    LaunchedEffect(splitPaneState) {

        snapshotFlow { splitPaneState.positionPercentage }.collect { newPosition ->

            if (newPosition != lastPosition) {
                // Position changed - dragging is happening
                isDragging = true
                lastPosition = newPosition

                // Cancel previous timeout if it exists
                dragTimeout?.cancel()

                // Start new timeout
                dragTimeout = scope.launch {
                    delay(150) // Adjust this delay as needed
                    isDragging = false
                }
            }

        }
    }




    Row(
        modifier = modifier
            .padding(top = BigPadding, bottom = DefaultPadding)
            .padding(
                horizontal = DefaultPadding,
                //vertical = BigPadding
            ),
    ) {

        Box(
            modifier = Modifier.wrapContentSize()
        ) {
            actionBar()
        }

        Column(
            modifier = Modifier,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

        HorizontalSplitPane(
            modifier = Modifier.weight(1f)/*.padding(bottom = BigPadding)*/,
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
                        modifier = Modifier.width(20.dp).fillMaxHeight()/*.background(
                            if (isHovered) Color.Red else Color.Blue
                        )*/
                    )
                }

                handle(
                    alignment = SplitterHandleAlignment.ABOVE
                ) {

                    BoxWithConstraints(
                        modifier = Modifier
                            .width(14.dp)
                            .fillMaxHeight()
                            .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                            .hoverable(interactionSource)
                            .markAsHandle() // Important: This makes the handle draggable
                            .cursorForHorizontalResize()


                    ) {
                        // Drag indicators
                        Column(
                            modifier = Modifier
                                .width(scaleInDp)
                                .height(maxHeight / 2 + scaleInDp * 6)
                                .background(
                                    colorAnimated,
                                    RoundedCornerShape(4.dp)
                                )
                                .align(Alignment.Center),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {

                            repeat(3) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .height(8.dp)
                                        .width(4.dp)

                                        //.padding(vertical = 4.dp)
                                        .background(
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                                        RoundedCornerShape(4.dp)
                                    )
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                            }

                            /*Icon(
                                Icons.Default.MoreVert,
                                "More options",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )*/

                        }

                    }
                }

            }
        }

            Row(
                modifier = Modifier.height(BigPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End

            ){

                Text(
                    modifier = Modifier.wrapContentWidth(),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    text ="55 Words • 348 Characters • 13 Lines",
                    fontSize = 12.sp,

                )

            }



    }



    }
}