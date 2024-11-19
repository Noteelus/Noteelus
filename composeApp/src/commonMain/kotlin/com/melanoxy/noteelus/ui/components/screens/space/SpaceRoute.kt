package com.melanoxy.noteelus.ui.components.screens.space

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.ui.components.screens.space.SpaceScreen
import com.melanoxy.noteelus.ui.components.screens.space.SpaceViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SpaceRoute() {

    val viewModel: SpaceViewModel = koinViewModel()

    SpaceScreen(
        uiState = viewModel.uiState,
        onNavigateToSecond = viewModel::onNextScreen
    )

}