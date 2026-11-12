package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp

// A drag that starts here is the app's, never the system's: Android's Back gesture at the sides of
// the screen leaves this alone, around it by outset too. Nothing on the desktop and the iPhone
expect fun Modifier.notSystemGestures(outset: Dp = Dp(0f)): Modifier

// How far something a finger drags must stand in, on its left and its right, to be clear of the
// system's gesture zones at the sides of the screen with reach to spare: the zone and reach, less
// what already lies between it and the screen's edge. Never less than nothing
internal fun gestureClearMargins(
    left: Float,
    right: Float,
    windowWidth: Float,
    gestureLeft: Float,
    gestureRight: Float,
    reach: Float,
): Pair<Float, Float> =
    (gestureLeft + reach - left).coerceAtLeast(0f) to (gestureRight + reach - (windowWidth - right)).coerceAtLeast(0f)

// The margins of gestureClearMargins for what measuredBy is put on, in pixels, while isOn; nothing
// else. Its place is read once laid out, and does not move with the margins put inside it
internal class GestureClearance {
    var left by mutableFloatStateOf(0f)
        internal set
    var right by mutableFloatStateOf(0f)
        internal set
    internal var measure: Modifier = Modifier
}

@Composable
internal fun rememberGestureClearance(isOn: Boolean, reach: Dp): GestureClearance {
    val clearance = remember { GestureClearance() }
    if (!isOn) {
        clearance.left = 0f
        clearance.right = 0f
        clearance.measure = Modifier
        return clearance
    }
    // Read only while on: what is not dragged composes nothing again as the insets change
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val gestures = WindowInsets.systemGestures
    val gestureLeft = gestures.getLeft(density, direction).toFloat()
    val gestureRight = gestures.getRight(density, direction).toFloat()
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat()
    val reachPx = with(density) { reach.toPx() }
    clearance.measure = Modifier.onGloballyPositioned { coordinates ->
        val at = coordinates.positionInWindow().x
        val (left, right) = gestureClearMargins(at, at + coordinates.size.width, windowWidth, gestureLeft, gestureRight, reachPx)
        clearance.left = left
        clearance.right = right
    }
    return clearance
}
