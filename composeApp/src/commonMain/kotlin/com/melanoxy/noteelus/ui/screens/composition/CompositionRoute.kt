package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CompositionRoute() {

    val compositionViewModel : CompositionViewModel = koinViewModel()

    CompositionScreen(
        compositionUiState = compositionViewModel.compositionUiState,
    )


}