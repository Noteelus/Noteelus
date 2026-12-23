package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDivider

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee

@Composable
fun NoteeDivider(
    modifier: Modifier = Modifier,
) {

    HorizontalDivider(
        modifier = modifier.fillMaxWidth().padding(BigPadding),
        thickness = 2.dp,
        color = Notee.colors.borderSoft
    )

}