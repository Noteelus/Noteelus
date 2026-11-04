package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.foundation.focusGroup
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.flow.filter

// The closed drawer waits left of the screen, its search bar with it. A field there with the focus
// gets the keyboard of a phone, with nothing in sight to type in, and old Android or a hardware
// keyboard move the focus on by themselves. So nothing in the drawer takes the focus while it is
// closed or closing, and what had it lets it go as soon as the drawer starts to close
@OptIn(ExperimentalMaterialApi::class)
fun Modifier.noFocusWhileDrawerClosed(drawerState: DrawerState): Modifier = composed {
    val focusManager = LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(drawerState) {
        snapshotFlow { hasFocus && drawerState.targetValue == DrawerValue.Closed }
            .filter { it }
            .collect { focusManager.clearFocus() }
    }
    onFocusChanged { hasFocus = it.hasFocus }
        .focusProperties {
            onEnter = { if (drawerState.targetValue == DrawerValue.Closed) cancelFocusChange() }
        }
        .focusGroup()
}
