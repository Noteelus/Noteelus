package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDetails

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.melanoxy.noteelus.ui.theme.BigPadding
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

// A :::details section: a row with its title and an arrow, which a tap opens or closes, then what it
// holds while it is open. A section with no title is called Détails
@Composable
fun NoteeDetails(
    modifier: Modifier = Modifier,
    title: AnnotatedString?,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    // What typing in its title writes, null when it is read-only
    titleEditing: NoteeShownEditing? = null,
    menuKey: String? = null,
    content: @Composable () -> Unit,
) {

    Column(modifier = modifier.fillMaxWidth()) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(Notee.colors.insetBg)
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
            modifier = Modifier.fillMaxWidth().padding(start = BigPadding, top = MediumPadding)
        ) {
            content()
        }

    }

}
