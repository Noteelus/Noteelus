package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState

@Composable
expect fun TwoPaneLayout(
    modifier: Modifier = Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
    singlePaneContent: (@Composable () -> Unit)? = null,
    topBar: (@Composable () -> Unit)? = null,
)