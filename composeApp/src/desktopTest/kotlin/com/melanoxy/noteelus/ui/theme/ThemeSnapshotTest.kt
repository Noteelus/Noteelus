package com.melanoxy.noteelus.ui.theme

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.settings_section_about
import noteelus.composeapp.generated.resources.settings_section_notes_and_data
import noteelus.composeapp.generated.resources.settings_section_shortcuts
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test

// Images of the app, written to build/theme-snapshots, for the theme work: the light theme must
// stay pixel for pixel what it was, so compare the light images of two runs (cmp). The dark ones
// are to look at. This test itself asserts nothing
class ThemeSnapshotTest {

    private val app = EditorTestApp()
    private val folder = File("build/theme-snapshots").apply { mkdirs() }

    @AfterTest
    fun closeApp() = app.close()

    private val note = listOf(
        "# Titre",
        "",
        "Du texte avec **gras**, *italique* et un [lien](https://example.com).",
        "",
        "| Quoi | Quand |",
        "|---|---|",
        "| Thème | lundi |",
        "",
        "> Une citation",
        "",
        "- [ ] une tâche",
        "- [x] une autre",
        "",
        "```kotlin",
        "val x = 1 // un commentaire",
        "```",
    ).joinToString("\n")

    // The owner's reference note: every element the rendered pane draws
    private val referenceNote = File("../docs/notee1/final-reference-note.md").readText()

    // The Lottie icons load in the background and then start: give them time to load, then play
    // every animation to its end twice, so an image never depends on how fast a load was
    private suspend fun showTheAnimationsToTheEnd(screen: TestScene) {
        repeat(2) {
            app.settle()
            app.settle()
            screen.clockMillis += 5_000
            app.settle()
        }
    }

    private fun TestScene.save(name: String) = File(folder, "$name.png").writeBytes(png())

    private suspend fun shoot(prefix: String, themeMode: ThemeMode = ThemeMode.Light) {
        val (_, notes) = app.folder("Projets", "Idées" to note, "Courses" to "lait", "Référence" to referenceNote)
        app.folder("Archives", "Vieux" to "texte")
        app.noteRepository.noteEditorSession.openNote(notes.first { it.title == "Idées" }.id)
        app.settle()

        // The whole app, then with the explorer open (the menu at the top of the left bar)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            showTheAnimationsToTheEnd(screen)
            screen.save(prefix)
            screen.clickAt(21f, 24f)
            showTheAnimationsToTheEnd(screen)
            screen.save("$prefix-explorer")
        }

        // Réglages, top to bottom
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.noteeManager.requestSettings()
            showTheAnimationsToTheEnd(screen)
            screen.save("$prefix-settings")
            listOf(
                Res.string.settings_section_notes_and_data,
                Res.string.settings_section_shortcuts,
                Res.string.settings_section_about,
            ).forEachIndexed { index, section ->
                val title = getString(section)
                screen.scrollIntoView { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.equals(title, ignoreCase = true) } == true }
                showTheAnimationsToTheEnd(screen)
                screen.save("$prefix-settings-${index + 1}")
            }
        }

        // The rendered pane alone on the reference note, page by page
        app.noteRepository.noteEditorSession.openNote(notes.first { it.title == "Référence" }.id)
        app.settle()
        TestScene {
            NoteeTheme(themeMode = themeMode) { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            showTheAnimationsToTheEnd(screen)
            screen.save("$prefix-reference-0")
            for (page in 1..5) {
                screen.scrollPage()
                showTheAnimationsToTheEnd(screen)
                screen.save("$prefix-reference-$page")
            }
        }
    }

    // One screen down in the rendered pane's list
    private fun TestScene.scrollPage() = scrollBy({ node -> node.config.getOrNull(SemanticsActions.ScrollBy) != null }, 500f)

    @Test
    fun lightSnapshots() = runBlocking { shoot("light") }

    @Test
    fun graphiteSnapshots() = runBlocking {
        app.userPreferencesRepository.setThemeMode(ThemeMode.Dark)
        app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
        shoot("graphite", ThemeMode.Dark)
    }
}
