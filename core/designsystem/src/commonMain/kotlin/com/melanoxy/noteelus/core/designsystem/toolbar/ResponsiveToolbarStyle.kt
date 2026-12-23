package com.melanoxy.noteelus.core.designsystem.toolbar

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.core.designsystem.scroller.ScrollbarStyle

@Immutable
data class ResponsiveToolbarStyle(
    val iconSize: Dp,
    val iconTint: Color,
    val spacerTint: Color,
    val backgroundIconColor: Color,
    val iconTintAccent: Color,
    val backgroundIconAccentColor: Color,
    val toolbarPadding: Dp,
    val backgroundToolbarColor: Color,
    val scrollbarStyle: ScrollbarStyle,
)