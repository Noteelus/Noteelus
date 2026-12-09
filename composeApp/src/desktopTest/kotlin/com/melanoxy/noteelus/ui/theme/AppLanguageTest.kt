package com.melanoxy.noteelus.ui.theme

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// Réglages' language changes the app's text at once, and Système gives the device's back
class AppLanguageTest {

    private val app = EditorTestApp()
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun frenchDevice() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun restore() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    @Test
    fun theFooterFollowsTheChosenLanguage() = runBlocking {
        val (_, notes) = app.folder("Dossier", "Note" to "un deux trois")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.settle()
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            fun footerSays(word: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains(word) } == true
            } != null

            app.waitUntil("the device's French") { footerSays("mots") }

            app.userPreferencesRepository.setLanguage(AppLanguage.English)
            app.waitUntil("English once chosen") { footerSays("words") && !footerSays("mots") }

            app.userPreferencesRepository.setLanguage(AppLanguage.French)
            app.waitUntil("French once chosen") { footerSays("mots") }

            app.userPreferencesRepository.setLanguage(AppLanguage.English)
            app.waitUntil("English again") { footerSays("words") }

            app.userPreferencesRepository.setLanguage(AppLanguage.Spanish)
            app.waitUntil("Spanish once chosen") { footerSays("palabras") }

            app.userPreferencesRepository.setLanguage(AppLanguage.Portuguese)
            app.waitUntil("Portuguese once chosen") { footerSays("palavras") }

            app.userPreferencesRepository.setLanguage(AppLanguage.Russian)
            app.waitUntil("Russian once chosen") { footerSays("слова") }

            app.userPreferencesRepository.setLanguage(AppLanguage.Turkish)
            app.waitUntil("Turkish once chosen") { footerSays("kelime") }

            app.userPreferencesRepository.setLanguage(AppLanguage.Chinese)
            app.waitUntil("Chinese once chosen") { footerSays("个词") }

            app.userPreferencesRepository.setLanguage(AppLanguage.System)
            app.waitUntil("Système gives the device's French back") { footerSays("mots") }
        }
    }
}
