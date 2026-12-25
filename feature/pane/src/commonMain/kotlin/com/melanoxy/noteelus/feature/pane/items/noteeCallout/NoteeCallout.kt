package com.melanoxy.noteelus.feature.pane.items.noteeCallout

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NoteeCalloutType
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.NoteeInlineText
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownTextController
import com.melanoxy.noteelus.feature.pane.NoteeShownTextField
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import com.melanoxy.noteelus.core.designsystem.theme.RoyalPurpleColor
import com.melanoxy.noteelus.core.designsystem.theme.SteelBlueColor
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_callout_caution
import com.melanoxy.noteelus.core.resources.composition_callout_important
import com.melanoxy.noteelus.core.resources.composition_callout_note
import com.melanoxy.noteelus.core.resources.composition_callout_tip
import com.melanoxy.noteelus.core.resources.composition_callout_warning
import org.jetbrains.compose.resources.stringResource

// A quote whose first line is [!tip], drawn as a quote with a bar of the colour of its type, and its
// title above its text: the name of its type when its first line gives none
@Composable
fun NoteeCallout(
    modifier: Modifier = Modifier,
    type: NoteeCalloutType,
    title: AnnotatedString?,
    text: AnnotatedString,
    // What typing in its title and in its text writes, null when they are read-only
    titleEditing: NoteeShownEditing? = null,
    textEditing: NoteeShownEditing? = null,
    menuKey: String? = null,
) {

    val titleController = if (titleEditing != null) remember { NoteeShownTextController() } else null
    val bodyController = if (textEditing != null) remember { NoteeShownTextController() } else null
    val paneSelection = LocalPaneSelection.current
    val barTarget = bodyController ?: titleController

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
            .height(IntrinsicSize.Min)
    ) {

        Row(
            modifier = Modifier
                .fillMaxHeight()
                .then(
                    if (barTarget == null) Modifier else Modifier.pointerInput(titleController, bodyController, paneSelection) {
                        detectTapGestures {
                            if (titleController?.isEditing != true && bodyController?.isEditing != true) {
                                paneSelection?.clear()
                                barTarget.startEditingAt()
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
                color = type.color()
            )

            Spacer(
                modifier = Modifier.width(MediumPadding)
            )
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {

            // A callout with no title shows the name of its type, where a typed title goes
            val typeName = AnnotatedString(stringResource(type.nameResource()))
            val titleStyle = NoteeStyle().copy(color = type.color(), textAlign = TextAlign.Start, fontWeight = FontWeight.Bold)
            if (titleEditing != null) NoteeShownTextField(
                text = title ?: AnnotatedString(""), style = titleStyle, editing = titleEditing, menuKey = menuKey, placeholder = typeName,
                controller = titleController,
            ) else NoteeInlineText(text = title ?: typeName, style = titleStyle)

            val textStyle = NoteeStyle().copy(color = Notee.colors.text, textAlign = TextAlign.Start, fontWeight = FontWeight.Normal)
            if (textEditing != null) NoteeShownTextField(
                text = text, style = textStyle, editing = textEditing, menuKey = menuKey, showsNothingWhenEmpty = false,
                controller = bodyController,
            ) else if (text.isNotEmpty()) NoteeInlineText(text = text, style = textStyle)

        }
    }

}

private fun NoteeCalloutType.color(): Color = when (this) {
    NoteeCalloutType.Note -> SteelBlueColor
    NoteeCalloutType.Tip -> ForestGreenColor
    NoteeCalloutType.Important -> RoyalPurpleColor
    NoteeCalloutType.Warning -> AmberGoldColor
    NoteeCalloutType.Caution -> PhoenixRedColor
}

internal fun NoteeCalloutType.nameResource() = when (this) {
    NoteeCalloutType.Note -> Res.string.composition_callout_note
    NoteeCalloutType.Tip -> Res.string.composition_callout_tip
    NoteeCalloutType.Important -> Res.string.composition_callout_important
    NoteeCalloutType.Warning -> Res.string.composition_callout_warning
    NoteeCalloutType.Caution -> Res.string.composition_callout_caution
}
