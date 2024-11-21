package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel

@Composable
fun NoteeMainScreen(
    editorViewModel: EditorViewModel,
    sharedComponentViewModel: SharedComponentViewModel
) {

    TwoPaneLayout(
        modifier = Modifier.fillMaxSize(),
        twoPaneLayoutUiState = sharedComponentViewModel.twoPaneLayoutUiState,
        firstContent = {

            EditorScreen(
                uiState = editorViewModel.uiState,
                onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
            )

        },
        secondContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF5F5F5))
            ) {
                Text(
                    "Right Panel",
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        },

        actionBar = {
            ActionBar(
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onActionClick = sharedComponentViewModel::onActionClick

            )

        }
    )


}