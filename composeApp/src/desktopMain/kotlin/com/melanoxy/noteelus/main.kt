package com.melanoxy.noteelus

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.di.initKoin

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
fun main() = application {
    initKoin()
    Window(
        onCloseRequest = ::exitApplication,
        title = "Notee",
        //undecorated = true,
    ) {

        val windowState = rememberWindowState()

        App(
            appConfiguration = AppConfiguration(
                windowSizeClass = calculateWindowSizeClass(),
                screenWidthInDp = windowState.size.width,
                screenHeightInDp = windowState.size.height
            )
        )

    }

}