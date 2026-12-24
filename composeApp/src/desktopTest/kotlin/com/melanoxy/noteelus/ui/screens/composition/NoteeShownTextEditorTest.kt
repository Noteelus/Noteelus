package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.noteePaneTextEditOf
import com.melanoxy.noteelus.core.notee.noteeSourceEditOf
import com.melanoxy.noteelus.feature.editor.composition.NoteePaneTextWriter
import com.melanoxy.noteelus.feature.editor.composition.NoteeParagraphWriter
import com.melanoxy.noteelus.feature.editor.composition.noteeEditableText
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownKey
import com.melanoxy.noteelus.feature.pane.NoteeShownTextEditor
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.editOf
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// What a text of the pane does with what the field gives it: bursts, refusals, values stepped over,
// and text being composed by an input method. The note here is one paragraph from offset 0
class NoteeShownTextEditorTest {

    private fun valueOf(source: String) = NoteeShownValue(if (source == "budget") "80" else "#NOM?", isChip = source != "budget")

    private var note = ""
    private val writes = mutableListOf<String>()
    private val bursts = mutableListOf<Any>()

    private fun shownOf(source: String) = noteeEditableText(source, ::valueOf, lightNoteeColors())

    private val editing = NoteeShownEditing(
        block = null,
        write = { expected, base, _, from, to, typed, burst ->
            if (expected != null && note != expected.text) NoteeShownWritten.Stale
            else noteeSourceEditOf(base, from, to, typed, ::valueOf)?.let { edit ->
                note = base.replaceRange(edit.start, edit.end, edit.text)
                writes += note
                bursts += burst
                NoteeShownWritten.Written(NoteePaneBlock(0, note), shownOf(note))
            } ?: NoteeShownWritten.Refused
        },
        isInNote = { block -> block.text == note },
        onUndo = {}, onRedo = {}, onFocusChange = { _, _ -> },
    )

    private fun editorOf(text: String): NoteeShownTextEditor {
        note = text
        return NoteeShownTextEditor(shownOf(text), NoteePaneBlock(0, text), editing.copy(block = NoteePaneBlock(0, text)))
    }

    // A key typed at the caret, as the field gives it
    private fun NoteeShownTextEditor.type(text: String) {
        val now = value
        val caret = now.selection.min
        onValueChange(TextFieldValue(now.text.substring(0, caret) + text + now.text.substring(now.selection.max), TextRange(caret + text.length)))
    }

    private fun NoteeShownTextEditor.backspace() {
        val now = value
        val caret = now.selection.min
        onValueChange(TextFieldValue(now.text.removeRange(caret - 1, caret), TextRange(caret - 1)))
    }

    // The Delete key: the character after the caret goes
    private fun NoteeShownTextEditor.delete() {
        val now = value
        val caret = now.selection.min
        onValueChange(TextFieldValue(now.text.removeRange(caret, caret + 1), TextRange(caret)))
    }

    private fun NoteeShownTextEditor.moveTo(caret: Int) = onValueChange(value.copy(selection = TextRange(caret)))

    @Test
    fun aBackspacePastWhereTheBurstBeganStaysInTheBurst() {
        val editor = editorOf("abc")
        editor.startAt(3)
        editor.type("d")
        editor.backspace()
        editor.backspace()
        assertEquals("ab", note)
        assertEquals("ab", editor.value.text)
        assertEquals(TextRange(2), editor.value.selection)
        assertEquals(1, bursts.distinct().size)
    }

    @Test
    fun aDeleteAfterWhatWasTypedStaysInTheBurst() {
        val editor = editorOf("abcd")
        editor.startAt(2)
        editor.type("x")
        editor.delete()
        assertEquals("abxd", note)
        assertEquals("abxd", editor.value.text)
        assertEquals(TextRange(3), editor.value.selection)
        assertEquals(1, bursts.distinct().size)
    }

    @Test
    fun aBurstIsWrittenAgainstItsStartSoThatATypedNameGetsItsBackslash() {
        val editor = editorOf("Prix ")
        editor.startAt(5)
        "\$budget".forEach { editor.type(it.toString()) }

        assertEquals("Prix \\\$budget", note)
        assertEquals("Prix \$budget", editor.value.text)
        assertEquals(TextRange(12), editor.value.selection)
        // One burst, one token
        assertEquals(1, bursts.distinct().size)
    }

