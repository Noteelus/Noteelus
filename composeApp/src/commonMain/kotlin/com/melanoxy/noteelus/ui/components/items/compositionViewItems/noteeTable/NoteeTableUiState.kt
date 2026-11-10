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
