package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.notee.NoteeShownValue
import com.melanoxy.noteelus.notee.noteeSourceEditOf
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
