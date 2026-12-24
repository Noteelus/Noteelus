package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.noteePaneTextEditOf
import com.melanoxy.noteelus.core.notee.noteeSharedBlocksOf
import com.melanoxy.noteelus.core.notee.noteeSourceEditOf
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.parseNoteeInlineWithMap
import com.melanoxy.noteelus.core.notee.readsAsNoteeParagraphs
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownKey
import com.melanoxy.noteelus.feature.pane.NoteeShownTextEditor
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_edit_in_editor
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Enter in the rendered pane, through the keys of the whole window, in the note the owner was in
// when Enter did nothing (13 November): « Idées en vrac », the pane alone and beside the editor. At
// every caret of every text, then the keys that come faster than the pane: two Enters or a letter
// and Enter in one frame, Enter right after a click or a menu, Enter while the pane reads the note
class PaneEnterTest {

    // A pane that reads the note slowly, for the keys typed while it reads
    @Volatile
    private var readingMillis = 0L

    private val app = EditorTestApp(notePaneParser = { text ->
        if (readingMillis > 0) Thread.sleep(readingMillis)
        noteeSharedBlocksOf(text)
    })
    private val session = app.noteRepository.noteEditorSession
    private var scene: TestScene? = null

    @AfterTest
    fun close() {
        scene?.close()
        app.close()
    }

    private val note = listOf(
        "# Idées en vrac",
        "",
        "- Repeindre la chambre en :u[vert sauge] -> demander des échantillons",
        "- ~~Acheter une perceuse~~ empruntée à Paul",
        "- Planter des :hl[tulipes] avant le 15 novembre",
        "- Une appli pour les recettes ?",
        "  - scanner les fiches papier",
        "  - les trier par saison",
        "- Réparer le vélo : `pneu arrière`, `frein avant`",
        "",
        "Lu sur le site de [l'ADEME](https://www.ademe.fr) : baisser le chauffage d'un degré fait économiser environ 7 % d'énergie.",
        "",
        "---",
        "",
        "*Ce qui est rayé est réglé.*",
        "",
        "",
    ).joinToString("\n")

    private val italic = "Ce qui est rayé est réglé."
    private val tulipes = "Planter des tulipes avant le 15 novembre"

    // The window as the owner had it: 800 by 600, the pane alone; or wider, beside the editor
    private suspend fun launch(mode: LayoutMode, text: String = note, width: Int = 800, height: Int = 600): TestScene {
        app.userPreferencesRepository.setLayout(mode, DesktopLayout())
        // Named otherwise in the explorer and the tabs, where its title would show beside the pane's
        val (folder, notes) = app.folder("Démo", "La note" to text)
        val launched = TestScene(width, height) { App(AppConfiguration(width.dp, height.dp)) }.also { scene = it }
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane is drawn") { launched.renderFrame(); launched.texts.any { it.first == italic } }
        return launched
    }

    private val field get() = scene!!.focusedFieldText

    // Frames drawn one after the other until it is so: the pane reads the note off the main thread
    private fun until(what: () -> String, timeoutMillis: Long = 3_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMillis
        while (true) {
            scene!!.renderFrame()
            if (condition()) return
            if (System.currentTimeMillis() > end) throw AssertionError("Timed out waiting until ${what()}")
            Thread.sleep(1)
        }
    }

    private fun boundsOf(shown: String) = scene!!.texts.firstOrNull { it.first == shown }?.second

    // A click just after the end of the text that shows this, or at its start
    private fun clickIn(shown: String, atTheEnd: Boolean) {
        until({ "'$shown' is drawn" }) { boundsOf(shown) != null }
        val bounds = boundsOf(shown)!!
        if (atTheEnd) scene!!.clickAt(bounds.right - 2, bounds.bottom - 4) else scene!!.clickAt(bounds.left + 1, bounds.top + 6)
        val caret = if (atTheEnd) shown.length else 0
        until({ "the caret is at $caret of '$shown', the field shows '$field' at ${scene!!.focusedFieldSelection}" }) {
            field == shown && scene!!.focusedFieldSelection == TextRange(caret)
        }
    }

