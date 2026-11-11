package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import com.melanoxy.noteelus.notee.NoteeColor
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.ui.screens.composition.tint
import noteelus.composeapp.generated.resources.composition_graph_color_blue
import noteelus.composeapp.generated.resources.composition_graph_color_green
import noteelus.composeapp.generated.resources.composition_graph_color_red
import noteelus.composeapp.generated.resources.composition_table_colour
import noteelus.composeapp.generated.resources.composition_table_colour_none
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlignCenter
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlignLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlignRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ColumnInsertLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ColumnInsertRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.RowInsertBottom
import com.melanoxy.noteelus.ui.icons.actionbariconpack.RowInsertTop
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_table_add_row
import noteelus.composeapp.generated.resources.composition_table_align_center
import noteelus.composeapp.generated.resources.composition_table_align_left
import noteelus.composeapp.generated.resources.composition_table_align_right
import noteelus.composeapp.generated.resources.composition_table_column_align
import noteelus.composeapp.generated.resources.composition_table_column_delete
import noteelus.composeapp.generated.resources.composition_table_column_insert_left
import noteelus.composeapp.generated.resources.composition_table_column_insert_right
import noteelus.composeapp.generated.resources.composition_table_column_move_left
import noteelus.composeapp.generated.resources.composition_table_column_move_right
import noteelus.composeapp.generated.resources.composition_table_column
import noteelus.composeapp.generated.resources.composition_table_row
import noteelus.composeapp.generated.resources.composition_table_row_delete
import noteelus.composeapp.generated.resources.composition_table_row_duplicate
import noteelus.composeapp.generated.resources.composition_table_row_insert_above
import noteelus.composeapp.generated.resources.composition_table_row_insert_below
import noteelus.composeapp.generated.resources.composition_table_row_move_down
import noteelus.composeapp.generated.resources.composition_table_row_move_up
import org.jetbrains.compose.resources.stringResource

// The menu entries of a cell of the body: « Ligne » and « Colonne », each with what it can do. A
// cell belongs to both alike, so neither is laid flat with the other tucked in a corner. The
// colours are the backgrounds of the row's cells and of the column's, its header first
@Composable
internal fun tableRowMenuEntries(
    row: Int,
    rowCount: Int,
    column: Int,
    columnCount: Int,
    rowColours: List<NoteeColor?>,
    columnColours: List<NoteeColor?>,
    onAction: (NoteeTableAction) -> Unit,
): List<NoteeMenuEntry> = listOf(
    NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.composition_table_row),
        icon = ActionbarIconPack.RowInsertBottom,
        entries = tableRowEntries(row, rowCount, rowColours, onAction),
    ),
    NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.composition_table_column),
        icon = ActionbarIconPack.ColumnInsertRight,
        entries = tableHeaderMenuEntries(column, columnCount, columnColours, onAction),
    ),
)

// « Couleur »: the colours of the text as dots, the one every cell has ringed, then « Aucune »,
// which only acts when a cell has one
@Composable
internal fun tableColourEntry(colours: List<NoteeColor?>, onColour: (NoteeColor?) -> Unit): NoteeMenuEntry {
    val shared = colours.distinct().singleOrNull()
    return NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.composition_table_colour),
        icon = ToolbarIconPack.ColorSwatch,
        entries = listOf(
            NoteeMenuEntry.Swatches(
                swatches = NoteeColor.entries.map { it.tint() to stringResource(colourNameOf(it)) },
                selectedIndex = shared?.let { NoteeColor.entries.indexOf(it) },
                onSelect = { index -> onColour(NoteeColor.entries[index]) },
            ),
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_colour_none),
                isEnabled = colours.any { it != null },
                onClick = { onColour(null) },
            ),
        ),
    )
}

private fun colourNameOf(colour: NoteeColor) = when (colour) {
    NoteeColor.Red -> Res.string.composition_graph_color_red
    NoteeColor.Green -> Res.string.composition_graph_color_green
    NoteeColor.Blue -> Res.string.composition_graph_color_blue
}

