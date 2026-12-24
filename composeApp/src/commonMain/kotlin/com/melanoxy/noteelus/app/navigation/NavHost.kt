package com.melanoxy.noteelus.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.NoteeMainRoute

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    // App keeps it above the lock: the screens' ViewModels and the back stack outlive a lock
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = "main",
        modifier = modifier,
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(0)
            ) + fadeIn(
                initialAlpha = 0.3f,
                animationSpec = tween(0)
            )
        },
        exitTransition = {
            fadeOut(animationSpec = tween(0)) +
                scaleOut(animationSpec = tween(0), targetScale = 0.9f)
        }
    ) {
        composable("main") {
            NoteeMainRoute()
        }
    }
}
