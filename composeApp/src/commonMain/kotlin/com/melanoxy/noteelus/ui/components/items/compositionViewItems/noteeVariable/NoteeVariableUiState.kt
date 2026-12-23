package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.core.notee.NoteeFieldSettings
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
    // The items of a choice, from its options=: picking one writes it
    val options: List<String> = emptyList(),
    // The settings dialog of the field, null when the pane cannot write them: a field that is not for
    // editing, a note of a newer version of Notee
    val settings: NoteeFieldSettingsUiState? = null,
)

// What the settings dialog of a field shows and does
data class NoteeFieldSettingsUiState(
    val initial: NoteeFieldSettings,
    // The value as the note holds it, which stays as it is whatever the type becomes
    val value: String,
    // How many formulas read the field's name, asked when the dialog opens
    val readers: () -> Int,
    // Whether the pane can write these settings: a name that does not read, or a label with a lone ], is not
    val accepts: (NoteeFieldSettings) -> Boolean,
    // Writes what changed, in one step of Annuler
    val onValidate: (NoteeFieldSettings) -> Unit,
)

// What the field says of how it is written, under it: its text and what the text names
data class NoteeVariableWarning(
    val text: StringResource,
    val args: List<String> = emptyList(),
)