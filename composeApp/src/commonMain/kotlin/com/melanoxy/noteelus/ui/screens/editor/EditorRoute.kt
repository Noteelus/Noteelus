package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.LocalAppConfiguration
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun EditorRoute() {

    val editorViewModel: EditorViewModel = koinViewModel()

    EditorScreen(
        editorUiState = editorViewModel.editorUiState,
        onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
        onKeyShortcutPressed = editorViewModel::onKeyShortcutPressed
    )

}