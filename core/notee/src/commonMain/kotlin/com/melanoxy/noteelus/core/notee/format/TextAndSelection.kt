package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange

// What a toolbar button works on and gives back: the whole text of the note and the selection in
// it. A button is a plain function from one to the other, so it is tested without a screen. The
// selection's start is after its end when the user selected backwards; a collapsed selection is
// the cursor
data class TextAndSelection(val text: String, val selection: TextRange)
