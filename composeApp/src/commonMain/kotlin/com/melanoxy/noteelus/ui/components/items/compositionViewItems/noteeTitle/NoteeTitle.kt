package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import com.melanoxy.noteelus.core.designsystem.theme.Notee

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownTextField
import com.melanoxy.noteelus.core.designsystem.theme.CompactPaneWidth
import com.melanoxy.noteelus.core.designsystem.theme.LocalPaneLineSpacing
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle

@Composable
fun NoteeTitle(
    modifier: Modifier = Modifier,
    uiState: NoteeTitleUiState,
    // The key of the pane's menu it is in
    menuKey: String? = null,
) {
    val textMeasurer = rememberTextMeasurer()
    val baseStyle = NoteeStyle()
    val lineSpacing = LocalPaneLineSpacing.current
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
                        lineHeight = candidate * 1.2 * lineSpacing,
                        fontWeight = FontWeight.Bold
                    ),
                    constraints = Constraints(maxWidth = constraints.maxWidth)
                ).lineCount <= 2
            } ?: candidates.last()
        }

        // A long title goes on over several lines, as far apart as its size needs. The smallest
        // level has the body's size: it stands apart by the muted colour and the letter spacing of
        // the app's small headings, a little lighter than the levels above it
        val isSmallest = uiState.level >= SMALLEST_TITLE_LEVEL
        val style = baseStyle.copy(
            fontSize = fontSize,
            lineHeight = fontSize * 1.2 * lineSpacing,
            fontWeight = if (isSmallest) FontWeight.SemiBold else FontWeight.Bold,
            color = if (isSmallest) Notee.colors.textMuted else Color.Unspecified,
            letterSpacing = if (isSmallest) SmallestTitleLetterSpacing else TextUnit.Unspecified,
        )
        val editing = uiState.editing
        if (editing != null) NoteeShownTextField(text = uiState.title, style = style, editing = editing, menuKey = menuKey)
        else NoteeInlineText(text = uiState.title, style = style)
    }

}

// The level of # shown at the body's size, set apart by its colour and its spacing instead
internal const val SMALLEST_TITLE_LEVEL = 6
private val SmallestTitleLetterSpacing = 0.6.sp