    // Annuler until the note is what it was, and the pane has read it again
    private fun undoTo(text: String) {
        repeat(4) { if (app.editorText != text) app.ui { session.undo(app.bufferId) } }
        assertEquals(text, app.editorText, "Annuler did not give the note back")
        until({ "the pane reads the note again" }) { app.compositionViewModel.compositionUiState.paneBuiltText() == text }
    }

    private fun show(text: String) = text.replace("\r", "\\r").replace("\n", "\\n")

    // ---- THE OWNER'S CASE ----

    // The caret at the end of the last block, a paragraph all in italics: Enter writes a line end
    // after the closing *, and the letter typed next lands on that new line, out of the italics
    private fun enterAtTheEndOfTheItalicParagraph(mode: LayoutMode, ending: String) = runBlocking {
        val before = note.substringBefore("*Ce qui")
        val text = "$before*$italic*$ending"
        launch(mode, text)
        clickIn(italic, atTheEnd = true)
        scene!!.pressKey(Key.Enter)
        app.waitForEditorText("$before*$italic*\n$ending")
        scene!!.typeText("Z")
        app.waitForEditorText("$before*$italic*\nZ$ending")
        until({ "the paragraph shows the new line, it shows '${show(field ?: "")}'" }) { field == "$italic\nZ" }
        assertEquals(TextRange(italic.length + 2), scene!!.focusedFieldSelection)
    }

    @Test
    fun enterAtTheEndOfTheItalicParagraphInThePaneAlone() = enterAtTheEndOfTheItalicParagraph(LayoutMode.Rendered, "\n\n")

    @Test
    fun enterAtTheEndOfTheItalicParagraphThatEndsTheNote() = enterAtTheEndOfTheItalicParagraph(LayoutMode.Rendered, "\n")

    @Test
    fun enterAtTheEndOfTheItalicParagraphBesideTheEditor() = enterAtTheEndOfTheItalicParagraph(LayoutMode.Advanced, "\n\n")

    // Under the last block, the empty paragraph a click below everything opens, which the note does
    // not hold yet: Enter writes its first line end, the caret on the line under it, and the letter
    // typed next lands there
    @Test
    fun enterInTheParagraphOpenedBelowTheLastBlock() = runBlocking {
        launch(LayoutMode.Rendered, height = 1000)
        until({ "the pane is laid out" }) { boundsOf(italic) != null }
        scene!!.clickAt(400f, 990f)
        until({ "the paragraph opened below has the caret, the field shows '${field?.let(::show)}'" }) { field == "" }
        assertEquals(note, app.editorText)
        scene!!.pressKey(Key.Enter)
        app.waitForEditorText(note + "\n")
        until({ "the paragraph shows its first line end, it shows '${field?.let(::show)}'" }) { field == "\n" }
        assertEquals(TextRange(1), scene!!.focusedFieldSelection)
        scene!!.typeText("Z")
        app.waitForEditorText(note + "\nZ")
    }

