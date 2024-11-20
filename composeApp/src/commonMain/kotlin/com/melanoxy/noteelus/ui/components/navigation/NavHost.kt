package com.melanoxy.noteelus.ui.components.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.melanoxy.noteelus.ui.screens.editor.EditorRoute
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.NoteeMainRoute
import com.melanoxy.noteelus.ui.screens.space.SpaceRoute

import kotlinx.coroutines.flow.collectLatest

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    navigator: Navigator
) {
    val navController = rememberNavController()

    LaunchedEffect(Unit) {
        navigator.navigationAction.collectLatest { action ->
            when (action) {
                is NavigationAction.Navigate -> navController.navigate(action.destination)
                NavigationAction.Back -> navController.popBackStack()
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = NoteeScreen.Space.route,
        modifier = modifier
    ) {

        composable(NoteeScreen.Space.route) {
            SpaceRoute()
        }

        composable(NoteeScreen.Editor.route){
            EditorRoute()
        }

        composable(NoteeScreen.Main.route){
            NoteeMainRoute()
        }

    }
}