    @Test
    fun aCaretThatMovesStartsANewBurst() {
        val editor = editorOf("ab")
        editor.startAt(2)
        editor.type("c")
        editor.moveTo(0)
        editor.type("d")
        assertEquals("dabc", note)
        assertEquals(2, bursts.distinct().size)
    }

    @Test
    fun aRefusedKeyLeavesTheTextAsItWasAndStartsANewBurst() {
        // A $ typed on its own is text; a b typed after it, in another change, would make it a name
        val editor = editorOf("\$")
        editor.startAt(1)
        editor.type("b")
        assertEquals("\$", note)
        assertEquals("\$", editor.value.text)
        assertEquals(TextRange(1), editor.value.selection)

        editor.type(" €")
        assertEquals("\$ €", note)
        assertEquals(1, bursts.distinct().size)
    }

    @Test
    fun theCaretStepsOverAValueAndABackspaceTakesItWhole() {
        val editor = editorOf("Sur \$budget €")
        editor.startAt(6)
        // A key to the left from after « 80 » lands before it
        editor.onValueChange(editor.value.copy(selection = TextRange(5)))
        assertEquals(TextRange(4), editor.value.selection)
        // A click inside it goes to its nearest side
        editor.startAt(5)
        assertEquals(TextRange(4), editor.value.selection)
        // A selection that ends inside it takes all of it
        editor.onValueChange(editor.value.copy(selection = TextRange(4, 5)))
        assertEquals(TextRange(4, 6), editor.value.selection)

        editor.moveTo(6)
        editor.backspace()
        assertEquals("Sur  €", note)
        assertEquals("Sur  €", editor.value.text)
        assertEquals(TextRange(4), editor.value.selection)
    }

    @Test
    fun composedTextIsNeverWrittenNorResetUntilItIsCommitted() {
        val editor = editorOf("caf")
        editor.startAt(3)
        // A dead key on the Mac: the accent is composed first
        editor.onValueChange(TextFieldValue("caf´", TextRange(4), composition = TextRange(3, 4)))
        assertEquals(emptyList(), writes)

        // A reading of the note while it composes changes nothing it shows
        note = "cafx"
        editor.onRead(shownOf("cafx"), NoteePaneBlock(0, "cafx"), editing)
        assertEquals("caf´", editor.value.text)
        note = "caf"
        editor.onRead(shownOf("caf"), NoteePaneBlock(0, "caf"), editing)

        editor.onValueChange(TextFieldValue("café", TextRange(4)))
        assertEquals(listOf("café"), writes)
        assertEquals(TextRange(4), editor.value.selection)
    }

    @Test
    fun whatIsLeftComposingIsWrittenWhenTheFocusGoes() {
        val editor = editorOf("bon")
        editor.startAt(3)
        editor.onValueChange(TextFieldValue("bonjour", TextRange(7), composition = TextRange(3, 7)))
        assertEquals(emptyList(), writes)
        editor.onFocusLost()
        assertEquals(listOf("bonjour"), writes)
    }

    @Test
    fun aBlockChangedUnderneathIsShownAsTheNoteHasIt() {
        val editor = editorOf("abc")
        editor.startAt(3)
        editor.type("d")
        assertEquals("abcd", note)
        // A parse behind the write changes nothing
        editor.onRead(shownOf("abc"), NoteePaneBlock(0, "abc"), editing)
        assertEquals("abcd", editor.value.text)
        // Annuler, or the editor: the note no longer holds what was written
        note = "xyz"
        editor.onRead(shownOf("xyz"), NoteePaneBlock(0, "xyz"), editing)
        assertEquals("xyz", editor.value.text)
        editor.type("!")
        assertEquals("xyz!", note)
    }

    @Test
    fun aLetterTypedAmongTheSameLettersIsWrittenWhereItWasTyped() {
        assertEquals(Triple(1, 1, "a"), editOf("aa", "aaa", 2))
        assertEquals(Triple(2, 2, "a"), editOf("aa", "aaa", 3))
        assertEquals(Triple(1, 3, "x"), editOf("abcd", "axd", 2))
        assertEquals(Triple(1, 2, ""), editOf("abc", "ac", 1))
    }

