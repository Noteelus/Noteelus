package com.melanoxy.noteelus.core.platform.clipboard

import com.melanoxy.noteelus.core.platform.CaptureTempCleanup
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import java.io.File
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

    @Test
    fun removesManagedCaptureFilesOnEvictionDeleteClearAndPrunesOrphanMediaOnReload() {
        val root = Files.createTempDirectory("noteelus-clip-cleanup-test-").toFile()
        try {
            val baseDir = File(root, "clipboard-history")
            val captureDir = File(root, "noteelus-captures").apply { mkdirs() }
            val userDir = File(root, "user-docs").apply { mkdirs() }
            val removedEvents = mutableListOf<List<ClipboardEntry>>()

            var tick = 1_000L
            val store = ClipboardHistoryStore(
                baseDir = baseDir,
                maxUnpinnedItems = { 10 },
                nowMs = { tick += 100L; tick },
                onEntriesRemoved = { removed, remaining ->
                    removedEvents += removed
                    val protected = remaining.flatMapTo(HashSet()) { it.filePaths }
                    CaptureTempCleanup.deleteIfManagedAndUnused(
                        paths = removed.flatMap { it.filePaths },
                        captureDir = captureDir,
                        stillProtectedPaths = protected,
                    )
                },
            )

            // 1) Eviction by history limit deletes old managed file, leaves external user file alone
            val evictedManaged = File(captureDir, "capture-1.mp4").apply { writeBytes(byteArrayOf(1, 2)) }
            val evictedExternal = File(userDir, "doc.pdf").apply { writeBytes(byteArrayOf(3, 4)) }
            store.recordFiles(listOf(evictedManaged.absolutePath))
            store.recordFiles(listOf(evictedExternal.absolutePath))

            for (i in 1..10) {
                store.recordText("Filler $i")
            }

            assertFalse(evictedManaged.exists())
            assertTrue(evictedExternal.exists())
            assertTrue(removedEvents.isNotEmpty())

            // 2) delete() deletes managed file
            val deletedManaged = File(captureDir, "capture-2.mp4").apply { writeBytes(byteArrayOf(5)) }
            val deletedEntry = store.recordFiles(listOf(deletedManaged.absolutePath))!!
            assertTrue(deletedManaged.exists())
            assertTrue(store.delete(deletedEntry.id))
            assertFalse(deletedManaged.exists())

            // 3) clearUnpinned() deletes unpinned managed file, keeps pinned managed file
            val pinnedManaged = File(captureDir, "capture-pinned.mp4").apply { writeBytes(byteArrayOf(6)) }
            val unpinnedManaged = File(captureDir, "capture-unpinned.mp4").apply { writeBytes(byteArrayOf(7)) }
            val pinnedEntry = store.recordFiles(listOf(pinnedManaged.absolutePath))!!
            store.togglePin(pinnedEntry.id)
            store.recordFiles(listOf(unpinnedManaged.absolutePath))
            store.clearUnpinned()
            assertTrue(pinnedManaged.exists())
            assertFalse(unpinnedManaged.exists())

            // 4) clearAll() deletes pinned managed file too
            store.clearAll()
            assertFalse(pinnedManaged.exists())

            // 5) Reloading from disk prunes orphan files in clipboard-history/media/
            val keptImg = store.recordImage(byteArrayOf(9, 8, 7), 10, 10)!!
            val keptMediaFile = store.imageFileOf(keptImg)!!
            val orphanMediaFile = File(File(baseDir, "media"), "orphan-stale.png").apply {
                writeBytes(byteArrayOf(1, 1, 1))
            }
            assertTrue(keptMediaFile.exists())
            assertTrue(orphanMediaFile.exists())

            val reloaded = ClipboardHistoryStore(baseDir = baseDir, maxUnpinnedItems = { 10 })
            assertTrue(keptMediaFile.exists())
            assertFalse(orphanMediaFile.exists())
            assertEquals(1, reloaded.entriesFlow.value.size)
        } finally {
            root.deleteRecursively()
        }
    }
}
