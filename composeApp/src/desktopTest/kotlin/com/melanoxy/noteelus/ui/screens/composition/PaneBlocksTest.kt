package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDetails.DetailsBodyBottom
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDetails.DetailsOutline
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_insert_block
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_insert
import noteelus.composeapp.generated.resources.composition_menu_move_down
import noteelus.composeapp.generated.resources.composition_menu_move_up
import noteelus.composeapp.generated.resources.composition_move_block
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A block of the pane moves by its handle or its menu, and a + under it inserts what the toolbar does
class PaneBlocksTest {

    private val app = EditorTestApp()

    private val scene = TestScene {
        NoteeTheme {
            CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
        }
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
    ).joinToString("\n")

    private val handle = runBlocking { getString(Res.string.composition_move_block) }
    private val plus = runBlocking { getString(Res.string.composition_insert_block) }
    private val up = runBlocking { getString(Res.string.composition_menu_move_up) }
    private val down = runBlocking { getString(Res.string.composition_menu_move_down) }
    private val editInEditor = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }
    private val insert = runBlocking { getString(Res.string.composition_menu_insert) }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private suspend fun openNote() {
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Dedans deux" } }
    }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun boundsOfText(text: String): Rect = scene.texts.first { it.first == text }.second

    // The pointer comes over the text, and the block's handle and + fade in
    private suspend fun pointAt(text: String) {
        val bounds = boundsOfText(text)
        scene.hoverAt(bounds.center.x, bounds.center.y)
        app.waitUntil("the handle of '$text' shows") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.allBoundsOf(isDescribed(handle)).size == 1
        }
    }

    // The pointer comes into the gap under the text's block, and the + fades in there
    private suspend fun pointUnder(text: String) {
        val bounds = boundsOfText(text)
        scene.hoverAt(bounds.center.x, bounds.bottom + 4f)
        app.waitUntil("the + under '$text' shows") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.allBoundsOf(isDescribed(plus)).size == 1
        }
    }

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }

    private fun TestScene.menuLabels(): List<String> = popupTexts.map { it.first }

    @Test
    fun nothingShowsBesideABlockUntilThePointerIsOverIt() = runBlocking {
        openNote()
        assertEquals(0, scene.allBoundsOf(isDescribed(handle)).size)
        assertEquals(0, scene.allBoundsOf(isDescribed(plus)).size)
        pointAt("Un paragraphe")
        // The handle is in the margin, left of the block, and the + waits for the gap under it
        val text = boundsOfText("Un paragraphe")
        val grip = scene.allBoundsOf(isDescribed(handle)).single()
        assert(grip.right <= text.left + 1f) { "the handle $grip is left of the text $text" }
        assertEquals(0, scene.allBoundsOf(isDescribed(plus)).size)
        pointUnder("Un paragraphe")
        val add = scene.allBoundsOf(isDescribed(plus)).single()
        val list = boundsOfText("pain")
        assert(add.center.y > text.bottom && add.center.y < list.top) { "the + $add is between $text and $list" }
    }

    @Test
    fun aDragByTheHandleMovesTheBlockInOneUndoStep() = runBlocking {
        openNote()
        pointAt("Courses")
        val grip = scene.allBoundsOf(isDescribed(handle)).single()
        val list = boundsOfText("pain")
        // Between the paragraph and the list
        scene.drag(grip.center.x, grip.center.y, grip.center.x, list.top - 6f, steps = 20)
        val moved = note.replace("# Courses\n\nUn paragraphe\n\n", "Un paragraphe\n\n# Courses\n\n")
        app.waitForEditorText(moved)
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun aDropWhereTheBlockIsWritesNothing() = runBlocking {
        openNote()
        pointAt("Un paragraphe")
        val grip = scene.allBoundsOf(isDescribed(handle)).single()
        scene.drag(grip.center.x, grip.center.y, grip.center.x, grip.center.y + 6f, steps = 10)
        app.settle()
        assertEquals(note, app.editorText)
    }

    @Test
    fun thePlusInsertsWhatTheToolbarDoesUnderTheBlock() = runBlocking {
        openNote()
        pointUnder("Un paragraphe")
        scene.clickOn(isDescribed(plus))
        // The titles and the lists under one entry each, the other kinds as they are: the whole
        // list shows in the app's first window, 600 dp high, without scrolling
        val kinds = listOf(getString(PaneInsertKind.Text.label), getString(PaneInsertFamily.Title.label), getString(PaneInsertFamily.List.label)) +
            PaneInsertKind.entries.filter { it.family == null && it != PaneInsertKind.Text }.map { getString(it.label) }
        app.waitUntil("the + menu shows ${kinds}, it shows ${scene.menuLabels()}") {
            scene.clockMillis += 100
            scene.popupCount == 1 && scene.menuLabels() == kinds
        }
        assertEquals(13, kinds.size)
        assertTrue(scene.popupTexts.all { it.second.top >= 24f && it.second.bottom <= 600f - 24f }, "the list is cut by the window: ${scene.popupTexts}")
        scene.clickOn(isText(getString(PaneInsertKind.Divider.label)))
        app.waitForEditorText(note.replace("Un paragraphe\n\n", "Un paragraphe\n\n---\n\n"))
        undo()
        app.waitForEditorText(note)
    }

    // The gap under a section's last block is the gap under the section too: it shows a + for each,
    // the block's indented as the block is
    @Test
    fun theGapUnderASectionsLastBlockHasAPlusForEach() = runBlocking {
        openNote()
        val inner = boundsOfText("Dedans deux")
        val divider = getString(PaneInsertKind.Divider.label)
        suspend fun insertWith(choose: (List<Rect>) -> Rect) {
            // Under the section's outline, which runs the body's padding under its last block
            scene.hoverAt(inner.center.x, inner.bottom + DetailsBodyBottom.value + DetailsOutline.value + 4f)
            app.waitUntil("two + show, ${scene.allBoundsOf(isDescribed(plus)).size} do") {
                scene.clockMillis += 100
                scene.renderFrame()
                scene.allBoundsOf(isDescribed(plus)).size == 2
            }
            val chosen = choose(scene.allBoundsOf(isDescribed(plus)).sortedBy { it.left })
            scene.clickAt(chosen.center.x, chosen.center.y)
            app.waitUntil("the + menu is open") {
                scene.clockMillis += 100
                scene.popupCount == 1 && scene.allBoundsOf(isText(divider)).isNotEmpty()
            }
            scene.clickOn(isText(divider))
        }
        insertWith { it.last() }
        app.waitForEditorText(note.replace("Dedans deux\n\n:::", "Dedans deux\n\n---\n\n:::"))
        undo()
        app.waitForEditorText(note)
        app.waitUntil("the pane is back") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.popupCount == 0 && scene.texts.none { it.first == "---" } && boundsOfText("Dedans deux") == inner
        }
        insertWith { it.first() }
        app.waitForEditorText("$note\n---\n")
    }

    // A block dragged to the bottom edge scrolls the pane, and lands under a block that was out of
    // sight when the drag began
    @Test
    fun aBlockDraggedToTheEdgeScrollsThePane() = runBlocking {
        val long = (0..39).joinToString("\n\n") { "Ligne %02d".format(it) } + "\n"
        val (folder, notes) = app.folder("Folder", "Long" to long)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(long)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Ligne 00" } }
        // The list draws only the lines it shows
        val lastInSight = scene.texts.filter { it.first.startsWith("Ligne") }.maxOf { it.first.removePrefix("Ligne ").toInt() }
        val firstOutOfSight = "Ligne %02d".format(lastInSight + 1)
        pointAt("Ligne 00")
        val grip = scene.allBoundsOf(isDescribed(handle)).single()
        val edge = androidx.compose.ui.geometry.Offset(grip.center.x, 592f)
        scene.drag(listOf(grip.center, edge, edge, edge), steps = 30)
        app.waitUntil("Ligne 00 lands under $firstOutOfSight, the note is ${app.editorText.take(80)}…") {
            val text = app.editorText
            text != long && text.indexOf("Ligne 00") > text.indexOf(firstOutOfSight)
        }
        assertEquals(long.length, app.editorText.length)
    }

    @Test
    fun aBlockInASectionMovesUpFromItsMenuInsideItsSection() = runBlocking {
        openNote()
        val inner = boundsOfText("Dedans deux")
        scene.rightClickAt(inner.center.x, inner.center.y)
        app.waitUntil("the block's menu shows Monter and Descendre, it shows ${scene.menuLabels()}") {
            scene.clockMillis += 100
            scene.popupCount == 1 && scene.menuLabels() == listOf(up, down, insert, editInEditor)
        }
        scene.clickOn(isText(up))
        app.waitForEditorText(note.replace("Dedans un\n\nDedans deux", "Dedans deux\n\nDedans un"))
    }

    // A move chosen on an older text writes nothing, even where the block's own lines are unchanged
    @Test
    fun aMoveOnAnOlderTextWritesNothing() = runBlocking {
        openNote()
        val session = app.noteRepository.noteEditorSession
        val older = note.replace("# Courses", "# Coursez")
        val parts = com.melanoxy.noteelus.notee.parseNoteeBlocks(older).filter { it !is com.melanoxy.noteelus.notee.NoteeBlock.Blank }
        var written = true
        app.ui { written = session.writePaneMove(app.bufferId, older, parts[2].start until parts[2].end, parts[1].start until parts[1].end, after = false) }
        assertFalse(written)
        app.settle()
        assertEquals(note, app.editorText)
    }

    // The text and the picture of one paragraph are one block: no + between them, and Descendre on
    // its text moves the whole paragraph
    @Test
    fun aParagraphWithAPictureMovesAsOneBlock() = runBlocking {
        val withPicture = "Texte avant\n![photo](absente.png)\nTexte après\n\nFin\n"
        val (folder, notes) = app.folder("Folder", "Photo" to withPicture)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(withPicture)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Fin" } }
        val before = boundsOfText("Texte avant")
        scene.hoverAt(before.center.x, before.bottom + 4f)
        repeat(5) { scene.clockMillis += 100; scene.renderFrame(); app.settle() }
        assertEquals(0, scene.allBoundsOf(isDescribed(plus)).size, "no + between the text and the picture")
        scene.rightClickAt(before.center.x, before.center.y)
        app.waitUntil("the menu shows Descendre") {
            scene.clockMillis += 100
            scene.popupCount == 1 && scene.menuLabels().contains(down)
        }
        scene.clickOn(isText(down))
        app.waitForEditorText("Fin\n\nTexte avant\n![photo](absente.png)\nTexte après\n")
    }

    // A note of a newer version is read-only in the pane: no handle shows
    @Test
    fun aNoteOfANewerVersionShowsNoHandle() = runBlocking {
        val newer = "::notee{v=99}\n\n# Titre\n\nTexte\n"
        val (folder, notes) = app.folder("Folder", "Newer" to newer)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(newer)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Texte" } }
        val text = boundsOfText("Texte")
        scene.hoverAt(text.center.x, text.center.y)
        repeat(5) { scene.clockMillis += 100; scene.renderFrame(); app.settle() }
        assertEquals(0, scene.allBoundsOf(isDescribed(handle)).size)
    }

    private suspend fun moveFromItsMenu(text: String, label: String) {
        val bounds = boundsOfText(text)
        scene.rightClickAt(bounds.center.x, bounds.center.y)
        app.waitUntil("the menu of '$text' shows $label, it shows ${scene.menuLabels()}") {
            scene.clockMillis += 100
            scene.popupCount == 1 && scene.menuLabels().contains(label)
        }
        scene.clickOn(isText(label))
        app.waitUntil("the menu is closed") { scene.clockMillis += 100; scene.popupCount == 0 }
    }

    // A block's Monter and Descendre follow its neighbours: the block under the title moved away,
    // the title's Descendre goes under the block that came there, not under the one that left
    @Test
    fun aBlocksMenuMovesFollowItsNewNeighbours() = runBlocking {
        openNote()
        moveFromItsMenu("Un paragraphe", down)
        val once = note.replace("Un paragraphe\n\n- [ ] pain\n\n", "- [ ] pain\n\nUn paragraphe\n\n")
        app.waitForEditorText(once)
        app.waitUntil("the pane shows the list above the paragraph") {
            boundsOfText("pain").top < boundsOfText("Un paragraphe").top
        }
        moveFromItsMenu("Courses", down)
        app.waitForEditorText(once.replace("# Courses\n\n- [ ] pain\n\n", "- [ ] pain\n\n# Courses\n\n"))
    }

    // The gap under a section's last block shows the section's + after a move made another block
    // the last one: under the new last block, not under the one that moved up
    @Test
    fun theSectionsPlusFollowsItsNewLastBlock() = runBlocking {
        val mixed = "Avant\n\n:::details[Section]{open}\n\nDedans un\n\n- [ ] dedans\n\n:::\n"
        val (folder, notes) = app.folder("Folder", "Mixed" to mixed)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(mixed)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "dedans" } }
        moveFromItsMenu("dedans", up)
        app.waitForEditorText(mixed.replace("Dedans un\n\n- [ ] dedans\n\n", "- [ ] dedans\n\nDedans un\n\n"))
        app.waitUntil("the pane shows the list above the paragraph") {
            boundsOfText("dedans").top < boundsOfText("Dedans un").top
        }
        val last = boundsOfText("Dedans un")
        // Under the section's outline, which runs the body's padding under its last block
        scene.hoverAt(last.center.x, last.bottom + DetailsBodyBottom.value + DetailsOutline.value + 4f)
        app.waitUntil("two + show under 'Dedans un', ${scene.allBoundsOf(isDescribed(plus))} do") {
            scene.clockMillis += 100
            scene.renderFrame()
            val pluses = scene.allBoundsOf(isDescribed(plus))
            pluses.size == 2 && pluses.all { it.center.y > last.bottom }
        }
    }

    // The handle and the + fade out as they faded in, instead of going at once
    @Test
    fun theHandleAndThePlusFadeOut() = runBlocking {
        openNote()
        suspend fun pointerLeavesAndFadesOut(label: String) {
            repeat(10) { scene.clockMillis += 100; scene.renderFrame() }
            // Below the last block, where no block is
            scene.hoverAt(400f, 590f)
            scene.renderFrame()
            scene.clockMillis += 60
            scene.renderFrame()
            assertEquals(1, scene.allBoundsOf(isDescribed(label)).size, "'$label' is still there in the middle of its fade")
            app.waitUntil("'$label' is gone") {
                scene.clockMillis += 100
                scene.renderFrame()
                scene.allBoundsOf(isDescribed(label)).isEmpty()
            }
        }
        pointAt("Un paragraphe")
        pointerLeavesAndFadesOut(handle)
        pointUnder("Un paragraphe")
        pointerLeavesAndFadesOut(plus)
    }
}
