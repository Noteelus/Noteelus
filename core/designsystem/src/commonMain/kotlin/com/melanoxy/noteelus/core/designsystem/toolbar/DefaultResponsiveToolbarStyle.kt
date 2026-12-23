package com.melanoxy.noteelus.core.designsystem.toolbar

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultSpaceExploreScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.IconSize

@Composable
fun DefaultResponsiveToolbarStyle() : ResponsiveToolbarStyle {
return ResponsiveToolbarStyle(
    iconSize = IconSize,
    iconTint = MaterialTheme.colorScheme.onBackground ,
    spacerTint = MaterialTheme.colorScheme.primary.copy(
        alpha = 0.7f
    ),
    iconTintAccent = MaterialTheme.colorScheme.background,
    backgroundIconColor = MaterialTheme.colorScheme.onTertiary,
    backgroundIconAccentColor = MaterialTheme.colorScheme.primary,
    toolbarPadding = DefaultPadding,
    backgroundToolbarColor = MaterialTheme.colorScheme.background,
    scrollbarStyle = DefaultToolbarScrollbarStyle()
)
}


