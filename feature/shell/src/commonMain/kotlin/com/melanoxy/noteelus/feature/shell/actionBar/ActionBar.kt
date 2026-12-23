package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.core.common.platformIsDesktop

@Composable
fun ActionBar(
    modifier: Modifier = Modifier,
    actionBarUiState: ActionBarUiState,
) {

    if (platformIsDesktop()) {
        DesktopActionBar(
            modifier = modifier.fillMaxHeight(),
            actionBarUiState = actionBarUiState,
        )
    } else {
        MobileActionBar(
            modifier = modifier.fillMaxSize(),
            actionBarUiState = actionBarUiState,
        )
    }

}


