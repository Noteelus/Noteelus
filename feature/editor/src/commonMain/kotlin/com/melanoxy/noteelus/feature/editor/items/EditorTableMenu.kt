package com.melanoxy.noteelus.feature.editor.items

import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeEditorTableAction
import com.melanoxy.noteelus.core.notee.NoteeEditorTableTarget
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.feature.pane.tint
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignCenter
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ColumnInsertLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ColumnInsertRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RowInsertBottom
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RowInsertTop
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_graph_color_blue
import com.melanoxy.noteelus.core.resources.composition_graph_color_green
import com.melanoxy.noteelus.core.resources.composition_graph_color_red
import com.melanoxy.noteelus.core.resources.composition_table_align_center
import com.melanoxy.noteelus.core.resources.composition_table_align_left
import com.melanoxy.noteelus.core.resources.composition_table_align_right
import com.melanoxy.noteelus.core.resources.composition_table_colour
import com.melanoxy.noteelus.core.resources.composition_table_colour_none
import com.melanoxy.noteelus.core.resources.composition_table_column
import com.melanoxy.noteelus.core.resources.composition_table_column_align
import com.melanoxy.noteelus.core.resources.composition_table_column_delete
import com.melanoxy.noteelus.core.resources.composition_table_column_insert_left
import com.melanoxy.noteelus.core.resources.composition_table_column_insert_right
import com.melanoxy.noteelus.core.resources.composition_table_column_move_left
import com.melanoxy.noteelus.core.resources.composition_table_column_move_right
import com.melanoxy.noteelus.core.resources.composition_table_row
import com.melanoxy.noteelus.core.resources.composition_table_row_delete
import com.melanoxy.noteelus.core.resources.composition_table_row_insert_above
import com.melanoxy.noteelus.core.resources.composition_table_row_insert_below
import com.melanoxy.noteelus.core.resources.composition_table_row_move_down
import com.melanoxy.noteelus.core.resources.composition_table_row_move_up
import com.melanoxy.noteelus.core.resources.editor_table_delete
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
    val colour: String,
    val colourNone: String,
    val colourRed: String,
    val colourGreen: String,
    val colourBlue: String,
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
    val colour = stringResource(Res.string.composition_table_colour)
    val colourNone = stringResource(Res.string.composition_table_colour_none)
    val colourRed = stringResource(Res.string.composition_graph_color_red)
    val colourGreen = stringResource(Res.string.composition_graph_color_green)
    val colourBlue = stringResource(Res.string.composition_graph_color_blue)
    return remember(
        row, rowInsertAbove, rowInsertBelow, rowMoveUp, rowMoveDown, rowDelete,
        column, columnInsertLeft, columnInsertRight, columnMoveLeft, columnMoveRight,
        columnAlign, alignLeft, alignCenter, alignRight, columnDelete, tableDelete,
        colour, colourNone, colourRed, colourGreen, colourBlue,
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
            colour = colour,
            colourNone = colourNone,
            colourRed = colourRed,
            colourGreen = colourGreen,
            colourBlue = colourBlue,
        )
    }
}

// Skippable host so typing in the editor does not re-read all menu string resources on each key.
@Composable
internal fun EditorTableMenuLabelsHost(tableHelp: EditorTableHelp) {
    tableHelp.updateMenuLabels(rememberEditorTableMenuLabels())
}

private fun editorTableColourEntry(
    colours: List<NoteeColor?>,
    labels: EditorTableMenuLabels,
    onColour: (NoteeColor?) -> Unit,
): NoteeMenuEntry {
    val shared = colours.distinct().singleOrNull()
    return NoteeMenuEntry.SubMenu(
        label = labels.colour,
        icon = ToolbarIconPack.ColorSwatch,
        entries = listOf(
            NoteeMenuEntry.Swatches(
                swatches = NoteeColor.entries.map { color ->
                    val name = when (color) {
                        NoteeColor.Red -> labels.colourRed
                        NoteeColor.Green -> labels.colourGreen
                        NoteeColor.Blue -> labels.colourBlue
                        is NoteeColor.Custom -> labels.colourRed
                    }
                    color.tint() to name
                },
                selectedIndex = shared?.let { NoteeColor.entries.indexOf(it) },
                onSelect = { index -> onColour(NoteeColor.entries[index]) },
                selectedCustomHex = (shared as? NoteeColor.Custom)?.hex,
                onSelectCustomHex = { hex -> onColour(NoteeColor.Custom(hex)) },
            ),
            NoteeMenuEntry.Action(
                label = labels.colourNone,
                isEnabled = colours.any { it != null },
                onClick = { onColour(null) },
            ),
        ),
    )
}

