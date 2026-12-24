package com.melanoxy.noteelus.feature.shell.twoPaneLayout

sealed class TwoPaneEvent {
    // The menu button. A phone's drawer covers the button once open, so there it only opens; a
    // tablet's panel leaves the button in sight, and the button sends it away too
    object ToggleDrawerOpening : TwoPaneEvent()
    // The explorer is needed in sight (a note to reveal in it): opens, never closes
    object OpenDrawer : TwoPaneEvent()
    object CloseDrawer : TwoPaneEvent()
}