package com.melanoxy.noteelus.ui.navigation

import androidx.navigation.NavHostController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

interface Navigator { //todo more possibility on navigation (backstack handling)
    suspend fun navigateTo(route: String)
    suspend fun navigateBack()
    fun setNavController(navHostController: NavHostController)
    fun getCurrentScreen(): NoteeScreen

    val navigationAction: SharedFlow<NavigationAction>
}

class NavigatorImpl : Navigator {

    private val _navigationAction = MutableSharedFlow<NavigationAction>()
    override val navigationAction = _navigationAction.asSharedFlow()

    private lateinit var navController: NavHostController

    override suspend fun navigateTo(route: String) {
        _navigationAction.emit(NavigationAction.Navigate(route))
    }

    override suspend fun navigateBack() {
        _navigationAction.emit(NavigationAction.Back)
    }

    override fun setNavController(navHostController: NavHostController) {
        navController = navHostController
    }

    override fun getCurrentScreen(): NoteeScreen {
        return navController.currentDestination?.route?.let {
            NoteeScreen.fromRoute(it)
        } ?: NoteeScreen.Space
    }

}

sealed class NavigationAction {
    data class Navigate(val destination: String) : NavigationAction()
    data object Back : NavigationAction()
}