package com.melanoxy.noteelus.feature.shell.twoPaneLayout

sealed class TwoPaneEvent {
    object ToggleDrawerOpening : TwoPaneEvent()
    object CloseDrawer : TwoPaneEvent()
}