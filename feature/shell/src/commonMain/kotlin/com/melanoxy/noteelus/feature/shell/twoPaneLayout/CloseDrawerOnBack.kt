package com.melanoxy.noteelus.feature.shell.twoPaneLayout

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.launch

// Back closes the open drawer. The drawer does not do it itself: Back would take the app away
// with the drawer still open. Like ClearFocusWhenDrawerOpens, it follows where the drawer is going
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun CloseDrawerOnBack(drawerState: DrawerState) {
    val scope = rememberCoroutineScope()
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = drawerState.targetValue == DrawerValue.Open,
        onBackCompleted = { scope.launch { drawerState.close() } }
    )
}

// The same for a tablet's panel while it is over the panes
@Composable
fun ClosePanelOnBack(isOver: Boolean, onClose: () -> Unit) {
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = isOver,
        onBackCompleted = onClose,
    )
}
