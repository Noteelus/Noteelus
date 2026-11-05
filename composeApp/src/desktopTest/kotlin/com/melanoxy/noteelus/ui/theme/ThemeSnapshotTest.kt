package com.melanoxy.noteelus.ui.theme

import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test

// Images of the app, written to build/theme-snapshots, for the theme work: the light theme must
// stay pixel for pixel what it was. Compare two runs' folders; this test itself asserts nothing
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

    @Test
    fun snapshots() = runBlocking {
        val (_, notes) = app.folder("Projets", "Idées" to note, "Courses" to "lait")
        app.folder("Archives", "Vieux" to "texte")
        app.noteRepository.noteEditorSession.openNote(notes.first { it.title == "Idées" }.id)
        app.settle()
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.settle(); app.settle(); app.settle()
            File(folder, "app.png").writeBytes(screen.png())
            app.noteeManager.requestSettings()
            app.settle(); app.settle(); app.settle()
            File(folder, "settings.png").writeBytes(screen.png())
        }
    }

    // The dark theme on each background, to look at; the light images above are the guard
    @Test
    fun darkSnapshots() = runBlocking {
        val (_, notes) = app.folder("Projets", "Idées" to note, "Courses" to "lait")
        app.noteRepository.noteEditorSession.openNote(notes.first { it.title == "Idées" }.id)
        app.userPreferencesRepository.setThemeMode(ThemeMode.Dark)
        for (background in DarkBackground.entries) {
            app.userPreferencesRepository.setDarkBackground(background)
            app.settle()
            TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
                app.settle(); app.settle(); app.settle()
                File(folder, "app-dark-${background.name.lowercase()}.png").writeBytes(screen.png())
            }
        }
    }
}
