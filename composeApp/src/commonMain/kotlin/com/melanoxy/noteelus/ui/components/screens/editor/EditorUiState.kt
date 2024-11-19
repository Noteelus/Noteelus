package com.melanoxy.noteelus.ui.components.screens.editor

import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import kotlinx.coroutines.flow.StateFlow

data class EditorUiState(
    val editorTextFieldValueStateFlow: StateFlow<TextFieldValue>,
    val toolbarItemList: StateFlow<List<ToolbarItem>>,
)