package com.melanoxy.noteelus.feature.pane.items.noteeList

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import com.melanoxy.noteelus.feature.pane.LocalPaneRows
import com.melanoxy.noteelus.feature.pane.PaneRows
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.core.designsystem.components.RoundedCornerCheckbox
import androidx.compose.runtime.key
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowRight
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.NoteeInlineText
import com.melanoxy.noteelus.feature.pane.NoteeShownTextController
import com.melanoxy.noteelus.feature.pane.NoteeShownTextField
import com.melanoxy.noteelus.feature.pane.PaneItemPartMenuArea
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_indent
import com.melanoxy.noteelus.core.resources.composition_menu_outdent
import org.jetbrains.compose.resources.stringResource
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle

// The lines of a list, each with its bullet, its number or its box. A box ticked here is
// written into the note by the view model
@Composable
fun NoteeList(
    modifier: Modifier = Modifier,
    uiState: NoteeListUiState,
) {

    // In the pane, each item has a handle of its own, where its block's frame shows them
    val rows = LocalPaneRows.current
    val levelWidth = with(LocalDensity.current) { BigPadding.toPx() }
    SideEffect {
        if (rows != null) {
            rows.isList = true
            rows.levels = uiState.items.map { it.level }
            rows.levelWidth = levelWidth
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DefaultPadding)
    ) {

        uiState.items.forEachIndexed { index, item ->
            // Each item keeps its field and its focus while the items around it come and go
            key(index) {
                NoteeListItemMenu(item, index) { NoteeListItemRow(item, rows, index) }
            }
        }

    }

}

// One item: its bullet, its number or its box, then its text. Where it is is told to the rows of
// its block, from the start of its mark
@Composable
private fun NoteeListItemRow(item: NoteeListItemUiState, rows: PaneRows?, index: Int) {
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val controller = if (item.editing != null) remember { NoteeShownTextController() } else null
    val paneSelection = LocalPaneSelection.current
    if (rows != null) DisposableEffect(rows, index) { onDispose { rows.forgetItem(index, placed[0]) } }
    Row(
        modifier = Modifier.padding(start = BigPadding * item.level)
            .then(
                if (rows == null) Modifier
                else Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val baseline = placeable[FirstBaseline].takeIf { it != AlignmentLine.Unspecified }?.toFloat()
                        rows.setItemBaseline(index, baseline)
                        layout(placeable.width, placeable.height) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .onGloballyPositioned { placed[0] = it; rows.placeItem(index, it) }
            ),
        verticalAlignment = Alignment.Top // the bullet sits on the first line of a wrapped item
    ) {

        val isChecked = item.isChecked
        if (isChecked != null) {
            // At least one line high, so that the box is centred on the first line; never less than the box, which it would squash
            Box(
                modifier = Modifier.heightIn(min = with(LocalDensity.current) { NoteeStyle().lineHeight.toDp() }),
                contentAlignment = Alignment.Center,
            ) {
                RoundedCornerCheckbox(
                    isChecked = isChecked,
                    onValueChange = item.onCheckedChange,
                    size = 18f
                )
            }
        } else {
            Text(
                modifier = Modifier
                    .widthIn(min = BigPadding)
                    .then(
                        if (controller == null) Modifier else Modifier.pointerInput(controller, paneSelection) {
                            detectTapGestures {
                                if (!controller.isEditing) {
                                    paneSelection?.clear()
                                    controller.startEditingAt()
                                }
                            }
                        }
                    ),
                text = item.number ?: if (item.level == 0) "•" else "◦",
                style = NoteeStyle().copy(
                    fontWeight = FontWeight.Normal
                )
            )
        }

        val textModifier = Modifier.padding(start = MediumPadding)
        val textStyle = NoteeStyle().copy(fontWeight = FontWeight.Normal)
        val editing = item.editing
        if (editing != null) NoteeShownTextField(
            modifier = textModifier, text = item.text, style = textStyle, editing = editing, menuKey = item.menuKey,
            controller = controller,
        ) else NoteeInlineText(modifier = textModifier, text = item.text, style = textStyle)

    }
}


// An item that can be typed in has a menu of its own: Indenter and Désindenter, what Tab and
// Shift+Tab do on a keyboard, above its list's entries
@Composable
private fun NoteeListItemMenu(item: NoteeListItemUiState, index: Int, content: @Composable () -> Unit) {
    val onIndent = item.onIndent
    if (onIndent == null) {
        content()
        return
    }
    PaneItemPartMenuArea(
        key = item.menuKey,
        entries = listOf(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_menu_indent),
                icon = ActionbarIconPack.ArrowRight,
                isEnabled = index > 0,
                onClick = { onIndent(true) },
            ),
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_menu_outdent),
                icon = ActionbarIconPack.ArrowLeft,
                isEnabled = item.level > 0,
                onClick = { onIndent(false) },
            ),
        ),
        content = content,
    )
}
