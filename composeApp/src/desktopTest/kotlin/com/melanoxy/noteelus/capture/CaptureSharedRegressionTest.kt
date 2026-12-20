package com.melanoxy.noteelus.capture

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.capture.ClipboardHistoryListContent
import com.melanoxy.noteelus.ui.capture.rememberFilteredClipboardEntries
import com.melanoxy.noteelus.ui.capture.rememberSkiaImageBitmap
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CompletableDeferred
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptureSharedRegressionTest {

    private fun samplePngBytes(): ByteArray = Surface.makeRasterN32Premul(8, 8).use { surf ->
        surf.canvas.clear(Color.Red.toArgb())
        surf.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    private fun waitFrames(scene: TestScene, timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > end) error("Timed out waiting for condition")
            scene.clockMillis += 100
            scene.renderFrame()
            Thread.sleep(15)
        }
    }

    @Test
    fun rememberFilteredClipboardEntriesClearsStaleSemanticScoresAcrossQueryChanges() {
        val now = 1_766_232_000_000L
        val e1 = ClipboardEntry("e1", ClipboardItemKind.TEXT, text = "alpha item", createdAtMs = now, contentHash = "1")
        val e2 = ClipboardEntry("e2", ClipboardItemKind.TEXT, text = "beta item", createdAtMs = now - 1000, contentHash = "2")
        val e3 = ClipboardEntry("e3", ClipboardItemKind.TEXT, text = "gamma item", createdAtMs = now - 2000, contentHash = "3")
        val entries = listOf(e1, e2, e3)

        var query by mutableStateOf("travel")
        val secondStarted = CompletableDeferred<Unit>()
        val secondRelease = CompletableDeferred<Map<String, Float>>()
        var latestResult: Pair<List<ClipboardEntry>, Set<String>> = emptyList<ClipboardEntry>() to emptySet()

        TestScene(width = 320, height = 200) {
            latestResult = rememberFilteredClipboardEntries(
                allEntries = entries,
                query = query,
                searchEntries = { q, list -> list.filter { it.text.orEmpty().contains(q, ignoreCase = true) } },
                semanticSearch = { q, _ ->
                    when (q) {
                        "travel" -> mapOf("e2" to 0.91f)
                        "budget" -> {
                            secondStarted.complete(Unit)
                            secondRelease.await()
                        }
                        else -> emptyMap()
                    }
                },
            )
            Text("count=${latestResult.first.size}")
        }.use { scene ->
            waitFrames(scene) { latestResult.second == setOf("e2") }
            assertEquals(listOf("e2"), latestResult.first.map { it.id })

            // Changing to another >= 2 char query clears stale semantic scores while second query is pending
            query = "budget"
            waitFrames(scene) { secondStarted.isCompleted }
            assertTrue(latestResult.second.isEmpty(), "Stale semantic IDs should clear on query change")
            assertTrue(latestResult.first.isEmpty(), "Stale semantic entries should clear before new ranker finishes")

            secondRelease.complete(mapOf("e3" to 0.87f))
            waitFrames(scene) { latestResult.second == setOf("e3") }
            assertEquals(listOf("e3"), latestResult.first.map { it.id })

            // Dropping below 2 chars clears semantic matches
            query = "x"
            waitFrames(scene) { latestResult.second.isEmpty() }
        }
    }

    @Test
    fun rememberSkiaImageBitmapTogglesWhenEnabledChangesWithSameKey() {
        val pngBytes = samplePngBytes()
        var currentBytes by mutableStateOf<ByteArray?>(pngBytes)
        var decoded: ImageBitmap? = null

        TestScene(width = 200, height = 200) {
            decoded = rememberSkiaImageBitmap(bytes = currentBytes, key = "stable-key")
            Box(Modifier.size(10.dp))
        }.use { scene ->
            waitFrames(scene) { decoded != null }
            assertNotNull(decoded)

            currentBytes = null
            waitFrames(scene) { decoded == null }
            assertNull(decoded, "Bitmap must clear when enabled toggles to false with same key")

            currentBytes = pngBytes
            waitFrames(scene) { decoded != null }
            assertNotNull(decoded, "Bitmap must re-decode when enabled toggles back to true with same key")
        }
    }

    @Test
    fun clipboardEntryRowUpdatesHoverCenterYWhenRowMovesWhileHovered() {
        val now = 1_766_232_000_000L
        val e0 = ClipboardEntry("e0", ClipboardItemKind.TEXT, text = "New top entry", createdAtMs = now + 1000, contentHash = "0")
        val e1 = ClipboardEntry("e1", ClipboardItemKind.TEXT, text = "Target hovered entry", createdAtMs = now, contentHash = "1")
        var entries by mutableStateOf(listOf(e1))
        val recordedY = mutableListOf<Int>()

        TestScene(width = 480, height = 400, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Column(Modifier.fillMaxSize()) {
                    ClipboardHistoryListContent(
                        entries = entries,
                        query = "",
                        onQueryChange = {},
                        selectedIndex = 0,
                        onSelectIndex = {},
                        isPaused = false,
                        linkedNoteTitle = null,
                        imageFileOf = { null },
                        onCopyEntry = { _, _ -> },
                        onInsertAtCursor = { _, _ -> },
                        onTogglePin = {},
                        onDeleteEntry = {},
                        onTogglePaused = {},
                        onClearUnpinned = {},
                        autoFocusSearch = false,
                        compact = true,
                        onHoverRowCenterY = { y -> recordedY += y },
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            val targetBounds = scene.texts.first { it.first == "Target hovered entry" }.second
            scene.hoverAt(targetBounds.center.x, targetBounds.center.y)
            waitFrames(scene) { recordedY.isNotEmpty() }
            val initialY = recordedY.last()

            // Insert a row above e1 so e1 shifts downward while pointer moves onto e1's new bounds
            entries = listOf(e0, e1)
            scene.renderFrame()
            val shiftedBounds = scene.texts.first { it.first == "Target hovered entry" }.second
            scene.hoverAt(shiftedBounds.center.x, shiftedBounds.center.y)
            waitFrames(scene) { recordedY.last() > initialY }
            assertTrue(recordedY.last() > initialY, "Expected hover center Y to increase from $initialY to ${recordedY.last()}")
        }
    }
}
