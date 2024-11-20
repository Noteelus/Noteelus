package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun TwoPaneLayout(
    modifier: Modifier = Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable () -> Unit,
)