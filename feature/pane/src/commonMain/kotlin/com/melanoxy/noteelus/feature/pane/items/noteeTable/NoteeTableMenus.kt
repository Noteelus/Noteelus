package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.feature.pane.tint
import com.melanoxy.noteelus.core.resources.composition_graph_color_blue
import com.melanoxy.noteelus.core.resources.composition_graph_color_green
import com.melanoxy.noteelus.core.resources.composition_graph_color_red
import com.melanoxy.noteelus.core.resources.composition_table_colour
import com.melanoxy.noteelus.core.resources.composition_table_colour_none
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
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
import com.melanoxy.noteelus.core.resources.composition_table_column_apply_width_all
import com.melanoxy.noteelus.core.resources.composition_table_column_auto_width
import com.melanoxy.noteelus.core.resources.composition_table_column_auto_width_all
import com.melanoxy.noteelus.core.resources.composition_table_column_delete
import com.melanoxy.noteelus.core.resources.composition_table_column_insert_left
import com.melanoxy.noteelus.core.resources.composition_table_column_insert_right
import com.melanoxy.noteelus.core.resources.composition_table_column_move_left
import com.melanoxy.noteelus.core.resources.composition_table_column_move_right
import com.melanoxy.noteelus.core.resources.composition_table_column
import com.melanoxy.noteelus.core.resources.composition_table_row
import com.melanoxy.noteelus.core.resources.composition_table_row_apply_height_all
import com.melanoxy.noteelus.core.resources.composition_table_row_auto_height
import com.melanoxy.noteelus.core.resources.composition_table_row_auto_height_all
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
    rowHeightDp: Int? = null,
    customRowHeightCount: Int = if (rowHeightDp != null) 1 else 0,
    allRowsSameHeight: Boolean = false,
    columnWidthDp: Int? = null,
    customColumnWidthCount: Int = if (columnWidthDp != null) 1 else 0,
    allColumnsSameWidth: Boolean = false,
): List<NoteeMenuEntry> = listOf(
    NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.composition_table_row),
        icon = ActionbarIconPack.RowInsertBottom,
        entries = tableRowEntries(row, rowCount, rowColours, onAction, rowHeightDp, customRowHeightCount, allRowsSameHeight),
    ),
    NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.composition_table_column),
        icon = ActionbarIconPack.ColumnInsertRight,
        entries = tableHeaderMenuEntries(column, columnCount, columnColours, onAction, columnWidthDp, customColumnWidthCount, allColumnsSameWidth),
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
    rowHeightDp: Int? = null,
    customRowHeightCount: Int = if (rowHeightDp != null) 1 else 0,
    allRowsSameHeight: Boolean = false,
): List<NoteeMenuEntry> = buildList {
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_row_insert_above),
            icon = ActionbarIconPack.RowInsertTop,
            onClick = { onAction(NoteeTableAction.InsertRow(row, below = false)) },
        ),
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_row_insert_below),
            icon = ActionbarIconPack.RowInsertBottom,
            onClick = { onAction(NoteeTableAction.InsertRow(row, below = true)) },
        ),
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_row_duplicate),
            icon = ActionbarIconPack.Files,
            onClick = { onAction(NoteeTableAction.DuplicateRow(row)) },
        ),
    )
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_row_move_up),
            icon = ActionbarIconPack.ArrowMoveUp,
            isEnabled = row > 0,
            onClick = { onAction(NoteeTableAction.MoveRow(row, down = false)) },
        ),
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_row_move_down),
            icon = ActionbarIconPack.ArrowMoveDown,
            isEnabled = row < rowCount - 1,
            onClick = { onAction(NoteeTableAction.MoveRow(row, down = true)) },
        ),
    )
    add(NoteeMenuEntry.Divider)
    add(tableColourEntry(rowColours) { colour -> onAction(NoteeTableAction.ColourRow(row, colour)) })
    if (rowHeightDp != null && rowCount > 1 && !allRowsSameHeight) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_row_apply_height_all),
                onClick = { onAction(NoteeTableAction.ResizeAllRows(rowHeightDp)) },
            ),
        )
    }
    if (rowHeightDp != null) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_row_auto_height),
                onClick = { onAction(NoteeTableAction.ResizeRow(row, null)) },
            ),
        )
    }
    if (rowCount > 1 && (customRowHeightCount > 1 || (rowHeightDp == null && customRowHeightCount > 0))) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_row_auto_height_all),
                onClick = { onAction(NoteeTableAction.ResizeAllRows(null)) },
            ),
        )
    }
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_row_delete),
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            onClick = { onAction(NoteeTableAction.DeleteRow(row)) },
        ),
    )
}

// The menu entries of a column header of the table. The colours are the backgrounds of the column's
// cells, its header first
@Composable
internal fun tableHeaderMenuEntries(
    column: Int,
    columnCount: Int,
    columnColours: List<NoteeColor?>,
    onAction: (NoteeTableAction) -> Unit,
    columnWidthDp: Int? = null,
    customColumnWidthCount: Int = if (columnWidthDp != null) 1 else 0,
    allColumnsSameWidth: Boolean = false,
): List<NoteeMenuEntry> = buildList {
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_column_insert_left),
            icon = ActionbarIconPack.ColumnInsertLeft,
            onClick = { onAction(NoteeTableAction.InsertColumn(column, right = false)) },
        ),
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_column_insert_right),
            icon = ActionbarIconPack.ColumnInsertRight,
            onClick = { onAction(NoteeTableAction.InsertColumn(column, right = true)) },
        ),
    )
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_column_move_left),
            icon = ActionbarIconPack.ArrowLeft,
            isEnabled = column > 0,
            onClick = { onAction(NoteeTableAction.MoveColumn(column, right = false)) },
        ),
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_column_move_right),
            icon = ActionbarIconPack.ArrowRight,
            isEnabled = column < columnCount - 1,
            onClick = { onAction(NoteeTableAction.MoveColumn(column, right = true)) },
        ),
    )
    // How the column looks, in a group of its own as a row's « Couleur »
    add(NoteeMenuEntry.Divider)
    add(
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
    )
    add(tableColourEntry(columnColours) { colour -> onAction(NoteeTableAction.ColourColumn(column, colour)) })
    if (columnWidthDp != null && columnCount > 1 && !allColumnsSameWidth) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_column_apply_width_all),
                onClick = { onAction(NoteeTableAction.ResizeAllColumns(columnWidthDp)) },
            ),
        )
    }
    if (columnWidthDp != null) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_column_auto_width),
                onClick = { onAction(NoteeTableAction.ResizeColumn(column, null)) },
            ),
        )
    }
    if (columnCount > 1 && (customColumnWidthCount > 1 || (columnWidthDp == null && customColumnWidthCount > 0))) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_table_column_auto_width_all),
                onClick = { onAction(NoteeTableAction.ResizeAllColumns(null)) },
            ),
        )
    }
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_column_delete),
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            isEnabled = columnCount > 1,
            onClick = { onAction(NoteeTableAction.DeleteColumn(column)) },
        ),
    )
}
