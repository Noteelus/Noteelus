package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

// A Back that nothing in the app takes leaves it as Home does: the app stays as it was, and comes
// back in the view the user was in, the editor or the rendered pane. Left to the system, Back
// closed the window of a phone and it came back on the editor. Composed before every other Back
// handler of the app, so that each of them comes first. Nothing where leave is null
@Composable
fun BackAtTheRootLeaves(leave: (() -> Unit)?) {
    if (leave == null) return
    val current by rememberUpdatedState(leave)
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = { current() })
}