    @Test
    fun remoteLineAppendedInsideParagraphWithPrefixMatchingIsInNoteUpdatesEditorImmediately() {
        var noteText = "Bonjour"
        fun prefixBlockEditing(block: NoteePaneBlock) = NoteeShownEditing(
            block = block,
            write = { expected, base, _, from, to, typed, burst ->
                if (expected != null && noteText != expected.text) NoteeShownWritten.Stale
                else noteeSourceEditOf(base, from, to, typed, ::valueOf)?.let { edit ->
                    noteText = base.replaceRange(edit.start, edit.end, edit.text)
                    writes += noteText
                    bursts += burst
                    NoteeShownWritten.Written(NoteePaneBlock(0, noteText, textVersion = 2L), shownOf(noteText))
                } ?: NoteeShownWritten.Refused
            },
            // Simulates resolveBlock/currentBlockOf matching only the first N lines of an appended paragraph
            isInNote = { b -> noteText.startsWith(b.text) },
            onUndo = {}, onRedo = {}, onFocusChange = { _, _ -> },
        )

        val initialBlock = NoteePaneBlock(0, "Bonjour", textVersion = 1L)
        val editor = NoteeShownTextEditor(shownOf("Bonjour"), initialBlock, prefixBlockEditing(initialBlock))
        editor.startAt(7)

        noteText = "Bonjour\nTexte de Bob"
        val remoteBlock = NoteePaneBlock(0, noteText, textVersion = 2L)
        val remoteEditing = prefixBlockEditing(remoteBlock)
        val remoteShown = shownOf(noteText)
        assertEquals(remoteShown, editor.restText(remoteShown, remoteEditing))

        editor.onRead(remoteShown, remoteBlock, remoteEditing)
        assertEquals("Bonjour\nTexte de Bob", editor.value.text)
    }

    @Test
    fun remoteParagraphInsertedAboveWithShiftedMatchingIsInNoteUpdatesEditorImmediately() {
        var noteText = "Alice"
        fun shiftedNoteEditing(block: NoteePaneBlock) = NoteeShownEditing(
            block = block,
            write = { expected, _, _, _, _, _, _ -> NoteeShownWritten.Stale },
            isInNote = { b -> b.text in noteText },
            onUndo = {}, onRedo = {}, onFocusChange = { _, _ -> },
        )

        val initialBlock = NoteePaneBlock(0, "Alice", textVersion = 1L)
        val editor = NoteeShownTextEditor(shownOf("Alice"), initialBlock, shiftedNoteEditing(initialBlock))
        editor.startAt(5)

        noteText = "Bob paragraph\n\nAlice"
        val remoteSlot0Block = NoteePaneBlock(0, "Bob paragraph", textVersion = 2L)
        val remoteEditing = shiftedNoteEditing(remoteSlot0Block)
        editor.onRead(shownOf("Bob paragraph"), remoteSlot0Block, remoteEditing)
        assertEquals("Bob paragraph", editor.value.text)
    }

    @Test
    fun staleBaseTextSelectionOnlyCallbackDoesNotDeleteRemoteText() {
        val editor = editorOf("Hello")
        editor.startAt(5)

        note = "Hello World"
        val updatedBlock = NoteePaneBlock(0, note, textVersion = 2L)
        editor.onRead(shownOf(note), updatedBlock, editing.copy(block = updatedBlock))
        assertEquals("Hello World", editor.value.text)

        editor.onValueChange(TextFieldValue("Hello", TextRange(0, 5)), baseText = "Hello")
        assertEquals("Hello World", note)
        assertEquals("Hello World", editor.value.text)
        assertEquals(TextRange(0, 5), editor.value.selection)
    }

    @Test
    fun stalePreRemoteDragSelectionDoesNotDeleteRemoteTextWhileRealBackspaceDoes() {
        val editor = editorOf("Hello")
        editor.startAt(2)

        note = "Hello World"
        val updatedBlock = NoteePaneBlock(0, note, textVersion = 2L)
        editor.onRead(shownOf(note), updatedBlock, editing.copy(block = updatedBlock))
        assertEquals("Hello World", editor.value.text)

        // Simulates a stale drag-selection callback with updated baseText but pre-remote text
        editor.onValueChange(TextFieldValue("Hello", TextRange(0, 5)), baseText = "Hello World")
        assertEquals("Hello World", note)
        assertEquals("Hello World", editor.value.text)
        assertEquals(TextRange(0, 5), editor.value.selection)

        // Now user explicitly selects " World" (5..11) and deletes it with Backspace -> real edit succeeds
        editor.onValueChange(editor.value.copy(selection = TextRange(5, 11)), baseText = "Hello World")
        editor.onValueChange(TextFieldValue("Hello", TextRange(5)), baseText = "Hello World")
        assertEquals("Hello", note)
        assertEquals("Hello", editor.value.text)
        assertEquals(TextRange(5), editor.value.selection)
    }

