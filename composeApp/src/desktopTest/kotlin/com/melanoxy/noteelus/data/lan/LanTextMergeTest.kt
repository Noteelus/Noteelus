package com.melanoxy.noteelus.data.lan

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.common.mapCompositionAcrossDiff
import com.melanoxy.noteelus.core.common.mapOffsetAcrossDiff
import com.melanoxy.noteelus.core.common.mapRangeAcrossDiff
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.noteeShownCaretIfInBlock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LanTextMergeTest {

    @Test
    fun characterLevelMergeCombinesNonOverlappingEditsOnSameLine() {
        val base = "Hello world from Noteelus"
        val mine = "Hi world from Noteelus"
        val theirs = "Hello world from Noteelus LAN"

        val mergedA = mergeLanNoteText(
            base = base,
            mine = mine,
            theirs = theirs,
            mineUpdatedAt = 100L,
            theirsUpdatedAt = 100L,
            myDeviceId = "dev-a",
            theirDeviceId = "dev-b",
        )
        val mergedB = mergeLanNoteText(
            base = base,
            mine = theirs,
            theirs = mine,
            mineUpdatedAt = 100L,
            theirsUpdatedAt = 100L,
            myDeviceId = "dev-b",
            theirDeviceId = "dev-a",
        )

        assertEquals("Hi world from Noteelus LAN", mergedA)
        assertEquals(mergedA, mergedB)
    }

    @Test
    fun simultaneousInsertionsAtExactSameOffsetConvergeDeterministically() {
        val base = "Start end"
        val mine = "Start A end"
        val theirs = "Start B end"

        val mergedA = mergeLanNoteText(
            base = base,
            mine = mine,
            theirs = theirs,
            mineUpdatedAt = 100L,
            theirsUpdatedAt = 100L,
            myDeviceId = "dev-a",
            theirDeviceId = "dev-b",
        )
        val mergedB = mergeLanNoteText(
            base = base,
            mine = theirs,
            theirs = mine,
            mineUpdatedAt = 100L,
            theirsUpdatedAt = 100L,
            myDeviceId = "dev-b",
            theirDeviceId = "dev-a",
        )

        assertEquals("Start A B end", mergedA)
        assertEquals(mergedA, mergedB)
    }

    @Test
    fun offsetRangeAndCompositionMappingPreservesNonOverlappingImeComposition() {
        val oldText = "Bonjour monde"
        val newText = "Salut ! Bonjour monde"
        // Caret was on 'm' of "monde" (index 8)
        assertEquals(16, mapOffsetAcrossDiff(oldText, newText, 8))
        // Selection on "monde" (8..13)
        assertEquals(TextRange(16, 21), mapRangeAcrossDiff(oldText, newText, TextRange(8, 13)))
        // Active IME composition on "monde" (8..13) shifts cleanly because edit happened before it
        assertEquals(TextRange(16, 21), mapCompositionAcrossDiff(oldText, newText, TextRange(8, 13)))

        // Edit inside the composing range clears IME composition safely
        val editedInside = "Bonjour mXnde"
        assertNull(mapCompositionAcrossDiff(oldText, editedInside, TextRange(8, 13)))
    }

    @Test
    fun noteeShownCaretIfInBlockIsolatesSubBlocksAndSiblings() {
        val listBlock = "- Alpha\n- Beta"
        assertEquals(0, noteeShownCaretIfInBlock(10, listBlock, NoteePaneText.ListItem(0), 12))
        assertEquals(5, noteeShownCaretIfInBlock(10, listBlock, NoteePaneText.ListItem(0), 17))
        assertNull(noteeShownCaretIfInBlock(10, listBlock, NoteePaneText.ListItem(0), 18))
        assertNull(noteeShownCaretIfInBlock(10, listBlock, NoteePaneText.ListItem(1), 15))
        assertEquals(0, noteeShownCaretIfInBlock(10, listBlock, NoteePaneText.ListItem(1), 20))
        assertEquals(4, noteeShownCaretIfInBlock(10, listBlock, NoteePaneText.ListItem(1), 24))

        val calloutBlock = "> [!tip] Head\n> Body"
        assertEquals(0, noteeShownCaretIfInBlock(0, calloutBlock, NoteePaneText.CalloutTitle, 9))
        assertNull(noteeShownCaretIfInBlock(0, calloutBlock, NoteePaneText.CalloutTitle, 16))
        assertNull(noteeShownCaretIfInBlock(0, calloutBlock, NoteePaneText.CalloutBody, 10))
        assertEquals(2, noteeShownCaretIfInBlock(0, calloutBlock, NoteePaneText.CalloutBody, 18))

        val titleBlock = "## Hello"
        assertEquals(2, noteeShownCaretIfInBlock(5, titleBlock, NoteePaneText.Title, 10))
        assertNull(noteeShownCaretIfInBlock(5, titleBlock, NoteePaneText.Title, 4))

        assertEquals(0, noteeShownCaretIfInBlock(4, "", null, 4))
        assertNull(noteeShownCaretIfInBlock(4, "", null, 5))
    }
}
