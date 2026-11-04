package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeError

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A part of the note that cannot be shown: its text as typed, in red, and why under it
@Composable
fun NoteeError(
    modifier: Modifier = Modifier,
    raw: String,
    reason: StringResource,
    reasonArgs: List<String> = emptyList(),
) {

    Column(
        modifier = modifier.fillMaxWidth()
            .background(PhoenixRedColor.copy(alpha = 0.08f), RoundedCornerShape(CornerShapeInSize))
            .padding(MediumPadding)
    ) {

        Text(
            text = raw,
            style = NoteeStyle().copy(
                color = PhoenixRedColor,
                fontWeight = FontWeight.Normal
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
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
