package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import kotlin.test.Test
import kotlin.test.assertEquals

// Where the caret goes in what the cell wrote, from where it was in what was typed
class NoteeCellCaretTest {

    @Test
    fun aBackspaceOnTheTwoHalvesOfAnEscapedPipeLeavesTheCaretWhereAPlainEditorPutsIt() {
        // `P \| U`: Backspace after the | leaves `P \ U` (caret 3), written `P  U`: between the spaces
        assertEquals(2, caretIn("P  U", "P \\ U", 3))
        // Backspace on the \ leaves `P | U` (caret 2), written `P  U`
        assertEquals(2, caretIn("P  U", "P | U", 2))
        // Delete between the two halves leaves `P \ U` with the caret at 3 too
        assertEquals(2, caretIn("P  U", "P \\ U", 3))
    }

    @Test
    fun aTextWrittenLongerOrAsLongAsTypedKeepsItsCaretAsBefore() {
        // A | that became \|, a \ the writer added before the caret
        assertEquals(3, caretIn("a\\|b", "a|b", 2))
        assertEquals(2, caretIn("ab", "ab", 2))
        // A space added after a trailing \ stays after the caret
        assertEquals(2, caretIn("a\\ ", "a\\", 2))
        // A line end typed is a space
        assertEquals(2, caretIn("a b", "a\nb", 2))
    }
}
