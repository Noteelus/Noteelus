package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// « Modifier dans l'éditeur »: the editor's cursor goes to the start of the block's text, and the
// note itself is not touched
class PaneEditInEditorTest {

    private val app = EditorTestApp()

    @AfterTest
    fun close() = app.close()

    private suspend fun openNote(text: String, itemCount: Int) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane has drawn $itemCount items") { app.renderedItems.size == itemCount }
    }

    private fun editItem(kind: String, rank: Int = 0) {
        fun flat(items: List<CompositionItem>): List<CompositionItem> =
            items.flatMap { listOf(it) + ((it as? CompositionItem.Details)?.let { d -> flat(d.items) } ?: emptyList()) }
        val item = flat(app.renderedItems).first { it.key.endsWith(":$kind:$rank") }
        app.compositionViewModel.compositionUiState.onEditInEditor(item.key)
    }

    private suspend fun assertCursorAt(offset: Int) {
        app.waitUntil("the cursor is at $offset") { app.cursor == offset }
        assertEquals(offset, app.selection.end, "the cursor is a point, not a selection")
    }

    @Test
    fun aTitleTakesTheCursorToItsHash() = runBlocking {
        val note = "Intro\n\n## Courses\n\nSuite"
        openNote(note, itemCount = 3)

        editItem("title")

        assertCursorAt(note.indexOf("## Courses"))
        assertEquals(note, app.editorText)
    }

    @Test
    fun aTableTakesTheCursorToItsFirstLine() = runBlocking {
        val note = "Avant\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\nAprès"
        openNote(note, itemCount = 3)

        editItem("table")

        assertCursorAt(note.indexOf("| a | b |"))
    }

    @Test
    fun aTableTakesTheCursorToItsCaptionLineWhenItHasOne() = runBlocking {
        val note = "Avant\n\nTable: Budget\n| a | b |\n|---|---|\n| 1 | 2 |"
        openNote(note, itemCount = 2)

        editItem("table")

        assertCursorAt(note.indexOf("Table: Budget"))
    }

    @Test
    fun aBlockAfterAFencedCodeBlockIsNotShiftedByTheFence() = runBlocking {
        val note = "```kotlin\nval a = 1\n\n# Pas un titre\n```\n\n# Vrai titre\n\nFin"
        openNote(note, itemCount = 3)

        editItem("title")

        assertCursorAt(note.indexOf("# Vrai titre"))
        editItem("code")
        assertCursorAt(0)
    }

    @Test
    fun anItemInsideASectionTakesTheCursorToItsOwnLine() = runBlocking {
        val note = ":::details[Plus]\nUn\n\n## Dedans\n:::\n\nFin"
        openNote(note, itemCount = 2)

        editItem("title")

        assertCursorAt(note.indexOf("## Dedans"))
    }

    @Test
    fun anAttachmentTakesTheCursorToTheStartOfItsParagraph() = runBlocking {
        app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/a.pdf"] = byteArrayOf(1)
        val note = "Intro\n\nTexte\n![Reçu](a.pdf)\n\nFin"
        openNote(note, itemCount = 4)

        val attachment = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single()
        app.compositionViewModel.compositionUiState.onEditInEditor(attachment.key)

        assertCursorAt(note.indexOf("Texte"))
    }

    @Test
    fun anUnknownKeyLeavesTheCursorWhereItIs() = runBlocking {
        openNote("# Un\n\nDeux", itemCount = 2)
        app.select(TextRange(6))
        app.waitUntil("the cursor is at 6") { app.cursor == 6 }

        app.compositionViewModel.compositionUiState.onEditInEditor("0:title:7")

        assertEquals(6, app.cursor)
        assertEquals("# Un\n\nDeux", app.editorText)
    }
}
