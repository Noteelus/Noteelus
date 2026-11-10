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
import androidx.compose.runtime.Composable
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

// The header cells, then the cells of each row, laid out on a grid
@Composable
private fun NoteeTableCells(uiState: NoteeTableUiState) {
    val columnCount = uiState.columns.size
    val shape = RoundedCornerShape(CornerShapeInSize)

    Layout(
        modifier = Modifier.clip(shape).border(1.dp, Notee.colors.borderSoft, shape),
        content = {
            // The first cell of a row ends where the row ends: a page of an export may end there
            val reportRowEnd = LocalPageBreaks.current
            val rowEnd = if (reportRowEnd == null) Modifier else Modifier.onGloballyPositioned(reportRowEnd)
            uiState.columns.forEachIndexed { index, column ->
                NoteeTableCell(modifier = if (index == 0) rowEnd else Modifier, text = column.header, alignment = column.alignment, isHeader = true)
            }
            uiState.rows.forEach { row ->
                row.forEachIndexed { index, cell ->
                    NoteeTableCell(
                        modifier = if (index == 0) rowEnd else Modifier,
                        text = cell, alignment = uiState.columns[index].alignment, isHeader = false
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

// One cell: its text as the note writes it, where its column lines it up. The cells of the header
// are bold on a grey background
@Composable
private fun NoteeTableCell(modifier: Modifier, text: AnnotatedString, alignment: NoteeTableAlignment, isHeader: Boolean) {
    val (boxAlignment, textAlign) = when (alignment) {
        NoteeTableAlignment.Center -> Alignment.TopCenter to TextAlign.Center
        NoteeTableAlignment.Right -> Alignment.TopEnd to TextAlign.End
        NoteeTableAlignment.Left, NoteeTableAlignment.None -> Alignment.TopStart to TextAlign.Start
    }

    Box(
        modifier = modifier
            .then(if (isHeader) Modifier.background(Notee.colors.insetBg) else Modifier)
            .border(0.5.dp, Notee.colors.borderSoft)
            .padding(horizontal = MediumPadding, vertical = MediumPadding / 2),
        contentAlignment = boxAlignment
    ) {
        NoteeInlineText(
            text = text,
            style = NoteeStyle().copy(
                color = Notee.colors.text,
                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                textAlign = textAlign
            )
        )
    }
}
