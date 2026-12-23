package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeBanner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A line across the top of the pane that says something of the whole note
@Composable
fun NoteeBanner(
    modifier: Modifier = Modifier,
    text: StringResource,
) {

    SelectionContainer {
        Text(
            modifier = modifier.fillMaxWidth()
                .background(AmberGoldColor.copy(alpha = 0.2f), RoundedCornerShape(CornerShapeInSize))
                .padding(MediumPadding),
            text = stringResource(text),
            style = NoteeStyle().copy(
                color = Notee.colors.text,
                fontWeight = FontWeight.Normal
            )
        )
    }

}
