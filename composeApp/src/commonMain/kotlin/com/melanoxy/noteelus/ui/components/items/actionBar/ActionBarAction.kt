package com.melanoxy.noteelus.ui.components.items.actionBar

sealed class ActionBarAction {
    object OnToggleDrawerButtonClicked : ActionBarAction()
    object OnToggleSwitchViewButtonClicked : ActionBarAction()
}