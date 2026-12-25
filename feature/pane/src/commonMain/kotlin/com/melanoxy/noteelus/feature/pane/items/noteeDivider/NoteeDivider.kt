package com.melanoxy.noteelus.feature.pane.items.noteeDivider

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
        modifier = modifier.fillMaxWidth().padding(horizontal = BigPadding, vertical = 6.dp),
        thickness = 2.dp,
        color = Notee.colors.borderSoft
    )

}