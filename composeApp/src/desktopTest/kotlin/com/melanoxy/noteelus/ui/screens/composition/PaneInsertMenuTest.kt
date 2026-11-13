package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_insert_bullet_list
import noteelus.composeapp.generated.resources.composition_insert_divider
import noteelus.composeapp.generated.resources.composition_insert_numbered_list
import noteelus.composeapp.generated.resources.composition_insert_picture
import noteelus.composeapp.generated.resources.composition_insert_text
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_insert
import noteelus.composeapp.generated.resources.toolbar_blockquote
import noteelus.composeapp.generated.resources.toolbar_checkbox
import noteelus.composeapp.generated.resources.toolbar_code
import noteelus.composeapp.generated.resources.toolbar_collapsed_section
import noteelus.composeapp.generated.resources.toolbar_field
import noteelus.composeapp.generated.resources.toolbar_graph
import noteelus.composeapp.generated.resources.toolbar_heading_1
import noteelus.composeapp.generated.resources.toolbar_heading_2
import noteelus.composeapp.generated.resources.toolbar_heading_3
import noteelus.composeapp.generated.resources.toolbar_table
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Verifies the Rendered Pane Right-Click "Insérer" (Insert) menu (Milestone 3 / Batch R):
// right clicking a rendered block displays "Insérer" alongside "Modifier dans l'éditeur",
// expanding it shows the complete catalog of blocks identical to the toolbar / PaneBlockPlus,
// selecting an item splices the block immediately after the target item, and undo reverts in a single step.
class PaneInsertMenuTest {

    private val app = EditorTestApp()

    private val scene = TestScene {
        NoteeTheme {
            CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
        }
    }

    private val note = listOf(
        "# Titre principal",
        "",
        "Premier paragraphe",
        "",
        "Deuxieme paragraphe",
    ).joinToString("\n")

    private val realLocale = Locale.getDefault()

    private val insertLabel = runBlocking { getString(Res.string.composition_menu_insert) }
    private val editInEditorLabel = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }
    private val dividerLabel = runBlocking { getString(Res.string.composition_insert_divider) }
    private val quoteLabel = runBlocking { getString(Res.string.toolbar_blockquote) }
    private val codeLabel = runBlocking { getString(Res.string.toolbar_code) }

    @AfterTest
    fun cleanup() {
        Locale.setDefault(realLocale)
        scene.close()
        app.close()
    }

    private suspend fun openNote() {
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Premier paragraphe" } }
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun boundsOfText(text: String): Rect = scene.texts.first { it.first == text }.second

    private fun TestScene.menuLabels(): List<String> =
        popupTexts.map { it.first }.filterNot { it.startsWith("⌘") || it.startsWith("Ctrl+") }

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
    private fun redo() = app.ui { app.noteRepository.noteEditorSession.redo(app.bufferId) }

    @Test
    fun rightClickOnRenderedItemShowsInsertSubmenuAlongsideEditInEditor() = runBlocking {
        openNote()
        val paragraph = boundsOfText("Premier paragraphe")
        scene.rightClickAt(paragraph.center.x, paragraph.center.y)

        app.waitUntil("the menu is open and contains Insérer and Modifier dans l'éditeur") {
            scene.clockMillis += 100
            scene.popupCount >= 1 &&
                scene.menuLabels().contains(insertLabel) &&
                scene.menuLabels().contains(editInEditorLabel)
        }
    }

    @Test
    fun expandingInsertSubmenuShowsAllToolbarBlockKinds() = runBlocking {
        openNote()
        val paragraph = boundsOfText("Premier paragraphe")
        scene.rightClickAt(paragraph.center.x, paragraph.center.y)

        app.waitUntil("the menu contains Insérer") {
            scene.clockMillis += 100
            scene.menuLabels().contains(insertLabel)
        }

        scene.clickOn(isText(insertLabel))

        val expectedCatalogLabels = PaneInsertKind.entries.map { getString(it.label) }

        app.waitUntil("the insert sub-menu is open with all catalog items: ${expectedCatalogLabels}") {
            scene.clockMillis += 100
            scene.menuLabels().containsAll(expectedCatalogLabels)
        }
    }

    @Test
    fun selectingDividerInsertsBlockAfterItemAndUndoRevertsInOneStep() = runBlocking {
        openNote()
        val paragraph = boundsOfText("Premier paragraphe")
        scene.rightClickAt(paragraph.center.x, paragraph.center.y)

        app.waitUntil("Insérer is visible") { scene.menuLabels().contains(insertLabel) }
        scene.clickOn(isText(insertLabel))

        app.waitUntil("Divider option is visible") { scene.menuLabels().contains(dividerLabel) }
        scene.clickOn(isText(dividerLabel))

        val expectedNote = listOf(
            "# Titre principal",
            "",
            "Premier paragraphe",
            "",
            "---",
            "",
            "Deuxieme paragraphe",
        ).joinToString("\n")

        app.waitForEditorText(expectedNote)

        // Single step undo reverts back to the original note
        undo()
        app.waitForEditorText(note)

        // Redo restores the inserted block
        redo()
        app.waitForEditorText(expectedNote)
    }

    @Test
    fun selectingQuoteInsertsQuoteBlockAfterItem() = runBlocking {
        openNote()
        val paragraph = boundsOfText("Premier paragraphe")
        scene.rightClickAt(paragraph.center.x, paragraph.center.y)

        app.waitUntil("Insérer is visible") { scene.menuLabels().contains(insertLabel) }
        scene.clickOn(isText(insertLabel))

        app.waitUntil("Quote option is visible") { scene.menuLabels().contains(quoteLabel) }
        scene.clickOn(isText(quoteLabel))

        val expectedNote = listOf(
            "# Titre principal",
            "",
            "Premier paragraphe",
            "",
            ">",
            "",
            "Deuxieme paragraphe",
        ).joinToString("\n")

        app.waitForEditorText(expectedNote)

        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun selectingCodeInsertsCodeFenceAfterItem() = runBlocking {
        openNote()
        val paragraph = boundsOfText("Premier paragraphe")
        scene.rightClickAt(paragraph.center.x, paragraph.center.y)

        app.waitUntil("Insérer is visible") { scene.menuLabels().contains(insertLabel) }
        scene.clickOn(isText(insertLabel))

        app.waitUntil("Code option is visible") { scene.menuLabels().contains(codeLabel) }
        scene.clickOn(isText(codeLabel))

        val expectedNote = listOf(
            "# Titre principal",
            "",
            "Premier paragraphe",
            "",
            "```",
            "```",
            "",
            "Deuxieme paragraphe",
        ).joinToString("\n")

        app.waitForEditorText(expectedNote)

        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun bilingualStringsParityBetweenEnglishAndFrench() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        assertEquals("Insérer", getString(Res.string.composition_menu_insert))
        assertEquals("Liste à puces", getString(Res.string.composition_insert_bullet_list))
        assertEquals("Liste numérotée", getString(Res.string.composition_insert_numbered_list))

        Locale.setDefault(Locale.US)
        assertEquals("Insert", getString(Res.string.composition_menu_insert))
        assertEquals("Bullet list", getString(Res.string.composition_insert_bullet_list))
        assertEquals("Numbered list", getString(Res.string.composition_insert_numbered_list))
    }
}
