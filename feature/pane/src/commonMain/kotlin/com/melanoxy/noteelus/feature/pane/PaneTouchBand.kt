package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

// The band over the rendered note on a tablet: the desktop's, with the note's title, as tall as a
// finger needs. The layout that frames the pane gives what stands at the band's end, its own three
// dots. A phone has none, and the desktop's band carries the window's controls
class PaneTouchBand(val trailing: @Composable RowScope.() -> Unit)

val LocalPaneTouchBand = compositionLocalOf<PaneTouchBand?> { null }

