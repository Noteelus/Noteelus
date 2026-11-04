package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A ``` block of the note: its lines as typed, in the font of the editor, and under them the hint
// it may have
@Composable
fun NoteeCode(
    modifier: Modifier = Modifier,
    code: AnnotatedString,
    hint: StringResource? = null,
) {

    Column(modifier = modifier.fillMaxWidth()) {

        Text(
            modifier = Modifier.fillMaxWidth()
                .background(SteamyGrayColor.copy(0.3f), RoundedCornerShape(CornerShapeInSize))
                .padding(MediumPadding),
            text = code,
            style = EditorStyle().copy(
                color = RavenBlackColor,
                fontWeight = FontWeight.Normal
            )
        )

        if (hint != null) Text(
            modifier = Modifier.padding(horizontal = MediumPadding),
            text = stringResource(hint),
            style = NoteeStyle().copy(
                color = RavenBlackColor.copy(alpha = 0.6f),
                fontSize = SmallTextSize,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Normal
            )
        )

    }

}
