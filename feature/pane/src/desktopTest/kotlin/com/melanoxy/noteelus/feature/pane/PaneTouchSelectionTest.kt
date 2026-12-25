package com.melanoxy.noteelus.feature.pane

import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeClipboardMemory
import com.melanoxy.noteelus.core.notee.NoteeRawSlices
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaneTouchSelectionTest {

    @AfterTest
    fun tearDown() {
        NoteeClipboardMemory.clear()
    }

    @Test
    fun extendByBlockAndExtendToBlockSelectAdjacentBlocksAndCopyLosslessly() {
        val note = "# Titre\n\nParagraphe milieu\n\n---"
        val ranges = mapOf(
            "title" to 0..6,
            "para" to 9..25,
            "div" to 28..30,
        )
        val built = PaneBuiltText(
            bufferId = 1L,
            text = note,
            rangeOf = { ranges[it] },
            itemRangeOf = { ranges[it] },
        )
        val selection = PaneNoteSelection()
        selection.builtProvider = { built }
        selection.itemKeysProvider = { listOf("title", "para", "div") }
        var copiedPlain: String? = null
        selection.onCopyText = { text, min, max -> text.substring(min, max).also { copiedPlain = it } }
        selection.onCopyHtml = { _, _, _ -> null }

        // Start on middle block
        assertTrue(selection.selectBlock("para"))
        assertEquals("para", selection.active?.singleBlockKey)
        assertTrue(selection.canExtendByBlock(up = true))
        assertTrue(selection.canExtendByBlock(up = false))

        // Extend down to include divider
        assertTrue(selection.extendByBlock(up = false))
        assertNull(selection.active?.singleBlockKey)
        assertEquals(9, selection.active?.minSource)
        assertEquals(31, selection.active?.maxSource)
        assertFalse(selection.canExtendByBlock(up = false))
        assertTrue(selection.canExtendByBlock(up = true))

        // Extend up to include heading
        assertTrue(selection.extendByBlock(up = true))
        assertEquals(0, selection.active?.minSource)
        assertEquals(31, selection.active?.maxSource)
        assertFalse(selection.canExtendByBlock(up = true))

        // Copy expanded multi-block selection losslessly
        assertTrue(selection.copySelection())
        assertEquals(note, copiedPlain)
        assertEquals(note, NoteeClipboardMemory.latest()?.blockRaw)

        // Reset to title and extendToBlock directly to divider
        assertTrue(selection.selectBlock("title"))
        assertTrue(selection.extendToBlock("div"))
        assertNull(selection.active?.singleBlockKey)
        assertEquals(0, selection.active?.minSource)
        assertEquals(31, selection.active?.maxSource)
    }

    @Test
    fun wordRangeAtHandlesWordsPunctuationSpacesAndEdges() {
        assertEquals(TextRange(0, 0), wordRangeAt("", 0))
        assertEquals(TextRange(0, 6), wordRangeAt("Billet retour", 0))
        assertEquals(TextRange(0, 6), wordRangeAt("Billet retour", 3))
        assertEquals(TextRange(0, 6), wordRangeAt("Billet retour", 6)) // steps back to "Billet"
        assertEquals(TextRange(7, 13), wordRangeAt("Billet retour", 9))
        assertEquals(TextRange(7, 13), wordRangeAt("Billet retour", 13))
        assertEquals(TextRange(4, 7), wordRangeAt("foo --- bar", 5))
        assertEquals(TextRange(1, 2), wordRangeAt("   ", 1))
    }

    @Test
    fun touchWordSelectionAndCopySlicesPreserveRawSlices() {
        val note = "# Billet retour\n\nLyon **Part Dieu**"
        val built = PaneBuiltText(
            bufferId = 1L,
            text = note,
            rangeOf = { null },
            itemRangeOf = { key ->
                when (key) {
                    "h" -> 0..14
                    "p" -> 17..34
                    else -> null
                }
            },
        )
        val selection = PaneNoteSelection()
        selection.builtProvider = { built }
        selection.onCopyText = { _, _, _ -> "Billet" }
        selection.onCopyHtml = { _, _, _ -> "<h1>Billet</h1>" }
        selection.onCopySlices = { _, _, _ -> NoteeRawSlices(inlineRaw = "Billet", blockRaw = "# Billet") }

        val wordStart = PaneSelectionPoint(2, "h", 0)
        val wordEnd = PaneSelectionPoint(8, "h", 6)
        assertTrue(selection.beginTouchWordSelection(PointerId(1L), wordStart, wordEnd))
        assertTrue(selection.isDraggingTouchHandle)
        assertEquals(2, selection.active?.minSource)
        assertEquals(8, selection.active?.maxSource)
        assertEquals(PointerId(1L), selection.touchDragPointerId)

        assertTrue(selection.copySelection())
        assertEquals("Billet", NoteeClipboardMemory.latest()?.inlineRaw)
        assertEquals("# Billet", NoteeClipboardMemory.latest()?.blockRaw)

        selection.endTouchDrag()
        assertFalse(selection.isDraggingTouchHandle)
        assertNull(selection.touchDragPointerId)

        // Start handle drag pins end; clear resets all touch drag state
        assertTrue(selection.beginTouchHandleDrag(isStart = true))
        assertTrue(selection.isDraggingTouchHandle)
        selection.clear()
        assertFalse(selection.hasAnySelection)
        assertFalse(selection.isDraggingTouchHandle)
    }
}
