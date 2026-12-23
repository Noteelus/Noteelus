package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeUnknown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A part of a newer version of Notee: its text as typed, in grey, and under it the hint it may have
@Composable
fun NoteeUnknown(
    modifier: Modifier = Modifier,
    raw: String,
    hint: StringResource? = null,
    hintArgs: List<String> = emptyList(),
) {

    Column(
        modifier = modifier.fillMaxWidth()
            .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
            .padding(MediumPadding)
    ) {

        SelectionContainer {
            Column {
                Text(
                    text = raw,
                    style = EditorStyle().copy(
                        color = Notee.colors.textFaded,
                        fontWeight = FontWeight.Normal
                    )
                )

                if (hint != null) Text(
                    text = stringResource(hint, *hintArgs.toTypedArray()),
                    style = NoteeStyle().copy(
                        color = Notee.colors.textFaded,
                        fontSize = SmallTextSize,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal
                    )
                )
            }
        }

    }

}
