package com.melanoxy.noteelus.ui.components.items

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.notee.NoteeEditorTableAction
import com.melanoxy.noteelus.notee.NoteeEditorTableTarget
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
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
import com.melanoxy.noteelus.ui.icons.actionbariconpack.RowInsertBottom
import com.melanoxy.noteelus.ui.icons.actionbariconpack.RowInsertTop
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_table_align_center
import noteelus.composeapp.generated.resources.composition_table_align_left
import noteelus.composeapp.generated.resources.composition_table_align_right
import noteelus.composeapp.generated.resources.composition_table_column
import noteelus.composeapp.generated.resources.composition_table_column_align
import noteelus.composeapp.generated.resources.composition_table_column_delete
import noteelus.composeapp.generated.resources.composition_table_column_insert_left
import noteelus.composeapp.generated.resources.composition_table_column_insert_right
import noteelus.composeapp.generated.resources.composition_table_column_move_left
import noteelus.composeapp.generated.resources.composition_table_column_move_right
import noteelus.composeapp.generated.resources.composition_table_row
import noteelus.composeapp.generated.resources.composition_table_row_delete
import noteelus.composeapp.generated.resources.composition_table_row_insert_above
import noteelus.composeapp.generated.resources.composition_table_row_insert_below
import noteelus.composeapp.generated.resources.composition_table_row_move_down
import noteelus.composeapp.generated.resources.composition_table_row_move_up
import noteelus.composeapp.generated.resources.editor_table_delete
import org.jetbrains.compose.resources.stringResource

// Provides table menu entries to desktop's right-click menu when right-clicking a table line in the editor
internal val LocalEditorTextMenus = staticCompositionLocalOf<(() -> List<NoteeMenuEntry>)?> { null }

@Immutable
internal data class EditorTableMenuLabels(
    val row: String,
    val rowInsertAbove: String,
    val rowInsertBelow: String,
    val rowMoveUp: String,
    val rowMoveDown: String,
    val rowDelete: String,
    val column: String,
    val columnInsertLeft: String,
    val columnInsertRight: String,
    val columnMoveLeft: String,
    val columnMoveRight: String,
    val columnAlign: String,
    val alignLeft: String,
    val alignCenter: String,
    val alignRight: String,
    val columnDelete: String,
    val tableDelete: String,
)

@Composable
internal fun rememberEditorTableMenuLabels(): EditorTableMenuLabels {
    val row = stringResource(Res.string.composition_table_row)
    val rowInsertAbove = stringResource(Res.string.composition_table_row_insert_above)
    val rowInsertBelow = stringResource(Res.string.composition_table_row_insert_below)
    val rowMoveUp = stringResource(Res.string.composition_table_row_move_up)
    val rowMoveDown = stringResource(Res.string.composition_table_row_move_down)
    val rowDelete = stringResource(Res.string.composition_table_row_delete)
    val column = stringResource(Res.string.composition_table_column)
    val columnInsertLeft = stringResource(Res.string.composition_table_column_insert_left)
    val columnInsertRight = stringResource(Res.string.composition_table_column_insert_right)
    val columnMoveLeft = stringResource(Res.string.composition_table_column_move_left)
    val columnMoveRight = stringResource(Res.string.composition_table_column_move_right)
    val columnAlign = stringResource(Res.string.composition_table_column_align)
    val alignLeft = stringResource(Res.string.composition_table_align_left)
    val alignCenter = stringResource(Res.string.composition_table_align_center)
    val alignRight = stringResource(Res.string.composition_table_align_right)
    val columnDelete = stringResource(Res.string.composition_table_column_delete)
    val tableDelete = stringResource(Res.string.editor_table_delete)
    return remember(
        row, rowInsertAbove, rowInsertBelow, rowMoveUp, rowMoveDown, rowDelete,
        column, columnInsertLeft, columnInsertRight, columnMoveLeft, columnMoveRight,
        columnAlign, alignLeft, alignCenter, alignRight, columnDelete, tableDelete,
    ) {
        EditorTableMenuLabels(
            row = row,
            rowInsertAbove = rowInsertAbove,
            rowInsertBelow = rowInsertBelow,
            rowMoveUp = rowMoveUp,
            rowMoveDown = rowMoveDown,
            rowDelete = rowDelete,
            column = column,
            columnInsertLeft = columnInsertLeft,
            columnInsertRight = columnInsertRight,
            columnMoveLeft = columnMoveLeft,
            columnMoveRight = columnMoveRight,
            columnAlign = columnAlign,
            alignLeft = alignLeft,
            alignCenter = alignCenter,
            alignRight = alignRight,
            columnDelete = columnDelete,
            tableDelete = tableDelete,
        )
    }
}

// Skippable host so typing in the editor does not re-read all menu string resources on each key.
@Composable
internal fun EditorTableMenuLabelsHost(tableHelp: EditorTableHelp) {
    tableHelp.updateMenuLabels(rememberEditorTableMenuLabels())
}

