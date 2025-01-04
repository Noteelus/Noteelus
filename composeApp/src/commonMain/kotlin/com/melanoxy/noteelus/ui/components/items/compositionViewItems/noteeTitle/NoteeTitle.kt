package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.melanoxy.noteelus.ui.theme.NoteeStyle

@Composable
fun NoteeTitle(
    modifier: Modifier = Modifier,
    uiState: NoteeTitleUiState,
) {

    Text(
        modifier = modifier,
        text = uiState.title,
        style = NoteeStyle().copy(
            fontSize = uiState.size.textSizeInSp
        ),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )


}