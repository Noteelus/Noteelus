package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.theme.NoteeStyle

@Composable
fun NoteeTitle(
    modifier: Modifier = Modifier,
    uiState: NoteeTitleUiState,
) {

    NoteeInlineText(
        modifier = modifier,
        text = uiState.title,
        // A long title goes on over several lines, as far apart as its size needs
        style = NoteeStyle().copy(
            fontSize = uiState.size.textSizeInSp,
            lineHeight = uiState.size.textSizeInSp * 1.2,
            fontWeight = FontWeight.Bold
        )
    )


}