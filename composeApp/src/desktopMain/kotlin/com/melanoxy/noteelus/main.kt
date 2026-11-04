package com.melanoxy.noteelus

import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.local.database.databaseFile
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.services.SaveOnExit
import com.melanoxy.noteelus.di.initKoin
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory

fun main() {
    // Clear database first, before anything else
    //clearDatabaseForDevelopment()

    // Cmd+Q, the Dock's Quit and a kill never close the window: the hook saves for them
    val saveOnExit = SaveOnExit()
    Runtime.getRuntime().addShutdownHook(saveOnExit.shutdownHook)

    // Then start your composable application
    application {

        initKoin()

        Window(
            onCloseRequest = { closeWindow(saveOnExit) },
            title = "Noteelus",
        ) {
            val windowState = rememberWindowState()

            App(
                appConfiguration = AppConfiguration(
                    screenWidthInDp = windowState.size.width,
                    screenHeightInDp = windowState.size.height,
                    platformSettings = FileKitPlatformSettings(this.window),
                )
            )
        }
    }
}

// The red button. The window waits for the save, which is bounded, then the app exits
fun ApplicationScope.closeWindow(saveOnExit: SaveOnExit) {
    try {
        saveOnExit.save()
    } finally {
        exitApplication()
    }
}

// todo for now i don't know how to clean the database
fun clearDatabaseForDevelopment() {
    val dbFile = databaseFile()
    if (dbFile.exists()) {
        dbFile.delete()
    }
}