    // Enter with words selected in an item takes its rule as with a caret: a new item under it, which
    // the letter typed next lands in, the words left as they were
    @Test
    fun enterWithASelectionInAnItem() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(tulipes, atTheEnd = true)
        scene!!.selectInFocusedField(12, 19)
        scene!!.renderFrame()
        scene!!.pressKey(Key.Enter)
        app.waitForEditorText(note.replace("15 novembre\n", "15 novembre\n- \n"))
        until({ "the new item has the caret, it shows '${field?.let(::show)}'" }) { field == "" }
        scene!!.typeText("Z")
        app.waitForEditorText(note.replace("15 novembre\n", "15 novembre\n- Z\n"))
    }

    // ---- EVERY CARET OF EVERY TEXT ----

    // A text of the note the pane types in, and what Enter writes there: a title and an item have a
    // rule of their own, wherever the caret is (docs/design/pane-editable.md); a paragraph gets the
    // line end where the caret is
    private sealed class Typed(val shown: AnnotatedString)
    private class TitleTyped(shown: AnnotatedString) : Typed(shown)
    private class ItemTyped(shown: AnnotatedString, val line: Int) : Typed(shown)
    private class ParagraphTyped(shown: AnnotatedString) : Typed(shown)

    private fun typedTexts(): List<Typed> = app.renderedItems.flatMap { item ->
        when (item) {
            is CompositionItem.Title -> listOf(TitleTyped(item.uiState.title))
            is CompositionItem.ItemList -> item.uiState.items.mapIndexed { index, it -> ItemTyped(it.text, line = 2 + index) }
            is CompositionItem.Text -> if (item.editing != null && !item.isEmptyLine) listOf(ParagraphTyped(item.text)) else emptyList()
            else -> emptyList()
        }
    }

    // The styles and the tags of each character
    private fun looksOf(text: AnnotatedString): List<Set<Any>> = text.text.indices.map { index ->
        (text.spanStyles.filter { it.start <= index && index < it.end }.map { it.item } +
            text.getStringAnnotations(index, index + 1).map { it.tag to it.item }).toSet()
    }

    private fun lines(text: String) = text.split("\n").toMutableList()

    private fun enterAtEveryCaret(mode: LayoutMode, width: Int, height: Int) = runBlocking {
        launch(mode, note, width, height)
        val texts = typedTexts()
        assertEquals(10, texts.size, "the title, seven items and two paragraphs: ${texts.map { it.shown.text }}")
        val problems = mutableListOf<String>()
        var carets = 0
        val started = System.currentTimeMillis()
        for (typed in texts) {
            val shown = typed.shown.text
            clickIn(shown, atTheEnd = false)
            val looks = looksOf(scene!!.focusedFieldStyledText!!)
            for (caret in 0..shown.length) {
                scene!!.selectInFocusedField(caret, caret)
                scene!!.renderFrame()
                // Inside the → of ->: the caret never goes there
                if (scene!!.focusedFieldSelection != TextRange(caret)) continue
                carets++
                val what = "Enter at $caret of '$shown'"
                scene!!.pressKey(Key.Enter)
                // Every write of a key is made on the main thread, at once
                val written = app.editorText
                when (typed) {
                    is ParagraphTyped -> {
                        val split = shown.substring(0, caret) + "\n" + shown.substring(caret)
                        if (written == note) {
                            problems += "$what wrote nothing"
                            continue
                        }
                        val start = note.indexOf(parseSourceOf(shown))
                        val end = start + parseSourceOf(shown).length
                        val tail = note.length - end
                        val region = written.substring(start, written.length - tail)
                        if (written.take(start) != note.take(start) || written.takeLast(tail) != note.takeLast(tail)) problems += "$what wrote outside its paragraph: '${show(written)}'"
                        else if (parseNoteeInline(region).text != split) problems += "$what shows '${show(parseNoteeInline(region).text)}': '${show(region)}'"
                        else if (!readsAsNoteeParagraphs(region)) problems += "$what made another block: '${show(region)}'"
                        until({ "$what: the paragraph shows the split line, it shows '${show(field ?: "")}'" }) { field == split }
                        if (scene!!.focusedFieldSelection != TextRange(caret + 1)) problems += "$what left the caret at ${scene!!.focusedFieldSelection}"
                        // The characters keep their looks, a space next to the line end apart
                        val looksAfter = looksOf(scene!!.focusedFieldStyledText!!)
                        val changed = (0 until shown.length).filter { index ->
                            looks[index] != looksAfter[if (index < caret) index else index + 1] && !shown[index].isWhitespace()
                        }
                        if (changed.isNotEmpty()) problems += "$what changed the look of ${changed.map { shown[it] }}: '${show(region)}'"
                        scene!!.typeText("Z")
                        val withZ = shown.substring(0, caret) + "\nZ" + shown.substring(caret)
                        until({ "$what: Z lands on the new line, the paragraph shows '${show(field ?: "")}'" }) { field == withZ }
                        val regionZ = app.editorText.let { it.substring(start, it.length - tail) }
                        if (parseNoteeInline(regionZ).text != withZ) problems += "$what then Z wrote '${show(regionZ)}'"
                    }
                    is TitleTyped, is ItemTyped -> {
                        val (afterEnter, afterZ) = when (typed) {
                            is TitleTyped -> if (caret == 0) {
                                "\n$note" to "\n" + note.replaceFirst("# Idées en vrac\n", "# ZIdées en vrac\n")
                            } else {
                                note.replaceFirst("# Idées en vrac\n", "# Idées en vrac\n\n\n") to note.replaceFirst("# Idées en vrac\n", "# Idées en vrac\n\nZ\n")
                            }
                            is ItemTyped -> {
                                val indent = lines(note)[typed.line].takeWhile { it == ' ' }
                                if (caret == 0) {
                                    val oldLine = lines(note)[typed.line]
                                    val body = oldLine.removePrefix("$indent- ")
                                    val withZBody = noteeSourceEditOf(body, 0, 0, "Z")!!.let { body.replaceRange(it.start, it.end, it.text) }
                                    lines(note).apply { add(typed.line, "$indent- ") }.joinToString("\n") to
                                        lines(note).apply {
                                            set(typed.line, "$indent- $withZBody")
                                            add(typed.line, "$indent- ")
                                        }.joinToString("\n")
                                } else {
                                    lines(note).apply { add(typed.line + 1, "$indent- ") }.joinToString("\n") to
                                        lines(note).apply { add(typed.line + 1, "$indent- Z") }.joinToString("\n")
                                }
                            }
                        }
                        if (written != afterEnter) {
                            problems += "$what wrote '${show(written)}'"
                            undoTo(note)
                            clickIn(shown, atTheEnd = false)
                            continue
                        }
                        val expectedField = if (caret == 0) shown else ""
                        until({ "$what: the text has the caret, the field shows '${field?.let(::show)}'" }) {
                            app.compositionViewModel.compositionUiState.paneBuiltText() == afterEnter &&
                                field == expectedField &&
                                scene!!.focusedFieldSelection == TextRange(0)
                        }
                        scene!!.typeText("Z")
                        try {
                            until({ "$what: Z" }) { app.editorText == afterZ }
                        } catch (e: AssertionError) {
                            problems += "$what then Z wrote '${show(app.editorText)}'"
                        }
                    }
                }
                undoTo(note)
                if (typed !is ParagraphTyped && !(typed is TitleTyped && caret == 0)) clickIn(shown, atTheEnd = false)
                else until({ "$what: the text shows its text again, it shows '${show(field ?: "")}'" }) { field == shown }
            }
        }
        println("PaneEnterTest $mode: $carets carets in ${System.currentTimeMillis() - started} ms")
        assertTrue(problems.isEmpty(), "${problems.size} Enters went wrong:\n" + problems.take(40).joinToString("\n"))
        assertTrue(carets > 350, "only $carets carets")
    }

    // The source in the note of the paragraph that shows this
    private fun parseSourceOf(shown: String) = lines(note).first { line -> line.isNotEmpty() && parseNoteeInline(line).text == shown }

    @Test
    fun enterAtEveryCaretOfEveryTextInThePaneAlone() = enterAtEveryCaret(LayoutMode.Rendered, 800, 600)

    @Test
    fun enterAtEveryCaretOfEveryTextBesideTheEditor() = enterAtEveryCaret(LayoutMode.Advanced, 1400, 1000)

    // ---- FASTER THAN THE PANE ----

    // Two Enters in one frame at the end of an item: a new item, which the second one ends with a
    // paragraph, as two Enters with frames between do; the letter after it lands there
    @Test
    fun twoEntersInOneFrameAtTheEndOfAnItem() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(tulipes, atTheEnd = true)
        scene!!.isFrozen = true
        scene!!.pressKey(Key.Enter)
        scene!!.pressKey(Key.Enter)
        scene!!.isFrozen = false
        val ended = note.replace("15 novembre\n", "15 novembre\n\n\n\n")
        app.waitForEditorText(ended)
        // The paragraph between the two lists has the caret: under « Planter… », and left of where the
        // text of an item starts, after its bullet
        until({ "the paragraph between the lists has the caret, the field shows '${field?.let(::show)}'" }) {
            val above = boundsOf(tulipes)
            val focused = scene!!.focusedBounds
            field == "" && above != null && focused != null && focused.top >= above.bottom && focused.left < above.left - 4
        }
        scene!!.typeText("Z")
        app.waitForEditorText(note.replace("15 novembre\n", "15 novembre\n\nZ\n\n"))
    }

    // The frame that draws the paragraph a second Enter opened in place of the empty item, which goes:
    // a letter typed right after it lands in that paragraph
    @Test
    fun aLetterRightAfterTheFrameThatDrawsTheParagraphEndingAList() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(tulipes, atTheEnd = true)
        scene!!.pressKey(Key.Enter)
        val added = note.replace("15 novembre\n", "15 novembre\n- \n")
        app.waitForEditorText(added)
        until({ "the new item has the caret" }) { field == "" && app.compositionViewModel.compositionUiState.paneBuiltText() == added }
        scene!!.isDrawnByTheTestOnly = true
        scene!!.pressKey(Key.Enter)
        val ended = note.replace("15 novembre\n", "15 novembre\n\n\n\n")
        app.waitForEditorText(ended)
        app.waitUntil("the pane read the ended list") { app.compositionViewModel.compositionUiState.paneBuiltText() == ended }
        // Let the items reach the pane's state, then one frame
        app.settle()
        scene!!.renderFrame()
        scene!!.typeText("Z")
        scene!!.isDrawnByTheTestOnly = false
        app.waitForEditorText(note.replace("15 novembre\n", "15 novembre\n\nZ\n\n"))
    }

    // Two Enters in one frame at the end of the italic paragraph: a line end, then a new paragraph
    @Test
    fun twoEntersInOneFrameAtTheEndOfAParagraph() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(italic, atTheEnd = true)
        scene!!.isFrozen = true
        scene!!.pressKey(Key.Enter)
        scene!!.pressKey(Key.Enter)
        scene!!.typeText("Z")
        scene!!.isFrozen = false
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\n\nZ\n"))
        until({ "the paragraph shows both lines, it shows '${field?.let(::show)}'" }) { field == "$italic\n\nZ" }
    }

    // Enter then a letter in one frame at the end of an item: the letter lands in the new item
    @Test
    fun enterThenALetterInOneFrameInAnItem() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(tulipes, atTheEnd = true)
        scene!!.isFrozen = true
        scene!!.pressKey(Key.Enter)
        scene!!.typeText("Z")
        scene!!.isFrozen = false
        app.waitForEditorText(note.replace("15 novembre\n", "15 novembre\n- Z\n"))
        until({ "the new item has the caret, it shows '${field?.let(::show)}'" }) { field == "Z" }
        app.settle()
        assertEquals(note.replace("15 novembre\n", "15 novembre\n- Z\n"), app.editorText)
    }

    // A letter then Enter in one frame: the letter where the caret was, then the line
    @Test
    fun aLetterThenEnterInOneFrame() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(italic, atTheEnd = true)
        scene!!.isFrozen = true
        scene!!.typeText("x")
        scene!!.pressKey(Key.Enter)
        scene!!.isFrozen = false
        // x is typed in the italics, as any letter there; the line end goes after them
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.x*\n\n"))
        scene!!.typeText("Z")
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.x*\nZ\n"))

        clickIn(tulipes, atTheEnd = true)
        scene!!.isFrozen = true
        scene!!.typeText("x")
        scene!!.pressKey(Key.Enter)
        scene!!.isFrozen = false
        val withItem = note.replace("réglé.*\n", "réglé.x*\nZ\n").replace("15 novembre\n", "15 novembrex\n- \n")
        app.waitForEditorText(withItem)
        until({ "the new item has the caret" }) { field == "" }
    }

    // Enter right after a click in another text goes where the click put the caret, even before
    // that text has drawn its field
    @Test
    fun enterRightAfterAClickInAnotherText() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(tulipes, atTheEnd = true)
        val bounds = boundsOf(italic)!!
        scene!!.isFrozen = true
        scene!!.clickAt(bounds.right - 2, bounds.bottom - 4)
        scene!!.pressKey(Key.Enter)
        scene!!.isFrozen = false
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\n\n"))
        until({ "the italic paragraph has the caret on its new line, it shows '${field?.let(::show)}'" }) { field == "$italic\n" }
        scene!!.typeText("Z")
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\nZ\n"))
    }

    // The menu of a right click leaves the keys in the text: Enter after it was closed, and Enter
    // while it is open, which closes it, each write their line end
    @Test
    fun enterAfterTheMenuOfARightClick() = runBlocking {
        val editInEditor = getString(Res.string.composition_menu_edit_in_editor)
        launch(LayoutMode.Rendered)
        clickIn(italic, atTheEnd = true)
        val bounds = scene!!.focusedBounds!!
        fun openTheMenu() {
            scene!!.rightClickAt(bounds.left + 10, bounds.center.y)
            until({ "the menu is open" }) { scene!!.popupTexts.any { it.first == editInEditor } }
            // The right click put the caret where it fell: back at the end
            scene!!.selectInFocusedField(italic.length, italic.length)
        }
        openTheMenu()
        scene!!.pressKey(Key.Escape)
        until({ "the menu is closed" }) { scene!!.popupTexts.none { it.first == editInEditor } }
        assertEquals(italic, field)
        scene!!.pressKey(Key.Enter)
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\n\n"))
        scene!!.typeText("Z")
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\nZ\n"))
        undoTo(note)
        until({ "the paragraph shows its text again, it shows '${field?.let(::show)}'" }) { field == italic }
        scene!!.selectInFocusedField(italic.length, italic.length)

        openTheMenu()
        scene!!.renderFrame()
        scene!!.pressKey(Key.Enter)
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\n\n"))
        // It fades out as the clock goes on
        until({ "the menu is closed, the menus show ${scene!!.popupTexts.map { it.first }}" }) {
            scene!!.clockMillis += 1_000
            scene!!.popupTexts.none { it.first == editInEditor }
        }
        scene!!.typeText("Z")
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\nZ\n"))
    }

    // Enter again while the pane is still reading the note the first Enter wrote: the frames go on,
    // the new item is not drawn yet. The second one ends the new item, as it would once drawn
    @Test
    fun enterWhileThePaneReadsTheNoteAfterTheFirstOne() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(tulipes, atTheEnd = true)
        readingMillis = 300
        scene!!.pressKey(Key.Enter)
        val added = note.replace("15 novembre\n", "15 novembre\n- \n")
        app.waitForEditorText(added)
        repeat(3) { scene!!.renderFrame() }
        assertTrue(app.compositionViewModel.compositionUiState.paneBuiltText() != added, "the pane read the note already")
        scene!!.pressKey(Key.Enter)
        scene!!.typeText("Z")
        readingMillis = 0
        app.waitForEditorText(note.replace("15 novembre\n", "15 novembre\n\nZ\n\n"))
        until({ "the paragraph between the lists has the caret, the field shows '${field?.let(::show)}'" }) { field == "Z" }

        // In a paragraph: each line end where the caret is, the pane reading or not
        undoTo(note)
        clickIn(italic, atTheEnd = true)
        readingMillis = 300
        scene!!.pressKey(Key.Enter)
        repeat(3) { scene!!.renderFrame() }
        scene!!.pressKey(Key.Enter)
        scene!!.typeText("Z")
        readingMillis = 0
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\n\nZ\n"))
    }

    // ---- EVERY CARET, AS THE PANE WRITES IT ----

    // What the pane writes for Enter at each caret of paragraphs and quotes with marks of every kind,
    // in \n and \r\n, and for the keys typed right before and after it in the same burst: the line
    // end where the caret is, the text around it in the looks it had, x typed before it in the look of
    // the character before the caret
    private val paragraphs = listOf(
        "Lu sur le site de [l'ADEME](https://www.ademe.fr) : baisser le chauffage d'un degré fait économiser environ 7 % d'énergie.",
        "*Ce qui est rayé est réglé.*",
        "Un *mot* et **gras** ~~barré~~ :red[rouge] :hl[fluo] :u[trait] `code` [lien](https://a.b) fin",
        "**a *b c* d** e _f g_ ***h i***",
        "a - b # c > d 1. e | f ::: g",
        "Repeindre la chambre en :u[vert sauge] -> demander des échantillons",
    )

    private fun stylesOf(source: String): List<Set<String>> {
        val inline = parseNoteeInline(source)
        return inline.text.indices.map { index -> inline.spans.filter { index >= it.start && index < it.end }.map { it::class.simpleName!! }.toSet() }
    }

    private fun lineEndAtEveryCaret(nl: String) {
        val problems = mutableListOf<String>()
        var tried = 0
        var lettersRefused = 0
        for (source in paragraphs) {
            val (inline, map) = parseNoteeInlineWithMap(source)
            val shown = inline.text
            val styles = stylesOf(source)
            for (caret in 0..shown.length) {
                if (map.isInsideAtomic(caret)) continue
                for (typed in listOf(nl, "${nl}Z", "x$nl", "x${nl}Z", "$nl$nl")) {
                    // A letter refused there, as right after the → of ->, or right before a mark that
                    // would no longer open after it (Z*mot*), is refused with or without Enter
                    if (typed.startsWith("x") && noteeSourceEditOf(source, caret, caret, "x") == null) continue
                    tried++
                    val what = "'${show(typed)}' at $caret of '$shown'"
                    val edit = noteeSourceEditOf(source, caret, caret, typed)
                    val withoutZ = typed.dropLast(1)
                    val line = if (typed.endsWith("Z")) noteeSourceEditOf(source, caret, caret, withoutZ)?.let { source.replaceRange(it.start, it.end, it.text) } else null
                    if (edit == null && line != null && noteeSourceEditOf(line, caret + withoutZ.length, caret + withoutZ.length, "Z") == null) {
                        lettersRefused++
                        continue
                    }
                    if (edit == null) {
                        problems += "$what was refused"
                        continue
                    }
                    val written = source.replaceRange(edit.start, edit.end, edit.text)
                    val after = parseNoteeInline(written).text
                    if (after != shown.substring(0, caret) + typed + shown.substring(caret)) problems += "$what shows '${show(after)}'"
                    // The text around keeps its looks, the spaces next to the line end apart
                    val stylesAfter = stylesOf(written)
                    val changed = shown.indices.filter { index ->
                        !shown[index].isWhitespace() && styles[index] != stylesAfter[if (index < caret) index else index + typed.length]
                    }
                    if (changed.isNotEmpty()) problems += "$what changed the look of ${changed.map { shown[it] }}: '${show(written)}'"
                    // x is typed in the look of the character before the caret, as any letter, but
                    // for a link, which a letter typed right at its end is not part of
                    if (typed.startsWith("x") && caret > 0) {
                        val look = if ("Link" !in styles.getOrElse(caret) { emptySet() }) styles[caret - 1] - "Link" else styles[caret - 1]
                        if (stylesAfter[caret] != look) problems += "$what typed x in ${stylesAfter[caret]}, not $look: '${show(written)}'"
                    }
                }
            }
        }
        // The same in a quote: each new line gets its >
        val quote = listOf("> *une citation* ici", "> deuxième **ligne**").joinToString(nl)
        val quoteNote = "Avant$nl$nl$quote$nl${nl}Après"
        val text = parseNoteeInline(NoteePaneText.Quote.linesOf(quote)!!.textOf(quote)).text
        for (caret in 0..text.length) {
            if (text.getOrNull(caret - 1) == '\r' && text.getOrNull(caret) == '\n') continue
            tried++
            val written = noteePaneTextEditOf(quoteNote, quoteNote.indexOf(quote), quote, NoteePaneText.Quote, caret, caret, nl)
            if (written == null) problems += "a line end at $caret of the quote '${show(text)}' was refused"
            else if (parseNoteeInline(written.second).text != text.substring(0, caret) + nl + text.substring(caret)) problems += "a line end at $caret of the quote shows '${show(written.second)}'"
            else if (written.first.split(nl).any { !it.startsWith(">") }) problems += "a line end at $caret of the quote wrote a line without its >: '${show(written.first)}'"
        }
        println("PaneEnterTest line ends ${nl.length}: $tried tried, $lettersRefused letters refused on the new line")
        assertTrue(problems.isEmpty(), "${problems.size} of $tried went wrong:\n" + problems.take(40).joinToString("\n"))
        assertTrue(tried > 1_400 && lettersRefused < 20, "$tried tried, $lettersRefused letters refused")
    }

    @Test
    fun aLineEndAtEveryCaretOfMarksOfEveryKind() = lineEndAtEveryCaret("\n")

    @Test
    fun aLineEndAtEveryCaretOfANoteOfCrLfLines() = lineEndAtEveryCaret("\r\n")

    // A line end at the end of a style closes it there and opens nothing on the new line; one inside
    // it closes it and opens it again; one at its start goes before it
    @Test
    fun whereTheLineEndGoesAmongTheMarks() {
        fun enter(source: String, caret: Int, typed: String = "\n") = noteeSourceEditOf(source, caret, caret, typed)!!.let { source.replaceRange(it.start, it.end, it.text) }
        assertEquals("*Ce qui est rayé est réglé.*\n", enter("*Ce qui est rayé est réglé.*", 26))
        assertEquals("\n*Ce qui est rayé est réglé.*", enter("*Ce qui est rayé est réglé.*", 0))
        assertEquals("*Ce qui e*\n*st rayé est réglé.*", enter("*Ce qui est rayé est réglé.*", 8))
        // A space never closes or opens a *: it goes out of the marks, next to the line end
        assertEquals("*Ce qui est* \n*rayé est réglé.*", enter("*Ce qui est rayé est réglé.*", 11))
        assertEquals("*Ce qui est*\n *rayé est réglé.*", enter("*Ce qui est rayé est réglé.*", 10))
        assertEquals("*Ce qui est rayé est réglé.x*\nZ", enter("*Ce qui est rayé est réglé.*", 26, "x\nZ"))
        assertEquals("a :u[vert]\n:u[ sauge] b", enter("a :u[vert sauge] b", 6))
        assertEquals("[l'AD](https://www.ademe.fr)\n[EME](https://www.ademe.fr) fin", enter("[l'ADEME](https://www.ademe.fr) fin", 4))
        assertEquals("a \n\\- b", enter("a - b", 2))
        assertEquals("a \n1\\. b", enter("a 1. b", 2))
    }

    // ---- WHAT AN ENTER NO TEXT CAN TAKE DOES ----

    // An Enter the text refuses is given to its kind, which opens a line: never nothing
    @Test
    fun anEnterTheTextRefusesIsGivenToItsKind() {
        val keys = mutableListOf<NoteeShownKey>()
        val editing = NoteeShownEditing(
            block = NoteePaneBlock(0, "abc"),
            write = { _, _, _, _, _, _, _ -> NoteeShownWritten.Refused },
            isInNote = { true }, onUndo = {}, onRedo = {}, onFocusChange = { _, _ -> },
            onKey = { key, _, _, _, _ -> keys += key; key == NoteeShownKey.EnterRefused },
        )
        val editor = NoteeShownTextEditor(AnnotatedString("abc"), NoteePaneBlock(0, "abc"), editing)
        editor.startAt(3)
        editor.typeAtSelection("d")
        assertEquals(emptyList(), keys)
        editor.typeAtSelection("\n")
        assertEquals(listOf(NoteeShownKey.Enter, NoteeShownKey.EnterRefused), keys)
        assertEquals("abc", editor.value.text)
    }

    // A paragraph given such an Enter opens a paragraph under it, which takes the caret, as a title does
    @Test
    fun aParagraphGivenAnEnterItCannotTakeOpensAParagraphUnderIt() = runBlocking {
        launch(LayoutMode.Rendered)
        clickIn(italic, atTheEnd = true)
        val editing = app.renderedItems.filterIsInstance<CompositionItem.Text>().first { it.text.text == italic }.editing!!
        var isTaken = false
        app.ui { isTaken = editing.onKey!!(NoteeShownKey.EnterRefused, editing.blockNow(), italic.length, italic) {} }
        assertTrue(isTaken)
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\n\n\n"))
        until({ "the new paragraph has the caret, the field shows '${field?.let(::show)}'" }) { field == "" }
        scene!!.typeText("Z")
        app.waitForEditorText(note.replace("réglé.*\n", "réglé.*\n\nZ\n"))
    }
}