    @Test
    fun pastingMultiLineOrTrailingNewlineIntoSingleLineBlockCollapsesLineBreaks() {
        var blockNote = "# Mon titre"
        var enterRefusedCount = 0
        val singleLineEditing = NoteeShownEditing(
            block = NoteePaneBlock(0, blockNote),
            write = { expected, base, _, from, to, typed, _ ->
                if (expected != null && blockNote != expected.text) NoteeShownWritten.Stale
                else noteePaneTextEditOf(blockNote, 0, base, NoteePaneText.Title, from, to, typed, ::valueOf)?.let { (newBlock, newText) ->
                    blockNote = newBlock
                    NoteeShownWritten.Written(NoteePaneBlock(0, blockNote), shownOf(newText))
                } ?: NoteeShownWritten.Refused
            },
            isInNote = { b -> b.text == blockNote },
            onUndo = {},
            onRedo = {},
            onFocusChange = { _, _ -> },
            onKey = { key, _, _, _, _ ->
                if (key == NoteeShownKey.EnterRefused) enterRefusedCount++
                false
            },
        )
        val editor = NoteeShownTextEditor(shownOf("Mon titre"), NoteePaneBlock(0, blockNote), singleLineEditing)
        editor.startAt("Mon titre".length)

        // Trailing newline paste succeeds cleanly without adding a stray trailing space
        editor.type(" final\n")
        assertEquals("# Mon titre final", blockNote)
        assertEquals("Mon titre final", editor.value.text)
        assertEquals(TextRange("Mon titre final".length), editor.value.selection)
        assertEquals(0, enterRefusedCount)

        // Multi-line paste collapses internal line breaks to single spaces
        editor.type(" — ligne 1\r\n\r\nligne 2\n")
        assertEquals("# Mon titre final — ligne 1 ligne 2", blockNote)
        assertEquals("Mon titre final — ligne 1 ligne 2", editor.value.text)
        assertEquals(0, enterRefusedCount)

        // Plain Enter still triggers EnterRefused (not collapsed to empty)
        editor.type("\n")
        assertEquals("# Mon titre final — ligne 1 ligne 2", blockNote)
        assertEquals(1, enterRefusedCount)
    }

