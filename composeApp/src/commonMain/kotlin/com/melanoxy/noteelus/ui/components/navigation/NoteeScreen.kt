package com.melanoxy.noteelus.ui.components.navigation

sealed class NoteeScreen(val route: String) {
    data object Space : NoteeScreen("space")
    data object Editor : NoteeScreen("editor")
    data object Main : NoteeScreen("main")
}