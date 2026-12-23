package com.melanoxy.noteelus.core.designsystem.scroller

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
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
    var containerSize by remember { mutableIntStateOf(0) }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val isHighlighted by remember {
        derivedStateOf {
            isHovered || isPressed || dragInteraction.value is DragInteraction.Start
        }
    }

    val density = LocalDensity.current
    val minimalHeight = with(density) { style.minimalHeight.toPx() }
    val visualThicknessPx = with(density) { style.thickness.toPx() }.roundToInt().coerceAtLeast(1)
    val hitThicknessPx = with(density) { style.hitThickness.toPx() }.roundToInt().coerceAtLeast(visualThicknessPx)

    val coroutineScope = rememberCoroutineScope()
    val sliderAdapter = remember(
        adapter, minimalHeight, reverseLayout, isVertical, coroutineScope
    ) {
        SliderAdapter(adapter, { containerSize }, minimalHeight, reverseLayout, isVertical, coroutineScope)
    }

    DisposableEffect(interactionSource, sliderAdapter) {
        onDispose {
            dragInteraction.value?.let { interaction ->
                sliderAdapter.onDragEnded()
                interactionSource.tryEmit(DragInteraction.Cancel(interaction))
                dragInteraction.value = null
            }
        }
    }

    val measurePolicy = if (isVertical) {
        remember(sliderAdapter, visualThicknessPx, hitThicknessPx) {
            verticalMeasurePolicy(sliderAdapter, { containerSize = it }, visualThicknessPx, hitThicknessPx)
        }
    } else {
        remember(sliderAdapter, visualThicknessPx, hitThicknessPx) {
            horizontalMeasurePolicy(sliderAdapter, { containerSize = it }, visualThicknessPx, hitThicknessPx)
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

    val isInteractive by remember(sliderAdapter) {
        derivedStateOf { sliderAdapter.isScrollable || dragInteraction.value != null }
    }

    Layout(
        content = {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        clip = true
                        shape = style.thumbStyle.shape
                    }
                    .drawBehind {
                        if (sliderAdapter.isScrollable) {
                            drawRect(thumbColor)
                        }
                    },
            )
        },
        modifier = modifier
            .drawBehind {
                if (sliderAdapter.isScrollable && trackColor.alpha > 0f) {
                    val trackWidth = if (isVertical) visualThicknessPx.toFloat().coerceAtMost(size.width) else size.width
                    val trackHeight = if (isVertical) size.height else visualThicknessPx.toFloat().coerceAtMost(size.height)
                    val offsetX = if (isVertical) size.width - trackWidth else 0f
                    val offsetY = if (isVertical) 0f else size.height - trackHeight
                    val outline = style.trackStyle.shape.createOutline(
                        size = Size(trackWidth, trackHeight),
                        layoutDirection = layoutDirection,
                        density = this,
                    )
                    translate(left = offsetX, top = offsetY) {
                        drawOutline(outline = outline, color = trackColor)
                    }
                }
            }
            .then(
                if (isInteractive) {
                    Modifier
                        .hoverable(interactionSource = interactionSource)
                        .scrollbarGestures(
                            isVertical = isVertical,
                            reverseLayout = reverseLayout,
                            enablePressToScroll = enablePressToScroll,
                            interactionSource = interactionSource,
                            draggedInteraction = dragInteraction,
                            sliderAdapter = sliderAdapter,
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
    visualThickness: Int,
    hitThickness: Int,
): MeasurePolicy {
    return MeasurePolicy { measurables, constraints ->
        setContainerSize(constraints.maxHeight)
        val layoutWidth = constraints.constrainWidth(hitThickness)
        val visualWidth = constraints.constrainWidth(visualThickness).coerceAtMost(layoutWidth)
        val isVisible = sliderAdapter.isScrollable
        val pixelRange = if (isVisible) sliderAdapter.thumbPixelRange else 0 until 0
        val placeable = measurables.first().measure(
            Constraints.fixed(
                width = visualWidth,
                height = pixelRange.size.coerceAtLeast(0),
            )
        )

        layout(
            width = layoutWidth,
            height = constraints.maxHeight,
        ) {
            placeable.place(layoutWidth - visualWidth, pixelRange.first)
        }
    }
}

private fun horizontalMeasurePolicy(
    sliderAdapter: SliderAdapter,
    setContainerSize: (Int) -> Unit,
    visualThickness: Int,
    hitThickness: Int,
): MeasurePolicy {
    return MeasurePolicy { measurables, constraints ->
        setContainerSize(constraints.maxWidth)
        val layoutHeight = constraints.constrainHeight(hitThickness)
        val visualHeight = constraints.constrainHeight(visualThickness).coerceAtMost(layoutHeight)
        val isVisible = sliderAdapter.isScrollable
        val pixelRange = if (isVisible) sliderAdapter.thumbPixelRange else 0 until 0
        val placeable = measurables.first().measure(
            Constraints.fixed(
                width = pixelRange.size.coerceAtLeast(0),
                height = visualHeight,
            )
        )

        layout(
            width = constraints.maxWidth,
            height = layoutHeight,
        ) {
            placeable.place(pixelRange.first, layoutHeight - visualHeight)
        }
    }
}

private val IntRange.size: Int
    get() = (last + 1 - first).coerceAtLeast(0)
