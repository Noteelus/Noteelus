package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.ui.screens.composition.tint
import com.melanoxy.noteelus.core.resources.composition_graph_color_blue
import com.melanoxy.noteelus.core.resources.composition_graph_color_green
import com.melanoxy.noteelus.core.resources.composition_graph_color_red
import com.melanoxy.noteelus.core.resources.composition_table_colour
import com.melanoxy.noteelus.core.resources.composition_table_colour_none
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignCenter
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ColumnInsertLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ColumnInsertRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RowInsertBottom
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RowInsertTop
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_table_align_center
import com.melanoxy.noteelus.core.resources.composition_table_align_left
import com.melanoxy.noteelus.core.resources.composition_table_align_right
import com.melanoxy.noteelus.core.resources.composition_table_column_align
import com.melanoxy.noteelus.core.resources.composition_table_column_delete
import com.melanoxy.noteelus.core.resources.composition_table_column_insert_left
import com.melanoxy.noteelus.core.resources.composition_table_column_insert_right
import com.melanoxy.noteelus.core.resources.composition_table_column_move_left
import com.melanoxy.noteelus.core.resources.composition_table_column_move_right
import com.melanoxy.noteelus.core.resources.composition_table_column
import com.melanoxy.noteelus.core.resources.composition_table_row
import com.melanoxy.noteelus.core.resources.composition_table_row_delete
import com.melanoxy.noteelus.core.resources.composition_table_row_duplicate
import com.melanoxy.noteelus.core.resources.composition_table_row_insert_above
import com.melanoxy.noteelus.core.resources.composition_table_row_insert_below
import com.melanoxy.noteelus.core.resources.composition_table_row_move_down
import com.melanoxy.noteelus.core.resources.composition_table_row_move_up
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
                selectedCustomHex = (shared as? NoteeColor.Custom)?.hex,
                onSelectCustomHex = { hex -> onColour(NoteeColor.Custom(hex)) },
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
    is NoteeColor.Custom -> Res.string.composition_graph_color_red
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
    // How the column looks, in a group of its own as a row's « Couleur »
    NoteeMenuEntry.Divider,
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
