@file:OptIn(InternalComposeUiApi::class)
@file:Suppress("DEPRECATION")

package com.melanoxy.noteelus.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

// The app has a light theme only: a system in dark mode leaves it light. On desktop
// isSystemInDarkTheme reads LocalSystemTheme, which Compose says it made public by mistake: once it
// is gone, the app run in a JVM of its own on a dark Mac can stand in for it
class LightThemeTest {

    @Test
    fun theThemeKeepsItsLightColorsOnADarkSystem() {
        var colorScheme: ColorScheme? = null
        TestScene {
            CompositionLocalProvider(LocalSystemTheme provides SystemTheme.Dark) {
                NoteeTheme { colorScheme = MaterialTheme.colorScheme }
            }
        }.close()

        assertEquals(LightColors.toString(), colorScheme.toString())
    }

    // App paints its background with the theme, out to the edge of the window
    @Test
    fun theAppStaysLightOnADarkSystem() = runBlocking {
        EditorTestApp().use { app ->
            TestScene {
                CompositionLocalProvider(LocalSystemTheme provides SystemTheme.Dark) {
                    App(AppConfiguration(800.dp, 600.dp))
                }
            }.use { screen ->
                app.settle()

                assertEquals(md_theme_light_surfaceVariant, screen.colorAt(1, 1))
            }
        }
    }
}
