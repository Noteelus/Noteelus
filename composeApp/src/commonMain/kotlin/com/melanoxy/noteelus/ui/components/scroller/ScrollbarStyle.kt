package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/**
 * Defines visual style of scrollbars (thickness, shapes, colors, etc).
 * Can be passed as a parameter of scrollbar.
 */
@Immutable
data class ScrollbarStyle(
    val minimalHeight: Dp,
    val thickness: Dp,
    val hoverDurationMillis: Int,
    val thumbStyle: ThumbStyle,
    val trackStyle: TrackStyle,
    val hitThickness: Dp = thickness,
)

/**
 * Defines visual style of scrollbar thumb.
 * Can be passed as a parameter of scrollbar.
 */
@Immutable
data class ThumbStyle(
    val shape: Shape,
    val unhoverColor: Color,
    val hoverColor: Color,
)

/**
 * Defines visual style of scrollbar track.
 * Can be passed as a parameter of scrollbar.
 */
@Immutable
data class TrackStyle(
    val shape: Shape,
    val unhoverColor: Color,
    val hoverColor: Color,
)

/**
 * Auto-hiding opacity for a scrollbar:
 * - Invisible (`0f`) at rest when not scrolled and not hovered/pressed/dragged.
 * - Immediately fades in (`1f`) when scrolling (tracking both [scrollPosition] changes—so 1-frame
 *   desktop mouse-wheel / trackpad steps and synchronous `scrollTo` always trigger—and
 *   [isScrollInProgress]), hovering, pressing, or dragging.
 * - Completes its fade-in before starting the idle hold timer, then smoothly fades back to `0f`.
 */
@Composable
internal fun rememberAutoHideScrollbarAlpha(
    scrollPosition: () -> Any,
    isScrollInProgress: () -> Boolean,
    interactionSource: MutableInteractionSource,
    resetKey: Any? = Unit,
    fadeInMillis: Int = 120,
    holdMillis: Long = 1000L,
    fadeOutMillis: Int = 300,
): State<Float> {
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val alpha = remember { Animatable(0f) }

    var scrollPulse by remember(resetKey) { mutableIntStateOf(0) }
    var lastHandledPulse by remember(resetKey) { mutableIntStateOf(0) }
    LaunchedEffect(resetKey) {
        snapshotFlow { scrollPosition() }
            .distinctUntilChanged()
            .drop(1)
            .collect { scrollPulse++ }
    }

    var scrolling by remember { mutableStateOf(false) }
    LaunchedEffect(resetKey) {
        snapshotFlow { isScrollInProgress() }
            .distinctUntilChanged()
            .collect { scrolling = it }
    }

    val keepVisible = isHovered || isDragged || isPressed || scrolling
    LaunchedEffect(resetKey, keepVisible, scrollPulse) {
        val hasNewScroll = scrollPulse != lastHandledPulse
        lastHandledPulse = scrollPulse
        if (keepVisible) {
            alpha.animateTo(1f, tween(durationMillis = fadeInMillis))
        } else if (hasNewScroll) {
            if (alpha.value < 1f) {
                alpha.animateTo(1f, tween(durationMillis = fadeInMillis))
            }
            delay(holdMillis)
            alpha.animateTo(0f, tween(durationMillis = fadeOutMillis))
        } else if (alpha.value > 0f) {
            delay(holdMillis)
            alpha.animateTo(0f, tween(durationMillis = fadeOutMillis))
        }
    }

    return alpha.asState()
}
