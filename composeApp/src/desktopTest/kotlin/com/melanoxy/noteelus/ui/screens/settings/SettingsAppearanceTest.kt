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

            screen.tap(text("English"))
            app.waitUntil("English is stored") { preferences.userPreferencesFlow.first().language == AppLanguage.English }
            preferences.setLanguage(AppLanguage.System)
        }
    }
}
