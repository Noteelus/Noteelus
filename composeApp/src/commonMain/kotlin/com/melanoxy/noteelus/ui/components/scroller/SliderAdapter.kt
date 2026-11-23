package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Optional hooks for [ScrollbarAdapter] implementations (e.g. variable-height lazy lists)
 * that freeze size estimates while the user is actively dragging the scrollbar thumb.
 */
internal interface DraggableScrollbarAdapter {
    fun onDragStarted()
    fun onDragEnded()
}

class SliderAdapter(
    val adapter: ScrollbarAdapter,
    private val trackSizeProvider: () -> Int,
    private val minHeight: Float,
    private val reverseLayout: Boolean,
    private val isVertical: Boolean,
    private val coroutineScope: CoroutineScope
) {
    constructor(
        adapter: ScrollbarAdapter,
        trackSize: Int,
        minHeight: Float,
        reverseLayout: Boolean,
        isVertical: Boolean,
        coroutineScope: CoroutineScope,
    ) : this(adapter, { trackSize }, minHeight, reverseLayout, isVertical, coroutineScope)

    internal val trackSize: Int
        get() = trackSizeProvider()

    private val contentSize get() = adapter.contentSize

    private val visiblePart: Double
        get() {
            val contentSize = contentSize
            return if (contentSize <= 0.0) {
                1.0
            } else {
                (adapter.viewportSize / contentSize).coerceIn(0.0, 1.0)
            }
        }

    val thumbSize: Double
        get() {
            val track = trackSize.toDouble()
            if (track <= 0.0) return 0.0
            if (adapter.maxScrollOffset <= 0.5) return track
            val minThumb = minHeight.toDouble().coerceAtMost(track)
            return (track * visiblePart).coerceIn(minThumb, track)
        }

    val isScrollable: Boolean
        get() {
            val track = trackSize.toDouble()
            return track > 0.0 && adapter.maxScrollOffset > 0.5 && thumbSize < track - 0.5
        }

    internal val extraScrollbarSpace: Double
        get() = (trackSize.toDouble() - thumbSize).coerceAtLeast(0.0)

    private val scrollScale: Double
        get() {
            val extraContentSpace = adapter.maxScrollOffset
            return if (extraContentSpace <= 0.0) 1.0 else extraScrollbarSpace / extraContentSpace
        }

    private val rawPosition: Double
        get() {
            val maxOffset = adapter.maxScrollOffset
            if (maxOffset <= 0.0) return 0.0
            val clampedOffset = adapter.scrollOffset.coerceIn(0.0, maxOffset)
            return scrollScale * clampedOffset
        }

    private val computedPosition: Double
        get() {
            val pos = if (reverseLayout) extraScrollbarSpace - rawPosition else rawPosition
            return pos.coerceIn(0.0, extraScrollbarSpace)
        }

    private var dragThumbPosition by mutableStateOf<Double?>(null)
    private var pendingTargetPosition: Double? = null
    private var dragJob: Job? = null
    private var dragGeneration = 0

    val position: Double
        get() = dragThumbPosition?.coerceIn(0.0, extraScrollbarSpace) ?: computedPosition

    val thumbCenter: Double
        get() = position + (thumbSize / 2.0)

    val bounds get() = position..position + thumbSize

    val thumbPixelRange: IntRange
        get() {
            val track = trackSize
            if (track <= 0) return 0 until 0
            val size = thumbSize.roundToInt().coerceIn(0, track)
            val maxStart = (track - size).coerceAtLeast(0)
            val start = position.roundToInt().coerceIn(0, maxStart)
            return start until (start + size)
        }

    /** Called when the thumb dragging starts. */
    fun onDragStarted() {
        dragGeneration++
        (adapter as? DraggableScrollbarAdapter)?.onDragStarted()
        dragThumbPosition = computedPosition
    }

    /**
     * Moves the thumb to [targetThumbTop] in track coordinates and conflates scrolling so fast
     * mouse movement never builds up a coroutine backlog.
     */
    fun setThumbPosition(targetThumbTop: Double) {
        val clamped = targetThumbTop.coerceIn(0.0, extraScrollbarSpace)
        dragThumbPosition = clamped
        pendingTargetPosition = clamped
        if (dragJob?.isActive != true) {
            dragJob = coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                while (true) {
                    val next = pendingTargetPosition ?: break
                    pendingTargetPosition = null
                    scrollToThumbPosition(next)
                }
            }
        }
    }

    /** Called when dragging stops or is cancelled. */
    fun onDragEnded() {
        val gen = dragGeneration
        val activeJob = dragJob
        if (activeJob?.isActive == true) {
            coroutineScope.launch {
                activeJob.join()
                if (dragGeneration == gen) {
                    dragThumbPosition = null
                    (adapter as? DraggableScrollbarAdapter)?.onDragEnded()
                }
            }
        } else {
            dragThumbPosition = null
            (adapter as? DraggableScrollbarAdapter)?.onDragEnded()
        }
    }

    /** Scrolls one viewport page towards [direction] (-1 for up/start, +1 for down/end). */
    fun scrollByPage(direction: Int) {
        if (direction == 0) return
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val maxOffset = adapter.maxScrollOffset
            if (maxOffset <= 0.0) return@launch
            val target = (adapter.scrollOffset + direction * adapter.viewportSize).coerceIn(0.0, maxOffset)
            adapter.scrollTo(target)
        }
    }

    private suspend fun scrollToThumbPosition(thumbPos: Double) {
        val maxOffset = adapter.maxScrollOffset
        if (maxOffset <= 0.0) return
        val extra = extraScrollbarSpace
        val rawPos = if (reverseLayout) extra - thumbPos else thumbPos
        val fraction = if (extra <= 0.0) 0.0 else (rawPos / extra).coerceIn(0.0, 1.0)
        adapter.scrollTo(fraction * maxOffset)
    }
}

val ScrollbarAdapter.maxScrollOffset: Double
    get() = (contentSize - viewportSize).coerceAtLeast(0.0)
