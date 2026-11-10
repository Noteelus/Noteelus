package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.ui.text.AnnotatedString
import org.jetbrains.compose.resources.StringResource

data class NoteeVariableUiState (
    val editType: String, // todo to EditType enum later
    val inputType: String, // todo to InputType enum later
    val onValueChange: (String) -> Unit,
    val name: String,
    val label: AnnotatedString, // read for its marks, as a paragraph is
    val value: String, // put initial value here
    val warnings: List<NoteeVariableWarning> = emptyList(),
    // Whether the field writes this text into the note: a number field takes no letter
    val accepts: (String) -> Boolean = { true },
    // The items of a choice, from its options=: a tap on one writes it
    val options: List<String> = emptyList(),
)

// What the field says of how it is written, under it: its text and what the text names
data class NoteeVariableWarning(
    val text: StringResource,
    val args: List<String> = emptyList(),
)