package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowLeftFromLine
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MaxPadding
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DustyGrayColor
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SteelGrayColor
import com.melanoxy.noteelus.ui.theme.TitaniumGrayColor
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
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
) {

    val isOnMinimalist by twoPaneLayoutUiState.isOnMinimalistVersionStateFlow.collectAsStateWithLifecycle()
    val isSecondScreenToFold by twoPaneLayoutUiState.isSecondScreenToFoldStateFlow.collectAsStateWithLifecycle()

    val hideSecondScreen = isSecondScreenToFold || isOnMinimalist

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
        animationSpec = tween(durationMillis = 300),
        label = ""
    )

    val colorAnimated by animateColorAsState(
        targetValue = if (isHovered || isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(
            alpha = 0.7f
        ), animationSpec = tween(durationMillis = 300), label = ""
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

    LaunchedEffect(hideSecondScreen) {

        if (hideSecondScreen) {
            splitPaneState.positionPercentage = 1f

        } else {

            val animator = Animatable(1f)

            animator.animateTo(
                targetValue = twoPaneLayoutUiState.splitPosition,
                animationSpec = tween(300)
            ) {
                splitPaneState.positionPercentage = this.value
            }
        }

    }




    Row(
        modifier = modifier.padding(DefaultPadding)
    ) {


        AnimatedVisibility(
            visible = !isOnMinimalist, enter = slideInHorizontally(
                initialOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(durationMillis = 400)
            ), exit = slideOutHorizontally(
                targetOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(durationMillis = 400)
            )
        ) {
            if (!isOnMinimalist) Box(
                modifier = Modifier.wrapContentSize().padding(end = DefaultPadding),
            ) {
                actionBar(actionBarUiState)
            }
        }

        Column(
            modifier = Modifier,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            HorizontalSplitPane(
                modifier = Modifier
                    .weight(1f),
                splitPaneState = splitPaneState
            ) {

                first(twoPaneLayoutUiState.paneMinSize) {
                    firstContent()
                }

                second(if (isSecondScreenToFold) 0.dp else twoPaneLayoutUiState.paneMinSize) {
                    if (!isSecondScreenToFold) secondContent()
                }
                if (!isOnMinimalist) splitter {

                    visiblePart {

                        Box(
                            modifier = Modifier.width(20.dp).fillMaxHeight()
                        )
                    }

                    handle(
                        alignment = SplitterHandleAlignment.ABOVE
                    ) {

                        if (!isSecondScreenToFold) {

                            BoxWithConstraints(
                                modifier = Modifier.width(14.dp).fillMaxHeight()
                                    .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                                    .hoverable(interactionSource).cursorForHorizontalResize()
                            ) {
                                // Drag indicators
                                Column(
                                    modifier = Modifier.width(scaleInDp)
                                        .height(maxHeight / 2 + scaleInDp * 6).background(
                                            colorAnimated, RoundedCornerShape(4.dp)
                                        ).align(Alignment.Center)
                                        .markAsHandle() // Important: This makes the handle draggable
                                    ,
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {

                                    repeat(3) {

                                        Spacer(modifier = Modifier.height(2.dp))

                                        Box(
                                            modifier = Modifier.height(8.dp).width(4.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.onPrimary.copy(
                                                        alpha = 0.9f
                                                    ),
                                                    RoundedCornerShape(4.dp)
                                                )
                                        )

                                        Spacer(modifier = Modifier.height(2.dp))

                                    }

                                }
                            }

                        } else {

                            Box(
                                Modifier
                                    .padding(vertical = BigPadding * 4)
                                    .background(
                                        Color.Transparent,
                                        RoundedCornerShape(
                                        topStart = CornerShapeInSize,
                                        bottomStart = CornerShapeInSize,
                                        topEnd = 0.dp,
                                        bottomEnd = 0.dp
                                    ))
                                    .wrapContentWidth()
                                    .fillMaxHeight()

                            ){

                                Icon(
                                    imageVector = NoteeIconPack.CaretLeft,
                                    contentDescription = "contentDescription",
                                    modifier = Modifier
                                        .size(SmallIconSize)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable{ twoPaneLayoutUiState.onUnFoldSecondScreen() }
                                        .padding(SmallPadding)
                                        .aspectRatio(1f)
                                        .align(Alignment.Center),
                                    tint = RavenBlackColor
                                )


                            }


                        }
                    }

                }
            }
            if (!isOnMinimalist) Row(
                modifier = Modifier.height(MaxPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End

            ) {

                Text(
                    modifier = Modifier.wrapContentWidth(),
                    color = MaterialTheme.colorScheme.surfaceTint,
                    text = "55 Words • 348 Characters • 13 Lines",
                    fontSize = 12.sp,

                    )

            }


        }


    }
}