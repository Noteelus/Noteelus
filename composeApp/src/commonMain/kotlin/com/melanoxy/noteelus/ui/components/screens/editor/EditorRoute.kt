package com.melanoxy.noteelus.ui.components.screens.editor

import androidx.compose.runtime.Composable
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun EditorRoute() {

    val editorViewModel: EditorViewModel = koinViewModel()

    EditorScreen(
        //uiState = editorViewModel.uiState,
        onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
    )

}