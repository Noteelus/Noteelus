package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

sealed class TwoPaneEvent {
    object ToggleDrawerOpening : TwoPaneEvent()
    object CloseDrawer : TwoPaneEvent()
}