package com.melanoxy.noteelus.ui.components.navigation

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

interface Navigator {
    suspend fun navigateTo(route: String)
    suspend fun navigateBack()
    val navigationAction: SharedFlow<NavigationAction>
}

class NavigatorImpl : Navigator {
    private val _navigationAction = MutableSharedFlow<NavigationAction>()
    override val navigationAction = _navigationAction.asSharedFlow()

    override suspend fun navigateTo(route: String) {
        _navigationAction.emit(NavigationAction.Navigate(route))
    }

    override suspend fun navigateBack() {
        _navigationAction.emit(NavigationAction.Back)
    }
}

sealed class NavigationAction {
    data class Navigate(val destination: String) : NavigationAction()
    data object Back : NavigationAction()
}