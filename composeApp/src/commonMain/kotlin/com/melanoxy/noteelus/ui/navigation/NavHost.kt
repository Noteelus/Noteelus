package com.melanoxy.noteelus.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.melanoxy.noteelus.ui.screens.composition.CompositionRoute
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
    navigator.setNavController(navController)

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
        modifier = modifier,
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(0) // Set duration to 0 for immediate transition
            ) + fadeIn(
                initialAlpha = 0.3f,
                animationSpec = tween(0) // Set duration to 0 for immediate transition
            )
        },
        exitTransition = {
            fadeOut(animationSpec = tween(0)) + // Set duration to 0 for immediate transition
                    scaleOut(animationSpec = tween(0), targetScale = 0.9f) // Set duration to 0 for immediate transition
        }
    ) {

        composable(NoteeScreen.Space.route) {
            SpaceRoute()
        }

        composable(NoteeScreen.Editor.route){
            EditorRoute()
        }

        composable(NoteeScreen.Composition.route){
            CompositionRoute()
        }

        composable(NoteeScreen.Main.route){
            NoteeMainRoute()
        }

    }
}