// Builds the editor's table menu matching the rendered pane's Row and Column submenus plus table deletion
internal fun editorTableMenuEntries(
    target: NoteeEditorTableTarget,
    labels: EditorTableMenuLabels,
    onAction: (NoteeEditorTableAction) -> Unit,
): List<NoteeMenuEntry> {
    val insertAbove = NoteeEditorTableAction.InsertRow(below = false)
    val insertBelow = NoteeEditorTableAction.InsertRow(below = true)
    val moveUp = NoteeEditorTableAction.MoveRow(down = false)
    val moveDown = NoteeEditorTableAction.MoveRow(down = true)
    val deleteRow = NoteeEditorTableAction.DeleteRow

    val rowEntries = listOf(
        NoteeMenuEntry.Action(
            label = labels.rowInsertAbove,
            icon = ActionbarIconPack.RowInsertTop,
            isEnabled = target.allows(insertAbove),
            onClick = { onAction(insertAbove) },
        ),
        NoteeMenuEntry.Action(
            label = labels.rowInsertBelow,
            icon = ActionbarIconPack.RowInsertBottom,
            isEnabled = target.allows(insertBelow),
            onClick = { onAction(insertBelow) },
        ),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            label = labels.rowMoveUp,
            icon = ActionbarIconPack.ArrowMoveUp,
            isEnabled = target.allows(moveUp),
            onClick = { onAction(moveUp) },
        ),
        NoteeMenuEntry.Action(
            label = labels.rowMoveDown,
            icon = ActionbarIconPack.ArrowMoveDown,
            isEnabled = target.allows(moveDown),
            onClick = { onAction(moveDown) },
        ),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            label = labels.rowDelete,
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            isEnabled = target.allows(deleteRow),
            onClick = { onAction(deleteRow) },
        ),
    )

    val insertLeft = NoteeEditorTableAction.InsertColumn(right = false)
    val insertRight = NoteeEditorTableAction.InsertColumn(right = true)
    val moveLeft = NoteeEditorTableAction.MoveColumn(right = false)
    val moveRight = NoteeEditorTableAction.MoveColumn(right = true)
    val deleteColumn = NoteeEditorTableAction.DeleteColumn

    val columnEntries = listOf(
        NoteeMenuEntry.Action(
            label = labels.columnInsertLeft,
            icon = ActionbarIconPack.ColumnInsertLeft,
            isEnabled = target.allows(insertLeft),
            onClick = { onAction(insertLeft) },
        ),
        NoteeMenuEntry.Action(
            label = labels.columnInsertRight,
            icon = ActionbarIconPack.ColumnInsertRight,
            isEnabled = target.allows(insertRight),
            onClick = { onAction(insertRight) },
        ),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            label = labels.columnMoveLeft,
            icon = ActionbarIconPack.ArrowLeft,
            isEnabled = target.allows(moveLeft),
            onClick = { onAction(moveLeft) },
        ),
        NoteeMenuEntry.Action(
            label = labels.columnMoveRight,
            icon = ActionbarIconPack.ArrowRight,
            isEnabled = target.allows(moveRight),
            onClick = { onAction(moveRight) },
        ),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.SubMenu(
            label = labels.columnAlign,
            icon = ActionbarIconPack.AlignLeft,
            entries = listOf(
                NoteeMenuEntry.Action(
                    label = labels.alignLeft,
                    icon = ActionbarIconPack.AlignLeft,
                    onClick = { onAction(NoteeEditorTableAction.AlignColumn(NoteeTableAlignment.Left)) },
                ),
                NoteeMenuEntry.Action(
                    label = labels.alignCenter,
                    icon = ActionbarIconPack.AlignCenter,
                    onClick = { onAction(NoteeEditorTableAction.AlignColumn(NoteeTableAlignment.Center)) },
                ),
                NoteeMenuEntry.Action(
                    label = labels.alignRight,
                    icon = ActionbarIconPack.AlignRight,
                    onClick = { onAction(NoteeEditorTableAction.AlignColumn(NoteeTableAlignment.Right)) },
                ),
            ),
        ),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            label = labels.columnDelete,
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            isEnabled = target.allows(deleteColumn),
            onClick = { onAction(deleteColumn) },
        ),
    )

    return listOf(
        NoteeMenuEntry.SubMenu(
            label = labels.row,
            icon = ActionbarIconPack.RowInsertBottom,
            entries = rowEntries,
        ),
        NoteeMenuEntry.SubMenu(
            label = labels.column,
            icon = ActionbarIconPack.ColumnInsertRight,
            entries = columnEntries,
        ),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            label = labels.tableDelete,
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            onClick = { onAction(NoteeEditorTableAction.DeleteTable) },
        ),
    )
}

@Composable
internal fun EditorTableTouchMenuOverlay(
    help: EditorTableHelp,
    linePadding: Dp,
) {
    var lastMenu by remember { mutableStateOf<EditorTableTouchMenu?>(null) }
    val current = help.touchMenu
    if (current != null) lastMenu = current
    val shown = current ?: lastMenu ?: return
    val linePaddingPx = with(LocalDensity.current) { linePadding.toPx() }
    NoteeMenu(
        expanded = current != null,
        onDismissRequest = { help.touchMenu = null },
        entries = help.touchMenuEntries(shown),
        at = Offset(linePaddingPx + shown.at.x, shown.at.y),
        isFocusable = false,
    )
}