// Builds the editor's table menu matching the rendered pane's Row and Column submenus plus colours and table deletion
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
    val canColourRow = target.allows(NoteeEditorTableAction.ColourRow(null))

    val rowEntries = buildList {
        add(
            NoteeMenuEntry.Action(
                label = labels.rowInsertAbove,
                icon = ActionbarIconPack.RowInsertTop,
                isEnabled = target.allows(insertAbove),
                onClick = { onAction(insertAbove) },
            ),
        )
        add(
            NoteeMenuEntry.Action(
                label = labels.rowInsertBelow,
                icon = ActionbarIconPack.RowInsertBottom,
                isEnabled = target.allows(insertBelow),
                onClick = { onAction(insertBelow) },
            ),
        )
        add(NoteeMenuEntry.Divider)
        add(
            NoteeMenuEntry.Action(
                label = labels.rowMoveUp,
                icon = ActionbarIconPack.ArrowMoveUp,
                isEnabled = target.allows(moveUp),
                onClick = { onAction(moveUp) },
            ),
        )
        add(
            NoteeMenuEntry.Action(
                label = labels.rowMoveDown,
                icon = ActionbarIconPack.ArrowMoveDown,
                isEnabled = target.allows(moveDown),
                onClick = { onAction(moveDown) },
            ),
        )
        if (canColourRow) {
            add(NoteeMenuEntry.Divider)
            add(
                editorTableColourEntry(target.rowColours, labels) { colour ->
                    onAction(NoteeEditorTableAction.ColourRow(colour))
                },
            )
        }
        add(NoteeMenuEntry.Divider)
        add(
            NoteeMenuEntry.Action(
                label = labels.rowDelete,
                icon = ActionbarIconPack.Trash,
                isDestructive = true,
                isEnabled = target.allows(deleteRow),
                onClick = { onAction(deleteRow) },
            ),
        )
    }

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
        editorTableColourEntry(target.columnColours, labels) { colour ->
            onAction(NoteeEditorTableAction.ColourColumn(colour))
        },
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            label = labels.columnDelete,
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            isEnabled = target.allows(deleteColumn),
            onClick = { onAction(deleteColumn) },
        ),
    )

    return buildList {
        add(
            NoteeMenuEntry.SubMenu(
                label = labels.row,
                icon = ActionbarIconPack.RowInsertBottom,
                entries = rowEntries,
            ),
        )
        add(
            NoteeMenuEntry.SubMenu(
                label = labels.column,
                icon = ActionbarIconPack.ColumnInsertRight,
                entries = columnEntries,
            ),
        )
        if (target.allows(NoteeEditorTableAction.ColourCell(null))) {
            add(
                editorTableColourEntry(listOf(target.cellColour), labels) { colour ->
                    onAction(NoteeEditorTableAction.ColourCell(colour))
                },
            )
        }
        add(NoteeMenuEntry.Divider)
        add(
            NoteeMenuEntry.Action(
                label = labels.tableDelete,
                icon = ActionbarIconPack.Trash,
                isDestructive = true,
                onClick = { onAction(NoteeEditorTableAction.DeleteTable) },
            ),
        )
    }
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

// While the table's own menu shows, from a long press on a table line, the system's text bar
// (« Tout sélectionner », « Saisie automatique ») and the caret's drop handle stay away: the field's
// own long press, at the same moment as the table's, put that bar over the menu's first entry and
// the handle beside it (the emulator's night pass of 15 November, finding 2). Android builds that
// bar from the text menu's entries, which are none while the menu shows (Android then opens no
// bar, and closes one already open as it reads them again); the other platforms show it through
// the text toolbar or the toolbar provider, both held back, a bar already up closed
internal fun Modifier.editorTableMenuKeepsTheTextBarAway(help: EditorTableHelp): Modifier =
    filterTextContextMenuComponents { help.touchMenu == null }

@Composable
internal fun EditorTableMenuKeepsTheSystemAway(help: EditorTableHelp, content: @Composable () -> Unit) {
    val platformToolbar = LocalTextToolbar.current
    val platformProvider = LocalTextContextMenuToolbarProvider.current
    val toolbar = remember(help, platformToolbar) { EditorTableTextToolbar(platformToolbar) { help.touchMenu != null } }
    val provider = remember(help, platformProvider) { platformProvider?.let { EditorTableToolbarProvider(it) { help.touchMenu != null } } }
    val isMenuShown = help.touchMenu != null
    LaunchedEffect(isMenuShown, platformToolbar) { if (isMenuShown) platformToolbar.hide() }
    val colors = LocalTextSelectionColors.current
    CompositionLocalProvider(
        LocalTextToolbar provides toolbar,
        LocalTextContextMenuToolbarProvider provides (provider ?: platformProvider),
        LocalTextSelectionColors provides if (isMenuShown) TextSelectionColors(handleColor = Color.Transparent, backgroundColor = colors.backgroundColor) else colors,
        content = content,
    )
}

// The platform's text toolbar, shown only while the table's menu is not
internal class EditorTableTextToolbar(private val platform: TextToolbar, private val isHeldBack: () -> Boolean) : TextToolbar {
    override val status: TextToolbarStatus get() = platform.status

    override fun hide() = platform.hide()

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        if (isHeldBack()) platform.hide() else platform.showMenu(rect, onCopyRequested, onPasteRequested, onCutRequested, onSelectAllRequested)
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
        onAutofillRequested: (() -> Unit)?,
    ) {
        if (isHeldBack()) platform.hide()
        else platform.showMenu(rect, onCopyRequested, onPasteRequested, onCutRequested, onSelectAllRequested, onAutofillRequested)
    }
}

// The platform's text menu bar, Android's: none while the table's menu shows, and one already up
// closed as that menu opens
internal class EditorTableToolbarProvider(private val platform: TextContextMenuProvider, private val isHeldBack: () -> Boolean) : TextContextMenuProvider {
    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        if (isHeldBack()) return
        coroutineScope {
            val shown = launch { platform.showTextContextMenu(dataProvider) }
            val watch = launch {
                snapshotFlow { isHeldBack() }.first { it }
                shown.cancel()
            }
            shown.join()
            watch.cancel()
        }
    }
}