    @Test
    fun remotePeerEditInSameParagraphListOrDetailsRebasesPasteInsteadOfDroppingIt() = runBlocking {
        val app = EditorTestApp()
        try {
            val session = app.noteRepository.noteEditorSession
            val paragraphWriter = NoteeParagraphWriter(session)
            val textWriter = NoteePaneTextWriter(session)

            suspend fun open(initial: String): Pair<Long, Long> {
                val (folder, notes) = app.folder("F-${initial.hashCode()}", "Note" to initial)
                app.ui { app.clickNote(folder, notes[0]) }
                app.waitForEditorText(initial)
                val state = session.editorStateFlow.value
                return state.bufferId to state.noteId!!
            }

            // 1. Same-paragraph remote edit during mid-burst paste rebases instead of returning Stale
            val (buf1, noteId1) = open("Bonjour monde")
            val rev1 = session.currentRemoteRevision()
            val pBlock1 = NoteePaneBlock(0, "Bonjour monde", revision = rev1, textVersion = session.currentTextVersion())
            val pEditor = NoteeShownTextEditor(
                shown = shownOf("Bonjour monde"),
                block = pBlock1,
                editing = NoteeShownEditing(
                    block = pBlock1,
                    write = { expected, base, baseShown, from, to, typed, burst ->
                        paragraphWriter.write(buf1, expected, base, baseShown, from, to, typed, burst, ::valueOf, ::shownOf, writing = {})
                    },
                    isInNote = { true },
                    onUndo = {},
                    onRedo = {},
                    onFocusChange = { _, _ -> },
                ),
            )
            pEditor.startAt("Bonjour monde".length)
            // Start a local burst first ("!"), then remote peer prepends "Peer: " in the SAME paragraph
            pEditor.type("!")
            assertEquals("Bonjour monde!", session.editorStateFlow.value.textFieldValue.text)
            session.applyLiveRemoteMerge(noteId1) { "Peer: $it" }
            assertEquals("Peer: Bonjour monde!", session.editorStateFlow.value.textFieldValue.text)

            // Paste arrives before onRead() catches up -> must rebase cleanly without duplicating "!"
            pEditor.type(" collé")
            assertEquals("Peer: Bonjour monde! collé", session.editorStateFlow.value.textFieldValue.text)
            assertEquals("Peer: Bonjour monde! collé", pEditor.value.text)

            // 2. Same-list remote edit (peer inserts an item above AND edits another item) rebases ListItem paste
            val listInitial = "- un\n- deux"
            val (buf2, noteId2) = open(listInitial)
            val rev2 = session.currentRemoteRevision()
            val listBlock = NoteePaneBlock(0, listInitial, revision = rev2, textVersion = session.currentTextVersion())
            session.applyLiveRemoteMerge(noteId2) { "- zéro\n- un modifié\n- deux" }
            val listWritten = textWriter.write(
                bufferId = buf2,
                kind = NoteePaneText.ListItem(1),
                expected = listBlock,
                base = listInitial,
                baseShown = "deux",
                from = 4,
                to = 4,
                typed = " collé",
                burst = Any(),
                valueOf = ::valueOf,
                styled = ::shownOf,
            )
            assertIs<NoteeShownWritten.Written>(listWritten)
            assertEquals("- zéro\n- un modifié\n- deux collé", session.editorStateFlow.value.textFieldValue.text)
            assertEquals("deux collé", listWritten.shown.text)

            // 3. Remote deletion of our list item still safely returns Stale (never pastes into wrong item)
            val (buf3, noteId3) = open("- alpha\n- beta")
            val rev3 = session.currentRemoteRevision()
            val listBlock3 = NoteePaneBlock(0, "- alpha\n- beta", revision = rev3, textVersion = session.currentTextVersion())
            session.applyLiveRemoteMerge(noteId3) { "- alpha" }
            val deletedRes = textWriter.write(
                bufferId = buf3,
                kind = NoteePaneText.ListItem(1),
                expected = listBlock3,
                base = "- alpha\n- beta",
                baseShown = "beta",
                from = 4,
                to = 4,
                typed = " oops",
                burst = Any(),
                valueOf = ::valueOf,
                styled = ::shownOf,
            )
            assertEquals(NoteeShownWritten.Stale, deletedRes)
            assertEquals("- alpha", session.editorStateFlow.value.textFieldValue.text)

            // 4. Local edit (without remote revision bump) still returns Stale as before
            val (buf4, _) = open("Local text")
            val rev4 = session.currentRemoteRevision()
            val localBlock = NoteePaneBlock(0, "Local text", revision = rev4, textVersion = session.currentTextVersion())
            session.edit(buf4) { it.copy(text = "Locally changed") }
            val localStale = paragraphWriter.write(
                buf4, localBlock, "Local text", "Local text", 10, 10, " paste", Any(), ::valueOf, ::shownOf, writing = {},
            )
            assertEquals(NoteeShownWritten.Stale, localStale)
            assertTrue(session.editorStateFlow.value.textFieldValue.text == "Locally changed")

            // 5. DetailsLabel remote edit on opener line rebases onto opener line (not whole container)
            val detailsInitial = ":::details[Titre]\nContenu\n:::"
            val (buf5, noteId5) = open(detailsInitial)
            val rev5 = session.currentRemoteRevision()
            val openerBlock = NoteePaneBlock(0, ":::details[Titre]", revision = rev5, textVersion = session.currentTextVersion())
            session.applyLiveRemoteMerge(noteId5) { ":::details[Peer Titre]\nContenu\n:::" }
            val detailsWritten = textWriter.write(
                bufferId = buf5,
                kind = NoteePaneText.DetailsLabel,
                expected = openerBlock,
                base = ":::details[Titre]",
                baseShown = "Titre",
                from = 5,
                to = 5,
                typed = " OK",
                burst = Any(),
                valueOf = ::valueOf,
                styled = ::shownOf,
            )
            assertIs<NoteeShownWritten.Written>(detailsWritten)
            assertEquals(":::details[Peer Titre OK]\nContenu\n:::", session.editorStateFlow.value.textFieldValue.text)
        } finally {
            app.close()
        }
    }
}
