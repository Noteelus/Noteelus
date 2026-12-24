package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.noteePaneTextEditOf
import com.melanoxy.noteelus.feature.pane.typed
import kotlin.test.Test
import kotlin.test.assertEquals

// An item's text cannot start with a space (the parser skips the spaces after its mark): the key that
// would leave one there takes it too, and the bench's expectation knows it
class PaneItemLeadingSpaceTest {

    private fun item(block: String, index: Int, from: Int, to: Int, typed: String) =
        noteePaneTextEditOf(block, 0, block, NoteePaneText.ListItem(index), from, to, typed)

    @Test
    fun deletingTheFirstCharacterOfAStyledWordTakesTheSpaceThatFollowsIt() {
        val block = "- **3 septembre** : une seule base"
        // Backspace after the 3, Delete before it and a cut of it: the same text, the caret at 0
        val expected = "- **septembre** : une seule base" to "**septembre** : une seule base"
        assertEquals(expected, item(block, 0, 0, 1, ""))
    }

    @Test
    fun aPlainItemAndANumberedItemAndABoxDoTheSame() {
        assertEquals("- b" to "b", item("- a b", 0, 0, 1, ""))
        assertEquals("1. b\n2. c" to "b", item("1. a b\n2. c", 0, 0, 1, ""))
        assertEquals("- [ ] b" to "b", item("- [ ] a b", 0, 0, 1, ""))
        // The second item of a list: its own text starts it
        assertEquals("- x\n- b" to "b", item("- x\n- a b", 1, 0, 1, ""))
    }

    @Test
    fun aKeyThatLeavesNoSpaceAtTheStartIsWrittenAsBefore() {
        assertEquals("- ab c" to "ab c", item("- a c", 0, 1, 1, "b"))
        assertEquals("- bc" to "bc", item("- abc", 0, 0, 1, ""))
        assertEquals("- a" to "a", item("- ab", 0, 1, 2, ""))
        // Typed text with a letter loses the spaces it starts with
        assertEquals("- xa b" to "xa b", item("- a b", 0, 0, 0, " x"))
    }

    @Test
    fun theBenchExpectsTheSameLaw() {
        val spaced = BenchExpectation(" septembre", 0)
        assertEquals(BenchExpectation("septembre", 0), spaced.withoutLeadingSpaces())
        assertEquals(BenchExpectation("b", 0), BenchExpectation("  b", 2).withoutLeadingSpaces())
        assertEquals(BenchExpectation("a b", 1), BenchExpectation("a b", 1).withoutLeadingSpaces())
    }
}
