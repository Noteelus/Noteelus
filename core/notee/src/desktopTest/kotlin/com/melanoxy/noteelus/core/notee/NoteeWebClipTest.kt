package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeWebClipCrop
import com.melanoxy.noteelus.core.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.core.notee.NoteeWebClipMode
import com.melanoxy.noteelus.core.notee.collectWebClipContainers
import com.melanoxy.noteelus.core.notee.formatWebClipBlock
import com.melanoxy.noteelus.core.notee.hasWebClipSnapshot
import com.melanoxy.noteelus.core.notee.isWebClip
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseWebClipMeta
import com.melanoxy.noteelus.core.notee.updateWebClipBlockInNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    @Test
    fun refreshPreservesImageSizingAttributes() {
        val noteText = """
            :::webclip[Guide]{url="https://noteelus.github.io/guide/" mode="bookmark" domain="noteelus.github.io"}
            ![Guide](old-cover.png){w=66% align=center}
            :::
        """.trimIndent()
        val container = collectWebClipContainers(parseNoteeBlocks(noteText)).single()

        val updated = updateWebClipBlockInNote(
            noteText = noteText,
            blockStart = container.start,
            blockEnd = container.end,
            newImageStoredName = "new-cover.png",
            newUpdatedIso = "2026-12-22T01:00:00Z",
            newTitle = "Guide Updated",
        )
        assertNotNull(updated)
        assertTrue("![Guide Updated](new-cover.png){w=66% align=center}" in updated, updated)
    }

    @Test
    fun refreshPreservesAndUpdatesArticleBodyMarkdown() {
        val noteText = """
            :::webclip[Essay]{url="https://example.com/essay" mode="article" domain="example.com"}
            ![Essay](cover.png)
            ## Heading

            Original body paragraph.
            :::
        """.trimIndent()
        val container = collectWebClipContainers(parseNoteeBlocks(noteText)).single()

        val preserved = updateWebClipBlockInNote(
            noteText = noteText,
            blockStart = container.start,
            blockEnd = container.end,
            newImageStoredName = null,
            newUpdatedIso = "2026-12-22T01:00:00Z",
        )
        assertNotNull(preserved)
        assertTrue("![Essay](cover.png)" in preserved, preserved)
        assertTrue("## Heading" in preserved, preserved)
        assertTrue("Original body paragraph." in preserved, preserved)

        val replaced = updateWebClipBlockInNote(
            noteText = noteText,
            blockStart = container.start,
            blockEnd = container.end,
            newImageStoredName = "cover-v2.png",
            newUpdatedIso = "2026-12-22T02:00:00Z",
            newBodyMarkdown = "Updated article text.",
        )
        assertNotNull(replaced)
        assertTrue("![Essay](cover-v2.png)" in replaced, replaced)
        assertTrue("Updated article text." in replaced, replaced)
        assertFalse("Original body paragraph." in replaced, replaced)
    }

    @Test
    fun fallbackMatchesByOrdinalAndUrlWhenOffsetsShifted() {
        val original = """
            :::webclip[First]{url="https://first.example" mode="bookmark"}
            :::

            :::webclip[Second]{url="https://second.example" mode="bookmark"}
            :::
        """.trimIndent()
        val origSecond = collectWebClipContainers(parseNoteeBlocks(original))[1]

        val shifted = "# Added title above\n\nSome extra paragraph\n\n$original"
        val updated = updateWebClipBlockInNote(
            noteText = shifted,
            blockStart = origSecond.start,
            blockEnd = origSecond.end,
            newImageStoredName = "second.png",
            newUpdatedIso = "2026-12-22T03:00:00Z",
            expectedUrl = "https://second.example",
            expectedMode = NoteeWebClipMode.BOOKMARK,
            blockOrdinal = 1,
        )
        assertNotNull(updated)
        assertTrue("![Second](second.png)" in updated, updated)
        assertTrue("# Added title above" in updated, updated)
    }

    @Test
    fun hasWebClipSnapshotDetectsEmptyAndPopulatedBlocks() {
        val noteText = """
            :::webclip[Empty Bookmark]{url="https://a.example" mode="bookmark"}
            :::

            :::webclip[Filled Bookmark]{url="https://b.example" mode="bookmark"}
            ![Filled Bookmark](b.png)
            :::

            :::webclip[Empty Easel]{url="https://c.example" mode="easel"}
            :::

            :::webclip[Empty Article]{url="https://d.example" mode="article"}
            :::

            :::webclip[Filled Article]{url="https://e.example" mode="article"}
            Paragraph body.
            :::
        """.trimIndent()
        val clips = collectWebClipContainers(parseNoteeBlocks(noteText))
        assertEquals(5, clips.size)
        assertFalse(hasWebClipSnapshot(noteText, clips[0]))
        assertTrue(hasWebClipSnapshot(noteText, clips[1]))
        assertFalse(hasWebClipSnapshot(noteText, clips[2]))
        assertFalse(hasWebClipSnapshot(noteText, clips[3]))
        assertTrue(hasWebClipSnapshot(noteText, clips[4]))
    }
}
