package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor

// A ``` block of the note: its lines as typed, in the font of the editor
@Composable
fun NoteeCode(
    modifier: Modifier = Modifier,
    code: AnnotatedString,
) {

    Text(
        modifier = modifier.fillMaxWidth()
            .background(SteamyGrayColor.copy(0.3f), RoundedCornerShape(CornerShapeInSize))
            .padding(MediumPadding),
        text = code,
        style = EditorStyle().copy(
            color = RavenBlackColor,
            fontWeight = FontWeight.Normal
        )
    )

}
