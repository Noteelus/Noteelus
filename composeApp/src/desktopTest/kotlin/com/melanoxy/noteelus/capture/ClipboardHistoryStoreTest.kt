package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ClipboardHistoryStoreTest {

    @Test
    fun dedupesPinnedLimitAndFuzzySearchPersistAcrossReload() {
        val tempDir = Files.createTempDirectory("noteelus-clip-test-").toFile()
        try {
            var tick = 1_000L
            val store = ClipboardHistoryStore(
                baseDir = tempDir,
                maxUnpinnedItems = { 10 },
                nowMs = { tick += 100L; tick },
            )

            val e1 = store.recordText("https://noteelus.github.io", sourceApp = "Arc")!!
            assertEquals(ClipboardItemKind.URL, e1.kind)
            store.togglePin(e1.id)

            for (i in 1..15) {
                store.recordText("Snippet number $i", sourceApp = "Notes")
            }

            // 1 pinned + max 10 unpinned = 11 total
            assertEquals(11, store.entriesFlow.value.size)
            assertTrue(store.entriesFlow.value.first().isPinned)
            assertEquals(e1.id, store.entriesFlow.value.first().id)

            // Re-copying an existing item dedupes & moves it to top of unpinned
            val existingCount = store.entriesFlow.value.size
            store.recordText("Snippet number 12", sourceApp = "Terminal")
            assertEquals(existingCount, store.entriesFlow.value.size)
            assertEquals("Snippet number 12", store.entriesFlow.value[1].text)
            assertEquals("Terminal", store.entriesFlow.value[1].sourceApp)

            // Fuzzy search
            val found = store.search("ntls")
            assertTrue(found.any { it.id == e1.id })

            // Reload from disk preserves everything
            val reloaded = ClipboardHistoryStore(baseDir = tempDir, maxUnpinnedItems = { 10 })
            assertEquals(11, reloaded.entriesFlow.value.size)
            assertTrue(reloaded.entriesFlow.value.first().isPinned)

            // Clear unpinned keeps pinned item
            reloaded.clearUnpinned()
            assertEquals(1, reloaded.entriesFlow.value.size)
            assertEquals(e1.id, reloaded.entriesFlow.value.first().id)

            // Record & delete image cleans up media file
            val imgEntry = reloaded.recordImage(byteArrayOf(1, 2, 3, 4), 100, 80, sourceApp = "Preview")!!
            val mediaFile = reloaded.imageFileOf(imgEntry)
            assertNotNull(mediaFile)
            assertTrue(mediaFile.exists())
            assertTrue(reloaded.delete(imgEntry.id))
            assertFalse(mediaFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
