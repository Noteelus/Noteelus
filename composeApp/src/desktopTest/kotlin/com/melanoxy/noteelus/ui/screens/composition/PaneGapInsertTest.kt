package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.feature.pane.PaneInsertFamily
import com.melanoxy.noteelus.feature.pane.PaneInsertKind
import com.melanoxy.noteelus.feature.pane.PanePlace
import com.melanoxy.noteelus.feature.pane.toolbarWrite
import com.melanoxy.noteelus.feature.pane.writePaneInsert
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_edit_in_editor
import com.melanoxy.noteelus.core.resources.composition_menu_insert
import com.melanoxy.noteelus.core.resources.composition_table_column_delete
import com.melanoxy.noteelus.core.resources.toolbar_word_title
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A right click, or a long press, where the rendered pane shows no block (the backlog's row R): in
// the gap between two blocks, under the last block, on a note with no block. The list of « Insérer »
// opens there, the one of the + of that gap, and what is chosen is written there in one step of
// Annuler
class PaneGapInsertTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    // Set before the scene is first used: the pane knows at its first drawing whether it is a phone's
    private var isTouch = false

    // High enough for the whole list of « Insérer », which scrolls in a lower window
    private val scene by lazy {
        TestScene(height = 800) {
            CompositionLocalProvider(LocalPaneIsTouch provides isTouch) {
                NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
            }
        }
    }

    private fun label(kind: PaneInsertKind) = runBlocking { getString(kind.label) }
    private fun label(family: PaneInsertFamily) = runBlocking { getString(family.label) }
    private val editInEditor = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private val note = listOf(
        "# Courses",
        "",
        "Un paragraphe",
        "",
        "- [ ] pain",
        "",
        ":::details[Section]{open}",
        "",
        "Dedans un",
        "",
        "Dedans deux",
        "",
        ":::",
        "",
        "Fin",
    ).joinToString("\n")

    private suspend fun open(text: String = note, shows: String? = "Fin") {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        if (shows != null) app.waitUntil("the pane shows '$shows', it shows ${scene.texts.map { it.first }}") { scene.renderFrame(); scene.texts.any { it.first == shows } }
        else app.waitUntil("the pane is built") { scene.renderFrame(); app.compositionViewModel.placeAfter(null) != null }
        // An empty note under a finger opens a line with the caret, and the pane scrolls to it: a touch
        // while it scrolls only stops it
        repeat(3) { app.settle(); scene.clockMillis += 1_000; scene.renderFrame() }
    }

    private fun isText(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
    private fun boundsOfText(text: String) = scene.texts.first { it.first == text }.second
    private fun menuLabels(): List<String> = scene.popupTexts.map { it.first }

    // A right click, or a long press, at this point of the pane: the list opens
    private suspend fun openTheListAt(at: Offset) {
        if (isTouch) scene.touch(listOf(at), isLongPress = true) else scene.rightClickAt(at.x, at.y)
        app.waitUntil("the list of Insérer is open, it shows ${menuLabels()}") {
            scene.clockMillis += 100; scene.renderFrame(); label(PaneInsertKind.Divider) in menuLabels()
        }
    }

    // The kind, under its family when it has one, from the open list
    private suspend fun choose(kind: PaneInsertKind) {
        kind.family?.let { family ->
            scene.clickOn(isText(label(family)))
            app.waitUntil("the list shows ${label(kind)}") { scene.clockMillis += 100; label(kind) in menuLabels() }
        }
        val entry = scene.popupTexts.last { it.first == label(kind) }.second
        scene.clickAt(entry.center.x, entry.center.y)
        app.waitUntil("the menus are closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupCount == 0 }
    }

    // The gap under the block that shows this text
    private fun gapUnder(text: String): Offset = boundsOfText(text).let { Offset(it.left + 40f, it.bottom + 4f) }

    @Test
    fun aRightClickInAGapOpensTheListAloneAndWritesThere() = runBlocking {
        open()
        openTheListAt(gapUnder("Un paragraphe"))
        // The list of the +, and nothing of a block's menu
        assertFalse(editInEditor in menuLabels(), "the menu shows ${menuLabels()}")
        assertEquals(1, scene.popupCount)
        choose(PaneInsertKind.Divider)
        val written = note.replace("Un paragraphe\n\n", "Un paragraphe\n\n---\n\n")
        app.waitForEditorText(written)
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    @Test
    fun aRightClickInTheGapBelowAnEmptyLineOpensTheListAndWritesThere() = runBlocking {
        val text = "### Bugs\n\n- un\n- deux\n\n\n### Inspiration"
        open(text, shows = "Inspiration")
        val inspiration = boundsOfText("Inspiration")
        openTheListAt(Offset(inspiration.left + 40f, inspiration.top - 3f))
        assertFalse(editInEditor in menuLabels(), "the menu shows ${menuLabels()}")
        assertEquals(1, scene.popupCount)
        choose(PaneInsertKind.Divider)
        app.waitForEditorText("### Bugs\n\n- un\n- deux\n\n---\n\n### Inspiration")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(text)
    }

    // A gap between two blocks of a section is the section's: the block goes inside it, and the
    // section's own menu stays closed
    @Test
    fun aGapInsideASectionWritesInsideIt() = runBlocking {
        open()
        openTheListAt(gapUnder("Dedans un"))
        assertEquals(1, scene.popupCount, "the section's menu opened too: ${menuLabels()}")
        choose(PaneInsertKind.Heading2)
        val title = getString(Res.string.toolbar_word_title)
        app.waitForEditorText(note.replace("Dedans un\n\n", "Dedans un\n\n## $title\n\n"))
        val section = parseNoteeBlocks(app.editorText).filterIsInstance<NoteeBlock.Container>().single()
        assertEquals(3, section.blocks.count { it !is NoteeBlock.Blank }, "the title is inside the section: ${section.blocks}")
    }

    // Under the last block, the block is the note's new end; Texte opens the line a click there
    // opens, ready to be typed in
    @Test
    fun underTheLastBlockTheBlockIsTheNewEnd() = runBlocking {
        open()
        val fin = boundsOfText("Fin")
        val under = Offset(fin.left + 40f, fin.bottom + 60f)
        openTheListAt(under)
        choose(PaneInsertKind.Code)
        app.waitForEditorText("$note\n\n```\n```")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)

        openTheListAt(under)
        choose(PaneInsertKind.Text)
        app.waitUntil("a new line under « Fin » takes the caret") { scene.renderFrame(); scene.focusedFieldText == "" }
        scene.typeText("Après")
        app.waitForEditorText("$note\n\nAprès")
    }

    @Test
    fun aLongPressOffersItToAFinger() = runBlocking {
        isTouch = true
        open()
        openTheListAt(gapUnder("Un paragraphe"))
        choose(PaneInsertKind.Divider)
        app.waitForEditorText(note.replace("Un paragraphe\n\n", "Un paragraphe\n\n---\n\n"))
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
        // Under the last block too, and the finger's lifting opens no line there
        val fin = boundsOfText("Fin")
        openTheListAt(Offset(fin.left + 40f, fin.bottom + 60f))
        assertEquals(null, scene.focusedFieldText, "the long press opened a line under the last block")
        choose(PaneInsertKind.Divider)
        app.waitForEditorText("$note\n\n---")
    }

    // A note of a newer Notee is only read by the pane: its gaps offer nothing
    @Test
    fun aNoteOfANewerNoteeOffersNothingInItsGaps() = runBlocking {
        val text = "::notee{v=99}\n\nUn paragraphe\n\nFin"
        open(text)
        scene.rightClickAt(gapUnder("Un paragraphe").x, gapUnder("Un paragraphe").y)
        val fin = boundsOfText("Fin")
        scene.rightClickAt(fin.left + 40f, fin.bottom + 60f)
        repeat(5) { scene.clockMillis += 200; scene.renderFrame(); Thread.sleep(40) }
        assertEquals(0, scene.popupCount, "a menu opened: ${menuLabels()}")
    }

    // Whatever asks, nothing is inserted into a note of a newer Notee, under a block or as its first:
    // the same calls write into a note of this Notee
    @Test
    fun nothingIsInsertedIntoANoteOfANewerNoteeWhateverAsks() = runBlocking {
        for ((index, version) in listOf("::notee{v=99}\n\n", "").withIndex()) {
            val text = version + "Un paragraphe\n\nFin"
            val (folder, notes) = app.folder("Version $index", "Note" to text)
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText(text)
            app.waitUntil("the pane shows 'Fin'") { scene.renderFrame(); scene.texts.any { it.first == "Fin" } && app.renderedItems.isNotEmpty() }
            val last = app.renderedItems.last().key
            app.ui { app.compositionViewModel.insertInPane(last, PaneInsertKind.Divider) }
            if (version.isEmpty()) {
                app.waitForEditorText("$text\n\n---")
            } else {
                app.settle()
                assertEquals(null, app.compositionViewModel.placeAfter(last))
                assertEquals(text, app.editorText, "a divider was written into a note of a newer Notee")
            }
        }
    }

    // ---- A NOTE WITH NO BLOCK ----

    private val notesWithNoBlock = listOf("", "\n\n", "\r\n\r\n", "  \n")

    // A right click on a note with no block: the list, and the block is its first
    @Test
    fun onANoteWithNoBlockTheBlockIsItsFirst() = runBlocking {
        for ((index, text) in notesWithNoBlock.withIndex()) {
            val (_, notes) = app.folder("Empty $index", "Note" to text)
            session.openNote(notes.single().id)
            app.waitForEditorText(text)
            app.waitUntil("the pane is built on note $index") { scene.renderFrame(); app.compositionViewModel.placeAfter(null)?.text == text }
            openTheListAt(Offset(200f, 200f))
            choose(PaneInsertKind.Table)
            app.waitUntil("a table is the first block of '$text', the note is '${app.editorText}'") {
                parseNoteeBlocks(app.editorText).filter { it !is NoteeBlock.Blank }.singleOrNull() is NoteeBlock.Table
            }
            app.ui { session.undo(app.bufferId) }
            app.waitForEditorText(text)
        }
    }

    @Test
    fun aLongPressOnANoteWithNoBlockOffersItToAFinger() = runBlocking {
        isTouch = true
        open("", shows = null)
        openTheListAt(Offset(200f, 200f))
        choose(PaneInsertKind.Divider)
        app.waitForEditorText("---")
    }

    // Every kind written at once, into every note with no block: one valid block of its kind, the
    // cursor in it, and Annuler gives the note back in one step. Texte writes nothing: the menu opens
    // a line to type in instead, as a click there does
    @Test
    fun eachKindWritesOneValidBlockIntoANoteWithNoBlock() = runBlocking {
        val kinds = PaneInsertKind.entries.filter { it !in setOf(PaneInsertKind.Text, PaneInsertKind.Picture, PaneInsertKind.File, PaneInsertKind.NoteLink, PaneInsertKind.Whiteboard) }
        for ((index, text) in notesWithNoBlock.withIndex()) {
            val (_, notes) = app.folder("Shape $index", "Note" to text)
            session.openNote(notes.single().id)
            app.waitForEditorText(text)
            for (kind in kinds) {
                val what = "$kind into '${text.replace("\r", "\\r").replace("\n", "\\n")}'"
                val words = kind.words.map { getString(it) }
                var isWritten = false
                app.ui { isWritten = session.writePaneInsert(PanePlace(app.bufferId, text, IntRange.EMPTY), kind.toolbarWrite(words)!!) }
                assertTrue(isWritten, "nothing was written: $what")
                val blocks = parseNoteeBlocks(app.editorText).filter { it !is NoteeBlock.Blank }
                assertEquals(1, blocks.size, "$what gave '${app.editorText}'")
                val cursor = session.editorStateFlow.value.textFieldValue.selection
                assertTrue(cursor.min >= blocks[0].start && cursor.max <= blocks[0].end, "$what: the cursor is at $cursor, the block at ${blocks[0].start}..${blocks[0].end}")
                app.ui { session.undo(app.bufferId) }
                assertEquals(text, app.editorText, "Annuler after $what")
            }
        }
        // A note that has a block takes nothing this way: the + of a block writes there
        val (_, notes) = app.folder("Full", "Note" to "Fin")
        session.openNote(notes.single().id)
        app.waitForEditorText("Fin")
        var isWritten = true
        app.ui { isWritten = session.writePaneInsert(PanePlace(app.bufferId, "Fin", IntRange.EMPTY), PaneInsertKind.Divider.toolbarWrite(emptyList())!!) }
        assertFalse(isWritten)
        assertEquals("Fin", app.editorText)
    }

    // ---- A TABLE'S CELL ----

    // A cell keeps the table's own menu, its row and its column, and « Insérer » writes under the
    // table, as from the table's own menu
    @Test
    fun aCellsMenuOffersInsererUnderTheTable() = runBlocking {
        val text = "Avant\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\nAprès"
        open(text, shows = "Après")
        for (cell in listOf("1", "a")) {
            val bounds = boundsOfText(cell)
            scene.rightClickAt(bounds.center.x, bounds.center.y)
            val insert = getString(Res.string.composition_menu_insert)
            app.waitUntil("the cell's menu offers $insert, it shows ${menuLabels()}") { scene.clockMillis += 100; scene.renderFrame(); insert in menuLabels() }
            // What destroys stays last
            val labels = menuLabels()
            assertTrue(labels.indexOf(insert) == labels.size - 1 || labels.last().startsWith(getString(Res.string.composition_table_column_delete)), "the menu shows $labels")
            scene.clickOn(isText(insert))
            app.waitUntil("the list shows ${label(PaneInsertKind.Divider)}") { scene.clockMillis += 100; label(PaneInsertKind.Divider) in menuLabels() }
            choose(PaneInsertKind.Divider)
            app.waitForEditorText(text.replace("| 1 | 2 |\n\n", "| 1 | 2 |\n\n---\n\n"))
            app.ui { session.undo(app.bufferId) }
            app.waitForEditorText(text)
        }
    }
}
