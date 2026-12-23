package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.TextUnit
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownEditing
import com.melanoxy.noteelus.core.designsystem.theme.BigTextSize
import com.melanoxy.noteelus.core.designsystem.theme.BigTitleTextSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumTextSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTitleTextSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumTitleTextSize

data class NoteeTitleUiState(
    val title: AnnotatedString,
    val size: NoteeTitleSize,
    // What typing in it writes, null when it is read-only, as in a note of a newer version
    val editing: NoteeShownEditing? = null,
    // How many # it has, 1 to 6, and what its menu's levels write, null when it is read-only
    val level: Int = 1,
    val onLevel: ((Int) -> Unit)? = null,
)

// Levels 1 to 6 of # run down the app's own sizes, one step each
enum class NoteeTitleSize(val textSizeInSp: TextUnit) {
    BIG_TITLE(textSizeInSp = BigTitleTextSize),
    MEDIUM_TITLE(textSizeInSp = MediumTitleTextSize),
    LARGE_TITLE(textSizeInSp = BigTextSize),
    DEFAULT_TITLE(textSizeInSp = DefaultTitleTextSize),
    SMALL_TITLE(textSizeInSp = MediumTextSize),
    TINY_TITLE(textSizeInSp = DefaultTextSize),
}
