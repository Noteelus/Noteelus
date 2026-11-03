package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.flow.filter

// The open drawer covers the editor: the editor gives up the focus, so the keyboard closes and a
// key typed over the drawer reaches no note. A drag opens the drawer too, so this follows its
// state, not the button. It follows where the drawer is going, so the focus goes as soon as the
// drawer starts to open, not once it has settled
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun ClearFocusWhenDrawerOpens(drawerState: DrawerState) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(drawerState) {
        snapshotFlow { drawerState.targetValue == DrawerValue.Open }
            .filter { it }
            .collect { focusManager.clearFocus() }
    }
}
