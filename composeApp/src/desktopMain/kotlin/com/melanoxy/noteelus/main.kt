package com.melanoxy.noteelus

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.di.initKoin
import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME
import java.io.File

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
fun main() {
    // Clear database first, before anything else
    //clearDatabaseForDevelopment()

    // Then start your composable application
    application {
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
}

// todo for now i don't know how to clean the database
fun clearDatabaseForDevelopment() {
    val dbFile = File(System.getProperty("java.io.tmpdir"), NOTEE_DATABASE_NAME)
    if (dbFile.exists()) {
        dbFile.delete()
    }
}