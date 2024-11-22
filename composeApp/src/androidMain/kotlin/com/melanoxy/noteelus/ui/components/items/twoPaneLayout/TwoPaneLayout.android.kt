package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.utils.CONTENT_ANIMATION_DURATION
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
actual fun TwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable () -> Unit,
) {

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(true) {
        twoPaneLayoutUiState.twoPaneLayoutEventSharedFlow.collectLatest { event ->
            when (event) {
                is TwoPaneEvent.OpenDrawer -> {
                    scope.launch {
                        drawerState.open()
                    }
                }
            }
        }
    }


// Screen content

    ModalDrawer(
        modifier = modifier,
        drawerState = drawerState,
        drawerShape =  RoundedCornerShape(topEnd = CornerShapeMaxSize, bottomEnd = CornerShapeMaxSize),
        drawerContent = {
            Column {
                Text("Text in Drawer")
                Button(onClick = {
                    scope.launch {
                        drawerState.close()
                    }
                }) {
                    Text("Close Drawer")
                }
            }
        },
        content = {

            Column(

            ) {
                val index by twoPaneLayoutUiState.paneIndexStateFlow.collectAsState()

                SwitchPaneContent(
                    modifier = Modifier.weight(1f),
                    index= index,
                    firstContent = firstContent,
                    secondContent = secondContent,
                    onSwipeDetected = twoPaneLayoutUiState.onSwipeDetected
                )

                Box(
                    modifier = Modifier.fillMaxWidth().height(50.dp)

                ){

                    actionBar.invoke()

                }



            }

        }
    )

}

@Composable
private fun SwitchPaneContent(
    modifier: Modifier,
    index: Int,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    onSwipeDetected: () -> Unit
) {

    var offsetX by remember { mutableFloatStateOf(0f) }
    val screenWidth =
        with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }

    //CONTENT TAB
    Box(
        modifier = modifier
            .fillMaxSize()
            //.weight(1f)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        // If dragged more than 1/3 of the screen width, switch content
                        if (abs(offsetX) > screenWidth / 3) {
                            if (offsetX > 0 && index > 0) {
                                // Swiping right, go back
                                onSwipeDetected()
                            } else if (offsetX < 0 && index == 0) {
                                // Swiping left, go forward
                                onSwipeDetected()
                            }
                        }
                        // Reset offset
                        offsetX = 0f
                    },
                    onDragCancel = {
                        offsetX = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        // Only allow dragging in valid directions
                        when {
                            index == 0 && dragAmount > 0 -> return@detectHorizontalDragGestures // Can't swipe right on first page
                            index == 1 && dragAmount < 0 -> return@detectHorizontalDragGestures // Can't swipe left on last page
                            else -> offsetX += dragAmount
                        }
                    }
                )
            }
    ) {

        AnimatedContent(
            modifier = Modifier.fillMaxSize(),
            targetState = index,
            transitionSpec = {
                if (targetState > initialState) {
                    slideInHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        initialOffsetX = { fullWidth -> fullWidth }
                    ) togetherWith slideOutHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        targetOffsetX = { fullWidth -> -fullWidth }
                    )
                } else {
                    slideInHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        initialOffsetX = { fullWidth -> -fullWidth }
                    ) togetherWith slideOutHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        targetOffsetX = { fullWidth -> fullWidth }
                    )
                }
            },
            label = ""
        ) { targetState ->

            if (targetState == 0) firstContent.invoke() else secondContent.invoke()

        }
    }

}