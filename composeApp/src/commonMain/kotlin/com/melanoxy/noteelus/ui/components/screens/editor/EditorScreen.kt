package com.melanoxy.noteelus.ui.components.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue

@Composable
fun EditorScreen(
    //uiState: EditorUiState,
    onEditorTextFieldValueChange:(TextFieldValue) -> Unit,
) {

    /*val editorTextFieldValue by uiState.editorTextFieldValueStateFlow.collectAsStateWithLifecycle()
    val toolbarItemList by uiState.toolbarItemList.collectAsStateWithLifecycle()*/


    Column(
        modifier = Modifier
            //.padding(bottom = animatedHeight.dp)
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer)

    ) {

     /*   TextFieldWithLineCount(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = DefaultPadding, horizontal = MediumPadding),
            textFieldValue = editorTextFieldValue,
            onValueChange = onEditorTextFieldValueChange,
        )

        ResponsiveToolbar(
            modifier = Modifier
                .fillMaxWidth(),
            items = toolbarItemList,
        )*/


    }


}