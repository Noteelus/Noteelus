package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun NoteeMainRoute() {

    val editorViewModel: EditorViewModel = koinViewModel()
    val sharedComponentViewModel: SharedComponentViewModel = koinViewModel()

    NoteeMainScreen(
        editorViewModel,
        sharedComponentViewModel
    )

}