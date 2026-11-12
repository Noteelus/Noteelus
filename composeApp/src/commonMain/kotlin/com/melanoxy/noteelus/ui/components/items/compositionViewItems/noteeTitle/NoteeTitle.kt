package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownTextField
import com.melanoxy.noteelus.ui.theme.CompactPaneWidth
import com.melanoxy.noteelus.ui.theme.NoteeStyle

@Composable
fun NoteeTitle(
    modifier: Modifier = Modifier,
    uiState: NoteeTitleUiState,
    // The key of the pane's menu it is in
    menuKey: String? = null,
) {
    val textMeasurer = rememberTextMeasurer()
    val baseStyle = NoteeStyle()
    val baseSize = uiState.size.textSizeInSp

    BoxWithConstraints(modifier = modifier) {
        // In a narrow pane, a title shrinks only when its own size would wrap onto three lines or more
        val fontSize = if (maxWidth >= CompactPaneWidth) {
            baseSize
        } else {
            // Never below 16, nor above its own size: a level 6 of 14 would otherwise grow to 16
            val floor = minOf(16f, baseSize.value)
            val candidates = listOf(
                baseSize,
                (baseSize.value * 0.75f).coerceAtLeast(floor).sp,
                (baseSize.value * 0.6f).coerceAtLeast(floor).sp,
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

        // A long title goes on over several lines, as far apart as its size needs
        val style = baseStyle.copy(
            fontSize = fontSize,
            lineHeight = fontSize * 1.2,
            fontWeight = FontWeight.Bold
        )
        val editing = uiState.editing
        if (editing != null) NoteeShownTextField(text = uiState.title, style = style, editing = editing, menuKey = menuKey)
        else NoteeInlineText(text = uiState.title, style = style)
    }

}