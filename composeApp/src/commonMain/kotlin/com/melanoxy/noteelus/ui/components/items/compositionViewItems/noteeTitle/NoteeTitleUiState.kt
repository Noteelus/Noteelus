package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.TextUnit
import com.melanoxy.noteelus.ui.theme.BigTitleTextSize
import com.melanoxy.noteelus.ui.theme.DefaultTitleTextSize
import com.melanoxy.noteelus.ui.theme.MediumTitleTextSize

data class NoteeTitleUiState(
    val title: AnnotatedString,
    val size: NoteeTitleSize,
)

enum class NoteeTitleSize(val textSizeInSp: TextUnit) {
    BIG_TITLE( textSizeInSp = BigTitleTextSize),
    MEDIUM_TITLE(textSizeInSp = MediumTitleTextSize),
    DEFAULT_TITLE(textSizeInSp = DefaultTitleTextSize)
}