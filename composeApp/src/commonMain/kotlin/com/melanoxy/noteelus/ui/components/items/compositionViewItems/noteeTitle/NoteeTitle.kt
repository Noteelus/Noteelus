package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.theme.CompactPaneWidth
import com.melanoxy.noteelus.ui.theme.NoteeStyle

@Composable
fun NoteeTitle(
    modifier: Modifier = Modifier,
    uiState: NoteeTitleUiState,
) {
    val textMeasurer = rememberTextMeasurer()
    val baseStyle = NoteeStyle()
    val baseSize = uiState.size.textSizeInSp

    BoxWithConstraints(modifier = modifier) {
        // In a narrow pane, a title shrinks only when its own size would wrap onto three lines or more
        val fontSize = if (maxWidth >= CompactPaneWidth) {
            baseSize
        } else {
            val candidates = listOf(
                baseSize,
                (baseSize.value * 0.75f).coerceAtLeast(16f).sp,
                (baseSize.value * 0.6f).coerceAtLeast(16f).sp,
            )
            candidates.firstOrNull { candidate ->
                textMeasurer.measure(
                    text = uiState.title,
                    style = baseStyle.copy(
                        fontSize = candidate,
                        lineHeight = candidate * 1.2,
                        fontWeight = FontWeight.Bold
                    ),
                    constraints = Constraints(maxWidth = constraints.maxWidth)
                ).lineCount <= 2
            } ?: candidates.last()
        }

        NoteeInlineText(
            text = uiState.title,
            // A long title goes on over several lines, as far apart as its size needs
            style = baseStyle.copy(
                fontSize = fontSize,
                lineHeight = fontSize * 1.2,
                fontWeight = FontWeight.Bold
            )
        )
    }

}