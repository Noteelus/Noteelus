package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.NoteeWebClipCrop
import com.melanoxy.noteelus.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.notee.NoteeWebClipMode
import com.melanoxy.noteelus.notee.formatWebClipBlock
import com.melanoxy.noteelus.notee.isWebClip
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.notee.parseWebClipMeta
import com.melanoxy.noteelus.notee.updateWebClipBlockInNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteeWebClipTest {

    @Test
    fun formatParseAndRefreshWebClipBlockRoundTrips() {
        val meta = NoteeWebClipMeta(
            title = "Metrics Dashboard",
            url = "https://metrics.example.com/board",
            mode = NoteeWebClipMode.EASEL,
            crop = NoteeWebClipCrop(0.1f, 0.2f, 0.5f, 0.4f),
            viewportWidth = 1440,
            viewportHeight = 900,
            scrollY = 120,
            updatedIso = "2026-12-11T05:00:00Z",
            domain = "metrics.example.com",
        )
        val formatted = formatWebClipBlock(meta, imageStoredName = "old-img.png")
        val noteText = "# Notes\n\n$formatted\n\nAfter"
        val blocks = parseNoteeBlocks(noteText)
        val container = blocks.filterIsInstance<NoteeBlock.Container>().single()
        assertTrue(container.isWebClip())

        val parsed = parseWebClipMeta(container)
        assertEquals("Metrics Dashboard", parsed.title)
        assertEquals("https://metrics.example.com/board", parsed.url)
        assertEquals(NoteeWebClipMode.EASEL, parsed.mode)
        assertEquals(1440, parsed.viewportWidth)
        assertEquals(900, parsed.viewportHeight)
        assertEquals(120, parsed.scrollY)

        val updatedNote = updateWebClipBlockInNote(
            noteText = noteText,
            blockStart = container.start,
            blockEnd = container.end,
            newImageStoredName = "new-img.png",
            newUpdatedIso = "2026-12-11T06:00:00Z",
            newTitle = "Metrics Live",
        )
        assertNotNull(updatedNote)
        assertTrue("![Metrics Live](new-img.png)" in updatedNote)
        assertTrue("2026-12-11T06:00:00Z" in updatedNote)
        assertTrue("# Notes" in updatedNote)
        assertTrue("After" in updatedNote)
    }
}
