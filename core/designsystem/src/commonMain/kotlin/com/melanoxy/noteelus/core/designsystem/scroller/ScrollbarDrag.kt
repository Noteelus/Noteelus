package com.melanoxy.noteelus.core.designsystem.scroller

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Unified pointer handler attached to the stationary scrollbar track.
 *
 * - Pressing on the thumb starts an anchored drag in stationary track coordinates so the thumb
 *   stays locked to the pointer without delta drift or coordinate feedback from moving the thumb.
 * - Pressing on the track outside the thumb either pages toward the pointer ([enablePressToScroll])
 *   or jumps the thumb center to the pointer and drags immediately.
 */
internal fun Modifier.scrollbarGestures(
    isVertical: Boolean,
    reverseLayout: Boolean,
    enablePressToScroll: Boolean,
    interactionSource: MutableInteractionSource,
    draggedInteraction: MutableState<DragInteraction.Start?>,
    sliderAdapter: SliderAdapter,
): Modifier = composed {
    val currentIsVertical by rememberUpdatedState(isVertical)
    val currentReverseLayout by rememberUpdatedState(reverseLayout)
    val currentEnablePressToScroll by rememberUpdatedState(enablePressToScroll)
    val currentInteractionSource by rememberUpdatedState(interactionSource)
    val currentDraggedInteraction by rememberUpdatedState(draggedInteraction)
    val currentSliderAdapter by rememberUpdatedState(sliderAdapter)
    val coroutineScope = rememberCoroutineScope()

    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val adapter = currentSliderAdapter
            if (!adapter.isScrollable) return@awaitEachGesture

            val vertical = currentIsVertical
            val axisPos = if (vertical) down.position.y else down.position.x
            val range = adapter.thumbPixelRange
            val inThumb = axisPos >= range.first.toFloat() && axisPos <= (range.last + 1).toFloat()

            if (inThumb || !currentEnablePressToScroll) {
                down.consume()
                val interaction = DragInteraction.Start()
                currentInteractionSource.tryEmit(interaction)
                currentDraggedInteraction.value = interaction

                val grabOffset: Double
                if (inThumb) {
                    grabOffset = axisPos.toDouble() - adapter.position
                    adapter.onDragStarted()
                } else {
                    grabOffset = adapter.thumbSize / 2.0
                    adapter.onDragStarted()
                    adapter.setThumbPosition(axisPos.toDouble() - grabOffset)
                }

                var isSuccess = false
                try {
                    isSuccess = drag(down.id) { change ->
                        val pos = if (vertical) change.position.y else change.position.x
                        adapter.setThumbPosition(pos.toDouble() - grabOffset)
                        change.consume()
                    }
                } finally {
                    adapter.onDragEnded()
                    val finishInteraction = if (isSuccess) {
                        DragInteraction.Stop(interaction)
                    } else {
                        DragInteraction.Cancel(interaction)
                    }
                    currentInteractionSource.tryEmit(finishInteraction)
                    currentDraggedInteraction.value = null
                }
            } else {
                down.consume()
                val reverse = currentReverseLayout
                fun directionTowards(pointerAxis: Float): Int {
                    val r = adapter.thumbPixelRange
                    return when {
                        pointerAxis < r.first -> if (reverse) 1 else -1
                        pointerAxis > r.last -> if (reverse) -1 else 1
                        else -> 0
                    }
                }

                val initialDirection = directionTowards(axisPos)
                if (initialDirection == 0) return@awaitEachGesture

                val pressInteraction = PressInteraction.Press(down.position)
                currentInteractionSource.tryEmit(pressInteraction)
                var released = false
                var pointerAxis = axisPos
                adapter.scrollByPage(initialDirection)
                val repeatJob = coroutineScope.launch {
                    delay(DelayBeforeSecondScrollOnTrackPress)
                    while (true) {
                        if (directionTowards(pointerAxis) == initialDirection) {
                            adapter.scrollByPage(initialDirection)
                        }
                        delay(DelayBetweenScrollsOnTrackPress)
                    }
                }
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            released = true
                            break
                        }
                        pointerAxis = if (vertical) change.position.y else change.position.x
                        change.consume()
                    }
                } finally {
                    repeatJob.cancel()
                    currentInteractionSource.tryEmit(
                        if (released) PressInteraction.Release(pressInteraction)
                        else PressInteraction.Cancel(pressInteraction)
                    )
                }
            }
        }
    }
}

private const val DelayBeforeSecondScrollOnTrackPress: Long = 300L
private const val DelayBetweenScrollsOnTrackPress: Long = 100L
