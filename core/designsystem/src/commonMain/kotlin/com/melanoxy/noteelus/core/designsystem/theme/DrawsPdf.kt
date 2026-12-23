package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.runtime.staticCompositionLocalOf

// True while the note is drawn for a PDF, whose code is drawn without ligatures: a ligature is one
// glyph for several characters, and the PDF could not say which
val LocalDrawsPdf = staticCompositionLocalOf { false }
