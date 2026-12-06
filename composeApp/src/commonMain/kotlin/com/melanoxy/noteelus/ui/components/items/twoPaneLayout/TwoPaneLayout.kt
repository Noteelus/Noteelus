package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState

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