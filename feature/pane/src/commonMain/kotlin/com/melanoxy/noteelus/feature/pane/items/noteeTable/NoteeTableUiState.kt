package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteePaneFocus
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneInsertionTarget
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.NoteeCellRect
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import org.jetbrains.compose.resources.StringResource

// An image embedded inside a table body cell, with its rank in the table's lightbox viewer list (-1 if missing locally)
data class NoteeTableCellImage(
    val file: NoteeAttachedFile,
    val viewerIndex: Int = -1,
)

// A table as the pane draws it: the caption of its Table: line above it, then its header and its
// rows, each of as many cells as there are columns
data class NoteeTableUiState(
    val caption: AnnotatedString?,
    val name: String?, // what a formula reads it by, null when its Table: line gives none
    // What its Table: line or its headers name wrong: Table: €, two Prix headers, a header Or
    val warnings: List<NoteeTableWarning> = emptyList(),
    val columns: List<NoteeTableColumnUiState>,
    val rows: List<List<AnnotatedString>>,
    // What each cell of the rows holds as typed, its formula and its marks in: a cell with the focus shows it
    val sources: List<List<String>> = emptyList(),
    // The background colour of each cell of the rows, and of each header, null for none
    val backgrounds: List<List<NoteeColor?>> = emptyList(),
    val headerBackgrounds: List<NoteeColor?> = emptyList(),
    // Explicit column widths ({w=<dp>} on header cells) and row minimum heights ({h=<dp>} on row cells); empty when none set
    val columnWidthsDp: List<Int?> = emptyList(),
    val headerHeightDp: Int? = null,
    val rowHeightsDp: List<Int?> = emptyList(),
    // Resolved image embeds and checkboxes for each body cell (empty when the table has none)
    val cellImages: List<List<NoteeTableCellImage?>> = emptyList(),
    val cellCheckboxes: List<List<Boolean?>> = emptyList(),
    // All locally resolved images across the table in order, exposed to LocalNoteeLargeViewer
    val allViewerFiles: List<NoteeAttachedFile> = emptyList(),
    // Toggles a [ ] / [x] checkbox cell directly without entering raw cell editing; null when read-only
    val onCheckboxToggle: ((row: Int, column: Int, checked: Boolean) -> Unit)? = null,
    // Writes what is typed into the cell at row and column, if the cell still holds expected in the
    // note, and says what it did. Null when the table is read-only
    val onCellChange: ((row: Int, column: Int, expected: String, text: String) -> NoteeCellWritten)? = null,
    // Annuler and Rétablir of the note, from a cell
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    // Whether a cell of the table has the focus
    val onFocusChange: (Boolean) -> Unit = {},
    // The names of the pane's menus for this table: unique among the tables of the pane
    val menuKey: String = "",
    // What the header cells and the Table: line hold as typed, for the cell that has the focus
    val headerSources: List<String> = emptyList(),
    val captionSource: String? = null,
    // The name each column is read by, null when it has none
    val columnNames: List<String?> = emptyList(),
    // How many formulas of the note read the name of the header at that column (row -1) or of the
    // Table: line (row -2). Asked when such a cell takes the focus, not for every parse
    val readers: (row: Int, column: Int) -> Int = { _, _ -> 0 },
    // Writes a row or column action of the table's menus, and says which cell takes the focus after
    // it as its row and column (row -1 is the header). Null when the table is read-only
    val onAction: ((NoteeTableAction) -> Pair<Int, Int>?)? = null,
    // What the toolbar does in a cell of the table while it has the focus. Null when read-only
    val toolbar: NoteeCellToolbar? = null,
)

// What the toolbar's buttons and Cmd+B, Cmd+I and Cmd+U do in a cell of a table (lot 6k). Equal
// when its functions are, as a table built again that the pane keeps
data class NoteeCellToolbar(
    val bufferId: Long,
    // Writes the formatted text into the cell at row and column, if the cell still holds expected in
    // the note, as one step of Annuler
    val onFormat: (row: Int, column: Int, expected: String, text: String) -> NoteeCellWritten,
    // Writes the block a toolbar function writes on an empty line, after the table
    val insertAfter: (function: (TextAndSelection) -> TextAndSelection) -> Unit,
    // A cell has taken the focus, or lost it: the toolbar acts on it meanwhile
    val onFocus: (focus: NoteePaneFocus, hasFocus: Boolean) -> Unit,
    val startOffset: () -> Int = { 0 },
    val cellStartOffset: (row: Int, column: Int) -> Int = { _, _ -> startOffset() },
    val captureInsertionTarget: (() -> PaneInsertionTarget?)? = null,
)

data class NoteeTableColumnUiState(
    val header: AnnotatedString,
    val alignment: NoteeTableAlignment,
)

// What the pane says under the caption, with what it names. A warning dot comes before what it says
data class NoteeTableWarning(
    val text: StringResource,
    val args: List<String> = emptyList(),
    val isDot: Boolean = false,
)

// What a cell's write did: Written with the text the cell then shows, Refused when that text would
// break the row, Stale when the cell no longer holds in the note what it showed, as after a row
// written above it or an Annuler: nothing is written then, and the cell takes the note's text
sealed interface NoteeCellWritten {
    class Written(val text: String) : NoteeCellWritten
    data object Refused : NoteeCellWritten
    data object Stale : NoteeCellWritten
}

// What the menus of a table's rows and columns, and its « + ligne », ask for. Rows and columns count from 0
sealed interface NoteeTableAction {
    data class InsertRow(val row: Int, val below: Boolean) : NoteeTableAction
    data class DuplicateRow(val row: Int) : NoteeTableAction
    data class DeleteRow(val row: Int) : NoteeTableAction
    data class MoveRow(val row: Int, val down: Boolean) : NoteeTableAction
    data object AddRow : NoteeTableAction
    data class InsertColumn(val column: Int, val right: Boolean) : NoteeTableAction
    data class DeleteColumn(val column: Int) : NoteeTableAction
    data class MoveColumn(val column: Int, val right: Boolean) : NoteeTableAction
    data class AlignColumn(val column: Int, val alignment: NoteeTableAlignment) : NoteeTableAction
    // The rectangle's writes. The cell said to take the focus is its top left one, given only when
    // something was written
    // With colours when the cells were copied inside the app: each pasted cell takes its own
    data class Paste(val row: Int, val column: Int, val cells: List<List<String>>, val colours: List<List<NoteeColor?>>? = null) : NoteeTableAction
    data class FillDown(val rect: NoteeCellRect) : NoteeTableAction
    data class Clear(val rect: NoteeCellRect) : NoteeTableAction
    // A background colour for the rectangle's cells, a row, or a column with its header; null takes it away
    data class ColourCells(val rect: NoteeCellRect, val colour: NoteeColor?) : NoteeTableAction
    data class ColourRow(val row: Int, val colour: NoteeColor?) : NoteeTableAction
    data class ColourColumn(val column: Int, val colour: NoteeColor?) : NoteeTableAction
    // Explicit width (in dp) for a column header, or minimum height (in dp) for a row (-1 is header); null resets to auto
    data class ResizeColumn(val column: Int, val widthDp: Int?) : NoteeTableAction
    data class ResizeRow(val row: Int, val heightDp: Int?) : NoteeTableAction
    data class ResizeAllColumns(val widthDp: Int?) : NoteeTableAction
    data class ResizeAllRows(val heightDp: Int?) : NoteeTableAction
}
