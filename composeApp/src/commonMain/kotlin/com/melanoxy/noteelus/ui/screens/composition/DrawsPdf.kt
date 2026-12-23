package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.staticCompositionLocalOf

// True while the note is drawn for a PDF, whose code is drawn without ligatures: a ligature is one
// glyph for several characters, and the PDF could not say which
internal val LocalDrawsPdf = staticCompositionLocalOf { false }
