package com.melanoxy.noteelus.ui.components.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.components.items.TextFieldWithLineCount
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding

@Composable
fun EditorScreen(
    uiState: EditorUiState,
    onEditorTextFieldValueChange:(TextFieldValue) -> Unit,
) {

    val editorTextFieldValue by uiState.editorTextFieldValueStateFlow.collectAsStateWithLifecycle()
    val toolbarItemList by uiState.toolbarItemList.collectAsStateWithLifecycle()


    Column(
        modifier = Modifier
            //.padding(bottom = animatedHeight.dp)
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer)

    ) {

        TextFieldWithLineCount(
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
        )


    }


}