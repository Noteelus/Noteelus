package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val TabEdgeFadeWidth = 36.dp
private val TabEdgeFadeRamp = 8.dp

@Composable
fun NoteeTabRow(
    selectedIndex: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
    // What follows the last tab, scrolling with the tabs
    trailing: (@Composable () -> Unit)? = null,
    tabs: @Composable () -> Unit
) {
    val tabPositions = remember { mutableStateListOf<Rect>() }
    var tabsTotalWidthPx by remember { mutableFloatStateOf(0f) }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // The line under the selected tab stays in the row: it showed past its end, under the
            // buttons beside it, when the tab was out of sight
            .clipToBounds()
            .fadedAtCutTabEdges(
                scroll = scrollState,
                contentEndPx = { tabsTotalWidthPx },
            )
    ) {

        val maxWidthPx = with(density) { maxWidth.toPx() }

            // Scrollable tabs
            Row(
                modifier = Modifier
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.CenterVertically,
            ) {

                Layout(
                    content = { tabs() },
                    modifier = Modifier
                ) { measures, constraints ->

                    val tabPlaceable = measures.map { measurable ->
                        measurable.measure(constraints.copy(minWidth = 0))
                    }

                    tabPositions.clear()

                    var left = 0

                    tabPlaceable.forEach { placeable ->
                        tabPositions.add(
                            Rect(
                                left = left.toFloat(),
                                top = 0f,
                                right = (left + placeable.width).toFloat(),
                                bottom = placeable.height.toFloat()
                            )
                        )
                        left += placeable.width
                    }
                    tabsTotalWidthPx = left.toFloat()

                    val width = maxOf(left, constraints.minWidth)
                    val height = maxOf(
                        tabPlaceable.maxByOrNull { it.height }?.height ?: 0,
                        constraints.minHeight
                    )

                    layout(width, height) {
                        var x = 0
                        tabPlaceable.forEach { placeable ->
                            placeable.place(x, 0)
                            x += placeable.width
                        }
                    }
                }

                trailing?.invoke()
            }

            // Animated Indicator
            if (tabPositions.isNotEmpty() && tabPositions.size > selectedIndex && selectedIndex != -1) {
                val indicatorOffset by animateFloatAsState(
                    targetValue = tabPositions[selectedIndex].left,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "indicator offset"
                )

                val indicatorWidth by animateFloatAsState(
                    targetValue = tabPositions[selectedIndex].right - tabPositions[selectedIndex].left,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "indicator width"
                )

                Box(
                    Modifier
                        .offset { IntOffset((indicatorOffset - scrollState.value).roundToInt(), 0) }
                        .width(with(density) { indicatorWidth.toDp() })
                        .height(2.dp)
                        .align(Alignment.BottomStart)
                        .background(
                            accentColor,
                            RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp)
                        )
                )
            }


        // The selected tab comes to the middle of the row, or as near as the scroll goes: at once when the
        // row changes width, with a move when another tab is selected. It waits for the tab's place: a
        // note just opened is selected before its tab is measured, and the scroll asked then went
        // nowhere, the tab staying out of sight past the row's end (the owner, 14 November)
        val selected = tabPositions.getOrNull(selectedIndex)
        val widthBefore = remember { floatArrayOf(maxWidthPx) }
        LaunchedEffect(selectedIndex, selected, maxWidthPx) {
            if (selected == null) return@LaunchedEffect
            val target = ((selected.left + selected.right) / 2 - maxWidthPx / 2)
                .coerceAtLeast(0f)
                // The end of the scroll itself, which counts what follows the last tab
                .coerceAtMost(scrollState.maxValue.toFloat())
                .roundToInt()
            if (widthBefore[0] != maxWidthPx) {
                widthBefore[0] = maxWidthPx
                scrollState.scrollTo(target)
            } else {
                scrollState.animateScrollTo(
                    target,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                )
            }
        }
    }
}

private fun Modifier.fadedAtCutTabEdges(
    scroll: ScrollState,
    contentEndPx: () -> Float,
    maxFade: Dp = TabEdgeFadeWidth,
    rampDistance: Dp = TabEdgeFadeRamp,
): Modifier = graphicsLayer {
    val leftOverflow = scroll.value.toFloat().coerceAtLeast(0f)
    val rightOverflow = (contentEndPx() - scroll.value - size.width).coerceAtLeast(0f)
    compositingStrategy = if (leftOverflow > 0.5f || rightOverflow > 0.5f) {
        CompositingStrategy.Offscreen
    } else {
        CompositingStrategy.Auto
    }
}.drawWithContent {
    drawContent()
    val leftOverflow = scroll.value.toFloat().coerceAtLeast(0f)
    val rightOverflow = (contentEndPx() - scroll.value - size.width).coerceAtLeast(0f)
    val maxFadePx = maxFade.toPx().coerceAtMost(size.width / 3f)
    val rampPx = rampDistance.toPx().coerceAtLeast(1f)
    if (leftOverflow > 0.5f) {
        val leftFade = ((leftOverflow / rampPx).coerceIn(0f, 1f)) * maxFadePx
        if (leftFade > 0.5f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.08f to Color.Transparent,
                    0.30f to Color.Black.copy(alpha = 0.18f),
                    0.65f to Color.Black.copy(alpha = 0.65f),
                    1.0f to Color.Black,
                    startX = 0f,
                    endX = leftFade,
                ),
                size = Size(leftFade, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }
    if (rightOverflow > 0.5f) {
        val rightFade = ((rightOverflow / rampPx).coerceIn(0f, 1f)) * maxFadePx
        if (rightFade > 0.5f) {
            val startX = size.width - rightFade
            drawRect(
                brush = Brush.horizontalGradient(
                    0.0f to Color.Black,
                    0.35f to Color.Black.copy(alpha = 0.65f),
                    0.70f to Color.Black.copy(alpha = 0.18f),
                    0.92f to Color.Transparent,
                    1.0f to Color.Transparent,
                    startX = startX,
                    endX = size.width,
                ),
                topLeft = Offset(startX, 0f),
                size = Size(rightFade, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }
}