package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.AppLanguageEnvironment
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test

// The dates the app writes follow its own Langue, not the device's
class AppLanguageDateTest {

    private val realLocale = Locale.getDefault()
    private val app = EditorTestApp()

    @AfterTest
    fun restore() {
        app.close()
        Locale.setDefault(realLocale)
    }

    private val date = Regex("""\d{2}:\d{2}$""")

    private fun TestScene.dates(): List<String> {
        val found = mutableListOf<String>()
        allBoundsOf { node ->
            val texts = node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            texts.filter { date.containsMatchIn(it) }.forEach { found += it }
            false
        }
        return found
    }

    @Test
    fun anEnglishAppOnAFrenchDeviceWritesEnglishDatesThenFrenchOnes() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        app.folder("Dossier", "Note" to "1")
        app.userPreferencesRepository.setSortMode(SortMode.Date)
        app.settle()
        val language = mutableStateOf(AppLanguage.English)
        // As App provides it, around the explorer the desktop shows
        TestScene {
            AppLanguageEnvironment(language.value) {
                NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
            }
        }.use { screen ->
            app.waitUntil("an English date shows, ${screen.dates()}") {
                screen.renderFrame()
                screen.dates().any { Regex("""^\d+ [A-Z][a-z]{2} """).containsMatchIn(it) }
            }
            // French by the app's own Langue: the device's, kept once per run, may be another
            language.value = AppLanguage.French
            app.waitUntil("a French date shows again, ${screen.dates()}") {
                screen.renderFrame()
                screen.dates().any { Regex("""^\d+ [a-zé]+\. """).containsMatchIn(it) }
            }
        }
    }
}
