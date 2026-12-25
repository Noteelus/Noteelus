package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.composed
import androidx.compose.ui.unit.Dp

// Android takes 200 dp of each side at most, and never the bottom's home gesture
actual fun Modifier.notSystemGestures(outset: Dp): Modifier = composed {
    val pad = with(LocalDensity.current) { outset.toPx() }
    systemGestureExclusion { coordinates ->
        Rect(-pad, -pad, coordinates.size.width + pad, coordinates.size.height + pad)
    }
}

actual fun Modifier.notSystemGesturesRect(enabled: Boolean, rectProvider: (LayoutCoordinates) -> Rect): Modifier =
    if (!enabled) this else systemGestureExclusion(rectProvider)
