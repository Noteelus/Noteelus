package com.melanoxy.noteelus.feature.pane.items.noteeQuote

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.NoteeInlineText
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownTextController
import com.melanoxy.noteelus.feature.pane.NoteeShownTextField
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.LocalPaneLineSpacing
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumTitleTextSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle

@Composable
fun NoteeQuote(
    modifier: Modifier = Modifier,
    quote: AnnotatedString,
    // What typing in it writes, null when it is read-only
    editing: NoteeShownEditing? = null,
    menuKey: String? = null,
) {

    val controller = if (editing != null) remember { NoteeShownTextController() } else null
    val paneSelection = LocalPaneSelection.current
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().background(
            Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize)
        )
    ) {

        Row(
            modifier = modifier.height(IntrinsicSize.Min)
        ) {

            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (controller == null) Modifier else Modifier.pointerInput(controller, paneSelection) {
                            detectTapGestures {
                                if (!controller.isEditing) {
                                    paneSelection?.clear()
                                    controller.startEditingAt()
                                }
                            }
                        }
                    )
            ) {
                VerticalDivider(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(1.dp)),
                    thickness = 8.dp,
                    color = Notee.colors.accent
                )

                Spacer(
                    modifier = Modifier.width(MediumPadding)
                )
            }

            val textModifier = Modifier
                .wrapContentHeight()
                .weight(1f)
            val style = NoteeStyle().copy(
                color = Notee.colors.text,
                fontSize = MediumTitleTextSize,
                textAlign = TextAlign.Start,
                lineHeight = MediumTitleTextSize * 1.2 * LocalPaneLineSpacing.current,
                fontWeight = FontWeight.SemiBold,
                fontStyle = FontStyle.Italic
            )
            if (editing != null) NoteeShownTextField(modifier = textModifier, text = quote, style = style, editing = editing, menuKey = menuKey, controller = controller)
            else NoteeInlineText(modifier = textModifier, text = quote, style = style)

        }
    }

}