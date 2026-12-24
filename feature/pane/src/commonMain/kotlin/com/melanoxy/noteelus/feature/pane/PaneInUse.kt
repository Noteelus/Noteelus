package com.melanoxy.noteelus.feature.pane

import androidx.compose.runtime.compositionLocalOf

// On a tablet that shows the editor and the rendered note side by side, the one of the two the user
// is in. Null wherever a pane has the window to itself (a phone, a pane alone on a tablet) and on
// the desktop, whose split has its own rules
enum class PaneInUse { Editor, Note }

val LocalPaneInUseOfTwo = compositionLocalOf<PaneInUse?> { null }
