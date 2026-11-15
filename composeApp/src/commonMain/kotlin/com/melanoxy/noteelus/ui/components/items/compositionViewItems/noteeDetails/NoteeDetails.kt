package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDetails

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownEditing
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownTextField
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_details_close
import noteelus.composeapp.generated.resources.composition_details_open
import noteelus.composeapp.generated.resources.composition_details_title
import org.jetbrains.compose.resources.stringResource

// How deep a section is in other sections: a section inside another is drawn a little quieter
private val LocalDetailsDepth = compositionLocalOf { 0 }

// A :::details section: a row with its title and an arrow, which a tap opens or closes, then what it
// holds while it is open. A section with no title is called Détails.
//
// Open or closed it is one container, in the call-outs' and code blocks' family: a rounded outline
// around the header bar and what it holds, so that the eye sees where the section ends. Closed, the
// outline is the header's own, so nothing moves when it opens; open, the header's lower corners are
// square against the body, whose words start under the title's
@Composable
fun NoteeDetails(
    modifier: Modifier = Modifier,
    title: AnnotatedString?,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    // What typing in its title writes, null when it is read-only
    titleEditing: NoteeShownEditing? = null,
    menuKey: String? = null,
    onEmptyBodyClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {

    val depth = LocalDetailsDepth.current
    val shape = RoundedCornerShape(CornerShapeInSize)
    val outline = Notee.colors.borderSoft.let { if (depth == 0) it else it.copy(alpha = it.alpha * 0.6f) }
    val headerFill = if (depth == 0) Notee.colors.insetBg else Notee.colors.insetBgSoft

    // Only the header is cut to the shape: what the body holds may draw past it, as the pane's
    // « + » under a section's last block does
    val headerShape = if (isOpen) RoundedCornerShape(topStart = CornerShapeInSize, topEnd = CornerShapeInSize) else shape

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(DetailsOutline, outline, shape)
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(headerShape)
                .background(headerFill)
                .clickable(
                    onClickLabel = stringResource(if (isOpen) Res.string.composition_details_close else Res.string.composition_details_open),
                    role = Role.Button
                ) { onOpenChange(!isOpen) }
                .padding(MediumPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {

            // It points down while the section is open
            Icon(
                modifier = Modifier.size(SmallIconSize).rotate(if (isOpen) 90f else 0f),
                imageVector = NoteeIconPack.CaretRight,
                contentDescription = null,
                tint = Notee.colors.text
            )

            Spacer(modifier = Modifier.width(MediumPadding))

            // A section with no title is called Détails, where a typed title goes. A tap on the title
            // types in it, and one on the arrow or the rest of the row opens or closes the section
            val placeholder = AnnotatedString(stringResource(Res.string.composition_details_title))
            val style = NoteeStyle().copy(color = Notee.colors.text)
            if (titleEditing != null) Box(modifier = Modifier.weight(1f)) {
                NoteeShownTextField(
                    // Its presses are its own: the row neither ripples nor opens under them
                    modifier = Modifier.width(IntrinsicSize.Max).pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent().changes.forEach { if (it.pressed != it.previousPressed) it.consume() }
                        }
                    },
                    text = title ?: AnnotatedString(""), style = style, editing = titleEditing, menuKey = menuKey, placeholder = placeholder,
                )
            } else NoteeInlineText(
                modifier = Modifier.weight(1f),
                text = title ?: placeholder,
                style = style
            )

        }

        if (isOpen) Column(
            modifier = Modifier
                .fillMaxWidth()
                .let {
                    if (onEmptyBodyClick != null) {
                        it.testTag(com.melanoxy.noteelus.ui.screens.composition.PANE_DETAILS_EMPTY_BODY_TAG)
                            .pointerHoverIcon(PointerIcon.Text)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onEmptyBodyClick,
                            )
                    } else {
                        it
                    }
                }
                .padding(
                    start = MediumPadding + SmallIconSize + MediumPadding,
                    end = DetailsBodyEnd,
                    top = MediumPadding,
                    bottom = DetailsBodyBottom,
                )
        ) {
            CompositionLocalProvider(LocalDetailsDepth provides depth + 1) { content() }
        }

    }

}

// The section's outline, and the room after its body's words and under them
internal val DetailsOutline = 1.dp
private val DetailsBodyEnd = 12.dp
// As much as above the body, so that it sits in the middle; the gap under the section, where the
// pane shows its « + », starts under the outline
internal val DetailsBodyBottom = 8.dp
