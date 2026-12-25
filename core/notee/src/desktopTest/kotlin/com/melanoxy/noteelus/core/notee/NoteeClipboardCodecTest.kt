package com.melanoxy.noteelus.core.notee

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeClipboardCodecTest {

    @AfterTest
    fun tearDown() {
        NoteeClipboardMemory.clear()
    }

    @Test
    fun dualSlicesSeparateInlineAndBlockRaw() {
        // Full heading preserves "# " in blockRaw while keeping inlineRaw clean for mid-sentence paste
        val fullTitle = noteePaneTextRawSlices("# **Billet** retour", NoteePaneText.Title, 0, "Billet retour".length)
        assertNotNull(fullTitle)
        assertEquals("**Billet** retour", fullTitle.inlineRaw)
        assertEquals("# **Billet** retour", fullTitle.blockRaw)

        // Partial heading selection has inlineRaw only
        val partTitle = noteePaneTextRawSlices("# Billet retour", NoteePaneText.Title, 7, 13)
        assertNotNull(partTitle)
        assertEquals("retour", partTitle.inlineRaw)
        assertNull(partTitle.blockRaw)

        // Full quote
        val fullQuote = noteePaneTextRawSlices("> Citation", NoteePaneText.Quote, 0, "Citation".length)
        assertNotNull(fullQuote)
        assertEquals("Citation", fullQuote.inlineRaw)
        assertEquals("> Citation", fullQuote.blockRaw)

        // Full list item preserves marker
        val listBlock = "- Premier\n- [x] **Fait**\n- Dernier"
        val fullItem = noteePaneTextRawSlices(listBlock, NoteePaneText.ListItem(1), 0, "Fait".length)
        assertNotNull(fullItem)
        assertEquals("**Fait**", fullItem.inlineRaw)
        assertEquals("- [x] **Fait**", fullItem.blockRaw)

        // Code block stays plain
        assertNull(noteePaneTextRawSlices("```\n**bold**\n```", NoteePaneText.Code, 0, 8))
    }

    @Test
    fun embedAndExtractRoundtripPreservesUtf8AndMarkers() {
        val payload = NoteeClipboardPayload(
            plain = "Été à Lyon 🚄",
            inlineRaw = "**Été** à Lyon 🚄",
            blockRaw = "## **Été** à Lyon 🚄",
            html = "<html><body><!--StartFragment--><h2><strong>Été</strong> à Lyon 🚄</h2><!--EndFragment--></body></html>",
        )
        val embedded = embedNoteeClipboardPayload(payload.html!!, payload)
        assertTrue(embedded.contains("<!--noteelus-v1:"))

        val extracted = extractNoteeClipboardPayload(embedded, payload.plain)
        assertNotNull(extracted)
        assertEquals(payload.plain, extracted.plain)
        assertEquals(payload.inlineRaw, extracted.inlineRaw)
        assertEquals(payload.blockRaw, extracted.blockRaw)
    }

    @Test
    fun memoryLruSupportsMultipleEntriesAndPriorityAvoidsExternalCollision() {
        for (i in 1..12) {
            NoteeClipboardMemory.record(
                NoteeClipboardPayload(plain = "item $i", inlineRaw = "**item $i**", blockRaw = null)
            )
        }
        // Evicted oldest two entries (LRU cap = 10)
        assertNull(NoteeClipboardMemory.findByPlain("item 1"))
        assertNull(NoteeClipboardMemory.findByPlain("item 2"))
        assertEquals("**item 3**", NoteeClipboardMemory.findByPlain("item 3")?.inlineRaw)
        assertEquals("**item 12**", NoteeClipboardMemory.latest()?.inlineRaw)

        // External unformatted HTML sharing plain text with an LRU item must NOT inherit stale Noteelus formatting
        val externalPlainHtml = "<span>item 12</span>"
        val resolvedExternal = resolveNoteeClipboardPayload("item 12", externalPlainHtml)
        assertNull(resolvedExternal.inlineRaw)
        assertNull(resolvedExternal.blockRaw)

        // When no HTML is provided (e.g. Gboard clipboard chip), LRU fallback applies
        val resolvedChip = resolveNoteeClipboardPayload("item 12", null)
        assertEquals("**item 12**", resolvedChip.inlineRaw)

        // Embedded Noteelus metadata wins over both external HTML conversion and LRU
        val metaHtml = embedNoteeClipboardPayload(
            "<html><body><!--StartFragment--><b>item 12</b><!--EndFragment--></body></html>",
            NoteeClipboardPayload(plain = "item 12", inlineRaw = ":red[item 12]", blockRaw = "# :red[item 12]"),
        )
        val resolvedMeta = resolveNoteeClipboardPayload("item 12", metaHtml)
        assertEquals(":red[item 12]", resolvedMeta.inlineRaw)
        assertEquals("# :red[item 12]", resolvedMeta.blockRaw)

        // clear() wipes memory on vault lock
        NoteeClipboardMemory.clear()
        assertNull(NoteeClipboardMemory.latest())
    }

    @Test
    fun selectionRawSlicesPreserveHeadingPrefixAndInlineMarksAcrossBlocks() {
        val note = "# Billet retour\n\nLyon **Part Dieu** 17:22\n\n---"

        // Selecting full visible text of heading (starting at sourceOffset = 2 after "# ") preserves "# "
        val fullTitle = noteePaneSelectionRawSlices(note, 2, "# Billet retour".length)
        assertNotNull(fullTitle)
        assertEquals("Billet retour", fullTitle.inlineRaw)
        assertEquals("# Billet retour", fullTitle.blockRaw)

        // Selecting partial heading keeps inlineRaw only
        val partialTitle = noteePaneSelectionRawSlices(note, 9, "# Billet retour".length)
        assertNotNull(partialTitle)
        assertEquals("retour", partialTitle.inlineRaw)
        assertNull(partialTitle.blockRaw)

        // Multi-block selection starting at heading visible offset 2 preserves "# " and bold markup
        val crossBlock = noteePaneSelectionRawSlices(note, 2, note.length)
        assertNotNull(crossBlock)
        assertNull(crossBlock.inlineRaw)
        assertEquals(note, crossBlock.blockRaw)

        // Deleting a heading starting at shownOffset 0 (sourceOffset = 2) leaves no orphaned "# "
        val deleted = noteePaneSelectionReplace(note, 2, "# Billet retour".length, "")
        assertNotNull(deleted)
        assertEquals("Lyon **Part Dieu** 17:22\n\n---", deleted.first)

        // Deleting from heading visible offset 0 across paragraph keeps trailing block cleanly
        val cutTwo = noteePaneSelectionReplace(note, 2, note.indexOf("---"), "")
        assertNotNull(cutTwo)
        assertEquals("---", cutTwo.first.trimStart('\n'))
    }
}
