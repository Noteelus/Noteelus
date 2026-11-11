package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.notee.NOTEE_CAPTION_ROW
import com.melanoxy.noteelus.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.screens.composition.LocalPageBreaks
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneMenuScope
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.screens.composition.PaneMenuArea
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultBorderSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_warning_formulas_read
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// How wide a column grows at most: past it, the text of its cells goes on over several lines
private val MaxCellWidth = 240.dp

// The formula reader info kept when a header or the caption takes the focus
private data class ReaderWarning(
    val cell: Pair<Int, Int>,
    val count: Int,
    val name: String,
)

// A table of the note: its caption above it, then its cells, each column as wide as its widest cell
// and each row as high as its highest cell. A table wider than the pane scrolls sideways, as on a phone
@Composable
fun NoteeTable(
    modifier: Modifier = Modifier,
    uiState: NoteeTableUiState,
) {
    val columnCount = uiState.columns.size
    val rowCount = uiState.rows.size
    val hasCaption = uiState.caption != null && uiState.captionSource != null

    // The functions below are kept from one drawing to the next (the menus hold on to them): they read
    // the table as it is now through this, never the table of the drawing that made them. Without it
    // a row could not be deleted after a key typed in a cell: the action was written against the
    // table as it was before the key, and the writer refused it
    val latest by rememberUpdatedState(uiState)

    // The cell that has the focus, by its row and its column (-2 is caption, -1 is header, >=0 is body)
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val onFocusChange by rememberUpdatedState(uiState.onFocusChange)

    // The focus target waiting for the new table state after an action
    var pendingFocus by remember { mutableStateOf<Pair<Pair<Int, Int>, Pair<List<List<String>>, List<String>>>?>(null) }

    // When the note's sources change after an action, the targeted cell takes the focus
    val currentSources = uiState.sources to uiState.headerSources
    LaunchedEffect(pendingFocus, currentSources) {
        val pending = pendingFocus
        if (pending != null && pending.second != currentSources) {
            editing = pending.first
            pendingFocus = null
        }
    }

    // How many formulas read the name of the header or of the caption that takes the focus, for the
    // rename warning
    var readerWarning by remember { mutableStateOf<ReaderWarning?>(null) }
    LaunchedEffect(editing) {
        val cell = editing
        val isRenamable = cell != null && (cell.first == NOTEE_HEADER_ROW || cell.first == NOTEE_CAPTION_ROW)
        val name = if (!isRenamable) null else if (cell!!.first == NOTEE_HEADER_ROW) uiState.columnNames.getOrNull(cell.second) else uiState.name
        readerWarning = if (name == null) null else ReaderWarning(cell!!, uiState.readers(cell.first, cell.second), name)
    }

    val renameWarning = readerWarning?.takeIf { warning ->
        editing == warning.cell && warning.count > 0 && run {
            val currentName = if (warning.cell.first == NOTEE_HEADER_ROW) {
                uiState.columnNames.getOrNull(warning.cell.second)
            } else {
                uiState.name
            }
            !warning.name.equals(currentName, ignoreCase = true)
        }
    }

    // Where a key sends the focus from a cell, traversing caption, headers, then body rows
    fun moved(from: Pair<Int, Int>, move: NoteeCellMove): Pair<Int, Int> {
        val (row, column) = from
        val columnCount = latest.columns.size
        val rowCount = latest.rows.size
        val hasCaption = latest.caption != null && latest.captionSource != null
        return when (row) {
            NOTEE_CAPTION_ROW -> when (move) {
                NoteeCellMove.Next -> if (columnCount > 0) NOTEE_HEADER_ROW to 0 else if (rowCount > 0) 0 to 0 else from
                NoteeCellMove.Previous -> from
                NoteeCellMove.Down -> if (columnCount > 0) NOTEE_HEADER_ROW to 0 else from
            }
            NOTEE_HEADER_ROW -> when (move) {
                NoteeCellMove.Next -> if (column + 1 < columnCount) NOTEE_HEADER_ROW to column + 1 else if (rowCount > 0) 0 to 0 else from
                NoteeCellMove.Previous -> if (column > 0) NOTEE_HEADER_ROW to column - 1 else if (hasCaption) NOTEE_CAPTION_ROW to 0 else from
                NoteeCellMove.Down -> if (rowCount > 0) 0 to column else from
            }
            else -> when (move) {
                NoteeCellMove.Next -> if (column + 1 < columnCount) row to column + 1 else if (row + 1 < rowCount) row + 1 to 0 else from
                NoteeCellMove.Previous -> if (column > 0) row to column - 1 else if (row > 0) row - 1 to columnCount - 1 else if (columnCount > 0) NOTEE_HEADER_ROW to columnCount - 1 else if (hasCaption) NOTEE_CAPTION_ROW to 0 else from
                NoteeCellMove.Down -> if (row + 1 < rowCount) row + 1 to column else from
            }
        }
    }

    fun onAction(action: NoteeTableAction) {
        // The cells are laid out by place: a field left where it was would show the text of a row
        // or a column that moved away, so it goes, and the cell the action names takes the focus
        editing = null
        val targetCell = latest.onAction?.invoke(action)
        if (targetCell != null) {
            pendingFocus = targetCell to (latest.sources to latest.headerSources)
        }
    }

    fun onSelectCell(cell: Pair<Int, Int>) {
        pendingFocus = null
        editing = cell
    }

    val isInPane = LocalPaneMenuScope.current != null && uiState.onAction != null

    // « + ligne » only shows while the pointer is on the table or one of its cells has the focus
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .hoverable(hoverSource)
            .onFocusChanged { onFocusChange(it.hasFocus) }
    ) {

        uiState.caption?.let { caption ->
            val isCaptionEditing = editing == (NOTEE_CAPTION_ROW to 0)
            val canEditCaption = uiState.captionSource != null && uiState.onCellChange != null
            if (isCaptionEditing && canEditCaption) {
                var isRefused by remember { mutableStateOf(false) }
                val ring = if (isRefused) Notee.colors.error else Notee.colors.accent
                val ringOutset = with(LocalDensity.current) { DefaultPadding.toPx() }
                val ringWidth = with(LocalDensity.current) { DefaultBorderSize.toPx() }
                // The ring is drawn around the text, outside its box, so that the caption does not move
                Box(
                    modifier = Modifier
                        .padding(bottom = MediumPadding)
                        .drawBehind {
                            val topLeft = Offset(-ringOutset, -ringOutset)
                            val ringSize = Size(size.width + 2 * ringOutset, size.height + 2 * ringOutset)
                            if (isRefused) drawRect(ring.copy(alpha = 0.12f), topLeft, ringSize)
                            drawRect(ring, topLeft, ringSize, style = Stroke(ringWidth))
                        },
                ) {
                    NoteeTableCellField(
                        source = uiState.captionSource!!,
                        style = NoteeStyle().copy(color = Notee.colors.text, fontStyle = FontStyle.Italic),
                        onWrite = { expected, typed -> uiState.onCellChange!!(NOTEE_CAPTION_ROW, 0, expected, typed) },
                        toolbar = uiState.toolbar,
                        onFormat = uiState.toolbar?.let { toolbar -> { expected, text -> toolbar.onFormat(NOTEE_CAPTION_ROW, 0, expected, text) } },
                        onUndo = uiState.onUndo,
                        onRedo = uiState.onRedo,
                        onMove = { move ->
                            pendingFocus = null
                            editing = moved(NOTEE_CAPTION_ROW to 0, move)
                        },
                        onLeave = {
                            if (editing == NOTEE_CAPTION_ROW to 0) editing = null
                        },
                        onRefusedChange = { isRefused = it },
                    )
                }
            } else {
                NoteeInlineText(
                    modifier = Modifier
                        .padding(bottom = MediumPadding)
                        .then(
                            if (canEditCaption) Modifier.pointerInput(Unit) {
                                detectTapGestures { onSelectCell(NOTEE_CAPTION_ROW to 0) }
                            } else Modifier
                        ),
                    text = caption,
                    style = NoteeStyle().copy(color = Notee.colors.text, fontStyle = FontStyle.Italic)
                )
            }
        }

        uiState.warnings.forEach { warning ->
            Text(
                modifier = Modifier.padding(bottom = MediumPadding),
                text = stringResource(warning.text, *warning.args.toTypedArray()),
                style = NoteeStyle().copy(
                    color = Notee.colors.textFaded,
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }

        Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            NoteeTableCells(
                uiState = uiState,
                editing = editing,
                onSelectCell = ::onSelectCell,
                onMoveCell = { from, move ->
                    pendingFocus = null
                    editing = moved(from, move)
                },
                onLeaveCell = { cell ->
                    if (editing == cell) editing = null
                },
                onAction = ::onAction,
                isInPane = isInPane,
            )
        }

        // Under the cells, so that the cell being typed in does not move when the warning comes
        if (renameWarning != null) {
            Text(
                modifier = Modifier.padding(top = MediumPadding),
                text = pluralStringResource(
                    Res.plurals.composition_warning_formulas_read,
                    renameWarning.count,
                    renameWarning.count,
                    renameWarning.name
                ),
                style = NoteeStyle().copy(
                    color = Notee.colors.textFaded,
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }

        if (isInPane) {
            NoteeTableAddRow(isShown = isHovered || editing != null, onClick = { onAction(NoteeTableAction.AddRow) })
        }

    }

}

// The header cells, then the cells of each row, laid out on a grid. A tap on a cell gives it
// the focus, unless the table is read-only
@Composable
private fun NoteeTableCells(
    uiState: NoteeTableUiState,
    editing: Pair<Int, Int>?,
    onSelectCell: (Pair<Int, Int>) -> Unit,
    onMoveCell: (Pair<Int, Int>, NoteeCellMove) -> Unit,
    onLeaveCell: (Pair<Int, Int>) -> Unit,
    onAction: (NoteeTableAction) -> Unit,
    isInPane: Boolean,
) {
    val columnCount = uiState.columns.size
    val rowCount = uiState.rows.size
    val shape = RoundedCornerShape(CornerShapeInSize)

    Layout(
        modifier = Modifier.clip(shape).border(1.dp, Notee.colors.borderSoft, shape),
        content = {
            // The first cell of a row ends where the row ends: a page of an export may end there
            val reportRowEnd = LocalPageBreaks.current
            val rowEnd = if (reportRowEnd == null) Modifier else Modifier.onGloballyPositioned(reportRowEnd)

            uiState.columns.forEachIndexed { index, column ->
                TableGridCell(
                    uiState = uiState, row = NOTEE_HEADER_ROW, column = index, text = column.header, isHeader = true,
                    source = uiState.headerSources.getOrNull(index), editing = editing, isInPane = isInPane,
                    menuKey = "${uiState.menuKey} column $index", entries = { tableHeaderMenuEntries(index, columnCount, onAction) },
                    outer = if (index == 0) rowEnd else Modifier,
                    onSelectCell = onSelectCell, onMoveCell = onMoveCell, onLeaveCell = onLeaveCell,
                )
            }

            uiState.rows.forEachIndexed { row, cells ->
                cells.forEachIndexed { index, cell ->
                    TableGridCell(
                        uiState = uiState, row = row, column = index, text = cell, isHeader = false,
                        source = uiState.sources.getOrNull(row)?.getOrNull(index), editing = editing, isInPane = isInPane,
                        menuKey = "${uiState.menuKey} row $row cell $index", entries = { tableRowMenuEntries(row, rowCount, index, columnCount, onAction) },
                        outer = if (index == 0) rowEnd else Modifier,
                        onSelectCell = onSelectCell, onMoveCell = onMoveCell, onLeaveCell = onLeaveCell,
                    )
                }
            }
        }
    ) { cells, constraints ->
        // The parser gives a table one column at least: a table built otherwise draws nothing
        if (columnCount == 0) return@Layout layout(0, 0) {}
        val totalRowCount = cells.size / columnCount
        val maxCellWidth = MaxCellWidth.roundToPx()
        // A column takes the width of its widest cell on one line, up to the largest width
        val widths = IntArray(columnCount) { column ->
            (0 until totalRowCount).maxOf { row -> cells[row * columnCount + column].maxIntrinsicWidth(Constraints.Infinity) }
                .coerceAtMost(maxCellWidth)
        }
        // A row takes the height of its highest cell at the width of its column
        val heights = IntArray(totalRowCount) { row ->
            (0 until columnCount).maxOf { column -> cells[row * columnCount + column].minIntrinsicHeight(widths[column]) }
        }
        val placed = cells.mapIndexed { index, cell ->
            cell.measure(Constraints.fixed(widths[index % columnCount], heights[index / columnCount]))
        }
        layout(widths.sum().coerceAtMost(constraints.maxWidth), heights.sum().coerceAtMost(constraints.maxHeight)) {
            var y = 0
            for (row in 0 until totalRowCount) {
                var x = 0
                for (column in 0 until columnCount) {
                    placed[row * columnCount + column].placeRelative(x, y)
                    x += widths[column]
                }
                y += heights[row]
            }
        }
    }
}

// One cell of the grid, a header (row -1) or a body cell. A tap gives it the focus when it can be
// written. In the pane it opens the menu of its row or of its column, in a wrapper that keeps the
// cell filling its slot; outside the pane's menus it is drawn with no wrapper
@Composable
private fun TableGridCell(
    uiState: NoteeTableUiState, row: Int, column: Int, text: AnnotatedString, isHeader: Boolean, source: String?,
    editing: Pair<Int, Int>?, isInPane: Boolean, menuKey: String, entries: @Composable () -> List<NoteeMenuEntry>, outer: Modifier,
    onSelectCell: (Pair<Int, Int>) -> Unit, onMoveCell: (Pair<Int, Int>, NoteeCellMove) -> Unit, onLeaveCell: (Pair<Int, Int>) -> Unit,
) {
    val here = row to column
    val onCellChange = uiState.onCellChange
    // The grid is cut to rounded corners: the ring of a cell in a corner follows that corner, or the
    // cut would take a piece of it
    val isTop = row == NOTEE_HEADER_ROW
    val isBottom = row == uiState.rows.lastIndex
    val isStart = column == 0
    val isEnd = column == uiState.columns.lastIndex
    val ringShape = RoundedCornerShape(
        topStart = if (isTop && isStart) CornerShapeInSize else 0.dp,
        topEnd = if (isTop && isEnd) CornerShapeInSize else 0.dp,
        bottomStart = if (isBottom && isStart) CornerShapeInSize else 0.dp,
        bottomEnd = if (isBottom && isEnd) CornerShapeInSize else 0.dp,
    )
    val canEdit = source != null && onCellChange != null

    @Composable
    fun cell(modifier: Modifier) = NoteeTableCell(
        modifier = modifier.then(if (canEdit) Modifier.pointerInput(here) { detectTapGestures { onSelectCell(here) } } else Modifier),
        text = text, alignment = uiState.columns[column].alignment, isHeader = isHeader, ringShape = ringShape,
        field = if (!canEdit || editing != here) null else { style, onRefusedChange ->
            NoteeTableCellField(
                source = source!!,
                style = style,
                onWrite = { expected, typed -> onCellChange!!(row, column, expected, typed) },
                toolbar = uiState.toolbar,
                onFormat = uiState.toolbar?.let { toolbar -> { expected, text -> toolbar.onFormat(row, column, expected, text) } },
                onUndo = uiState.onUndo,
                onRedo = uiState.onRedo,
                onMove = { move -> onMoveCell(here, move) },
                onLeave = { onLeaveCell(here) },
                onRefusedChange = onRefusedChange,
            )
        }
    )

    if (isInPane) PaneMenuArea(key = menuKey, entries = entries(), modifier = outer) { cell(Modifier.fillMaxSize()) } else cell(outer)
}

// One cell: its text as the note writes it, where its column lines it up, or the field that edits it
// while it has the focus. The cells of the header are bold on a grey background
@Composable
private fun NoteeTableCell(
    modifier: Modifier,
    text: AnnotatedString,
    alignment: NoteeTableAlignment,
    isHeader: Boolean,
    ringShape: Shape = RectangleShape,
    field: (@Composable (style: TextStyle, onRefusedChange: (Boolean) -> Unit) -> Unit)? = null,
) {
    val (boxAlignment, textAlign) = when (alignment) {
        NoteeTableAlignment.Center -> Alignment.TopCenter to TextAlign.Center
        NoteeTableAlignment.Right -> Alignment.TopEnd to TextAlign.End
        NoteeTableAlignment.Left, NoteeTableAlignment.None -> Alignment.TopStart to TextAlign.Start
    }

    // The cell with the focus has a ring in the accent, as a spreadsheet's cell. A text it refuses
    // turns the ring red and tints the cell, so that it never reads as the focus alone
    var isRefused by remember(field != null) { mutableStateOf(false) }
    val ring = when {
        field == null -> null
        isRefused -> Notee.colors.error
        else -> Notee.colors.accent
    }

    Box(
        modifier = modifier
            .then(if (isHeader) Modifier.background(Notee.colors.insetBg) else Modifier)
            .then(if (field != null && isRefused) Modifier.background(Notee.colors.error.copy(alpha = 0.12f)) else Modifier)
            .border(0.5.dp, Notee.colors.borderSoft)
            .then(if (ring != null) Modifier.border(DefaultBorderSize, ring, ringShape) else Modifier)
            .padding(horizontal = MediumPadding, vertical = MediumPadding / 2),
        contentAlignment = boxAlignment
    ) {
        val style = NoteeStyle().copy(
            color = Notee.colors.text,
            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
            textAlign = textAlign
        )
        if (field != null) field(style) { isRefused = it } else NoteeInlineText(text = text, style = style)
    }
}
