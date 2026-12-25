package com.melanoxy.noteelus.feature.pane

import com.melanoxy.noteelus.core.notee.NoteeClipboardMemory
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
}
