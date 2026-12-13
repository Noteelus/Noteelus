package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.notee.NoteeTableAligner
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.screens.settings.SettingsSection
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.settings_align_tables
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// The editor's tables lined up, as pictures in both themes for a person to look at, written to
// build/editor-tables: a note with two tables before and after, one being typed in with the caret
// in a cell, one too wide for a phone. And Réglages' switch that turns it off and on
class EditorTablesPicturesTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private val out = File("build/editor-tables").apply { mkdirs() }

    private val twoTables = """
        # Novembre

        Table: budget
        | Poste | Prévu | Dépensé |
        |---|---:|---:|
        | Loyer | 950 | 950 |
        | Alimentation | 400 | 372,40 |
        | Transports | 75 | 81,90 |

        Table: courses
        | Article | Qté | Prix (€) | Où |
        |---|:---:|---:|---|
        | Pâtes | 2 | 1,20 | supérette |
        | Café | 1 | 6,50 | |
        | Fruits de saison | 3 | 2,10 | marché |
    """.trimIndent()

    private val tooWide = """
        # Travaux

        | Pièce | Ce qui reste à faire | Devis |
        |---|---|---:|
        | Cuisine | Le plan de travail et la crédence | 1 840 € |
        | Salle de bains | Les joints | 120 € |

        | Qui | Quand |
        |---|---|
        | Paul | lundi |
        | Léa | jeudi |
    """.trimIndent()

    private fun scene(width: Int, height: Int, theme: ThemeMode) = TestScene(width = width * 2, height = height * 2, density = 2f) {
        NoteeTheme(themeMode = theme) {
            // The editor's colours follow the theme, as the app publishes it
            val colors = Notee.colors
            LaunchedEffect(colors) { app.appearanceState.publish(colors) }
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, height.dp)) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                )
            }
        }
    }

    private fun TestScene.shownText(): String? {
        var text: String? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            text = layouts.firstOrNull()?.layoutInput?.text?.text
            text != null
        }
        return text
    }

    private var noteCount = 0

    private suspend fun picture(
        name: String, note: String, width: Int, height: Int, theme: ThemeMode, aligned: Boolean, caret: Int? = null, expected: String?,
        shows: (String) -> Boolean = { it == expected },
    ) {
        app.userPreferencesRepository.setAlignEditorTables(aligned)
        app.waitUntil("the setting is $aligned") { app.userPreferencesRepository.userPreferencesFlow.first().alignEditorTables == aligned }
        scene(width, height, theme).use { screen ->
            val (folder, notes) = app.folder("Dossier ${noteCount++}", name to note)
            app.ui { app.clickNote(folder, notes.single()) }
            app.waitForEditorText(note)
            app.waitUntil("the editor shows\n$expected") { screen.renderFrame(); screen.shownText()?.let(shows) == true }
            if (caret != null) {
                screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
                app.select(TextRange(caret))
            }
            app.settle()
            screen.renderFrame()
            File(out, "$name-${theme.name.lowercase()}.png").writeBytes(screen.png())
        }
    }

    private fun shown(note: String, columns: Int = 1_000) = NoteeTableAligner().shownOf(note, columns)?.text ?: note

    @Test
    fun picturesInBothThemes() = runBlocking {
        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            picture("two-tables-before", twoTables, 560, 330, theme, aligned = false, expected = twoTables)
            picture("two-tables-after", twoTables, 560, 330, theme, aligned = true, expected = shown(twoTables))
            val typing = twoTables.replace("| Alimentation |", "| Alimentation bio |")
            val caret = typing.indexOf("Alimentation bio") + "Alimentation bio".length
            picture("typing-in-a-cell", typing, 560, 330, theme, aligned = true, caret = caret, expected = shown(typing))
            // A phone: the first table would not fit once lined up and is cut to the width, the second
            // fits
            val phone = tooWide.substringAfter("\n\n| Qui")
            picture("too-wide-on-a-phone", tooWide, 300, 400, theme, aligned = true, expected = null) { shownText ->
                shownText.endsWith(shown("| Qui$phone")) && shownText.substringAfter("\n\n").substringBefore("\n\n").lines().let { lines -> lines.size == 4 && lines.map { it.length }.distinct().size == 1 }
            }
        }
        assertTrue(File(out, "two-tables-after-dark.png").length() > 0)
    }

    @Test
    fun reglagesTurnItOffAndOn() = runBlocking {
        val label = getString(Res.string.settings_align_tables)
        val row = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = app.userPreferencesRepository,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.EDITOR),
                )
            }
        }.use { screen ->
            app.settle()
            // On by default
            assertTrue(app.userPreferencesRepository.userPreferencesFlow.first().alignEditorTables)
            screen.scrollIntoView(row)
            screen.clickOn(row)
            app.waitUntil("off is stored") { !app.userPreferencesRepository.userPreferencesFlow.first().alignEditorTables }
            // The switch shows it before the next click, as a person sees it move
            app.waitUntil("the switch shows off") { screen.renderFrame(); screen.toggles.any { it.first == ToggleableState.Off && screen.boundsOf(row)?.contains(it.second) == true } }
            screen.clickOn(row)
            app.waitUntil("on is stored") { app.userPreferencesRepository.userPreferencesFlow.first().alignEditorTables }
        }
    }
}
