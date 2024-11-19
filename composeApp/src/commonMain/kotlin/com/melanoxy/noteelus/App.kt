package com.melanoxy.noteelus

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.*
import com.melanoxy.noteelus.di.viewModelModule
import com.melanoxy.noteelus.ui.components.navigation.AppNavigation
import com.melanoxy.noteelus.ui.components.navigation.Navigator
import org.koin.compose.KoinApplication
import org.koin.compose.LocalKoinScope

@Composable
fun App() {
    KoinApplication({ modules(viewModelModule) }) {
        MaterialTheme {
            val navigator = LocalKoinScope.current.get<Navigator>()
            AppNavigation(navigator = navigator)
        }
    }
}