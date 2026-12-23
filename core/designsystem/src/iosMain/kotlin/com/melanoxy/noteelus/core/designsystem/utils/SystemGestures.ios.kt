package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

// The iPhone's back swipe belongs to a navigation the app does not use
actual fun Modifier.notSystemGestures(outset: Dp): Modifier = this
