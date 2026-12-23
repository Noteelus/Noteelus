package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeFrame

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A ::: container of a newer version of Notee: what it holds, shown as usual, in a thin frame
// captioned with its name, and the hint it may have
@Composable
fun NoteeFrame(
    modifier: Modifier = Modifier,
    name: String,
    hint: StringResource? = null,
    hintArgs: List<String> = emptyList(),
    content: @Composable () -> Unit,
) {

    Column(
        modifier = modifier.fillMaxWidth()
            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
            .padding(MediumPadding)
    ) {

        Text(
            text = name,
            style = EditorStyle().copy(
                color = Notee.colors.textFaded,
                fontSize = SmallTextSize,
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

        Column(modifier = Modifier.padding(top = MediumPadding)) {
            content()
        }

    }

}
