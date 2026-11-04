package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.foundation.focusGroup
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties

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
