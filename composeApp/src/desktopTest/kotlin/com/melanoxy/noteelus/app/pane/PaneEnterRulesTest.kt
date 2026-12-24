package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.isAnEmptyLine
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import javax.swing.SwingUtilities
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The rules of Enter in the rendered pane (docs/design/pane-enter.md), through the keys of the whole
// window: Enter continues the block, Enter on its empty new line leaves it by one level, and each
// Enter after that takes the caret one line down, where the next letter lands. The owner's case (14
// November): « La valise » ending on its call-out, his window with the editor beside the pane; there
// the third Enter wrote a blank line the pane showed nothing of, and the letter after it was held for
// a line that was never drawn
class PaneEnterRulesTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private var scene: TestScene? = null

    @AfterTest
    fun close() {
        scene?.close()
        app.close()
    }

    // ---- THE WINDOW ----

    // High enough for the call-out at the end of the note to be drawn in the narrow pane beside the editor
    private suspend fun launch(text: String, mode: LayoutMode = LayoutMode.Advanced, width: Int = 1400, height: Int = 1800, drawn: String): TestScene {
        app.userPreferencesRepository.setLayout(mode, DesktopLayout())
        val (folder, notes) = app.folder("Démo", "La note" to text)
        val launched = TestScene(width, height) { App(AppConfiguration(width.dp, height.dp)) }.also { scene = it }
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        until({ "the pane is drawn" }) { launched.texts.any { it.first == drawn } }
        return launched
    }

    private val field get() = scene!!.focusedFieldText
    private val top get() = scene!!.focusedBounds?.top ?: -1f

    private fun until(what: () -> String, timeoutMillis: Long = 4_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMillis
        while (true) {
            scene!!.renderFrame()
            if (condition()) return
            if (System.currentTimeMillis() > end) throw AssertionError("Timed out waiting until ${what()}")
            Thread.sleep(1)
        }
    }

    private fun boundsOf(shown: String) = scene!!.texts.firstOrNull { it.first == shown }?.second

    private fun clickAtTheEndOf(shown: String) {
        anchor = shown
        lastBelow = Float.NaN
        until({ "'$shown' is drawn" }) { boundsOf(shown) != null }
        val bounds = boundsOf(shown)!!
        scene!!.clickAt(bounds.left + 2, bounds.top + 6)
        until({ "'$shown' has the caret, the field shows '${show(field)}'" }) { field == shown }
        // A text on several lines ends on its last one: the caret goes there as the End key would
        scene!!.selectInFocusedField(shown.length, shown.length)
        until({ "the caret is at the end of '$shown', the field shows '${show(field)}' at ${scene!!.focusedFieldSelection}" }) {
            field == shown && scene!!.focusedFieldSelection == TextRange(shown.length)
        }
    }

    private fun built() = app.compositionViewModel.compositionUiState.paneBuiltText()

    // The text the caret is measured from, the block it started in, which the pane may scroll with
    private var anchor: String? = null

    // How far under the anchor the text with the caret is, as last measured
    private var lastBelow = Float.NaN

    private fun below(): Float {
        val from = anchor?.let(::boundsOf) ?: return Float.NaN
        return top - from.top
    }

    // The source as each key leaves it, then the field that has the caret, its caret and, after a
    // key that takes it down a line, how far under the block it started in it is, the pane scrolled
    // or not
    private fun key(what: String, source: String, typed: String, caret: Int = typed.length, goesDown: Boolean = false, press: () -> Unit) {
        val before = lastBelow
        press()
        until({ "$what: the source is '${show(source)}', it is '${show(app.editorText)}'" }) { app.editorText == source }
        until({ "$what: the caret is at $caret of '${show(typed)}', the field shows '${show(field)}' at ${scene!!.focusedFieldSelection}" }) {
            built() == source && field == typed && scene!!.focusedFieldSelection == TextRange(caret)
        }
        if (goesDown) until({ "$what: the caret went down a line under '$anchor', from $before to ${below()}" }) { below() > before + 8 }
        repeat(3) { scene!!.renderFrame() }
        lastBelow = below()
        if (System.getenv("PANE_ENTER_DEBUG") != null) println("PANE_ENTER $what: $before -> $lastBelow, top $top")
    }

    private fun enter(what: String, source: String, typed: String, caret: Int = typed.length, goesDown: Boolean = false) =
        key(what, source, typed, caret, goesDown) { scene!!.pressKey(Key.Enter) }

    private fun letter(what: String, source: String, typed: String, caret: Int = typed.length) =
        key(what, source, typed, caret) { scene!!.typeText("Z") }

    // Annuler until the note is what it was, the pane reading it again
    private fun undoTo(text: String, times: Int = 6) {
        repeat(times) { if (app.editorText != text) app.ui { session.undo(app.bufferId) } }
        assertEquals(show(text), show(app.editorText), "Annuler did not give the note back")
        until({ "the pane reads the note again" }) { built() == text }
    }

    private val undoSteps get() = session.editorStateFlow.value.undoHistory.undoSteps.size

    // A click on a text far from the end: the caret leaves what was typed there
    private fun leaveTo(shown: String) {
        until({ "'$shown' is drawn" }) { boundsOf(shown) != null }
        val bounds = boundsOf(shown)!!
        scene!!.clickAt(bounds.left + 2, bounds.center.y)
        until({ "'$shown' has the caret, the field shows '${show(field)}'" }) { field == shown }
    }

    // What a phone's keyboard sends for Enter when it sends no key, as Gboard can: a line end
    // committed at the caret of the field that has the focus
    private fun commitAsAKeyboard(text: String) = SwingUtilities.invokeAndWait {
        val image = TestScene::class.java.getDeclaredField("scene").apply { isAccessible = true }.get(scene) as ImageComposeScene
        fun focused(node: SemanticsNode): SemanticsNode? =
            if (node.config.getOrNull(SemanticsProperties.Focused) == true) node else node.children.firstNotNullOfOrNull(::focused)
        val node = checkNotNull(image.semanticsOwners.firstNotNullOfOrNull { focused(it.unmergedRootSemanticsNode) }) { "No field has the focus" }
        checkNotNull(node.config.getOrNull(SemanticsActions.InsertTextAtCursor)?.action) { "The field takes no text" }(AnnotatedString(text))
    }

    private fun show(text: String?) = text?.replace("\r", "\\r")?.replace("\n", "⏎")

    // ---- THE OWNER'S NOTE ----

    // « La valise » as his window had it: the demo note ending on its call-out
    private val valise = RepoPaths.composeResource("files/demo/lisbonne-valise.md").readText().let { demo ->
        demo.substring(0, demo.indexOf("\n\n---") + 1)
    }
    private val billet = "Un billet de 24 heures, environ 7 €, couvre le métro, les trams et les bus ; un trajet seul dans le tram 28 coûte 3,10 €."
    // The item over the call-out, where a click takes the caret away from the end of the note
    private val livre = "Un livre pour l'avion"

    @Test
    fun theOwnersNoteEndsOnItsCallout() {
        assertTrue(valise.endsWith("> [!note]\n> $billet\n"), show(valise.takeLast(80)))
    }

    // Enter at the end of the call-out's text: a new line in the box, the caret on it, and Z there
    @Test
    fun enterInTheCalloutGivesALineInTheBox() = runBlocking {
        launch(valise, drawn = billet)
        clickAtTheEndOf(billet)
        enter("Enter", "$valise> \n", "$billet\n")
        letter("Z", "$valise> Z\n", "$billet\nZ")
        undoTo(valise)
    }

    // Enter, Enter: the empty line of the box goes, and the caret is in a paragraph under the box; Z
    // lands there, the usual gap above it
    @Test
    fun enterTwiceLeavesTheCallout() = runBlocking {
        launch(valise, drawn = billet)
        clickAtTheEndOf(billet)
        enter("Enter 1", "$valise> \n", "$billet\n")
        enter("Enter 2", "$valise\n\n", "")
        val box = boundsOf(billet)!!
        assertTrue(top > box.bottom, "the paragraph is not under the box: $top, the box ends at ${box.bottom}")
        letter("Z", "$valise\nZ\n", "Z")
        assertEquals(3, undoSteps, "one step of Annuler per key")
        undoTo(valise, times = 3)
    }

    // Enter three times, then more: the caret goes down a line at each, visibly, and Z lands on the
    // line it went to, which shows once Z is there (4.2): one empty line under the usual gap per Enter
    @Test
    fun enterThenTakesTheCaretDownALineEachTime() = runBlocking {
        launch(valise, drawn = billet)
        clickAtTheEndOf(billet)
        enter("Enter 1", "$valise> \n", "$billet\n")
        enter("Enter 2", "$valise\n\n", "")
        enter("Enter 3", "$valise\n\n\n", "", goesDown = true)
        val third = top
        letter("Z", "$valise\n\nZ\n", "Z")
        assertEquals(4, undoSteps, "one step of Annuler per key")
        // Once the caret has left it, Z stays where it was typed
        leaveTo(livre)
        until({ "Z is drawn where it was typed" }) { boundsOf("Z") != null }
        assertTrue(kotlin.math.abs(boundsOf("Z")!!.top - third) < 12, "Z moved once the caret left it: ${boundsOf("Z")!!.top} for $third")
        undoTo(valise, times = 4)

        clickAtTheEndOf(billet)
        enter("Enter 1", "$valise> \n", "$billet\n")
        enter("Enter 2", "$valise\n\n", "")
        enter("Enter 3", "$valise\n\n\n", "", goesDown = true)
        enter("Enter 4", "$valise\n\n\n\n", "", goesDown = true)
        enter("Enter 5", "$valise\n\n\n\n\n", "", goesDown = true)
        letter("Z", "$valise\n\n\n\nZ\n", "Z")
        undoTo(valise, times = 6)
    }

    // Enter after Enter at the end of the note, the caret left without a letter: the lines it wrote
    // stay in the note and show in the pane, and Annuler takes them back step by step
    @Test
    fun theLinesTypedUnderTheLastBlockGoOnceTheCaretLeavesThem() = runBlocking {
        launch(valise, drawn = billet)
        clickAtTheEndOf(billet)
        enter("Enter 1", "$valise> \n", "$billet\n")
        enter("Enter 2", "$valise\n\n", "")
        enter("Enter 3", "$valise\n\n\n", "", goesDown = true)
        enter("Enter 4", "$valise\n\n\n\n", "", goesDown = true)
        leaveTo(livre)
        app.waitForEditorText("$valise\n\n\n\n")
        until({ "the pane reads the note again" }) { built() == "$valise\n\n\n\n" }
        assertEquals(4, undoSteps, "one step of Annuler per Enter")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText("$valise\n\n\n")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText("$valise\n\n")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText("$valise> \n")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(valise)
    }

    // The blank lines the editor left at the end of the note stay: thirteen empty lines under the
    // call-out, as in his window. The keys write theirs above them, and keep them when leaving
    @Test
    fun theBlankLinesTheEditorLeftStay() = runBlocking {
        val thirteen = valise + "\n".repeat(12)
        launch(thirteen, drawn = billet)
        val note = valise.dropLast(1)
        clickAtTheEndOf(billet)
        enter("Enter 1", "$note\n> \n" + "\n".repeat(12), "$billet\n")
        enter("Enter 2", "$note\n\n\n" + "\n".repeat(12), "")
        enter("Enter 3", "$note\n\n\n\n" + "\n".repeat(12), "", goesDown = true)
        leaveTo(livre)
        app.waitForEditorText("$note\n\n\n\n" + "\n".repeat(12))
        undoTo(thirteen, times = 3)
        clickAtTheEndOf(billet)
        enter("Enter 1", "$note\n> \n" + "\n".repeat(12), "$billet\n")
        enter("Enter 2", "$note\n\n\n" + "\n".repeat(12), "")
        enter("Enter 3", "$note\n\n\n\n" + "\n".repeat(12), "", goesDown = true)
        letter("Z", "$note\n\n\nZ\n" + "\n".repeat(12), "Z")
    }

    // Backspace is the way back: on the paragraph under the box, the caret goes back to the end of
    // the box's last line, and the note ends as it did
    @Test
    fun backspaceUnderTheBoxGoesBackIntoIt() = runBlocking {
        launch(valise, drawn = billet)
        clickAtTheEndOf(billet)
        enter("Enter 1", "$valise> \n", "$billet\n")
        enter("Enter 2", "$valise\n\n", "")
        // The blank line left under the box goes with the caret
        key("Backspace", valise, billet) { scene!!.pressKey(Key.Backspace) }
        letter("Z", valise.dropLast(1) + "Z\n", "${billet}Z")
    }

    // The same beside the editor or in the pane alone, and with the soft keyboard's way, a line end
    // typed as text
    @Test
    fun theOwnersSequenceInThePaneAloneAndAsTypedText() = runBlocking {
        launch(valise, mode = LayoutMode.Rendered, width = 800, height = 900, drawn = billet)
        clickAtTheEndOf(billet)
        key("Enter 1 as text", "$valise> \n", "$billet\n") { commitAsAKeyboard("\n") }
        key("Enter 2 as text", "$valise\n\n", "") { commitAsAKeyboard("\n") }
        key("Enter 3 as text", "$valise\n\n\n", "", goesDown = true) { commitAsAKeyboard("\n") }
        letter("Z", "$valise\n\nZ\n", "Z")
    }

    // ---- EVERY KIND OF BLOCK ----

    // Enter three times at the end of a text, then Z: what the note holds after each key, and the
    // caret's text then. goesDown: from the third Enter on, the caret goes down a line
    private class Kind(val name: String, val before: String, val shown: String, val after: List<Pair<String, String>>, val withZ: Pair<String, String>, val downFrom: Int = 2)

    private fun runKind(kind: Kind, mode: LayoutMode = LayoutMode.Rendered) = runBlocking {
        launch(kind.before, mode = mode, width = 900, height = 1000, drawn = kind.shown)
        clickAtTheEndOf(kind.shown)
        kind.after.forEachIndexed { index, (source, typed) ->
            enter("${kind.name}, Enter ${index + 1}", source, typed, goesDown = index >= kind.downFrom)
        }
        letter("${kind.name}, Z", kind.withZ.first, kind.withZ.second)
        assertEquals(kind.after.size + 1, undoSteps, "${kind.name}: one step of Annuler per key")
        undoTo(kind.before, times = kind.after.size + 1)
    }

    @Test
    fun aQuote() = runKind(Kind(
        "a quote", "Avant\n\n> Une citation\n\nAprès", "Une citation",
        listOf("Avant\n\n> Une citation\n> \n\nAprès" to "Une citation\n", "Avant\n\n> Une citation\n\n\n\nAprès" to "", "Avant\n\n> Une citation\n\n\n\n\nAprès" to ""),
        "Avant\n\n> Une citation\n\n\nZ\n\nAprès" to "Z",
    ))

    @Test
    fun aQuoteThatEndsTheNote() = runKind(Kind(
        "a quote at the end", "Avant\n\n> Une citation\n", "Une citation",
        listOf("Avant\n\n> Une citation\n> \n" to "Une citation\n", "Avant\n\n> Une citation\n\n\n" to "", "Avant\n\n> Une citation\n\n\n\n" to ""),
        "Avant\n\n> Une citation\n\n\nZ\n" to "Z",
    ))

    @Test
    fun aCalloutOfAnotherType() = runKind(Kind(
        "a tip", "Avant\n\n> [!tip] Sacs\n> Un conseil\n", "Un conseil",
        listOf("Avant\n\n> [!tip] Sacs\n> Un conseil\n> \n" to "Un conseil\n", "Avant\n\n> [!tip] Sacs\n> Un conseil\n\n\n" to "", "Avant\n\n> [!tip] Sacs\n> Un conseil\n\n\n\n" to ""),
        "Avant\n\n> [!tip] Sacs\n> Un conseil\n\n\nZ\n" to "Z",
    ))

    @Test
    fun aBulletItem() = runKind(Kind(
        "a bullet item", "Avant\n\n- un\n- deux\n\nAprès", "deux",
        listOf("Avant\n\n- un\n- deux\n- \n\nAprès" to "", "Avant\n\n- un\n- deux\n\n\n\nAprès" to "", "Avant\n\n- un\n- deux\n\n\n\n\nAprès" to ""),
        "Avant\n\n- un\n- deux\n\n\nZ\n\nAprès" to "Z",
    ))

    @Test
    fun aBulletItemThatEndsTheNote() = runKind(Kind(
        "a bullet item at the end", "Avant\n\n- un\n- deux\n", "deux",
        listOf("Avant\n\n- un\n- deux\n- \n" to "", "Avant\n\n- un\n- deux\n\n\n" to "", "Avant\n\n- un\n- deux\n\n\n\n" to ""),
        "Avant\n\n- un\n- deux\n\n\nZ\n" to "Z",
    ))

    // Two Enters lift the item once, three leave the list
    @Test
    fun aNestedItem() = runKind(Kind(
        "a nested item", "Avant\n\n- un\n  - sous\n\nAprès", "sous",
        listOf(
            "Avant\n\n- un\n  - sous\n  - \n\nAprès" to "",
            "Avant\n\n- un\n  - sous\n- \n\nAprès" to "",
            "Avant\n\n- un\n  - sous\n\n\n\nAprès" to "",
            "Avant\n\n- un\n  - sous\n\n\n\n\nAprès" to "",
        ),
        "Avant\n\n- un\n  - sous\n\n\nZ\n\nAprès" to "Z",
        downFrom = 3,
    ))

    // The demo's plain item under a box item under a box item: up one level at a time
    @Test
    fun aNestedItemTwoLevelsDown() = runKind(Kind(
        "an item two levels down", "- [ ] Des chaussures\n  - [ ] avec semelles\n    - test\n- [x] Un maillot\n\nAprès", "test",
        listOf(
            "- [ ] Des chaussures\n  - [ ] avec semelles\n    - test\n    - \n- [x] Un maillot\n\nAprès" to "",
            "- [ ] Des chaussures\n  - [ ] avec semelles\n    - test\n  - \n- [x] Un maillot\n\nAprès" to "",
            "- [ ] Des chaussures\n  - [ ] avec semelles\n    - test\n- \n- [x] Un maillot\n\nAprès" to "",
        ),
        "- [ ] Des chaussures\n  - [ ] avec semelles\n    - test\n- Z\n- [x] Un maillot\n\nAprès" to "Z",
        downFrom = 3,
    ))

    @Test
    fun aNumberedItem() = runKind(Kind(
        "a numbered item", "Avant\n\n1. un\n2. deux\n\nAprès", "deux",
        listOf("Avant\n\n1. un\n2. deux\n3. \n\nAprès" to "", "Avant\n\n1. un\n2. deux\n\n\n\nAprès" to "", "Avant\n\n1. un\n2. deux\n\n\n\n\nAprès" to ""),
        "Avant\n\n1. un\n2. deux\n\n\nZ\n\nAprès" to "Z",
    ))

    @Test
    fun aCheckboxItem() = runKind(Kind(
        "a checkbox item", "Avant\n\n- [x] un\n- [x] deux\n", "deux",
        listOf("Avant\n\n- [x] un\n- [x] deux\n- [ ] \n" to "", "Avant\n\n- [x] un\n- [x] deux\n\n\n" to "", "Avant\n\n- [x] un\n- [x] deux\n\n\n\n" to ""),
        "Avant\n\n- [x] un\n- [x] deux\n\n\nZ\n" to "Z",
    ))

    // Inside a section the paragraph under the list is the section's, and so are the lines under it
    @Test
    fun anItemInsideASection() = runKind(Kind(
        "an item in a section", "Avant\n\n:::details[Section]{open}\n\n- dedans\n\n:::\n\nAprès", "dedans",
        listOf(
            "Avant\n\n:::details[Section]{open}\n\n- dedans\n- \n\n:::\n\nAprès" to "",
            "Avant\n\n:::details[Section]{open}\n\n- dedans\n\n\n\n:::\n\nAprès" to "",
            "Avant\n\n:::details[Section]{open}\n\n- dedans\n\n\n\n\n:::\n\nAprès" to "",
        ),
        "Avant\n\n:::details[Section]{open}\n\n- dedans\n\n\nZ\n\n:::\n\nAprès" to "Z",
    ))

    // A title ending the note: Enter gives the paragraph under it, then lines
    @Test
    fun aTitleThatEndsTheNote() = runKind(Kind(
        "a title at the end", "Avant\n\n# Titre\n", "Titre",
        listOf("Avant\n\n# Titre\n\n\n" to "", "Avant\n\n# Titre\n\n\n\n" to "", "Avant\n\n# Titre\n\n\n\n\n" to ""),
        "Avant\n\n# Titre\n\n\n\nZ\n" to "Z",
        downFrom = 1,
    ))

    // A paragraph ending the note holds its own lines while it has the caret; left without a letter,
    // they stay and show as empty lines
    @Test
    fun aParagraphThatEndsTheNoteLeftWithoutALetter() = runBlocking {
        launch("Avant\n\nDernier.\n", mode = LayoutMode.Rendered, width = 900, height = 1000, drawn = "Dernier.")
        clickAtTheEndOf("Dernier.")
        enter("Enter 1", "Avant\n\nDernier.\n\n", "Dernier.\n")
        enter("Enter 2", "Avant\n\nDernier.\n\n\n", "Dernier.\n\n")
        leaveTo("Avant")
        app.waitForEditorText("Avant\n\nDernier.\n\n\n")
        until({ "the pane shows the empty lines at the end" }) { built() == "Avant\n\nDernier.\n\n\n" && app.renderedItems.count { it.isAnEmptyLine } == 2 }
        undoTo("Avant\n\nDernier.\n", times = 2)
    }

    // Enter at the start of a title or an item moves the whole line down, the caret staying at its
    // start, and Backspace there brings it back up
    @Test
    fun enterAtTheStartOfATitleOrAnItemMovesTheWholeLineDown() = runBlocking {
        val text = "Notes et ses photos, ou touchez + Étape.\n\n## L'itinéraire complet\n\n- un\n- deux\n"
        val title = "L'itinéraire complet"
        launch(text, mode = LayoutMode.Rendered, width = 900, height = 1000, drawn = "deux")
        anchor = "Notes et ses photos, ou touchez + Étape."
        until({ "'$title' is drawn" }) { boundsOf(title) != null }
        val bounds = boundsOf(title)!!
        scene!!.clickAt(bounds.left + 1, bounds.top + 6)
        until({ "the caret is at 0 of '$title'" }) { field == title && scene!!.focusedFieldSelection == TextRange(0) }
        lastBelow = below()

        enter("Title Enter 1", "Notes et ses photos, ou touchez + Étape.\n\n\n## L'itinéraire complet\n\n- un\n- deux\n", title, caret = 0, goesDown = true)
        enter("Title Enter 2", "Notes et ses photos, ou touchez + Étape.\n\n\n\n## L'itinéraire complet\n\n- un\n- deux\n", title, caret = 0, goesDown = true)
        key("Title Backspace 1", "Notes et ses photos, ou touchez + Étape.\n\n\n## L'itinéraire complet\n\n- un\n- deux\n", title, caret = 0) { scene!!.pressKey(Key.Backspace) }
        key("Title Backspace 2", text, title, caret = 0) { scene!!.pressKey(Key.Backspace) }

        val itemBounds = boundsOf("deux")!!
        scene!!.clickAt(itemBounds.left + 1, itemBounds.top + 6)
        until({ "the caret is at 0 of 'deux'" }) { field == "deux" && scene!!.focusedFieldSelection == TextRange(0) }
        lastBelow = below()
        enter("Item Enter 1", "Notes et ses photos, ou touchez + Étape.\n\n## L'itinéraire complet\n\n- un\n- \n- deux\n", "deux", caret = 0, goesDown = true)
        key("Item Backspace", text, "deux", caret = 0) { scene!!.pressKey(Key.Backspace) }
    }

    // ---- EVERY CARET OF « LA VALISE » ----

    // Enter at every caret of every text of his note, beside the editor, in a window where the whole
    // note shows, then Z: yesterday's every-caret test on « Idées en vrac » (PaneEnterTest), here with
    // a quote, a call-out at the end of the note, checkbox items and a nested one. A title gives a
    // paragraph under it, an item a new empty item under it of the same indent and an empty box,
    // wherever the caret is; a paragraph, a quote and a call-out a line end where the caret is, in
    // their kind, and the source outside them as it was
    private sealed class Text(val shown: String)
    private class TitleText(shown: String, val line: String) : Text(shown)
    private class ItemText(shown: String, val line: String) : Text(shown)
    private class LinesText(shown: String) : Text(shown)

    @Test
    fun enterAtEveryCaretOfLaValise() = runBlocking {
        launch(valise, width = 1400, height = 1400, drawn = billet)
        val sourceLines = valise.split("\n")
        val texts = app.renderedItems.flatMap { item ->
            when (item) {
                is CompositionItem.Title -> listOf(TitleText(item.uiState.title.text, sourceLines.first { it.startsWith("#") && it.trimStart('#').trim() == item.uiState.title.text }))
                is CompositionItem.ItemList -> item.uiState.items.map { listItem ->
                    ItemText(listItem.text.text, sourceLines.first { it.trimStart().startsWith("- ") && it.trimEnd().endsWith(listItem.text.text) })
                }
                is CompositionItem.Quote -> listOf(LinesText(item.quote.text))
                is CompositionItem.Callout -> listOf(LinesText(item.text.text))
                is CompositionItem.Text -> if (item.editing != null && !item.isEmptyLine) listOf(LinesText(item.text.text)) else emptyList()
                else -> emptyList()
            }
        }
        assertEquals(19, texts.size, "four titles, twelve items, the value's paragraph, a quote and the call-out: ${texts.map { it.shown }}")
        val problems = mutableListOf<String>()
        var carets = 0
        for (typed in texts) {
            val shown = typed.shown
            for (caret in 0..shown.length) {
                // A text that kept the caret through Annuler shows its text again as a field
                until({ "'$shown' shows again, the field shows '${show(field)}'" }) { field == shown || boundsOf(shown) != null }
                if (field != shown) clickAtTheEndOf(shown)
                scene!!.selectInFocusedField(caret, caret)
                scene!!.renderFrame()
                // Inside a value: the caret never goes there
                if (scene!!.focusedFieldSelection != TextRange(caret)) continue
                carets++
                val what = "Enter at $caret of '$shown'"
                scene!!.pressKey(Key.Enter)
                when (typed) {
                    is TitleText, is ItemText -> {
                        val line = if (typed is TitleText) typed.line else (typed as ItemText).line
                        val mark = if (typed is TitleText) "" else line.substringBefore("- ") + "- " + (if ("- [" in line) "[ ] " else "")
                        val after = if (typed is TitleText) "\n\n" else "\n$mark"
                        val written = if (caret == 0) valise.replaceFirst("$line\n", "$mark\n$line\n") else valise.replaceFirst("$line\n", "$line$after\n")
                        val expectedField = if (caret == 0) shown else ""
                        val withZ = when {
                            caret == 0 -> valise.replaceFirst("$line\n", "$mark\n${line.dropLast(shown.length)}Z$shown\n")
                            typed is TitleText -> valise.replaceFirst("$line\n", "$line\n\nZ\n")
                            else -> valise.replaceFirst("$line\n", "$line${after}Z\n")
                        }
                        try {
                            until({ "$what: the source" }, timeoutMillis = 2_000) { app.editorText == written }
                            until({ "$what: the text has the caret" }, timeoutMillis = 2_000) {
                                built() == written && field == expectedField && scene!!.focusedFieldSelection == TextRange(0)
                            }
                            scene!!.typeText("Z")
                            until({ "$what: Z" }, timeoutMillis = 2_000) { app.editorText == withZ }
                        } catch (e: AssertionError) {
                            problems += "$what wrote '${show(app.editorText.takeLast(200))}'"
                        }
                    }
                    is LinesText -> {
                        val split = shown.substring(0, caret) + "\n" + shown.substring(caret)
                        try {
                            until({ "$what: the field shows the split line" }, timeoutMillis = 2_000) { field == split && scene!!.focusedFieldSelection == TextRange(caret + 1) }
                            scene!!.typeText("Z")
                            val withZ = shown.substring(0, caret) + "\nZ" + shown.substring(caret)
                            until({ "$what: Z" }, timeoutMillis = 2_000) { field == withZ }
                            // The note read again holds a block of the same kind showing that text
                            until({ "$what: the block keeps its kind" }, timeoutMillis = 2_000) {
                                built() == app.editorText && app.renderedItems.any { item ->
                                    when (item) {
                                        is CompositionItem.Quote -> item.quote.text == withZ
                                        is CompositionItem.Callout -> item.text.text == withZ
                                        // At its very start a paragraph moves down a line: the empty
                                        // line above it is one of the note's, between two blocks
                                        is CompositionItem.Text -> item.text.text == withZ || caret == 0 && item.text.text == withZ.removePrefix("\n")
                                        else -> false
                                    }
                                }
                            }
                        } catch (e: AssertionError) {
                            problems += "$what: the field shows '${show(field)}', the source '${show(app.editorText.takeLast(200))}'"
                        }
                    }
                }
                undoTo(valise, times = 4)
            }
        }
        println("PaneEnterRulesTest La valise: $carets carets")
        assertTrue(problems.isEmpty(), "${problems.size} Enters went wrong:\n" + problems.take(30).joinToString("\n"))
        assertTrue(carets > 500, "only $carets carets")
    }

    // ---- ANY NOTE, ANY TEXT, 1 TO 4 ENTERS, THEN A LETTER ----

    private class Part(val source: String, val shown: List<String>)

    private val parts = listOf(
        Part("Un paragraphe simple.", listOf("Un paragraphe simple.")),
        Part("Avec *un mot* en italique.", listOf("Avec un mot en italique.")),
        Part("## Un titre", listOf("Un titre")),
        Part("- premier\n- second", listOf("premier", "second")),
        Part("- haut\n  - bas", listOf("haut", "bas")),
        Part("1. un\n2. deux", listOf("un", "deux")),
        Part("- [ ] à faire\n- [x] fait", listOf("à faire", "fait")),
        Part("> Une citation", listOf("Une citation")),
        Part("> [!tip] Astuce\n> Le texte de l'astuce", listOf("Le texte de l'astuce")),
    )

    // Where the caret of the field with the focus is drawn: its line's top, and the field's left
    private fun caretAt(): Pair<Float, Float>? {
        val bounds = scene!!.focusedBounds ?: return null
        val text = field ?: return null
        val selection = scene!!.focusedFieldSelection ?: return null
        val line = text.take(selection.start.coerceAtMost(text.length)).count { it == '\n' }
        return bounds.top + line * 16f to bounds.left
    }

    // The same, once it stayed where it is for five frames: a box that lost a line is one line
    // shorter a frame after the text under it took the caret
    private fun settledCaret(): Pair<Float, Float>? {
        var last = caretAt()
        var same = 0
        val end = System.currentTimeMillis() + 1_000
        while (same < 5 && System.currentTimeMillis() < end) {
            scene!!.renderFrame()
            val now = caretAt()
            if (now == last) same++ else same = 0
            last = now
        }
        return last
    }

    // A line that is a mark alone, which shows an empty box, item or line of a card
    private fun emptyMarks(text: String) = text.lines().count { line -> Regex("""\s*(>|[-*+]|\d{1,3}[.)])\s*(\[[ xX]])?\s*""").matches(line) }

    @Test
    fun anyRunOfEntersThenALetter() = runBlocking {
        // PANE_ENTER_CASES and PANE_ENTER_SEED try more notes, or others
        val random = Random(System.getenv("PANE_ENTER_SEED")?.toIntOrNull() ?: 1411)
        val notes = (0 until (System.getenv("PANE_ENTER_CASES")?.toIntOrNull() ?: 40)).map {
            val chosen = parts.shuffled(random).take(2 + random.nextInt(3))
            chosen.joinToString("\n\n") { it.source } + listOf("", "\n", "\n\n").random(random) to chosen
        }
        app.userPreferencesRepository.setLayout(LayoutMode.Rendered, DesktopLayout())
        val (folder, entities) = app.folder("Démo", *notes.mapIndexed { index, (text, _) -> "Note $index" to text }.toTypedArray())
        scene = TestScene(900, 1000) { App(AppConfiguration(900.dp, 1000.dp)) }
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        val problems = mutableListOf<String>()
        notes.forEachIndexed { index, (text, chosen) ->
            val part = chosen.random(random)
            val shown = part.shown.random(random)
            val enters = 1 + random.nextInt(4)
            val what = "$enters Enter in '$shown' of '${show(text)}'"
            app.ui { app.clickNote(folder, entities[index]) }
            app.waitForEditorText(text)
            until({ "$what: the note is drawn" }) { built() == text && boundsOf(shown) != null }
            clickAtTheEndOf(shown)
            var isStuck = false
            for (enter in 1..enters) {
                val before = app.editorText
                val caretBefore = settledCaret()
                scene!!.pressKey(Key.Enter)
                until({ "$what: Enter $enter wrote nothing" }) { app.editorText != before && built() == app.editorText }
                // The caret goes down a line, or left as an item goes up a level or ends its list,
                // once the blocks around it are laid out again
                val hasMoved = try {
                    until({ "$what: the caret after Enter $enter" }, timeoutMillis = 2_000) {
                        val now = settledCaret()
                        now != null && caretBefore != null && (now.first > caretBefore.first + 4 || now.second < caretBefore.second - 4)
                    }
                    true
                } catch (e: AssertionError) {
                    false
                }
                if (System.getenv("PANE_ENTER_DEBUG") != null) println("PANE_ENTER $index $what, Enter $enter: '${show(app.editorText)}' field '${show(field)}' caret $caretBefore -> ${caretAt()}")
                if (!hasMoved) {
                    problems += "$what: the caret did not move at Enter $enter, from $caretBefore to ${caretAt()}: '${show(app.editorText)}'"
                    isStuck = true
                    break
                }
            }
            if (isStuck) {
                undoTo(text, times = enters + 1)
                return@forEachIndexed
            }
            scene!!.typeText("Q")
            val isWritten = try {
                until({ "$what: Q is written" }, timeoutMillis = 2_000) { app.editorText.count { it == 'Q' } == 1 }
                true
            } catch (e: AssertionError) {
                false
            }
            val written = app.editorText
            if (!isWritten) {
                problems += "$what: Q is lost, the note is '${show(written)}'"
                undoTo(text, times = enters + 1)
                return@forEachIndexed
            }
            until({ "$what: the pane reads the note" }) { built() == written }
            if (field?.contains('Q') != true) problems += "$what: Q is not where the caret is, the field shows '${show(field)}'"
            if (emptyMarks(written) > emptyMarks(text)) problems += "$what: an empty mark is left: '${show(written)}'"
            repeat(enters + 1) { app.ui { session.undo(app.bufferId) } }
            if (app.editorText != text) problems += "$what: Annuler ${enters + 1} times gives '${show(app.editorText)}'"
        }
        assertTrue(problems.isEmpty(), "${problems.size} of ${notes.size} went wrong:\n" + problems.joinToString("\n"))
    }
}
