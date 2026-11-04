package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeUnknown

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
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A part of a newer version of Notee: its text as typed on one grey line, and under it the hint it
// may have
@Composable
fun NoteeUnknown(
    modifier: Modifier = Modifier,
    raw: String,
    hint: StringResource? = null,
    hintArgs: List<String> = emptyList(),
) {

    Column(
        modifier = modifier.fillMaxWidth()
            .background(SteamyGrayColor.copy(0.3f), RoundedCornerShape(CornerShapeInSize))
            .padding(MediumPadding)
    ) {

        Text(
            text = raw,
            style = EditorStyle().copy(
                color = RavenBlackColor.copy(alpha = 0.6f),
                fontWeight = FontWeight.Normal
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (hint != null) Text(
            text = stringResource(hint, *hintArgs.toTypedArray()),
            style = NoteeStyle().copy(
                color = RavenBlackColor.copy(alpha = 0.6f),
                fontSize = SmallTextSize,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Normal
            )
        )

    }

}
