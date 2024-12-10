package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel

@Composable
fun NoteeMainScreen(
    editorViewModel: EditorViewModel,
    sharedComponentViewModel: SharedComponentViewModel
) {

    TwoPaneLayout(modifier = Modifier.fillMaxSize(),
        twoPaneLayoutUiState = sharedComponentViewModel.twoPaneLayoutUiState,
        firstContent = {

            EditorScreen(
                editorUiState = editorViewModel.uiState,
                onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = editorViewModel::onKeyShortcutPressed
            )

        },
        secondContent = {

            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF5F5F5))
            ) {

                Text(
                    text = "Right Panel", modifier = Modifier.align(Alignment.Center)
                )

            }

        },

        actionBar = {

            ActionBar(
                modifier = Modifier,
                actionBarUiState = sharedComponentViewModel.actionBarUiState
                //onActionClick = sharedComponentViewModel::onActionClick
            )

        })


}
