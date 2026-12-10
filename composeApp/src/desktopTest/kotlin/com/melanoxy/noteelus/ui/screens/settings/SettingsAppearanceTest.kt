package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// Réglages' Langue, Thème, Fond sombre and Couleur d'accent each store what is clicked
class SettingsAppearanceTest {

    private val app = EditorTestApp()
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun TestScene.tap(matches: (SemanticsNode) -> Boolean) {
        scrollIntoView(matches)
        clickOn(matches)
    }

    @Test
    fun eachChoiceIsStored() = runBlocking {
        val preferences = app.userPreferencesRepository
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                )
            }
        }.use { screen ->
            app.settle()
            screen.tap(text("Sombre"))
            app.waitUntil("Sombre is stored") { preferences.userPreferencesFlow.first().themeMode == ThemeMode.Dark }

            screen.tap(text("Encre"))
            app.waitUntil("Encre is stored") { preferences.userPreferencesFlow.first().darkBackground == DarkBackground.Ink }

            screen.tap(described("Violet"))
            app.waitUntil("Violet is stored") { preferences.userPreferencesFlow.first().accentColor == AccentColor.Violet }

            screen.tap(text("Langue"))
            app.waitUntil("language dropdown opens") { screen.boundsOf(text("English")) != null }
            screen.clickOn(text("English"))
            app.waitUntil("English is stored") { preferences.userPreferencesFlow.first().language == AppLanguage.English }
            preferences.setLanguage(AppLanguage.System)
        }
    }

    // « Animer les GIF »: the line under it says the state the switch is in, not one position's
    // rule. On, it read « Désactivé, … » (the Pixel pass, 14 November)
    @Test
    fun theLineUnderAnimerLesGifSaysTheStateItIsIn() = runBlocking<Unit> {
        val preferences = app.userPreferencesRepository
        val on = "Activé, un GIF s'anime dans la note"
        val off = "Désactivé, un GIF montre sa première image"
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                )
            }
        }.use { screen ->
            preferences.setAnimateGifs(true)
            app.settle()
            screen.scrollIntoView(text("Animer les GIF"))
            app.waitUntil("the line of the switch on") { screen.allBoundsOf(text(on)).isNotEmpty() }
            assertTrue(screen.allBoundsOf(text(off)).isEmpty(), "a switch that is on says it is off")

            preferences.setAnimateGifs(false)
            app.waitUntil("the line of the switch off") { screen.allBoundsOf(text(off)).isNotEmpty() }
            assertTrue(screen.allBoundsOf(text(on)).isEmpty(), "a switch that is off says it is on")
            preferences.setAnimateGifs(true)
        }
    }
}
