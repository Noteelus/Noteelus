package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

data class TwoPaneLayoutUiState (
    val twoPaneLayoutEventSharedFlow: SharedFlow<TwoPaneEvent>,
    // ---- DESKTOP ----
    val splitPosition: Float = 0.5f,
    val paneMinSize: Dp = 250.dp,
    val isOnMinimalistVersionStateFlow: StateFlow<Boolean>,
    val isFirstScreenToFoldStateFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val onUnFoldFirstScreen: () -> Unit = {},
    val isSecondScreenToFoldStateFlow: StateFlow<Boolean>,
    val onUnFoldSecondScreen: () -> Unit,
    // The editor's share of the split as the user left it, which the split follows; none keeps
    // splitPosition. A drag of the bar gives its new place
    val splitPositionStateFlow: StateFlow<Float>? = null,
    val onSplitPositionChange: (Float) -> Unit = {},
    // ---- MOBILE ----
    val paneIndexStateFlow: StateFlow<Int>,
    // ---- DESKTOP FOOTER ----
    val noteCountsStateFlow: StateFlow<NoteCounts> = MutableStateFlow(NoteCounts(0, 0, 0, 0)),
    )

// What the Mac's footer shows of the open note
data class NoteCounts(val words: Int, val characters: Int, val lines: Int, val media: Int = 0)

// A word is a run of characters that are not white space; an empty note has no line
fun noteCountsOf(text: String): NoteCounts {
    var words = 0
    var inWord = false
    var lines = if (text.isEmpty()) 0 else 1
    for (char in text) {
        if (char == '\n') lines++
        if (char.isWhitespace()) inWord = false else if (!inWord) { inWord = true; words++ }
    }
    return NoteCounts(
        words = words,
        characters = text.length,
        lines = lines,
        media = attachmentNamesOf(text).size,
    )
}