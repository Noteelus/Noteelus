package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import org.jetbrains.compose.resources.StringResource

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
    // Writes what is typed into the cell at row and column, if the cell still holds expected in the
    // note, and says what it did. Null when the table is read-only
    val onCellChange: ((row: Int, column: Int, expected: String, text: String) -> NoteeCellWritten)? = null,
    // Annuler and Rétablir of the note, from a cell
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    // Whether a cell of the table has the focus
    val onFocusChange: (Boolean) -> Unit = {},
)

data class NoteeTableColumnUiState(
    val header: AnnotatedString,
    val alignment: NoteeTableAlignment,
)

// What the pane says under the caption, with what it names
data class NoteeTableWarning(
    val text: StringResource,
    val args: List<String> = emptyList(),
)

// What a cell's write did: Written with the text the cell then shows, Refused when that text would
// break the row, Stale when the cell no longer holds in the note what it showed, as after a row
// written above it or an Annuler: nothing is written then, and the cell takes the note's text
sealed interface NoteeCellWritten {
    class Written(val text: String) : NoteeCellWritten
    data object Refused : NoteeCellWritten
    data object Stale : NoteeCellWritten
}
