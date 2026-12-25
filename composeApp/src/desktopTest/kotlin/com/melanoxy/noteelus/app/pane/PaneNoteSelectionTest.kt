@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.app.pane

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.noteePaneSelectionCopiedText
import com.melanoxy.noteelus.core.notee.noteePaneSelectionReplace
import com.melanoxy.noteelus.core.notee.noteeShownRangeInBlock
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.feature.pane.NoteeCopiedPaneSelection
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_node_actions
import com.melanoxy.noteelus.core.resources.menu_text_copy
import com.melanoxy.noteelus.core.resources.pane_selection_handle_end
import com.melanoxy.noteelus.core.resources.pane_selection_handle_start
import org.jetbrains.compose.resources.getString
import com.melanoxy.noteelus.feature.editor.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaneNoteSelectionTest {

    private val app = EditorTestApp()
    private var opened = 0

    private val clipboardManager = object : ClipboardManager {
        @Volatile
        var text: String? = null

        override fun getText(): AnnotatedString? = text?.let { AnnotatedString(it) }
        override fun setText(annotatedString: AnnotatedString) {
            text = annotatedString.text
        }
    }

    private val nativeClipboard = object : Clipboard {
        @Volatile
        var entry: ClipEntry? = null

        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            entry = clipEntry
        }

        val text: String?
            get() = (entry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
    }

    private val openedUris = mutableListOf<String>()
    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            openedUris += uri
        }
    }

    private var paneScene: TestScene? = null
    private var editorScene: TestScene? = null

    private fun openPaneScene(isTouch: Boolean = false): TestScene = paneScene ?: TestScene {
        CompositionLocalProvider(
            LocalClipboard provides nativeClipboard,
            LocalClipboardManager provides clipboardManager,
            LocalUriHandler provides platformUriHandler,
            LocalPaneIsTouch provides isTouch,
        ) {
            ProvideNoteeContextMenus {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
    }.also { paneScene = it }

    private fun openEditorScene(): TestScene = editorScene ?: TestScene(width = 700, height = 420) {
        CompositionLocalProvider(
            LocalAppConfiguration provides AppConfiguration(700.dp, 420.dp),
            LocalClipboard provides nativeClipboard,
            LocalClipboardManager provides clipboardManager,
        ) {
            NoteeTheme {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                )
            }
        }
    }.also { editorScene = it }

    @AfterTest
    fun close() {
        NoteeCopiedPaneSelection.clear()
        paneScene?.close()
        editorScene?.close()
        app.close()
    }

    private suspend fun openNote(text: String) {
        openedUris.clear()
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.settle()
    }

    private fun charCenterInScene(scene: TestScene, shownText: String, charIndex: Int): Offset {
        var found: Offset? = null
        scene.boundsOf { node ->
            val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty()
            val editable = node.config.getOrNull(SemanticsProperties.EditableText)
            val matches = texts.any { it.text == shownText } || editable?.text == shownText
            if (matches) {
                val results = ArrayList<TextLayoutResult>(1)
                val ok = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results) == true
                val layout = results.firstOrNull()
                if (ok && layout != null && shownText.isNotEmpty()) {
                    val idx = charIndex.coerceIn(0, shownText.lastIndex)
                    val box = layout.getBoundingBox(idx)
                    val origin = node.positionInRoot
                    found = Offset(origin.x + box.left + 1f, origin.y + box.center.y)
                }
            }
            found != null
        }
        return checkNotNull(found) { "Could not locate '$shownText'[$charIndex] on screen (texts=${scene.texts.map { it.first }})" }
    }

    private fun afterCharInScene(scene: TestScene, shownText: String, charIndexExclusive: Int): Offset {
        if (charIndexExclusive <= 0) return charCenterInScene(scene, shownText, 0)
        var found: Offset? = null
        scene.boundsOf { node ->
            val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty()
            val editable = node.config.getOrNull(SemanticsProperties.EditableText)
            val matches = texts.any { it.text == shownText } || editable?.text == shownText
            if (matches) {
                val results = ArrayList<TextLayoutResult>(1)
                val ok = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results) == true
                val layout = results.firstOrNull()
                if (ok && layout != null && shownText.isNotEmpty()) {
                    val idx = (charIndexExclusive - 1).coerceIn(0, shownText.lastIndex)
                    val box = layout.getBoundingBox(idx)
                    val origin = node.positionInRoot
                    found = Offset(origin.x + box.right - 0.5f, origin.y + box.center.y)
                }
            }
            found != null
        }
        return checkNotNull(found) { "Could not locate after '$shownText'[$charIndexExclusive]" }
    }

    // ---- PURE ENGINE TESTS ----

    @Test
    fun pureShownRangesAndReplacesKeepNoteeValid() {
        val valueOf: (String) -> NoteeShownValue = { NoteeShownValue("80", isChip = false) }
        val paragraph = "Sur \$budget €, **bonjour** monde"
        // Shown: "Sur 80 €, bonjour monde"
        val fullRange = noteeShownRangeInBlock(0, paragraph, null, 0, paragraph.length, valueOf)
        assertEquals(TextRange(0, "Sur 80 €, bonjour monde".length), fullRange)

        // Joining two paragraphs across bold marks leaves balanced marks
        val twoParagraphs = "Bonjour **tout le monde**\n\n*Comment ça* va ?"
        val startCut = twoParagraphs.indexOf("tout") // inside **...**
        val endCut = twoParagraphs.indexOf("va ?") // right after "*Comment ça* "
        val (joined, caret) = noteePaneSelectionReplace(twoParagraphs, startCut, endCut, "")!!
        assertEquals("Bonjour va ?", joined)
        assertEquals("Bonjour ".length, caret)

        // Joining partial list items removes intermediate items and keeps list valid
        val listNote = "- Pommes\n- Bananes\n- Poires"
        val listFrom = listNote.indexOf("mes")
        val listTo = listNote.indexOf("res")
        val (joinedList, listCaret) = noteePaneSelectionReplace(listNote, listFrom, listTo, "")!!
        assertEquals("- Pomres", joinedList)
        assertEquals("- Pom".length, listCaret)

        // Title + Paragraph single-line join keeps Title
        val titleNote = "# Mon grand\n\ntitre final"
        val titleFrom = titleNote.indexOf("grand")
        val titleTo = titleNote.indexOf("titre")
        val (joinedTitle, _) = noteePaneSelectionReplace(titleNote, titleFrom, titleTo, "")!!
        assertEquals("# Mon titre final", joinedTitle)

        // Newer version note is never modified
        assertNull(noteePaneSelectionReplace("::notee{v=99}\n\nBonjour", 0, 20, ""))

        // Copied text strips markdown marks cleanly
        val copied = noteePaneSelectionCopiedText("# Courses\n\nAcheter **du pain**\n\n- Pommes", 0, 40)
        assertEquals("Courses\n\nAcheter du pain\n\n- Pommes", copied)
    }

    // ---- RENDERED PANE: CTRL+A & CMD+A ----

    @Test
    fun ctrlAAndCmdASelectEntireNoteInPrettyViewAndUndoRestoresIt() = runBlocking {
        val scene = openPaneScene()
        val original = "# Mon titre\n\nPremier **paragraphe** ici.\n\n- Élément un\n- Élément deux"

        // 1. Ctrl+A right after opening the note (fallback focus, no paragraph clicked yet)
        openNote(original)
        app.waitUntil("title is drawn") { scene.renderFrame(); scene.texts.any { it.first == "Mon titre" } }
        scene.pressKey(Key.A, withControlKey = true)
        scene.renderFrame()
        scene.pressKey(Key.C, withControlKey = true)
        scene.renderFrame()
        assertEquals("Mon titre\n\nPremier paragraphe ici.\n\n- Élément un\n- Élément deux", clipboardManager.text)

        // Delete entire note with Backspace, then undo with Ctrl+Z
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("")
        app.settle()
        scene.renderFrame()
        scene.pressKey(Key.Z, withControlKey = true)
        app.waitForEditorText(original)

        // 2. Cmd+A while a single paragraph has focus -> selects the WHOLE note (not just that paragraph!)
        app.waitUntil("paragraph is drawn again") { scene.renderFrame(); scene.texts.any { it.first == "Premier paragraphe ici." } }
        val pBounds = scene.texts.first { it.first == "Premier paragraphe ici." }.second
        scene.clickAt(pBounds.left + 10f, pBounds.center.y)
        app.waitUntil("paragraph field focused") { scene.renderFrame(); scene.focusedFieldText == "Premier paragraphe ici." }

        scene.pressKey(Key.A, withCommandKey = true)
        scene.renderFrame()
        // Cut whole note and paste lossless Notee source back with Cmd+V
        scene.pressKey(Key.X, withCommandKey = true)
        app.waitForEditorText("")
        app.settle()
        scene.renderFrame()
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText(original)

        // Select all again with Ctrl+A and type directly over selection
        app.waitUntil("title is drawn") { scene.renderFrame(); scene.texts.any { it.first == "Mon titre" } }
        scene.pressKey(Key.A, withControlKey = true)
        scene.renderFrame()
        scene.typeText("Nouveau texte")
        app.waitForEditorText("Nouveau texte")
    }

    // ---- RENDERED PANE: SHIFT + CLICK ----

    @Test
    fun shiftClickInPrettyViewRespectsStartAndArrivalPointsForwardBackwardAndRepeated() = runBlocking {
        val scene = openPaneScene()
        val note = "Bonjour tout le monde\n\nMilieu de la note\n\nAu revoir les amis"
        openNote(note)
        app.waitUntil("paragraphs drawn") {
            scene.renderFrame()
            scene.texts.any { it.first == "Bonjour tout le monde" } &&
                scene.texts.any { it.first == "Au revoir les amis" }
        }

        // Click right after "Bonjour " (offset 8 in first paragraph) -> point de départ
        val startPos = afterCharInScene(scene, "Bonjour tout le monde", "Bonjour ".length)
        scene.clickAt(startPos.x, startPos.y)
        app.waitUntil("caret at 'Bonjour '") {
            scene.renderFrame()
            scene.focusedFieldText == "Bonjour tout le monde" && scene.focusedFieldSelection == TextRange("Bonjour ".length)
        }

        // Shift+click right before "les amis" in third paragraph -> point d'arrivée (forward)
        val endPos = charCenterInScene(scene, "Au revoir les amis", "Au revoir ".length)
        scene.shiftClickAt(endPos.x, endPos.y)
        scene.renderFrame()

        // Copy verifies exact range from point de départ to point d'arrivée
        scene.pressKey(Key.C, withCommandKey = true)
        scene.renderFrame()
        assertEquals("tout le monde\n\nMilieu de la note\n\nAu revoir ", clipboardManager.text)

        // Repeated Shift+click to an earlier arrival point (in second paragraph, before "la note") keeps original point de départ!
        val midPos = charCenterInScene(scene, "Milieu de la note", "Milieu de ".length)
        scene.shiftClickAt(midPos.x, midPos.y)
        scene.renderFrame()
        scene.pressKey(Key.C, withCommandKey = true)
        scene.renderFrame()
        assertEquals("tout le monde\n\nMilieu de ", clipboardManager.text)

        // Repeated Shift+click BEFORE point de départ (backward, at 'B' of "Bonjour") keeps original point de départ ("Bonjour ")!
        val beforeStartPos = charCenterInScene(scene, "Bonjour tout le monde", 0)
        scene.shiftClickAt(beforeStartPos.x, beforeStartPos.y)
        scene.renderFrame()
        assertEquals(TextRange("Bonjour ".length, 0), scene.focusedFieldSelection)

        // Shift+click forward again to "les amis" in third paragraph, then Backspace joins cleanly!
        scene.shiftClickAt(endPos.x, endPos.y)
        scene.renderFrame()
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("Bonjour les amis")
        app.waitUntil("joined paragraph drawn and focused") {
            scene.renderFrame()
            scene.focusedFieldText == "Bonjour les amis" || scene.texts.any { it.first == "Bonjour les amis" }
        }

        // Undo brings back the three paragraphs
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
    }

    // ---- RAW EDITOR: CTRL+A & SHIFT+CLICK ACROSS SCROLLED NOTE ----

    @Test
    fun rawEditorCtrlAAndShiftClickAcrossScrolledLinesKeepExactStartAndEnd() = runBlocking {
        val scene = openEditorScene()
        val lines = (1..60).joinToString("\n") { "Ligne numéro %02d avec du texte pour tester le défilement".format(it) }
        openNote(lines)
        app.waitUntil("editor holds lines") {
            scene.renderFrame()
            app.editorViewModel.editorUiState.editorStateFlow.value.textFieldValue.text == lines
        }

        // 1. Ctrl+A selects all even on macOS
        val firstLinePos = charCenterInScene(scene, lines, 6)
        scene.clickAt(firstLinePos.x, firstLinePos.y)
        scene.renderFrame()
        scene.pressKey(Key.A, withControlKey = true)
        app.waitUntil("Ctrl+A selected whole note") {
            scene.renderFrame()
            app.editorViewModel.editorUiState.editorStateFlow.value.textFieldValue.selection == TextRange(0, lines.length)
        }

        // 2. Place cursor at startOffset = 6 on line 1, scroll down, and Shift+click on a lower line:
        //    viewport must NOT yank back to line 1 and selection must be exact TextRange(6, arrivalOffset)!
        val startOffset = 6
        app.editorViewModel.onEditorTextFieldValueChange(
            app.editorViewModel.editorUiState.editorStateFlow.value.bufferId,
            app.editorViewModel.editorUiState.editorStateFlow.value.textFieldValue.copy(selection = TextRange(startOffset)),
        )
        scene.renderFrame()

        // Scroll down deterministically until line 40 is comfortably inside the viewport
        val targetSubstring = "Ligne numéro 40"
        val arrivalExpected = lines.indexOf(targetSubstring) + 5
        repeat(15) {
            val pos = runCatching { charCenterInScene(scene, lines, arrivalExpected) }.getOrNull()
            if (pos != null && pos.y in 60f..340f) return@repeat
            val delta = when {
                pos == null -> 300f
                pos.y > 340f -> (pos.y - 220f).coerceAtLeast(80f)
                else -> (pos.y - 200f).coerceAtMost(-80f)
            }
            scene.scrollBy({ SemanticsProperties.EditableText in it.config }, delta)
            Thread.sleep(100)
            scene.clockMillis += 5_000
            scene.renderFrame()
        }
        val clickTarget = charCenterInScene(scene, lines, arrivalExpected)
        assertTrue(clickTarget.y in 20f..390f, "Line 40 should be inside viewport: $clickTarget")
        scene.shiftClickAt(clickTarget.x, clickTarget.y)
        scene.renderFrame()

        val afterForwardShiftClick = app.editorViewModel.editorUiState.editorStateFlow.value.textFieldValue.selection
        assertEquals(startOffset, afterForwardShiftClick.start, "Point de départ must remain $startOffset")
        assertTrue(
            kotlin.math.abs(afterForwardShiftClick.end - arrivalExpected) <= 1,
            "Point d'arrivée must land at clicked char ($arrivalExpected), got ${afterForwardShiftClick.end}"
        )

        // 3. Reverse direction: place cursor near bottom (arrivalExpected), scroll back up to top, Shift+click at offset 6!
        app.editorViewModel.onEditorTextFieldValueChange(
            app.editorViewModel.editorUiState.editorStateFlow.value.bufferId,
            app.editorViewModel.editorUiState.editorStateFlow.value.textFieldValue.copy(selection = TextRange(arrivalExpected)),
        )
        scene.renderFrame()
        repeat(15) {
            val pos = runCatching { charCenterInScene(scene, lines, startOffset) }.getOrNull()
            if (pos != null && pos.y in 50f..260f) return@repeat
            val delta = if (pos == null) -300f else (pos.y - 120f).coerceAtMost(-80f)
            scene.scrollBy({ SemanticsProperties.EditableText in it.config }, delta)
            Thread.sleep(100)
            scene.clockMillis += 5_000
            scene.renderFrame()
        }
        val topTarget = charCenterInScene(scene, lines, startOffset)
        assertTrue(topTarget.y in 20f..380f, "Line 1 should be inside viewport: $topTarget")
        scene.shiftClickAt(topTarget.x, topTarget.y)
        scene.renderFrame()

        val afterBackwardShiftClick = app.editorViewModel.editorUiState.editorStateFlow.value.textFieldValue.selection
        assertEquals(arrivalExpected, afterBackwardShiftClick.start, "Point de départ at bottom must remain $arrivalExpected")
        assertTrue(
            kotlin.math.abs(afterBackwardShiftClick.end - startOffset) <= 1,
            "Point d'arrivée at top must land at clicked char ($startOffset), got ${afterBackwardShiftClick.end}"
        )
    }

    @Test
    fun shiftClickAcrossScrolledOffBlocksInPrettyViewKeepsOffScreenAnchor() = runBlocking {
        val scene = openPaneScene()
        val blocks = (1..30).joinToString("\n\n") { "Paragraphe numéro %02d dans la vue rendue".format(it) }
        openNote(blocks)
        app.waitUntil("first block drawn") {
            scene.renderFrame()
            scene.texts.any { it.first == "Paragraphe numéro 01 dans la vue rendue" }
        }

        // Click after "Paragraphe " in block 01 (point de départ)
        val firstBlockText = "Paragraphe numéro 01 dans la vue rendue"
        val startPos = afterCharInScene(scene, firstBlockText, "Paragraphe ".length)
        scene.clickAt(startPos.x, startPos.y)
        app.waitUntil("first block focused") {
            scene.renderFrame()
            scene.focusedFieldText == firstBlockText && scene.focusedFieldSelection == TextRange("Paragraphe ".length)
        }

        // Scroll down until block 01 is disposed off-screen and block 25 is visible
        val targetBlockText = "Paragraphe numéro 25 dans la vue rendue"
        repeat(20) {
            scene.renderFrame()
            val targetBounds = scene.texts.firstOrNull { it.first == targetBlockText }?.second
            if (targetBounds != null && targetBounds.center.y in 80f..480f) return@repeat
            scene.scrollBy({ SemanticsActions.ScrollBy in it.config }, 320f)
            Thread.sleep(100)
            scene.clockMillis += 5_000
            scene.renderFrame()
        }
        assertTrue(scene.texts.none { it.first == firstBlockText }, "Block 01 must be scrolled off-screen")
        assertTrue(scene.texts.any { it.first == targetBlockText }, "Block 25 must be visible")

        // Shift+click right before "dans la vue rendue" in block 25 (point d'arrivée)
        val arrivalPos = charCenterInScene(scene, targetBlockText, "Paragraphe numéro 25 ".length)
        scene.shiftClickAt(arrivalPos.x, arrivalPos.y)
        scene.renderFrame()

        // Delete selection with Backspace: block 01 prefix "Paragraphe " joins with block 25 suffix "dans la vue rendue"!
        scene.pressKey(Key.Backspace)
        val expectedJoined = buildString {
            append("Paragraphe dans la vue rendue")
            for (i in 26..30) {
                append("\n\n")
                append("Paragraphe numéro %02d dans la vue rendue".format(i))
            }
        }
        app.waitForEditorText(expectedJoined)
    }

    @Test
    fun cmdVOnFallbackFocusAndSingleBlockSelectionPastesTextInNonEmptyPrettyView() = runBlocking {
        val scene = openPaneScene()
        val initial = "Premier paragraphe\n\n---\n\nDernier paragraphe"
        openNote(initial)
        app.waitUntil("note drawn in Pretty View") {
            scene.renderFrame()
            scene.texts.any { it.first == "Premier paragraphe" } &&
                scene.texts.any { it.first == "Dernier paragraphe" }
        }

        // 1. No block focused (fallback focus) -> Cmd/Ctrl+V appends pasted text as a new paragraph
        clipboardManager.text = "Paragraphe collé en bas"
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText("$initial\n\nParagraphe collé en bas")
        app.waitUntil("appended paragraph rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Paragraphe collé en bas" } ||
                scene.focusedFieldText == "Paragraphe collé en bas"
        }

        // 2. Click divider to select single non-text block -> Cmd/Ctrl+V inserts after divider without deleting it
        val topBounds = scene.texts.first { it.first == "Premier paragraphe" }.second
        val midBounds = scene.texts.first { it.first == "Dernier paragraphe" }.second
        val dividerY = (topBounds.bottom + midBounds.top) / 2f
        scene.clickAt(topBounds.center.x, dividerY)
        scene.renderFrame()

        clipboardManager.text = "Inséré après le séparateur"
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText("Premier paragraphe\n\n---\n\nInséré après le séparateur\n\nDernier paragraphe\n\nParagraphe collé en bas")
    }

    @Test
    fun remoteLanEditPreservesPrettyViewSelectionAndAllowsCopyAndPaste() = runBlocking {
        val scene = openPaneScene()
        val initial = "Bonjour monde\n\nDeuxième bloc"
        openNote(initial)
        val noteId = app.noteRepository.noteEditorSession.editorStateFlow.value.noteId!!
        app.waitUntil("note drawn") {
            scene.renderFrame()
            scene.texts.any { it.first == "Bonjour monde" } && scene.texts.any { it.first == "Deuxième bloc" }
        }

        // Select entire note via Ctrl+A
        scene.pressKey(Key.A, withControlKey = true)
        scene.renderFrame()

        // Remote LAN peer inserts a paragraph at the top -> selection must stay alive and remap cleanly!
        app.noteRepository.noteEditorSession.applyLiveRemoteMerge(noteId) { "Intro distante\n\n$it" }
        app.waitUntil("remote intro rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Intro distante" }
        }

        // Cmd/Ctrl+C still copies the remapped selection (not wiped by the remote edit)
        scene.pressKey(Key.C, withControlKey = true)
        scene.renderFrame()
        assertEquals("Bonjour monde\n\nDeuxième bloc", clipboardManager.text)

        // Another remote edit lands right BEFORE Cmd/Ctrl+V (before PaneBuiltText catches up) ->
        // replacePaneSelection rebases on the remote revision instead of silently failing!
        app.noteRepository.noteEditorSession.applyLiveRemoteMerge(noteId) { "Préfixe — $it" }
        clipboardManager.text = "Remplacement collé"
        scene.pressKey(Key.V, withControlKey = true)
        app.waitForEditorText("Préfixe — Intro distante\n\nRemplacement collé")
    }

    @Test
    fun copyInPrettyViewWritesStyledHtmlAndPreservesStylesOnPasteInPaneAndRawEditor() = runBlocking {
        val scene = openPaneScene()
        val note = "Bonjour **gras** et :red[rouge] [lien](https://example.com)\n\nAutre paragraphe"
        openNote(note)
        app.waitUntil("styled paragraph drawn") {
            scene.renderFrame()
            scene.texts.any { it.first == "Bonjour gras et rouge lien" } &&
                scene.texts.any { it.first == "Autre paragraphe" }
        }

        // 1. Multi-block copy (Cmd/Ctrl+A + C) writes styled HTML alongside plain text
        scene.pressKey(Key.A, withControlKey = true)
        scene.renderFrame()
        scene.pressKey(Key.C, withControlKey = true)
        scene.renderFrame()
        assertEquals("Bonjour gras et rouge lien\n\nAutre paragraphe", clipboardManager.text)
        val wholeHtml = app.clipboard.copiedHtml
        assertTrue(wholeHtml != null && wholeHtml.contains("<strong>gras</strong>"), "Expected bold HTML, got: $wholeHtml")
        assertTrue(wholeHtml.contains("#EA312C"), "Expected red color HTML, got: $wholeHtml")
        assertTrue(wholeHtml.contains("href=\"https://example.com\""), "Expected link HTML, got: $wholeHtml")

        // 2. Single-block selection inside first paragraph ("gras et rouge lien") -> rich HTML + lossless raw paste
        val targetShown = "Bonjour gras et rouge lien"
        val pBounds = scene.texts.first { it.first == targetShown }.second
        scene.clickAt(pBounds.left + 10f, pBounds.center.y)
        app.waitUntil("paragraph focused") {
            scene.renderFrame()
            scene.focusedFieldText == targetShown
        }
        val selStart = charCenterInScene(scene, targetShown, "Bonjour ".length)
        val selEnd = afterCharInScene(scene, targetShown, targetShown.length)
        scene.clickAt(selStart.x, selStart.y)
        scene.renderFrame()
        scene.shiftClickAt(selEnd.x, selEnd.y)
        scene.renderFrame()
        app.clipboard.copiedHtml = null
        scene.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("single-block rich copy completed") {
            scene.renderFrame()
            app.clipboard.copiedHtml != null
        }
        val inlineHtml = app.clipboard.copiedHtml!!
        assertTrue(inlineHtml.contains("<strong>gras</strong>"), "Expected inline bold HTML, got: $inlineHtml")
        assertTrue(inlineHtml.contains("#EA312C"), "Expected inline red color HTML, got: $inlineHtml")
        assertTrue(inlineHtml.contains("href=\"https://example.com\""), "Expected inline link HTML, got: $inlineHtml")
        assertEquals("gras et rouge lien", NoteeCopiedPaneSelection.shownText)
        assertEquals("**gras** et :red[rouge] [lien](https://example.com)", NoteeCopiedPaneSelection.rawSource)
        clipboardManager.text = "gras et rouge lien"

        // Paste inline right after "Autre " (where ** opens cleanly) keeps bold, color, and link!
        val secondMidPos = afterCharInScene(scene, "Autre paragraphe", "Autre ".length)
        scene.clickAt(secondMidPos.x, secondMidPos.y)
        app.waitUntil("second paragraph focused") {
            scene.renderFrame()
            scene.focusedFieldText == "Autre paragraphe"
        }
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText(
            "Bonjour **gras** et :red[rouge] [lien](https://example.com)\n\nAutre **gras** et :red[rouge] [lien](https://example.com)paragraphe"
        )

        // Paste into a fresh empty note in the raw editor also inserts the lossless Notee source!
        val edScene = openEditorScene()
        openNote("")
        app.waitUntil("raw editor ready") {
            edScene.renderFrame()
            app.editorViewModel.editorUiState.editorStateFlow.value.textFieldValue.text == ""
        }
        edScene.clickAt(80f, 80f)
        edScene.renderFrame()
        edScene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText("**gras** et :red[rouge] [lien](https://example.com)")
    }

    @Test
    fun pasteRawBlockIntoTopPlacedParagraphAndEmptyLinePreservesTitleStyle() = runBlocking {
        // 1. Pasting "# Billet retour" into a PlacedParagraph opened above the first block places it
        //    at the TOP of the note (not appended to the end) and keeps the heading syntax.
        openNote("---\n\n# Billet retour")
        app.waitUntil("first block ready") {
            app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value.isNotEmpty()
        }
        val firstKey = app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value.first().key
        app.ui { app.compositionViewModel.compositionUiState.onGapClicked(null, firstKey) }
        app.waitUntil("top placed paragraph opened") {
            app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value != null
        }
        val placed = app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value!!
        val pasteTop = placed.item.editing?.toolbar?.pasteRawBlock
        assertNotNull(pasteTop, "Expected pasteRawBlock on top PlacedParagraph")
        assertTrue(pasteTop(null, "# Billet retour"))
        app.waitForEditorText("# Billet retour\n\n---\n\n# Billet retour")

        // 2. Pasting "# Billet retour" into an existing empty paragraph line preserves heading syntax
        //    at that exact line.
        openNote("Premier\n\n\n\nDernier")
        app.waitUntil("empty paragraph item ready") {
            app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value.any {
                it is CompositionItem.Text && it.editing?.block?.text?.isEmpty() == true
            }
        }
        val emptyItem = app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value
            .filterIsInstance<CompositionItem.Text>()
            .first { it.editing?.block?.text?.isEmpty() == true }
        val emptyBlock = emptyItem.editing!!.block!!
        val pasteEmpty = emptyItem.editing!!.toolbar?.pasteRawBlock
        assertNotNull(pasteEmpty, "Expected pasteRawBlock on empty paragraph")
        assertTrue(pasteEmpty(emptyBlock, "# Billet retour"))
        app.waitForEditorText("Premier\n\n# Billet retour\n\nDernier")
    }

    @Test
    fun cutFormattedTextPreservesStyleViaPreCollapsePriming() = runBlocking {
        val scene = openPaneScene()
        val initial = "Bonjour **gras** fin\n\nAutre  ligne"
        openNote(initial)
        app.waitUntil("paragraph shown") {
            scene.renderFrame()
            scene.texts.any { it.first == "Bonjour gras fin" }
        }
        val pBounds = scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Bonjour gras fin" }
        }!!
        scene.clickAt(pBounds.left + 10f, pBounds.center.y)
        app.waitUntil("paragraph focused") {
            scene.renderFrame()
            scene.focusedFieldText == "Bonjour gras fin"
        }
        val selStart = charCenterInScene(scene, "Bonjour gras fin", "Bonjour ".length)
        val selEnd = afterCharInScene(scene, "Bonjour gras fin", "Bonjour gras".length)
        scene.clickAt(selStart.x, selStart.y)
        scene.renderFrame()
        scene.shiftClickAt(selEnd.x, selEnd.y)
        scene.renderFrame()
        app.clipboard.copiedHtml = null
        scene.pressKey(Key.X, withCommandKey = true)
        app.waitUntil("cut removed text and wrote rich html") {
            scene.renderFrame()
            app.clipboard.copiedHtml != null
        }
        val cutHtml = app.clipboard.copiedHtml!!
        assertTrue(cutHtml.contains("<strong>gras</strong>"), "Expected bold HTML on Cut, got: $cutHtml")
        assertTrue(cutHtml.contains("<!--noteelus-v1:"), "Expected embedded Notee metadata on Cut, got: $cutHtml")
        clipboardManager.text = "gras"

        val destPos = afterCharInScene(scene, "Autre  ligne", "Autre ".length)
        scene.clickAt(destPos.x, destPos.y)
        app.waitUntil("second line focused") {
            scene.renderFrame()
            scene.focusedFieldText == "Autre  ligne"
        }
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText("Bonjour  fin\n\nAutre **gras** ligne")
    }

    @Test
    fun pastingFullHeadingMidSentenceUsesInlineRawWithoutHash() = runBlocking {
        val scene = openPaneScene()
        openNote("# **Billet** retour\n\nAller Lyon")
        app.waitUntil("heading and paragraph shown") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour" } && scene.texts.any { it.first == "Aller Lyon" }
        }
        val hBounds = scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Billet retour" }
        }!!
        scene.clickAt(hBounds.left + 10f, hBounds.center.y)
        app.waitUntil("heading focused") {
            scene.renderFrame()
            scene.focusedFieldText == "Billet retour"
        }
        val hStart = charCenterInScene(scene, "Billet retour", 0)
        val hEnd = afterCharInScene(scene, "Billet retour", "Billet retour".length)
        scene.clickAt(hStart.x, hStart.y)
        scene.renderFrame()
        scene.shiftClickAt(hEnd.x, hEnd.y)
        scene.renderFrame()
        app.clipboard.copiedHtml = null
        scene.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("heading copied") {
            scene.renderFrame()
            app.clipboard.copiedHtml != null
        }
        assertTrue(app.clipboard.copiedHtml!!.contains("<!--noteelus-v1:"))
        clipboardManager.text = "Billet retour"

        // Paste into the middle of "Aller Lyon" -> must insert inline "**Billet** retour", NOT "# **Billet** retour"
        val midPos = afterCharInScene(scene, "Aller Lyon", "Aller ".length)
        scene.clickAt(midPos.x, midPos.y)
        app.waitUntil("paragraph focused") {
            scene.renderFrame()
            scene.focusedFieldText == "Aller Lyon"
        }
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText("# **Billet** retour\n\nAller **Billet** retourLyon")
    }

    @Test
    fun touchLongPressSelectsWordWithHandlesWithoutOpeningBlockMenu() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val startHandleDesc = getString(Res.string.pane_selection_handle_start)
        val endHandleDesc = getString(Res.string.pane_selection_handle_end)
        val copyDesc = getString(Res.string.menu_text_copy)
        openNote("# Billet retour\n\nLyon **Part Dieu** 17:22")
        app.waitUntil("heading rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour" }
        }
        val billetPos = charCenterInScene(scene, "Billet retour", 2)
        scene.touch(listOf(billetPos), isLongPress = true)
        app.waitUntil("both selection handles appear and no block menu opens") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.popupCount == 0 &&
                scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }.size == 1 &&
                scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(endHandleDesc) == true }.size == 1
        }
        assertEquals(0, scene.popupCount, "Long-press on text must NOT open the block menu")
        scene.clickOn { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyDesc) == true }
        app.waitUntil("copied word") {
            scene.renderFrame()
            clipboardManager.text == "Billet"
        }
    }

    @Test
    fun touchLongPressAndDragAcrossBlocksCopiesLosslesslyWithHeadingPrefix() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val copyDesc = getString(Res.string.menu_text_copy)
        val note = "# Billet retour\n\nLyon **Part Dieu** 17:22"
        openNote(note)
        app.waitUntil("blocks rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour" } && scene.texts.any { it.first == "Lyon Part Dieu 17:22" }
        }
        val startPos = charCenterInScene(scene, "Billet retour", 1)
        val endPos = afterCharInScene(scene, "Lyon Part Dieu 17:22", "Lyon Part Dieu 17:22".length)
        scene.touch(listOf(startPos, endPos), isLongPress = true, steps = 12)
        app.waitUntil("selection bar appears") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyDesc) == true }.isNotEmpty()
        }
        app.clipboard.copiedHtml = null
        scene.clickOn { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyDesc) == true }
        app.waitUntil("copied cross-block selection") {
            scene.renderFrame()
            app.clipboard.copiedHtml != null
        }
        assertEquals("Billet retour\n\nLyon Part Dieu 17:22", clipboardManager.text)
        val rawHtml = app.clipboard.copiedHtml!!
        assertTrue(rawHtml.contains("<h1"), "Expected heading HTML, got: $rawHtml")
        assertTrue(rawHtml.contains("<strong>Part Dieu</strong>"), "Expected bold HTML, got: $rawHtml")
        assertEquals(note, NoteeCopiedPaneSelection.rawSource)
    }

    @Test
    fun touchDragHandlesExtendUpAndDownAcrossBlocksAndAllowCrossover() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val startHandleDesc = getString(Res.string.pane_selection_handle_start)
        val endHandleDesc = getString(Res.string.pane_selection_handle_end)
        val copyDesc = getString(Res.string.menu_text_copy)
        openNote("# Titre haut\n\nMilieu mot fin\n\nBas ligne")
        app.waitUntil("blocks rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Milieu mot fin" } && scene.texts.any { it.first == "Bas ligne" }
        }
        // Long-press middle word "mot"
        val motPos = charCenterInScene(scene, "Milieu mot fin", "Milieu ".length + 1)
        scene.touch(listOf(motPos), isLongPress = true)
        app.waitUntil("handles visible") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }.size == 1 &&
                scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(endHandleDesc) == true }.size == 1
        }
        val midBounds = scene.texts.first { it.first == "Milieu mot fin" }.second
        // Drag End handle down onto "Bas ligne"
        val endHandle = scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(endHandleDesc) == true }!!
        val basBounds = scene.texts.first { it.first == "Bas ligne" }.second
        scene.touch(listOf(endHandle.center, Offset(basBounds.right + 24f, endHandle.center.y + (basBounds.center.y - midBounds.center.y))), steps = 10)
        scene.renderFrame()
        // Drag Start handle up onto "# Titre haut"
        val startHandle = scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }!!
        val hautBounds = scene.texts.first { it.first == "Titre haut" }.second
        scene.touch(listOf(startHandle.center, Offset(hautBounds.left + 2f, startHandle.center.y + (hautBounds.center.y - midBounds.center.y))), steps = 10)
        scene.renderFrame()
        scene.clickOn { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyDesc) == true }
        app.waitUntil("copied extended selection across all three blocks (got=${clipboardManager.text})") {
            scene.renderFrame()
            clipboardManager.text?.contains("Titre haut") == true && clipboardManager.text?.contains("Bas ligne") == true
        }
        assertTrue(NoteeCopiedPaneSelection.rawSource?.startsWith("# Titre haut") == true)

        // Crossover: long-press "mot" again and drag Start handle DOWN past "mot" onto "Bas ligne"
        clipboardManager.text = null
        scene.touch(listOf(motPos), isLongPress = true)
        app.waitUntil("handles visible for crossover") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }.size == 1
        }
        val crossStart = scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }!!
        scene.touch(listOf(crossStart.center, Offset(basBounds.right + 24f, crossStart.center.y + (basBounds.center.y - midBounds.center.y))), steps = 10)
        scene.renderFrame()
        scene.clickOn { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyDesc) == true }
        app.waitUntil("copied crossed-over selection (got=${clipboardManager.text})") {
            scene.renderFrame()
            clipboardManager.text?.contains("Bas ligne") == true
        }
    }

    @Test
    fun touchLongPressInsideFocusedFieldSwitchesToFreeSelectionHandles() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val startHandleDesc = getString(Res.string.pane_selection_handle_start)
        val endHandleDesc = getString(Res.string.pane_selection_handle_end)
        openNote("Premier bloc texte\n\nDeuxième bloc")
        app.waitUntil("blocks rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Premier bloc texte" }
        }
        // First tap enters editing (BasicTextField)
        val firstPos = charCenterInScene(scene, "Premier bloc texte", 2)
        scene.touch(listOf(firstPos))
        app.waitUntil("field focused") {
            scene.renderFrame()
            scene.focusedFieldText == "Premier bloc texte"
        }
        // Long-press inside the focused field switches to free cross-block handles
        val wordPos = charCenterInScene(scene, "Premier bloc texte", "Premier ".length + 1)
        scene.touch(listOf(wordPos), isLongPress = true)
        app.waitUntil("free selection handles replace editing field") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }.size == 1 &&
                scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(endHandleDesc) == true }.size == 1
        }
    }

    @Test
    fun touchTapOutsideDismissesSelectionAndDotsOpensBlockMenu() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val startHandleDesc = getString(Res.string.pane_selection_handle_start)
        val dotsDesc = getString(Res.string.a11y_node_actions)
        openNote("# Billet retour\n\nAutre paragraphe")
        app.waitUntil("blocks rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour" } && scene.texts.any { it.first == "Autre paragraphe" }
        }
        val billetPos = charCenterInScene(scene, "Billet retour", 2)
        scene.touch(listOf(billetPos), isLongPress = true)
        app.waitUntil("handles visible") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }.size == 1
        }
        // Tap outside clears selection
        val otherBounds = scene.texts.first { it.first == "Autre paragraphe" }.second
        scene.touch(listOf(Offset(otherBounds.center.x, otherBounds.center.y)))
        app.waitUntil("selection dismissed") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }.isEmpty()
        }
        // Long-press again and tap ⋮ on the bar to open the block menu
        scene.touch(listOf(billetPos), isLongPress = true)
        app.waitUntil("bar visible") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(dotsDesc) == true }.size == 1
        }
        scene.clickOn { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(dotsDesc) == true }
        app.waitUntil("block menu opens") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.popupCount == 1
        }
    }

    @Test
    fun touchLongPressOnHeadingThenDragRightHandleDownSelectsBelowBlocks() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val startHandleDesc = getString(Res.string.pane_selection_handle_start)
        val endHandleDesc = getString(Res.string.pane_selection_handle_end)
        val copyDesc = getString(Res.string.menu_text_copy)
        val note = "# Billet retour\n\nLyon **Part Dieu** 17:22\n\n---"
        openNote(note)
        app.waitUntil("heading and paragraph rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour" } && scene.texts.any { it.first == "Lyon Part Dieu 17:22" }
        }
        // Long-press "Billet" on the tall H1 heading and release
        val billetPos = charCenterInScene(scene, "Billet retour", 2)
        scene.touch(listOf(billetPos), isLongPress = true)
        app.waitUntil("handles visible on heading") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(startHandleDesc) == true }.size == 1 &&
                scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(endHandleDesc) == true }.size == 1
        }
        // Grab the right (end) handle and drag it down onto "Lyon Part Dieu 17:22" and across "---"
        val headingBounds = scene.texts.first { it.first == "Billet retour" }.second
        val lineBounds = scene.texts.first { it.first == "Lyon Part Dieu 17:22" }.second
        val endHandle = scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(endHandleDesc) == true }!!
        val dragTargetY = endHandle.center.y + (lineBounds.bottom - headingBounds.bottom) + 28f
        scene.touch(listOf(endHandle.center, Offset(lineBounds.right + 24f, dragTargetY)), steps = 12)
        scene.renderFrame()
        scene.clickOn { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyDesc) == true }
        app.waitUntil("copied heading and paragraph below (got=${clipboardManager.text})") {
            scene.renderFrame()
            clipboardManager.text?.contains("Billet retour") == true &&
                clipboardManager.text?.contains("Lyon Part Dieu 17:22") == true
        }
        val raw = NoteeCopiedPaneSelection.rawSource.orEmpty()
        assertTrue(raw.startsWith("# Billet retour"), "Expected '# Billet retour' prefix, got: $raw")
        assertTrue(raw.contains("**Part Dieu**"), "Expected bold markup preserved, got: $raw")
    }

    @Test
    fun nativeAndroidCollapseBeforeCopyAndGetClipEntryPastePreservesStyle() = runBlocking {
        // 1. Simulate Android's copyWithResult(cancelSelection=true) -> onValueChange collapses selection -> setClipEntry
        val richPayload = com.melanoxy.noteelus.core.notee.NoteeClipboardPayload(
            plain = "Billet retour",
            inlineRaw = "Billet retour",
            blockRaw = "# Billet retour",
            html = "<h1>Billet retour</h1>",
        )
        var livePayload: com.melanoxy.noteelus.core.notee.NoteeClipboardPayload? = richPayload
        val controller = com.melanoxy.noteelus.core.platform.NoteeRichClipboardController(
            prepareCopyPayload = { livePayload },
        )
        // onValueChange primes BEFORE selection collapses
        controller.primeCopy()
        // Compose now collapses selection so live query returns null
        livePayload = null
        // setClipEntry consumes the primed payload matching the plain text
        val consumed = controller.consumePrimedCopy("Billet retour")
        assertNotNull(consumed)
        assertEquals("# Billet retour", consumed.blockRaw)

        // 2. Simulate Android's getClipEntry() paste interception
        val embeddedHtml = com.melanoxy.noteelus.core.notee.embedNoteeClipboardPayload("<h1>Billet retour</h1>", richPayload)
        val richEntry = com.melanoxy.noteelus.core.platform.richClipEntryOf("Billet retour", embeddedHtml)
        val plainEntry = ClipEntry(java.awt.datatransfer.StringSelection("Plain only"))
        var pasted: com.melanoxy.noteelus.core.notee.NoteeClipboardPayload? = null
        val onGetClipEntry: suspend (ClipEntry?) -> Boolean = { entry ->
            val payload = com.melanoxy.noteelus.core.platform.resolvePastePayload(entry, null, null)
            if (payload != null && payload.hasFormatting) {
                pasted = payload
                true
            } else {
                false
            }
        }
        assertTrue(onGetClipEntry(richEntry), "Rich ClipEntry must be intercepted and return true so Android returns null")
        assertEquals("# Billet retour", pasted?.blockRaw)
        assertTrue(!onGetClipEntry(plainEntry), "Plain-only ClipEntry must fall through to default paste")
    }

    @Test
    fun tapAfterTextDirectlyAbovePdfPlacesCaretAndAllowsEditingAndEnter() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val initial = "# Billet retour\n\nLyon Part Dieu **17:22** - :hl[29/12/2026]\n![doc.pdf](doc.pdf)"
        openNote(initial)
        app.waitUntil("heading and line above pdf rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour" } &&
                scene.texts.any { it.first == "Lyon Part Dieu 17:22 - 29/12/2026" }
        }
        val lineBounds = scene.texts.first { it.first == "Lyon Part Dieu 17:22 - 29/12/2026" }.second
        // Tap to the right of the highlighted date, just like in the user screenshot
        scene.touch(listOf(Offset(lineBounds.right + 40f, lineBounds.center.y)))
        app.waitUntil("text segment becomes editable") {
            scene.renderFrame()
            scene.focusedFieldText == "Lyon Part Dieu 17:22 - 29/12/2026"
        }
        scene.typeText(" OK")
        app.waitForEditorText("# Billet retour\n\nLyon Part Dieu **17:22** - :hl[29/12/2026 OK]\n![doc.pdf](doc.pdf)")
    }

    @Test
    fun pasteIntoEmptyLineAbovePdfSeparatesWithBlankLine() = runBlocking {
        val scene = openPaneScene(isTouch = false)
        val initial = "\n![doc.pdf](doc.pdf)"
        openNote(initial)
        app.waitUntil("pdf rendered with empty line above") {
            scene.renderFrame()
            scene.texts.any { it.first.contains("doc.pdf") }
        }
        val pdfBounds = scene.texts.first { it.first.contains("doc.pdf") }.second
        scene.clickAt(pdfBounds.left, maxOf(10f, pdfBounds.top - 20f))
        app.waitUntil("empty line focused") {
            scene.renderFrame()
            scene.focusedFieldText == ""
        }
        val payload = com.melanoxy.noteelus.core.notee.NoteeClipboardPayload(
            plain = "Billet retour\nLyon Part Dieu 17:22",
            inlineRaw = "Billet retour\nLyon Part Dieu 17:22",
            blockRaw = "# Billet retour\nLyon Part Dieu 17:22",
            html = "<h1>Billet retour</h1><p>Lyon Part Dieu 17:22</p>",
        )
        val embeddedHtml = com.melanoxy.noteelus.core.notee.embedNoteeClipboardPayload(payload.html!!, payload)
        clipboardManager.text = payload.plain
        app.clipboard.copyRich(payload.plain, embeddedHtml)
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText("# Billet retour\nLyon Part Dieu 17:22\n\n![doc.pdf](doc.pdf)")
    }

    @Test
    fun imeCommitWithTrailingNewlineTriggersBlockEnterRule() = runBlocking {
        val seenKeys = mutableListOf<com.melanoxy.noteelus.feature.pane.NoteeShownKey>()
        val editor = com.melanoxy.noteelus.feature.pane.NoteeShownTextEditor(
            shown = AnnotatedString("Buy "),
            block = com.melanoxy.noteelus.feature.pane.NoteePaneBlock(0, "- Buy "),
            editing = com.melanoxy.noteelus.feature.pane.NoteeShownEditing(
                block = com.melanoxy.noteelus.feature.pane.NoteePaneBlock(0, "- Buy "),
                write = { expected, base, baseShown, from, to, typed, _ ->
                    if ('\n' in typed || '\r' in typed) com.melanoxy.noteelus.feature.pane.NoteeShownWritten.Refused
                    else {
                        val next = baseShown.replaceRange(from, to, typed)
                        val blk = com.melanoxy.noteelus.feature.pane.NoteePaneBlock(expected?.start ?: 0, "- $next")
                        com.melanoxy.noteelus.feature.pane.NoteeShownWritten.Written(blk, AnnotatedString(next))
                    }
                },
                isInNote = { true },
                onUndo = {},
                onRedo = {},
                onFocusChange = { _, _ -> },
                onKey = { key, _, _, shown, _ ->
                    seenKeys += key
                    key == com.melanoxy.noteelus.feature.pane.NoteeShownKey.Enter && shown == "Buy milk"
                },
            ),
        )
        editor.startAt(4)
        editor.onValueChange(
            androidx.compose.ui.text.input.TextFieldValue("Buy milk\n", TextRange(9)),
            baseText = "Buy ",
        )
        assertEquals("Buy milk", editor.committedText)
        assertEquals(listOf(com.melanoxy.noteelus.feature.pane.NoteeShownKey.Enter), seenKeys)
    }

    @Test
    fun touchSelectionAbovePdfDoesNotHighlightPdfCard() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val initial = "Billet **retour** Lyon\n![doc.pdf](doc.pdf)"
        openNote(initial)
        app.waitUntil("text and pdf rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour Lyon" } &&
                scene.texts.any { it.first.contains("doc.pdf") }
        }
        val copyDesc = getString(Res.string.menu_text_copy)
        val billetPos = charCenterInScene(scene, "Billet retour Lyon", 2)
        scene.touch(listOf(billetPos), isLongPress = true)
        app.waitUntil("selection bar visible") {
            scene.clockMillis += 50
            scene.renderFrame()
            scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyDesc) == true }.size == 1
        }
        val built = app.compositionViewModel.compositionUiState.builtTextStateFlow.value!!
        val pdfItem = app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value
            .filterIsInstance<CompositionItem.Attachment>().first()
        val pdfRange = built.itemRangeOf(pdfItem.key)!!
        val lineEnd = initial.indexOf('\n')
        assertTrue(pdfRange.first > lineEnd, "Expected PDF itemRangeOf ($pdfRange) to start after newline ($lineEnd)")
    }

    @Test
    fun detectGboardChipPasteGuardsCompositionAndClipboard() {
        com.melanoxy.noteelus.core.notee.NoteeClipboardMemory.clear()
        val payload = com.melanoxy.noteelus.core.notee.NoteeClipboardPayload(
            plain = "Lyon",
            inlineRaw = "**Lyon**",
            blockRaw = "**Lyon**",
        )
        com.melanoxy.noteelus.core.notee.NoteeClipboardMemory.record(payload)

        // Composing text must never trigger chip paste
        assertNull(
            com.melanoxy.noteelus.core.platform.detectGboardChipPaste(
                baseCommitted = "De ",
                renderedText = "De ",
                changed = androidx.compose.ui.text.input.TextFieldValue("De Lyon", TextRange(7), composition = TextRange(3, 7)),
                isDesktop = false,
                currentClipboardPlain = "Lyon",
            ),
        )
        // Mismatched clipboard plain must reject stale memory hit
        assertNull(
            com.melanoxy.noteelus.core.platform.detectGboardChipPaste(
                baseCommitted = "De ",
                renderedText = "De ",
                changed = androidx.compose.ui.text.input.TextFieldValue("De Lyon", TextRange(7)),
                isDesktop = false,
                currentClipboardPlain = "Paris",
            ),
        )
        // Exact clipboard match without composition triggers paste
        val hit = com.melanoxy.noteelus.core.platform.detectGboardChipPaste(
            baseCommitted = "De ",
            renderedText = "De ",
            changed = androidx.compose.ui.text.input.TextFieldValue("De Lyon", TextRange(7)),
            isDesktop = false,
            currentClipboardPlain = "Lyon",
        )
        assertNotNull(hit)
        assertEquals(3, hit.first)
        assertEquals(3, hit.second)
        assertEquals("**Lyon**", hit.third.inlineRaw)
    }

    @Test
    fun touchToolbarFormatsActivePaneSelectionAndWhitespaceRightOfLinkPlacesCaret() = runBlocking {
        val scene = openPaneScene(isTouch = true)
        val initial = "# Billet retour\n\nVoir [doc](https://example.com)"
        openNote(initial)
        app.waitUntil("note rendered") {
            scene.renderFrame()
            scene.texts.any { it.first == "Billet retour" } &&
                scene.texts.any { it.first == "Voir doc" }
        }
        val updated = app.compositionViewModel.compositionUiState.onFormatPaneSelection(
            initial,
            "# Billet ".length,
            "# Billet retour".length,
            com.melanoxy.noteelus.feature.pane.PrettyFormatTool.Bold,
        )
        assertNotNull(updated)
        assertTrue(updated.first.startsWith("# Billet **retour**"), updated.first)

        // Tap whitespace well to the right of the short link "Voir doc" -> places caret instead of opening link
        val docRight = charCenterInScene(scene, "Voir doc", "Voir doc".lastIndex)
        val rightWhitespace = Offset(docRight.x + 180f, docRight.y)
        scene.touch(listOf(rightWhitespace), isLongPress = false)
        app.waitUntil("link line opened for editing") {
            scene.clockMillis += 40
            scene.renderFrame()
            scene.allBoundsOf { SemanticsProperties.EditableText in it.config }.isNotEmpty()
        }
        assertTrue(openedUris.isEmpty(), "Tapping whitespace right of link must not open the URL (opened=$openedUris)")
    }
}
