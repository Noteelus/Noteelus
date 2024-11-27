package com.melanoxy.noteelus.ui.navigation

sealed class NoteeScreen(val route: String) {
    data object Space : NoteeScreen("space")
    data object Editor : NoteeScreen("editor")
    data object Main : NoteeScreen("main")

    companion object {
        fun fromRoute(route: String): NoteeScreen =
            when (route) {
                Space.route -> Space
                Editor.route -> Editor
                Main.route -> Main
                else -> throw IllegalArgumentException("Route not found: $route")
            }
    }

}