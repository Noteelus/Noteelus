package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import com.melanoxy.noteelus.ui.screens.composition.LocalPageBreaks
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultBorderSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import org.jetbrains.compose.resources.stringResource

// How wide a column grows at most: past it, the text of its cells goes on over several lines
private val MaxCellWidth = 240.dp

// A table of the note: its caption above it, then its cells, each column as wide as its widest cell
// and each row as high as its highest cell. A table wider than the pane scrolls sideways, as on a phone
@Composable
fun NoteeTable(
    modifier: Modifier = Modifier,
    uiState: NoteeTableUiState,
) {

    Column(modifier = modifier.fillMaxWidth()) {

        uiState.caption?.let { caption ->
            NoteeInlineText(
                modifier = Modifier.padding(bottom = MediumPadding),
                text = caption,
                style = NoteeStyle().copy(color = Notee.colors.text, fontStyle = FontStyle.Italic)
            )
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
            NoteeTableCells(uiState = uiState)
        }

    }

}

// The header cells, then the cells of each row, laid out on a grid. A tap on a cell of a row gives it
// the focus, unless the table is read-only
@Composable
private fun NoteeTableCells(uiState: NoteeTableUiState) {
    val columnCount = uiState.columns.size
    val shape = RoundedCornerShape(CornerShapeInSize)
    // The cell that has the focus, by its row and its column
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val onFocusChange by rememberUpdatedState(uiState.onFocusChange)

    // The cell a key sends the focus to, or the same one at an end of the table
    fun moved(from: Pair<Int, Int>, move: NoteeCellMove): Pair<Int, Int> {
        val (row, column) = from
        val rowCount = uiState.rows.size
        return when (move) {
            NoteeCellMove.Next -> if (column + 1 < columnCount) row to column + 1 else if (row + 1 < rowCount) row + 1 to 0 else from
            NoteeCellMove.Previous -> if (column > 0) row to column - 1 else if (row > 0) row - 1 to columnCount - 1 else from
            NoteeCellMove.Down -> if (row + 1 < rowCount) row + 1 to column else from
        }
    }

    Layout(
        modifier = Modifier.clip(shape).border(1.dp, Notee.colors.borderSoft, shape)
            .onFocusChanged { onFocusChange(it.hasFocus) },
        content = {
            // The first cell of a row ends where the row ends: a page of an export may end there
            val reportRowEnd = LocalPageBreaks.current
            val rowEnd = if (reportRowEnd == null) Modifier else Modifier.onGloballyPositioned(reportRowEnd)
            uiState.columns.forEachIndexed { index, column ->
                NoteeTableCell(modifier = if (index == 0) rowEnd else Modifier, text = column.header, alignment = column.alignment, isHeader = true)
            }
            uiState.rows.forEachIndexed { row, cells ->
                cells.forEachIndexed { index, cell ->
                    val source = uiState.sources.getOrNull(row)?.getOrNull(index)
                    val onCellChange = uiState.onCellChange
                    val here = row to index
                    val canEdit = source != null && onCellChange != null
                    NoteeTableCell(
                        modifier = (if (index == 0) rowEnd else Modifier).then(
                            if (canEdit) Modifier.pointerInput(here) { detectTapGestures { editing = here } } else Modifier
                        ),
                        text = cell, alignment = uiState.columns[index].alignment, isHeader = false,
                        field = if (!canEdit || editing != here) null else { style, onRefusedChange ->
                            NoteeTableCellField(
                                source = source!!,
                                style = style,
                                onWrite = { expected, typed -> onCellChange!!(row, index, expected, typed) },
                                onUndo = uiState.onUndo,
                                onRedo = uiState.onRedo,
                                onMove = { move -> editing = moved(editing ?: here, move) },
                                onLeave = { if (editing == here) editing = null },
                                onRefusedChange = onRefusedChange,
                            )
                        }
                    )
                }
            }
        }
    ) { cells, constraints ->
        // The parser gives a table one column at least: a table built otherwise draws nothing
        if (columnCount == 0) return@Layout layout(0, 0) {}
        val rowCount = cells.size / columnCount
        val maxCellWidth = MaxCellWidth.roundToPx()
        // A column takes the width of its widest cell on one line, up to the largest width
        val widths = IntArray(columnCount) { column ->
            (0 until rowCount).maxOf { row -> cells[row * columnCount + column].maxIntrinsicWidth(Constraints.Infinity) }
                .coerceAtMost(maxCellWidth)
        }
        // A row takes the height of its highest cell at the width of its column
        val heights = IntArray(rowCount) { row ->
            (0 until columnCount).maxOf { column -> cells[row * columnCount + column].minIntrinsicHeight(widths[column]) }
        }
        val placed = cells.mapIndexed { index, cell ->
            cell.measure(Constraints.fixed(widths[index % columnCount], heights[index / columnCount]))
        }
        layout(widths.sum().coerceAtMost(constraints.maxWidth), heights.sum().coerceAtMost(constraints.maxHeight)) {
            var y = 0
            for (row in 0 until rowCount) {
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

// One cell: its text as the note writes it, where its column lines it up, or the field that edits it
// while it has the focus. The cells of the header are bold on a grey background
@Composable
private fun NoteeTableCell(
    modifier: Modifier, text: AnnotatedString, alignment: NoteeTableAlignment, isHeader: Boolean,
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
            .then(if (ring != null) Modifier.border(DefaultBorderSize, ring) else Modifier)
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