// What a row can do
@Composable
internal fun tableRowEntries(
    row: Int,
    rowCount: Int,
    rowColours: List<NoteeColor?>,
    onAction: (NoteeTableAction) -> Unit,
): List<NoteeMenuEntry> = listOf(
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_row_insert_above),
        icon = ActionbarIconPack.RowInsertTop,
        onClick = { onAction(NoteeTableAction.InsertRow(row, below = false)) },
    ),
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_row_insert_below),
        icon = ActionbarIconPack.RowInsertBottom,
        onClick = { onAction(NoteeTableAction.InsertRow(row, below = true)) },
    ),
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_row_duplicate),
        icon = ActionbarIconPack.Files,
        onClick = { onAction(NoteeTableAction.DuplicateRow(row)) },
    ),
    NoteeMenuEntry.Divider,
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_row_move_up),
        icon = ActionbarIconPack.ArrowMoveUp,
        isEnabled = row > 0,
        onClick = { onAction(NoteeTableAction.MoveRow(row, down = false)) },
    ),
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_row_move_down),
        icon = ActionbarIconPack.ArrowMoveDown,
        isEnabled = row < rowCount - 1,
        onClick = { onAction(NoteeTableAction.MoveRow(row, down = true)) },
    ),
    NoteeMenuEntry.Divider,
    tableColourEntry(rowColours) { colour -> onAction(NoteeTableAction.ColourRow(row, colour)) },
    NoteeMenuEntry.Divider,
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_row_delete),
        icon = ActionbarIconPack.Trash,
        isDestructive = true,
        onClick = { onAction(NoteeTableAction.DeleteRow(row)) },
    ),
)

// The menu entries of a column header of the table. The colours are the backgrounds of the column's
// cells, its header first
@Composable
internal fun tableHeaderMenuEntries(
    column: Int,
    columnCount: Int,
    columnColours: List<NoteeColor?>,
    onAction: (NoteeTableAction) -> Unit,
): List<NoteeMenuEntry> = listOf(
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_column_insert_left),
        icon = ActionbarIconPack.ColumnInsertLeft,
        onClick = { onAction(NoteeTableAction.InsertColumn(column, right = false)) },
    ),
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_column_insert_right),
        icon = ActionbarIconPack.ColumnInsertRight,
        onClick = { onAction(NoteeTableAction.InsertColumn(column, right = true)) },
    ),
    NoteeMenuEntry.Divider,
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_column_move_left),
        icon = ActionbarIconPack.ArrowLeft,
        isEnabled = column > 0,
        onClick = { onAction(NoteeTableAction.MoveColumn(column, right = false)) },
    ),
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_column_move_right),
        icon = ActionbarIconPack.ArrowRight,
        isEnabled = column < columnCount - 1,
        onClick = { onAction(NoteeTableAction.MoveColumn(column, right = true)) },
    ),
    NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.composition_table_column_align),
        icon = ActionbarIconPack.AlignLeft,
        entries = listOf(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_align_left),
                icon = ActionbarIconPack.AlignLeft,
                onClick = { onAction(NoteeTableAction.AlignColumn(column, NoteeTableAlignment.Left)) },
            ),
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_align_center),
                icon = ActionbarIconPack.AlignCenter,
                onClick = { onAction(NoteeTableAction.AlignColumn(column, NoteeTableAlignment.Center)) },
            ),
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_align_right),
                icon = ActionbarIconPack.AlignRight,
                onClick = { onAction(NoteeTableAction.AlignColumn(column, NoteeTableAlignment.Right)) },
            ),
        ),
    ),
    tableColourEntry(columnColours) { colour -> onAction(NoteeTableAction.ColourColumn(column, colour)) },
    NoteeMenuEntry.Divider,
    NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_table_column_delete),
        icon = ActionbarIconPack.Trash,
        isDestructive = true,
        isEnabled = columnCount > 1,
        onClick = { onAction(NoteeTableAction.DeleteColumn(column)) },
    ),
)

// The « + ligne » control under the table cells
@Composable
internal fun NoteeTableAddRow(
    isShown: Boolean,
    onClick: () -> Unit,
) {
    // It only shows while the pointer is on its table or a cell of it has the focus, and fades in
    // and out. Its place is kept, so that nothing under the table moves when it comes
    val alpha by animateFloatAsState(if (isShown) 1f else 0f)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val color = if (isHovered || isPressed) Notee.colors.accent else Notee.colors.textFaded

    Row(
        modifier = Modifier
            .padding(top = DefaultPadding)
            .graphicsLayer { this.alpha = alpha }
            .then(if (isShown) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                showRipple = false,
                enabled = isShown,
                role = Role.Button,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = ActionbarIconPack.Plus,
            contentDescription = null,
            modifier = Modifier.size(SmallIconSize),
            tint = color,
        )
        Spacer(modifier = Modifier.width(DefaultPadding))
        Text(
            text = stringResource(Res.string.composition_table_add_row),
            style = NoteeStyle().copy(
                color = color,
                fontSize = SmallTextSize,
            ),
        )
    }
}
