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
    // Writes what is typed into the cell at row and column, and gives the text the cell then holds, or
    // null when it writes nothing. Null when the table is read-only
    val onCellChange: ((row: Int, column: Int, text: String) -> String?)? = null,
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
