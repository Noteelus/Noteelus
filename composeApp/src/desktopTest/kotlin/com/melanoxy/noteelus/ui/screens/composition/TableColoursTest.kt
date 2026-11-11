package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_graph_color_red
import noteelus.composeapp.generated.resources.composition_graph_color_blue
import noteelus.composeapp.generated.resources.composition_table_colour
import noteelus.composeapp.generated.resources.composition_table_row
import noteelus.composeapp.generated.resources.composition_table_row_delete
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The colours of a table's cells in the pane: drawn as a soft tint in both themes, chosen from the
// menus as one step, and kept by typing and by a copy and paste inside the app
class TableColoursTest {

    private val app = EditorTestApp()
    private var opened = 0
    private var scene: TestScene? = null

    // The tests never touch the system's clipboard, which the person and the other apps share
    private val clipboard = object : ClipboardManager {
        @Volatile
        var text: String? = null

        override fun getText(): AnnotatedString? = text?.let { AnnotatedString(it) }
        override fun setText(annotatedString: AnnotatedString) {
            text = annotatedString.text
        }
    }

    // The pane's texts take their colours from the app's own setting, so it is set too
    private suspend fun sceneIn(themeMode: ThemeMode): TestScene {
        app.userPreferencesRepository.setThemeMode(themeMode)
        app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
        return TestScene {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                ProvideNoteeContextMenus {
                    NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
                        CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                    }
                }
            }
        }.also { scene = it }
    }

    @AfterTest
    fun close() {
        scene?.close()
        app.close()
    }

    private suspend fun TestScene.openNote(text: String, shown: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the table is drawn") { texts.any { it.first == shown } }
    }

    private fun TestScene.cell(shown: String) = texts.first { it.first == shown }.second

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    // The menu fades out with the scene's clock, which only moves when a check moves it
    private suspend fun TestScene.waitForTheMenuToGo() {
        app.waitUntil("the menu is gone") {
            clockMillis += 100
            popupCount == 0
        }
    }

    private fun near(a: Color, b: Color, by: Float = 0.03f) =
        abs(a.red - b.red) < by && abs(a.green - b.green) < by && abs(a.blue - b.blue) < by

    // The colour over a background at this alpha, as the cell paints it
    private fun over(background: Color, color: Color, alpha: Float) = Color(
        background.red + (color.red - background.red) * alpha,
        background.green + (color.green - background.green) * alpha,
        background.blue + (color.blue - background.blue) * alpha,
    )

    private val drawn = "| Quoi | Prix |\n|---|---|\n| Musée {bg=red} | 12 |\n| Café | 3 |"

    // Each coloured cell is a soft wash of its colour over the card, a plain cell is the card, and the
    // header keeps its own grey under its colour
    private fun checkTheTint(themeMode: ThemeMode) = runBlocking {
        val colors = if (themeMode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors()
        val alpha = if (themeMode == ThemeMode.Dark) 0.26f else 0.16f
        with(sceneIn(themeMode)) {
            openNote(drawn, "Musée")
            // The padding of a cell, 8 dp, between its edge and its text: a pixel there is its background
            fun backgroundOf(shown: String) = cell(shown).let { colorAt(it.left.toInt() - 4, it.center.y.toInt()) }
            app.waitUntil("the coloured cell is a soft red, it is ${backgroundOf("Musée")}") {
                near(backgroundOf("Musée"), over(colors.cardBg, PhoenixRedColor, alpha))
            }
            assertTrue(near(backgroundOf("Café"), colors.cardBg), "a plain cell is the card, it is ${backgroundOf("Café")}")
            assertEquals("Musée", texts.first { it.first == "Musée" }.first, "the group is not shown")
        }
    }

    @Test
    fun aColouredCellIsASoftTintInTheLightTheme() = checkTheTint(ThemeMode.Light)

    @Test
    fun aColouredCellIsASoftTintInTheDarkTheme() = checkTheTint(ThemeMode.Dark)

    private val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |\n| Thé | 1 |"

    // A real sequence: « Couleur » > red on a selection of two cells, a key typed in one of them,
    // « Ligne » > « Supprimer la ligne » on another row, then three undos, each giving back the note
    // as it was one step before
    @Test
    fun aSelectionColouredThenAKeyThenARowDeletedThenThreeUndos() = runBlocking {
        with(sceneIn(ThemeMode.Light)) {
            openNote(note, "Musée")
            drag(cell("Musée").center, cell("12").center)
            app.waitUntil("the anchor has the focus") { textFields.singleOrNull()?.first == "Musée" }
            app.settle()
            val colour = getString(Res.string.composition_table_colour)
            val red = getString(Res.string.composition_graph_color_red)
            val anchor = textFields.first { it.first == "Musée" }.second
            rightClickAt(anchor.x, anchor.y)
            app.waitUntil("the selection's menu is open") { popupTexts.any { it.first == colour } }
            clickOn(isText(colour))
            app.waitUntil("the colours are open") { boundsOf(isDescribed(red)) != null }
            clickOn(isDescribed(red))
            val coloured = note.replace("| Musée | 12 |", "| Musée {bg=red} | 12 {bg=red} |")
            app.waitForEditorText(coloured)
            waitForTheMenuToGo()

            // The cell with the focus shows its text alone, and what is typed keeps the colour
            clickAt(cell("12").center.x, cell("12").center.y)
            app.waitUntil("the cell has the focus, it shows '$focusedFieldText'") { focusedFieldText == "12" }
            typeText("5")
            val typed = coloured.replace("| 12 {bg=red} |", "| 125 {bg=red} |")
            app.waitForEditorText(typed)

            val row = getString(Res.string.composition_table_row)
            val rowDelete = getString(Res.string.composition_table_row_delete)
            rightClickAt(cell("Café").center.x, cell("Café").center.y)
            app.waitUntil("the cell's menu is open") { popupTexts.any { it.first == row } }
            clickOn(isText(row))
            app.waitUntil("the row's entries are open") { popupTexts.any { it.first == rowDelete } }
            clickOn(isText(rowDelete))
            val deleted = typed.replace("| Café | 3 |\n", "")
            app.waitForEditorText(deleted)
            waitForTheMenuToGo()

            clickAt(cell("Musée").center.x, cell("Musée").center.y)
            app.waitUntil("the cell has the focus, it shows '$focusedFieldText'") { focusedFieldText == "Musée" }
            pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(typed)
            pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(coloured)
            pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(note)
            app.settle()
            assertEquals(note, app.editorText)
        }
    }

    // A colour changes no text, and the selection's anchor still gets the focus back: the keys undo
    // it at once, with no click first
    @Test
    fun aColourChosenFromTheMenuIsUndoneAtOnceByTheKeys() = runBlocking {
        with(sceneIn(ThemeMode.Light)) {
            openNote(note, "Musée")
            drag(cell("Musée").center, cell("12").center)
            app.waitUntil("the anchor has the focus") { textFields.singleOrNull()?.first == "Musée" }
            app.settle()
            val colour = getString(Res.string.composition_table_colour)
            val red = getString(Res.string.composition_graph_color_red)
            val anchor = textFields.first { it.first == "Musée" }.second
            rightClickAt(anchor.x, anchor.y)
            app.waitUntil("the selection's menu is open") { popupTexts.any { it.first == colour } }
            clickOn(isText(colour))
            app.waitUntil("the colours are open") { boundsOf(isDescribed(red)) != null }
            clickOn(isDescribed(red))
            app.waitForEditorText(note.replace("| Musée | 12 |", "| Musée {bg=red} | 12 {bg=red} |"))
            waitForTheMenuToGo()
            app.waitUntil("the anchor has the focus again, it shows '$focusedFieldText'") { focusedFieldText == "Musée" }
            pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(note)
        }
    }

    // A cell on its own has « Couleur » first in its menu: the colour goes on that cell alone, and the
    // cell takes the focus, so that the keys undo it at once
    @Test
    fun aLoneCellIsColouredFromItsOwnMenuAndUndoneByTheKeys() = runBlocking {
        with(sceneIn(ThemeMode.Light)) {
            openNote(note, "Musée")
            val colour = getString(Res.string.composition_table_colour)
            val blue = getString(Res.string.composition_graph_color_blue)
            rightClickAt(cell("12").center.x, cell("12").center.y)
            app.waitUntil("the cell's menu is open") { popupTexts.any { it.first == colour } }
            clickOn(isText(colour))
            app.waitUntil("the colours are open") { boundsOf(isDescribed(blue)) != null }
            clickOn(isDescribed(blue))
            app.waitForEditorText(note.replace("| Musée | 12 |", "| Musée | 12 {bg=blue} |"))
            waitForTheMenuToGo()
            app.waitUntil("the cell has the focus, it shows '$focusedFieldText'") { focusedFieldText == "12" }
            pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(note)
        }
    }

    // Cells copied in the app paste back with their colours; the same cells from another app keep
    // the colours of the cells they land on; a cut empties the cells and keeps their colours
    @Test
    fun aCopyAndPasteInsideTheAppKeepsTheColours() = runBlocking {
        val coloured = "| Quoi | Prix |\n|---|---|\n| Musée {bg=red} | 12 |\n| Café | 3 {bg=green} |\n| Thé | 1 |"
        with(sceneIn(ThemeMode.Light)) {
            openNote(coloured, "Musée")
            drag(cell("Musée").center, cell("12").center)
            app.waitUntil("the anchor has the focus") { textFields.singleOrNull()?.first == "Musée" }
            app.settle()
            pressKey(Key.C, withCommandKey = true)
            app.waitUntil("the cells are copied") { clipboard.text == "Musée\t12" }

            clickAt(cell("Café").center.x, cell("Café").center.y)
            app.waitUntil("the cell has the focus, it shows '$focusedFieldText'") { focusedFieldText == "Café" }
            pressKey(Key.V, withCommandKey = true)
            val pasted = coloured.replace("| Café | 3 {bg=green} |", "| Musée {bg=red} | 12 |")
            app.waitForEditorText(pasted)
            app.settle()

            // Text from another app, the same as the copy's but for one letter
            clipboard.text = "Thés\t2"
            clickAt(cell("Thé").center.x, cell("Thé").center.y)
            app.waitUntil("the cell has the focus, it shows '$focusedFieldText'") { focusedFieldText == "Thé" }
            pressKey(Key.V, withCommandKey = true)
            val foreign = pasted.replace("| Thé | 1 |", "| Thés | 2 |")
            app.waitForEditorText(foreign)
            app.settle()

            val first = texts.first { it.first == "Musée" }.second
            drag(first.center, Offset(cell("12").center.x, first.center.y))
            app.waitUntil("the anchor has the focus") { textFields.firstOrNull()?.first == "Musée" }
            app.settle()
            pressKey(Key.X, withCommandKey = true)
            app.waitForEditorText(foreign.replaceFirst("| Musée {bg=red} | 12 |", "| {bg=red} |  |"))
        }
    }
}
