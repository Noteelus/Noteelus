package com.melanoxy.noteelus.ui.navigation

sealed class NoteeScreen(val route: String) {
    data object Main : NoteeScreen("main")

    companion object {
        fun fromRoute(route: String): NoteeScreen =
            when (route) {
                Main.route -> Main
                else -> throw IllegalArgumentException("Route not found: $route")
            }
    }

}