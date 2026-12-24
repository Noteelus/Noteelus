package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.feature.explorer.SharedComponentViewModel
import com.melanoxy.noteelus.feature.editor.composition.CompositionViewModel
import com.melanoxy.noteelus.feature.editor.EditorViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun NoteeMainRoute() {

    val editorViewModel: EditorViewModel = koinViewModel()
    val compositionViewModel: CompositionViewModel = koinViewModel()
    val sharedComponentViewModel: SharedComponentViewModel = koinViewModel()


    NoteeMainScreen(
        editorViewModel,
        compositionViewModel,
        sharedComponentViewModel,
    )

}