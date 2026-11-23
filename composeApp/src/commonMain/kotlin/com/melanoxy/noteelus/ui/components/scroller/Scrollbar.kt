package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.roundToInt

/**
 * The actual implementation of the scrollbar.
 */
@Composable
internal fun Scrollbar(
    adapter: ScrollbarAdapter,
    reverseLayout: Boolean,
    style: ScrollbarStyle,
    interactionSource: MutableInteractionSource,
    isVertical: Boolean,
    enablePressToScroll: Boolean,
    modifier: Modifier = Modifier,
) {
    val dragInteraction = remember { mutableStateOf<DragInteraction.Start?>(null) }
    DisposableEffect(interactionSource) {
        onDispose {
            dragInteraction.value?.let { interaction ->
                interactionSource.tryEmit(DragInteraction.Cancel(interaction))
                dragInteraction.value = null
            }
        }
    }

    var containerSize by remember { mutableStateOf(0) }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val isHighlighted by remember {
        derivedStateOf {
            isHovered || dragInteraction.value is DragInteraction.Start
        }
    }

    val minimalHeight = with(LocalDensity.current) { style.minimalHeight.toPx() }

    val coroutineScope = rememberCoroutineScope()
    val sliderAdapter = remember(
        adapter, minimalHeight, reverseLayout, isVertical, coroutineScope
    ) {
        SliderAdapter(adapter, { containerSize }, minimalHeight, reverseLayout, isVertical, coroutineScope)
    }

    val scrollThickness = with(LocalDensity.current) { style.thickness.toPx() }
    val measurePolicy = if (isVertical) {
        remember(sliderAdapter, scrollThickness) {
            verticalMeasurePolicy(sliderAdapter, { containerSize = it }, scrollThickness.roundToInt())
        }
    } else {
        remember(sliderAdapter, scrollThickness) {
            horizontalMeasurePolicy(sliderAdapter, { containerSize = it }, scrollThickness.roundToInt())
        }
    }

    val thumbColor by animateColorAsState(
        if (isHighlighted) style.thumbStyle.hoverColor else style.thumbStyle.unhoverColor,
        animationSpec = TweenSpec(durationMillis = style.hoverDurationMillis)
    )

    val trackColor by animateColorAsState(
        if (isHighlighted) style.trackStyle.hoverColor else style.trackStyle.unhoverColor,
        animationSpec = TweenSpec(durationMillis = style.hoverDurationMillis)
    )

    val isVisible by remember(sliderAdapter) {
        derivedStateOf { containerSize > 0 && sliderAdapter.thumbSize < containerSize }
    }

    Box(
        modifier = modifier
            .width(style.thickness)
            .graphicsLayer {
                clip = true
                shape = style.trackStyle.shape
            }
            .drawBehind {
                val visible = containerSize > 0 && sliderAdapter.thumbSize < containerSize
                drawRect(if (visible) trackColor else Color.Transparent)
            },
    )

    Layout(
        content = {
            Box(
                modifier = Modifier
                    .then(
                        if (isVisible) {
                            Modifier.scrollbarDrag(
                                interactionSource = interactionSource,
                                draggedInteraction = dragInteraction,
                                sliderAdapter = sliderAdapter,
                                enableDragAnywhere = false,
                            )
                        } else {
                            Modifier
                        }
                    )
                    .graphicsLayer {
                        clip = true
                        shape = style.thumbStyle.shape
                    }
                    .drawBehind {
                        val visible = containerSize > 0 && sliderAdapter.thumbSize < containerSize
                        drawRect(if (visible) thumbColor else Color.Transparent)
                    },
            )
        },
        modifier = modifier
            .then(
                if (isVisible) {
                    Modifier
                        .hoverable(interactionSource = interactionSource)
                        .then(
                            if (enablePressToScroll) {
                                Modifier.scrollOnPressTrack(isVertical, reverseLayout, sliderAdapter)
                            } else {
                                Modifier.scrollbarDrag(
                                    interactionSource = interactionSource,
                                    draggedInteraction = dragInteraction,
                                    sliderAdapter = sliderAdapter,
                                    enableDragAnywhere = true,
                                )
                            }
                        )
                } else {
                    Modifier
                }
            ),
        measurePolicy = measurePolicy,
    )
}

private fun verticalMeasurePolicy(
    sliderAdapter: SliderAdapter,
    setContainerSize: (Int) -> Unit,
    scrollThickness: Int,
): MeasurePolicy {
    return MeasurePolicy { measurables, constraints ->
        setContainerSize(constraints.maxHeight)
        val isVisible = sliderAdapter.thumbSize < constraints.maxHeight
        val pixelRange = if (isVisible) sliderAdapter.thumbPixelRange else 0 until 0
        val placeable = measurables.first().measure(
            Constraints.fixed(
                width = constraints.constrainWidth(scrollThickness),
                height = pixelRange.size,
            )
        )

        layout(
            width = placeable.width,
            height = constraints.maxHeight,
        ) {
            placeable.place(0, pixelRange.first)
        }
    }
}

private fun horizontalMeasurePolicy(
    sliderAdapter: SliderAdapter,
    setContainerSize: (Int) -> Unit,
    scrollThickness: Int,
): MeasurePolicy {
    return MeasurePolicy { measurables, constraints ->
        setContainerSize(constraints.maxWidth)
        val pixelRange = sliderAdapter.thumbPixelRange
        val placeable = measurables.first().measure(
            Constraints.fixed(
                width = pixelRange.size,
                height = constraints.constrainHeight(scrollThickness),
            )
        )

        layout(
            width = constraints.maxWidth,
            height = placeable.height,
        ) {
            placeable.place(pixelRange.first, 0)
        }
    }
}

private val IntRange.size: Int
    get() = last + 1 - first
