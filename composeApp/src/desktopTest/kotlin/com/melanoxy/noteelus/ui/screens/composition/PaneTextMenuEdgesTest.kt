@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_text_formula
import noteelus.composeapp.generated.resources.composition_text_value
import noteelus.composeapp.generated.resources.toolbar_link
import noteelus.composeapp.generated.resources.toolbar_text_color
import org.jetbrains.compose.resources.getString
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The menu of a text being typed in, in the smallest window the app has (440 by 480 dp), opened by
// the window's right and bottom edges (the backlog's row R): the row of the marks is whole, no entry
// is cut, and no menu leaves the window
class PaneTextMenuEdgesTest {

    private class TestClipboard : Clipboard {
        private val awtClipboard = java.awt.datatransfer.Clipboard("PaneTextMenuEdgesTest").apply { setContents(StringSelection("collé"), null) }
        override val nativeClipboard get() = awtClipboard
        override suspend fun getClipEntry(): ClipEntry? = awtClipboard.getContents(null)?.let { ClipEntry(it) }
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            (clipEntry?.nativeClipEntry as? Transferable)?.let { awtClipboard.setContents(it, null) }
        }
    }

    private val app = EditorTestApp()
    private val scene = TestScene(WIDTH, HEIGHT) {
        ProvideNoteeContextMenus {
            CompositionLocalProvider(LocalClipboard provides TestClipboard()) {
                NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private fun isDescribed(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }

    private val window = Rect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat())

    private fun assertInTheWindow(what: String, bounds: Rect) {
        assertTrue(bounds.width > 0 && bounds.height > 0, "$what has no size: $bounds")
        assertTrue(bounds.left >= 0 && bounds.top >= 0 && bounds.right <= window.right && bounds.bottom <= window.bottom, "$what leaves the window: $bounds")
    }

    // A note whose last paragraph is by the bottom of the window, long enough to reach its right edge
    private val last = "La dernière ligne de la note, assez longue pour le bord"
    private val note = (1..9).joinToString("\n\n") { "Paragraphe $it" } + "\n\n::var[Loyer]{loyer=820}\n\n" + last

    private suspend fun typeInTheLast() {
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane shows the last paragraph") { scene.renderFrame(); scene.texts.any { it.first == last } }
        val atRest = scene.texts.first { it.first == last }.second
        assertTrue(atRest.bottom > HEIGHT - 160, "the last paragraph is not by the bottom: $atRest")
        scene.clickAt(atRest.right - 1f, atRest.center.y)
        app.waitUntil("the last paragraph is typed in") { scene.renderFrame(); scene.focusedFieldText == last }
    }

    private suspend fun rightClickByTheEdges(until: () -> Boolean) {
        val field = scene.textFields.first { it.first == last }.second
        // By the right edge of the window, on the text's line
        scene.rightClickAt(WIDTH - 24f, field.y)
        app.waitUntil("the menu is open, it shows ${scene.popupTexts.map { it.first }}") { scene.clockMillis += 100; scene.renderFrame(); until() }
        repeat(3) { scene.clockMillis += 1_000; scene.renderFrame() }
    }

    @Test
    fun aSelectionsMenuByTheEdgesOfTheSmallestWindowIsWhole() = runBlocking {
        typeInTheLast()
        scene.selectInFocusedField(3, 11)
        scene.renderFrame()
        val bold = getString(PaneMark.Bold.label)
        rightClickByTheEdges { scene.allBoundsOf(isDescribed(bold)).isNotEmpty() }
        File(PICTURES, "selection.png").writeBytes(scene.png())
        // The eight buttons of the row, each whole, side by side on one line
        val labels = PaneMark.entries.map { getString(it.label) } + getString(Res.string.toolbar_link)
        val buttons = labels.map { label -> label to scene.allBoundsOf(isDescribed(label)).single() }
        buttons.forEach { (label, bounds) -> assertInTheWindow("the button $label", bounds) }
        assertEquals(1, buttons.map { it.second.top }.distinct().size, "the buttons are on several lines: $buttons")
        val byPlace = buttons.map { it.second }.sortedBy { it.left }
        byPlace.zipWithNext { a, b -> assertTrue(a.right <= b.left, "two buttons overlap: $a and $b") }
        assertTrue(byPlace.all { it.width == byPlace[0].width && it.height == byPlace[0].height }, "a button is cut: $byPlace")
        // Every entry under it
        val texts = scene.popupTexts
        assertTrue(texts.any { it.first == getString(Res.string.toolbar_text_color) } && texts.any { it.first == getString(Res.string.composition_menu_edit_in_editor) }, "the menu shows ${texts.map { it.first }}")
        texts.forEach { (label, bounds) -> assertInTheWindow("the entry $label", bounds) }
        // A button is over another paragraph of the pane: its click is the menu's alone, and the text
        // typed in keeps the caret
        val (_, button) = buttons.first()
        assertTrue(scene.texts.any { it.first.startsWith("Paragraphe") && it.second.top < button.center.y && button.center.y < it.second.bottom }, "no paragraph is under the button")
        scene.clickAt(button.center.x, button.center.y)
        app.waitForEditorText(note.replace("dernière", "**dernière**"))
        app.waitUntil("the menu is closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupCount == 0 }
        assertEquals(last, scene.focusedFieldText)
    }

    @Test
    fun aCaretsMenuAndItsListOfFieldsByTheEdgesOfTheSmallestWindowAreWhole() = runBlocking {
        typeInTheLast()
        val formula = getString(Res.string.composition_text_formula)
        rightClickByTheEdges { scene.popupTexts.any { it.first == formula } }
        // The names of the fields open beside it
        val value = getString(Res.string.composition_text_value)
        val entry = scene.popupTexts.first { it.first == value }.second
        scene.clickAt(entry.center.x, entry.center.y)
        app.waitUntil("the names of the fields show, the menus show ${scene.popupTexts.map { it.first }}") { scene.clockMillis += 100; scene.renderFrame(); scene.popupTexts.any { it.first == "loyer" } }
        repeat(3) { scene.clockMillis += 1_000; scene.renderFrame() }
        File(PICTURES, "caret.png").writeBytes(scene.png())
        scene.popupTexts.forEach { (label, bounds) -> assertInTheWindow("the entry $label", bounds) }
    }

    private companion object {
        const val WIDTH = 440
        const val HEIGHT = 480
        // To look at, as the other pictures of the menus
        val PICTURES = File("build/right-click-pictures/edges").apply { mkdirs() }
    }
}
