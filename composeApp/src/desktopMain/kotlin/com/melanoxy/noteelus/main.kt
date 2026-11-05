package com.melanoxy.noteelus

import java.awt.Desktop
import org.koin.mp.KoinPlatform
import kotlinx.coroutines.flow.map
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.window.MacTitleBar
import com.melanoxy.noteelus.ui.window.MacTitleBarHeight
import com.melanoxy.noteelus.ui.window.drawUnderTheMacTitleBar
import com.melanoxy.noteelus.ui.window.isMac
import com.melanoxy.noteelus.ui.window.toggleAlwaysOnTop
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.unit.dp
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

    // Koin starts once, here: the application block below runs again each time the pin changes,
    // and a second start throws and closes the app
    initKoin()
    val koin = KoinPlatform.getKoin()

    application {

        // The pin and Réglages keep the window above the others; the setting stays on this device
        val alwaysOnTop by remember {
            koin.get<UserPreferencesRepository>().userPreferencesFlow.map { it.noteeIsAlwaysOnTop }
        }.collectAsState(initial = false)

        // The Mac's app menu gets « Réglages… » with Cmd+, as every Mac app does
        LaunchedEffect(Unit) {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_PREFERENCES)) {
                Desktop.getDesktop().setPreferencesHandler { koin.get<NoteeManager>().requestSettings() }
            }
        }

        // Hoisted so the Mac's band can tell when the window is in full screen
        val windowState = rememberWindowState()

        Window(
            onCloseRequest = { closeWindow(saveOnExit) },
            title = "Noteelus",
            state = windowState,
            alwaysOnTop = alwaysOnTop,
        ) {
            val scope = rememberCoroutineScope()
            val app = @Composable {
                App(
                    appConfiguration = AppConfiguration(
                        // Dialogs are sized on the first window, 800 by 600, whatever its size now
                        screenWidthInDp = 800.dp,
                        screenHeightInDp = 600.dp,
                        platformSettings = FileKitPlatformSettings(this.window),
                    )
                )
            }

            if (isMac()) {
                // The app draws under the Mac's title bar, which keeps its three buttons, and the pin
                // sits at its right end. In full screen macOS hides the bar, and the band goes too
                remember { window.drawUnderTheMacTitleBar() }
                val isFullScreen = windowState.placement == WindowPlacement.Fullscreen
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().padding(top = if (isFullScreen) 0.dp else MacTitleBarHeight)) { app() }
                    if (!isFullScreen) {
                        NoteeTheme {
                            MacTitleBar(
                                isAlwaysOnTop = alwaysOnTop,
                                onTogglePin = {
                                    scope.launch { koin.get<UserPreferencesRepository>().toggleAlwaysOnTop() }
                                },
                            )
                        }
                    }
                }
            } else {
                app()
            }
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