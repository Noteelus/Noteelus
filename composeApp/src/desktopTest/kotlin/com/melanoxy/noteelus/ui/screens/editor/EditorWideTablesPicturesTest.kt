package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.EditorResultsWay
import com.melanoxy.noteelus.ui.screens.editor.EditorWideTablesTest.Companion.OWNERS_NOTE
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// The owner's table of 13 November in the editor, as pictures in both themes for him to look at,
// written to build/editor-tables: wider than the editor beside the pane and on a phone, cut to its
// width and scrolled (wide-*), and the results of its formulas shown the way chosen (chosen-*) and
// the other way (alternative-*)
class EditorWideTablesPicturesTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private val out = File("build/editor-tables").apply { mkdirs() }

    private fun scene(width: Int, height: Int, theme: ThemeMode, way: EditorResultsWay) = TestScene(width = width * 2, height = height * 2, density = 2f) {
        NoteeTheme(themeMode = theme) {
            val colors = Notee.colors
            LaunchedEffect(colors) { app.appearanceState.publish(colors) }
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, height.dp)) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                    editorResults = app.compositionViewModel.editorResultsStateFlow,
                    resultsWay = way,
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

    private suspend fun picture(name: String, width: Int, height: Int, theme: ThemeMode, way: EditorResultsWay, caret: Int, shows: (String) -> Boolean) {
        scene(width, height, theme, way).use { screen ->
            val (folder, notes) = app.folder("Dossier ${noteCount++}", "Refonte" to OWNERS_NOTE)
            app.ui { app.clickNote(folder, notes.single()) }
            app.waitForEditorText(OWNERS_NOTE)
            screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
            app.select(TextRange(caret))
            val shown = runCatching { app.waitUntil("the editor shows what $name should", 10_000) { screen.renderFrame(); screen.shownText()?.let(shows) == true } }
            app.settle()
            screen.renderFrame()
            println("$name-${theme.name.lowercase()}:\n${screen.shownText()}")
            shown.getOrThrow()
            File(out, "$name-${theme.name.lowercase()}.png").writeBytes(screen.png())
        }
    }

    @Test
    fun picturesInBothThemes() = runBlocking {
        val inText = OWNERS_NOTE.indexOf("de travail")
        val inEtat = OWNERS_NOTE.indexOf("En retard") + "En retard".length
        val inReste = OWNERS_NOTE.indexOf("=prévus - passés", OWNERS_NOTE.indexOf("| Paiement")) + 4
        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            // Beside the pane: cut, at its start then scrolled to the caret in État
            picture("wide-desktop", 640, 400, theme, EditorResultsWay.After, inText) { "→ 25" in it && "Responsable" in it && "État" !in it }
            picture("wide-desktop-scrolled", 640, 400, theme, EditorResultsWay.After, inEtat) { "En retard" in it && "| Lot" !in it }
            // A phone
            picture("wide-phone", 360, 640, theme, EditorResultsWay.After, inReste) { "=pré" in it && "| Lot" !in it && "→ 25" in it }
            // The results, the editor alone and wide enough for the whole table, and on a phone
            picture("chosen-desktop", 1_240, 400, theme, EditorResultsWay.After, inText) { "→ 9" in it && "État" in it }
            picture("chosen-phone", 360, 640, theme, EditorResultsWay.After, inText) { "→ 25" in it }
            picture("alternative-desktop", 1_240, 400, theme, EditorResultsWay.InPlace, inReste) { "=prévus - passés" in it && "**25 jours**" in it }
            picture("alternative-phone", 360, 640, theme, EditorResultsWay.InPlace, inReste) { "**25 jours**" in it }
        }
        assertTrue(File(out, "chosen-desktop-dark.png").length() > 0)
    }
}
