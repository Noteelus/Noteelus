package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState

@Composable
actual fun TwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
) {
    MobileTwoPaneLayout(
        modifier = modifier,
        twoPaneLayoutUiState = twoPaneLayoutUiState,
        actionBarUiState = actionBarUiState,
        firstContent = firstContent,
        secondContent = secondContent,
        actionBar = actionBar,
        screenWidthDp = LocalAppConfiguration.current.screenWidthInDp,
        adaptToSoftKeyboard = false,
    )
}
