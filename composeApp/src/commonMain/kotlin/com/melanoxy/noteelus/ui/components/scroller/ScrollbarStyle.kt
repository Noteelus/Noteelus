package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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

@Composable
internal fun rememberScrollbarAlpha(
    state: ScrollableState,
    interactionSource: MutableInteractionSource,
): State<Float> {
    var isScrollInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .collect { isScrollInProgress = it }
    }
    val isDragging by interactionSource.collectIsDraggedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val scrollbarAlpha = remember { Animatable(0f) }
    LaunchedEffect(isDragging, isHovered, isScrollInProgress) {
        launch {
            if (isDragging || isHovered || isScrollInProgress) {
                scrollbarAlpha.animateTo(1f)
            } else {
                delay(1000L)
                scrollbarAlpha.animateTo(0f)
            }
        }
    }
    return scrollbarAlpha.asState()
}
