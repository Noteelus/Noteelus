package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.material.DrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.flow.filter

// The open drawer covers the editor: the editor gives up the focus, so the keyboard closes and a
// key typed over the drawer reaches no note. A drag opens the drawer too, so this follows its
// state, not the button
@Composable
fun ClearFocusWhenDrawerOpens(drawerState: DrawerState) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(drawerState) {
        snapshotFlow { drawerState.isOpen }
            .filter { it }
            .collect { focusManager.clearFocus() }
    }
}
