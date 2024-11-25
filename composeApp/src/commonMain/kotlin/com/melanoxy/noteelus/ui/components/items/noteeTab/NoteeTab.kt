package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt


@Composable
fun NoteeTabRow(
    selectedIndex: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
    tabs: @Composable () -> Unit
) {
    val tabPositions = remember { mutableStateListOf<Rect>() }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }

        Box(
            modifier = Modifier
        ) {
            // Scrollable tabs
            Row(
                modifier = Modifier.horizontalScroll(scrollState)
            ) {

                Layout(
                    content = { tabs() },
                    modifier = Modifier
                ) { measurables, constraints ->
                    val tabPlaceables = measurables.map { measurable ->
                        measurable.measure(constraints.copy(minWidth = 0))
                    }

                    tabPositions.clear()
                    var left = 0
                    tabPlaceables.forEach { placeable ->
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
                        tabPlaceables.maxByOrNull { it.height }?.height ?: 0,
                        constraints.minHeight
                    )

                    layout(width, height) {
                        var x = 0
                        tabPlaceables.forEach { placeable ->
                            placeable.place(x, 0)
                            x += placeable.width
                        }
                    }
                }
            }

            // Animated Indicator
            if (tabPositions.isNotEmpty()) {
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
        }

        // Scroll to selected tab
        LaunchedEffect(selectedIndex) {
            if (tabPositions.isNotEmpty()) {
                val selectedTab = tabPositions[selectedIndex]
                val tabCenter = (selectedTab.left + selectedTab.right) / 2
                val scrollCenter = maxWidthPx / 2

                coroutineScope.launch {
                    val targetScroll = (tabCenter - scrollCenter).coerceAtLeast(0f)
                    scrollState.animateScrollTo(
                        targetScroll.roundToInt(),
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun NoteeTab(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedTabColor: Color,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .let { if(selected) it else it.clickable(role = Role.Tab, onClick = onClick) },
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (selected) selectedTabColor else MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            ProvideTextStyle(
                MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = if (selected) MaterialTheme.typography.bodyLarge.fontSize else MaterialTheme.typography.bodyLarge.fontSize*0.9f
                )
            ) {
                content()
            }
        }
    }
}


