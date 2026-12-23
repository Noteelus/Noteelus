package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeError

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.melanoxy.noteelus.ui.screens.composition.CompositionAction
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A part of the note that cannot be shown: its text as typed, in red, and why under it
@Composable
fun NoteeError(
    modifier: Modifier = Modifier,
    raw: String,
    reason: StringResource,
    reasonArgs: List<String> = emptyList(),
    // A button under the reason, as « saisir la clé »
    action: CompositionAction? = null,
) {

    Column(
        modifier = modifier.fillMaxWidth()
            .background(PhoenixRedColor.copy(alpha = 0.08f), RoundedCornerShape(CornerShapeInSize))
            .padding(MediumPadding)
    ) {

        SelectionContainer {
            Column {
                Text(
                    text = raw,
                    style = NoteeStyle().copy(
                        color = PhoenixRedColor,
                        fontWeight = FontWeight.Normal
                    )
                )

                Text(
                    text = stringResource(reason, *reasonArgs.toTypedArray()),
                    style = NoteeStyle().copy(
                        color = PhoenixRedColor.copy(alpha = 0.8f),
                        fontSize = SmallTextSize,
                        fontStyle = FontStyle.Italic
                    )
                )
            }
        }

        if (action != null) TextButton(onClick = action.onClick) {
            Text(text = stringResource(action.label), style = NoteeStyle().copy(color = PhoenixRedColor))
        }

    }

}
