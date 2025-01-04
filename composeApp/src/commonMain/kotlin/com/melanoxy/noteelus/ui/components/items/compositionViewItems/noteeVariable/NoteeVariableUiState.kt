package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

data class NoteeVariableUiState (
    val editType: String, // todo to EditType enum later
    val inputType: String, // todo to InputType enum later
    val onValueChange: (String) -> Unit,
    val name: String,
    val label: String,
    val value: String, // put initial value here
)