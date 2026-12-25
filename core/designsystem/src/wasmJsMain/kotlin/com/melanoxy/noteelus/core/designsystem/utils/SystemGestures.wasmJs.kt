package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Dp

actual fun Modifier.notSystemGestures(outset: Dp): Modifier = this

actual fun Modifier.notSystemGesturesRect(enabled: Boolean, rectProvider: (LayoutCoordinates) -> Rect): Modifier = this
