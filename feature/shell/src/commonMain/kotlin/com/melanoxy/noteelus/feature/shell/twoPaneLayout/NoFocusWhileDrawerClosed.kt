package com.melanoxy.noteelus.feature.shell.twoPaneLayout

import androidx.compose.foundation.focusGroup
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties

// True while a mobile drawer covers the main content (open, opening, or still sliding closed).
val LocalIsDrawerOpen = compositionLocalOf { false }

// The closed drawer waits left of the screen, its search bar with it. A field there with the focus
// gets the keyboard of a phone, with nothing in sight to type in, and old Android or a hardware
// keyboard move the focus on by themselves. So while the drawer is closed or closing, what is in
// it cannot have the focus, which it loses as soon as the drawer starts to close, and a search for
// the next one to focus passes it by. The explorer's list holds its rows apart: the focus is
// refused at the drawer's edge for them
@OptIn(ExperimentalMaterialApi::class)
fun Modifier.noFocusWhileDrawerClosed(drawerState: DrawerState): Modifier {
    val isClosed = { drawerState.targetValue == DrawerValue.Closed }
    return focusProperties { onEnter = { if (isClosed()) cancelFocusChange() } }
        .focusGroup()
        .focusProperties { if (isClosed()) canFocus = false }
}

// The same guard for a panel that is not in a drawer: a tablet's panel beside its panes, while it
// is closed and waits out of the window
fun Modifier.noFocusWhile(isBlocked: () -> Boolean): Modifier =
    focusProperties { onEnter = { if (isBlocked()) cancelFocusChange() } }
        .focusGroup()
        .focusProperties { if (isBlocked()) canFocus = false }

// The symmetric guard for the main content behind an open (or sliding) drawer: while the
// drawer covers the screen, nothing behind it can take the focus or open the soft keyboard
// (for example when switching Space in the drawer opens a blank note in the pane behind it).
@OptIn(ExperimentalMaterialApi::class)
fun Modifier.noFocusWhileDrawerOpen(drawerState: DrawerState): Modifier {
    val isOpen = { drawerState.targetValue != DrawerValue.Closed || drawerState.currentValue != DrawerValue.Closed }
    return focusProperties { onEnter = { if (isOpen()) cancelFocusChange() } }
        .focusGroup()
        .focusProperties { if (isOpen()) canFocus = false }
}
