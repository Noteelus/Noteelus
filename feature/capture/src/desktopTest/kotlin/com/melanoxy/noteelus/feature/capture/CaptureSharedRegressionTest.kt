package com.melanoxy.noteelus.feature.capture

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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettings
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.data.keychain.DesktopAutoType
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.feature.capture.ui.ClipboardHistoryListContent
import com.melanoxy.noteelus.feature.capture.ui.DesktopClipboardPaletteContent
import com.melanoxy.noteelus.feature.capture.ui.TrayPopoverCardContent
import com.melanoxy.noteelus.feature.capture.ui.normalizeAndValidateWebClipUrl
import com.melanoxy.noteelus.feature.capture.ui.normalizeWebClipUrl
import com.melanoxy.noteelus.feature.capture.ui.rememberFilteredClipboardEntries
import com.melanoxy.noteelus.feature.capture.ui.rememberSkiaImageBitmap
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.CompletableDeferred
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import java.awt.Canvas
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.event.KeyAdapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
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

    @Test
    fun trayPopoverClipboardTabHandlesKeyboardNavigationInsertPinDeleteAndQuickPick() {
        val now = 1_766_232_000_000L
        val e1 = ClipboardEntry("e1", ClipboardItemKind.TEXT, text = "Premier élément", createdAtMs = now, contentHash = "1")
        val e2 = ClipboardEntry("e2", ClipboardItemKind.TEXT, text = "Deuxième élément", createdAtMs = now - 1000, contentHash = "2")
        val e3 = ClipboardEntry("e3", ClipboardItemKind.TEXT, text = "Troisième élément", createdAtMs = now - 2000, contentHash = "3")
        val snapshot = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = true)
            .toSnapshot(clipboardCount = 3, availableNotes = emptyList())

        val inserted = mutableListOf<Pair<String, Boolean>>()
        val sentToNoteelus = mutableListOf<String>()
        val pinned = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        var dismissCount = 0

        TestScene(width = 328, height = 432) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                TrayPopoverCardContent(
                    activeTab = 1,
                    onActiveTabChange = {},
                    isRecording = false,
                    recordingSeconds = 0,
                    isLockedHidden = false,
                    settingsSnapshot = snapshot,
                    allEntries = listOf(e1, e2, e3),
                    searchEntries = { _, list -> list },
                    imageFileOf = { null },
                    onDismiss = { dismissCount++ },
                    onOpenMainWindow = {},
                    onOpenSettings = {},
                    onQuitApp = {},
                    onSelectDestination = {},
                    onTriggerAction = {},
                    onTriggerOcr = {},
                    onStopRecording = {},
                    onCopyClipboard = { _, _ -> },
                    onInsertClipboardAtCursor = { entry, plain -> inserted += entry.id to plain },
                    onSendClipboardToNoteelus = { entry -> sentToNoteelus += entry.id },
                    onToggleClipboardPaused = {},
                    onTogglePin = { entry -> pinned += entry.id },
                    onDeleteEntry = { entry -> deleted += entry.id },
                    onClearUnpinned = {},
                    autoFocusClipboardSearch = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            scene.renderFrame()

            // ArrowDown selects e2; Shift+Enter inserts e2 as plain text and dismisses
            scene.pressKey(Key.DirectionDown)
            scene.renderFrame()
            scene.pressKey(Key.Enter, withShift = true)
            scene.renderFrame()
            assertEquals(listOf("e2" to true), inserted)
            assertEquals(1, dismissCount)

            // Cmd/Ctrl+P pins e2; Cmd/Ctrl+Backspace deletes e2
            scene.pressKey(Key.P, withCommandKey = true)
            scene.pressKey(Key.Backspace, withCommandKey = true)
            scene.renderFrame()
            assertEquals(listOf("e2"), pinned)
            assertEquals(listOf("e2"), deleted)

            // Cmd/Ctrl+Enter sends e2 to Noteelus and dismisses
            scene.pressKey(Key.Enter, withCommandKey = true)
            scene.renderFrame()
            assertEquals(listOf("e2"), sentToNoteelus)
            assertEquals(2, dismissCount)

            // Cmd/Ctrl+3 quick-picks 3rd entry directly at cursor
            scene.pressKey(Key.Three, withCommandKey = true)
            scene.renderFrame()
            assertEquals(listOf("e2" to true, "e3" to false), inserted)
            assertEquals(3, dismissCount)
        }
    }

    @Test
    fun clipboardPaletteHandlesCmdOrCtrlNumberQuickPick() {
        val now = 1_766_232_000_000L
        val e1 = ClipboardEntry("p1", ClipboardItemKind.TEXT, text = "Alpha", createdAtMs = now, contentHash = "1")
        val e2 = ClipboardEntry("p2", ClipboardItemKind.TEXT, text = "Beta", createdAtMs = now - 1000, contentHash = "2")
        val e3 = ClipboardEntry("p3", ClipboardItemKind.TEXT, text = "Gamma", createdAtMs = now - 2000, contentHash = "3")

        val inserted = mutableListOf<Pair<String, Boolean>>()
        var dismissCount = 0

        TestScene(width = 560, height = 480) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                DesktopClipboardPaletteContent(
                    isLockedHidden = false,
                    filtered = listOf(e1, e2, e3),
                    query = "",
                    onQueryChange = {},
                    selectedIndex = 0,
                    onSelectIndex = {},
                    isPaused = false,
                    linkedNoteTitle = null,
                    imageFileOf = { null },
                    onCopyEntry = { _, _ -> },
                    onInsertAtCursor = { entry, plain -> inserted += entry.id to plain },
                    onSendToNoteelus = {},
                    onTogglePin = {},
                    onDeleteEntry = {},
                    onTogglePaused = {},
                    onClearUnpinned = {},
                    onUnlockApp = {},
                    onDismiss = { dismissCount++ },
                    autoFocusSearch = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            scene.renderFrame()

            scene.pressKey(Key.Two, withCommandKey = true)
            scene.renderFrame()
            assertEquals(listOf("p2" to false), inserted)
            assertEquals(1, dismissCount)

            scene.pressKey(Key.Three, withCommandKey = true, withShift = true)
            scene.renderFrame()
            assertEquals(listOf("p2" to false, "p3" to true), inserted)
            assertEquals(2, dismissCount)
        }
    }

    @Test
    fun desktopAutoTypeRecognizesAllOverlayTitlesAndResolvesKeyListeningTarget() {
        assertTrue(DesktopAutoType.isOverlayWindowTitle("Noteelus Tray"))
        assertTrue(DesktopAutoType.isOverlayWindowTitle("Noteelus Toast"))
        assertTrue(DesktopAutoType.isOverlayWindowTitle("Capture texte Noteelus"))
        assertTrue(DesktopAutoType.isOverlayWindowTitle("Aperçu capture"))
        assertTrue(DesktopAutoType.isOverlayWindowTitle("Noteelus Webclip"))
        assertTrue(DesktopAutoType.isOverlayWindowTitle("Noteelus Sélection 1"))
        assertTrue(DesktopAutoType.isOverlayWindowTitle("Noteelus MCP Activity"))
        assertFalse(DesktopAutoType.isOverlayWindowTitle("Noteelus"))
        assertFalse(DesktopAutoType.isOverlayWindowTitle("Safari"))
        assertFalse(DesktopAutoType.isOverlayWindowTitle(null))

        if (!GraphicsEnvironment.isHeadless()) {
            val bareFrame = Frame("Noteelus")
            val trayOverlay = Frame("Noteelus Tray")
            val mainWithLayer = Frame("Noteelus")
            val skiaLikeLayer = Canvas().apply {
                isFocusable = true
                addKeyListener(object : KeyAdapter() {})
            }
            val overlayLayer = Canvas().apply {
                isFocusable = true
                addKeyListener(object : KeyAdapter() {})
            }
            trayOverlay.add(overlayLayer)
            mainWithLayer.add(skiaLikeLayer)
            try {
                // Bare JFrame with no KeyListener must NOT be selected as synthetic paste target
                assertNull(DesktopAutoType.resolveAwtPasteTarget(bareFrame, focusOwner = null))
                // Overlay window focusOwner must be ignored and main window's key-listening child resolved instead
                assertSame(skiaLikeLayer, DesktopAutoType.resolveAwtPasteTarget(mainWithLayer, focusOwner = overlayLayer))
                // When focusOwner is null, resolves key-listening descendant inside main window
                assertSame(skiaLikeLayer, DesktopAutoType.resolveAwtPasteTarget(mainWithLayer, focusOwner = null))
            } finally {
                bareFrame.dispose()
                trayOverlay.dispose()
                mainWithLayer.dispose()
            }
        }
    }

    @Test
    fun webClipUrlNormalizationAndValidationRejectsBlankAndUnsafeSchemes() {
        assertEquals("", normalizeWebClipUrl("   "))
        assertEquals("https://example.com", normalizeWebClipUrl("example.com"))
        assertEquals("http://example.com/a", normalizeWebClipUrl("  http://example.com/a  "))

        val validCases = listOf(
            "example.com" to "https://example.com",
            "noteelus.github.io/guide/?q=1" to "https://noteelus.github.io/guide/?q=1",
            "  https://sub.domain.org:8443/path  " to "https://sub.domain.org:8443/path",
            "http://localhost:8080/app" to "http://localhost:8080/app",
        )
        validCases.forEach { (raw, expected) ->
            assertEquals(expected, normalizeAndValidateWebClipUrl(raw), "Expected valid URL for '$raw'")
        }

        val invalidCases = listOf(
            "",
            "   ",
            "-flag-injection.com",
            "https://example.com/\nnewline",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "ftp://example.com/file",
            "data:text/html,<b>hi</b>",
            "https://",
            "https://.example.com",
            "https://example.com.",
            "https://bad..example.com",
        )
        invalidCases.forEach { raw ->
            assertNull(normalizeAndValidateWebClipUrl(raw), "Expected invalid URL to be rejected: '$raw'")
        }
    }
}
