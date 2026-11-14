package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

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
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // The line under the selected tab stays in the row: it showed past its end, under the
            // buttons beside it, when the tab was out of sight
            .clipToBounds()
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