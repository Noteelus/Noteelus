package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.noteeCaptionRange
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class NoteeTableCellFocusTest {

    @Test
    fun mapsNormalCellSelectionAndCaret() {
        val note = "| Name | City |\n| --- | --- |\n| Alice | Paris |"
        val cellStart = note.indexOf("Alice")
        val sel = mapTableCellSelectionToSource(
            cellStart = cellStart,
            shownText = "Alice",
            selection = TextRange(1, 4),
            isRefused = false,
            committedText = "Alice",
        )
        assertEquals("lic", note.substring(sel.min, sel.max))

        val caret = mapTableCellSelectionToSource(
            cellStart = cellStart,
            shownText = "Alice",
            selection = TextRange(5),
            isRefused = false,
            committedText = "Alice",
        )
        assertEquals(TextRange(cellStart + 5), caret)
    }

    @Test
    fun stripsLeadingAndTrailingNoteeSpacesFromShownSelection() {
        // Note holds trimmed "hello" at cellStart, while user typed "  hello  " in the cell field
        val note = "| A | B |\n| --- | --- |\n| hello | world |"
        val cellStart = note.indexOf("hello")

        val sel = mapTableCellSelectionToSource(
            cellStart = cellStart,
            shownText = "  hello  ",
            selection = TextRange(2, 7),
            isRefused = false,
            committedText = "hello",
        )
        assertEquals("hello", note.substring(sel.min, sel.max))

        // Selection extending into trailing spaces clamps to writtenLen (never spills into " | ")
        val extended = mapTableCellSelectionToSource(
            cellStart = cellStart,
            shownText = "  hello  ",
            selection = TextRange(0, 9),
            isRefused = false,
            committedText = "hello",
        )
        assertEquals("hello", note.substring(extended.min, extended.max))
    }

    @Test
    fun refusedEditDoesNotOverflowCellBoundsIntoDelimiter() {
        val note = "| A | B |\n| --- | --- |\n| ok | next |"
        val cellStart = note.indexOf("ok")

        val res = mapTableCellSelectionToSource(
            cellStart = cellStart,
            shownText = "ok | broken long refused input",
            selection = TextRange(0, 30),
            isRefused = true,
            committedText = "ok",
        )
        // Refused text is not in the note; returns collapsed caret clamped within committed "ok"
        assertEquals(TextRange(cellStart), res)
    }

    @Test
    fun captionRangeSkipsTablePrefixEvenWhenCaptionStartsWithTableOrTab() {
        val note = "Intro\n\nTable: Tab\n| A |\n| --- |\n| 1 |"
        val table = parseNoteeBlocks(note).filterIsInstance<NoteeBlock.Table>().single()
        val raw = note.substring(table.start, table.end)
        val range = noteeCaptionRange(raw, table)
        assertNotNull(range)
        val captionStart = table.start + range.first
        assertEquals("Tab", note.substring(captionStart, captionStart + 3))
        // Must NOT match "Tab" inside "Table:" at table.start
        assertEquals(table.start + "Table: ".length, captionStart)
    }
}
