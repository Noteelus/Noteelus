package com.melanoxy.noteelus.feature.capture

import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteWriter
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettings
import com.melanoxy.noteelus.feature.capture.data.NoOpDesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.TrayAnchorRect
import com.melanoxy.noteelus.feature.capture.data.WindowsMonitorTransform
import com.melanoxy.noteelus.feature.capture.data.computeWindowsScrollBorderExStyle
import com.melanoxy.noteelus.feature.capture.data.computeWindowsToolWindowExStyle
import com.melanoxy.noteelus.feature.capture.data.isWindowsTrayPopoverTrigger
import com.melanoxy.noteelus.feature.capture.data.physicalRectToLogical
import com.melanoxy.noteelus.feature.capture.data.shouldExcludeWindowsOverlayFromCapture
import com.melanoxy.noteelus.feature.capture.data.shouldSuppressTrayReopenAfterFocusDismiss
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.feature.capture.data.clipboard.ClipboardHistoryMonitor
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.feature.capture.ui.CaptureOverlayPurpose
import com.melanoxy.noteelus.feature.capture.ui.SelectionSubMode
import com.melanoxy.noteelus.feature.capture.ui.computeGlobalSelectionRect
import com.melanoxy.noteelus.feature.capture.ui.computeHoverPreviewPosition
import com.melanoxy.noteelus.feature.capture.ui.computePopoverPositionForBounds
import com.melanoxy.noteelus.feature.capture.ui.estimatePreviewSizeDp
import com.melanoxy.noteelus.feature.capture.ui.isPointerInHoverPreviewOrBridge
import com.melanoxy.noteelus.feature.capture.ui.pickScreenForAnchor
import com.melanoxy.noteelus.feature.capture.ui.resolveOverlayScreens
import com.melanoxy.noteelus.feature.capture.ui.toggleAreaWindowSubMode
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.awt.Point
import java.awt.Rectangle
import java.awt.event.MouseEvent
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopTrayPositionTest {

    @Test
    fun pickScreenAndPositionWorkAcrossSecondaryDisplays() {
        val primary = Rectangle(0, 0, 1440, 900)
        val rightSecondary = Rectangle(1440, 0, 2560, 1440)
        val leftSecondary = Rectangle(-1920, 0, 1920, 1080)
        val topSecondary = Rectangle(0, -1080, 1920, 1080)
        val screens = listOf(primary, rightSecondary, leftSecondary, topSecondary)

        val rightAnchor = TrayAnchorRect(x = 3820.0, y = 4.0, width = 28.0, height = 22.0)
        val pickedRight = pickScreenForAnchor(rightAnchor, pointer = null, screens = screens)
        assertEquals(rightSecondary, pickedRight)
        val posRight = computePopoverPositionForBounds(
            anchor = rightAnchor,
            widthPx = 328,
            heightPx = 398,
            bounds = pickedRight,
            topInset = 25,
            bottomInset = 0,
            isMacOs = true,
        )
        // Clamped within rightSecondary horizontal bounds (not forced back to primary 0..1440)
        assertEquals(3664f, posRight.x.value)
        assertEquals(32f, posRight.y.value)

        val leftAnchor = TrayAnchorRect(x = -210.0, y = 4.0, width = 28.0, height = 22.0)
        val pickedLeft = pickScreenForAnchor(leftAnchor, pointer = null, screens = screens)
        assertEquals(leftSecondary, pickedLeft)
        val posLeft = computePopoverPositionForBounds(
            anchor = leftAnchor,
            widthPx = 328,
            heightPx = 398,
            bounds = pickedLeft,
            topInset = 25,
            bottomInset = 0,
            isMacOs = true,
        )
        assertEquals(-360f, posLeft.x.value)
        assertEquals(32f, posLeft.y.value)

        val topAnchor = TrayAnchorRect(x = 1700.0, y = -1076.0, width = 28.0, height = 22.0)
        val pickedTop = pickScreenForAnchor(topAnchor, pointer = null, screens = screens)
        assertEquals(topSecondary, pickedTop)
        val posTop = computePopoverPositionForBounds(
            anchor = topAnchor,
            widthPx = 328,
            heightPx = 398,
            bounds = pickedTop,
            topInset = 25,
            bottomInset = 0,
            isMacOs = true,
        )
        assertEquals(1550f, posTop.x.value)
        assertEquals(-1048f, posTop.y.value)

        val pickedByPointer = pickScreenForAnchor(anchor = null, pointer = Point(-800, 300), screens = screens)
        assertEquals(leftSecondary, pickedByPointer)
    }

    @Test
    fun recordFromCaptureAddsImageTextAndFilesToClipboardHistoryAndRespectsPause() {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val tempDir = Files.createTempDirectory("noteelus-mon-test-").toFile()
        try {
            val storage = object : FileStorageManager {
                override fun getStoragePath(): String = tempDir.absolutePath
                override suspend fun saveFile(fileName: String, data: ByteArray): String =
                    File(tempDir, fileName).apply { writeBytes(data) }.absolutePath
                override suspend fun saveFileNamed(fileName: String, data: ByteArray): String = saveFile(fileName, data)
                override suspend fun readFile(filePath: String): ByteArray? = File(filePath).takeIf { it.isFile }?.readBytes()
                override suspend fun deleteFile(filePath: String): Boolean = File(filePath).delete()
                override suspend fun fileExists(filePath: String): Boolean = File(filePath).exists()
                override fun appendToCrashLog(entry: String) = Unit
            }
            val repo = NoteRepositoryImp(db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(), scope, fileStorageManager = storage)
            val writer = CaptureNoteWriter(repo, NoteFiles(storage, db), vault = null, appLock = null)
            val settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = true)
            val store = ClipboardHistoryStore(File(tempDir, "clip"))
            val monitor = ClipboardHistoryMonitor(NoOpDesktopCapturePlatform, store, settings, writer, scope)

            monitor.recordFromCaptureImage(byteArrayOf(10, 20, 30, 40), 320, 200)
            monitor.recordFromCaptureText("Extracted OCR note")
            monitor.recordFromCaptureFiles(listOf("/tmp/recording.mp4"))

            val entries = store.entriesFlow.value
            assertEquals(3, entries.size)
            assertEquals(ClipboardItemKind.FILES, entries[0].kind)
            assertEquals("Noteelus", entries[0].sourceApp)
            assertEquals(ClipboardItemKind.TEXT, entries[1].kind)
            assertEquals("Extracted OCR note", entries[1].text)
            assertEquals(ClipboardItemKind.IMAGE, entries[2].kind)
            assertEquals(320, entries[2].imageWidth)

            settings.clipboardPaused = true
            monitor.recordFromCaptureText("Ignored while paused")
            assertEquals(3, store.entriesFlow.value.size)

            settings.clipboardPaused = false
            settings.clipboardEnabled = false
            monitor.recordFromCaptureText("Ignored while disabled")
            assertEquals(3, store.entriesFlow.value.size)
        } finally {
            scope.cancel()
            db.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun hoverPreviewPlacesToLeftOrFlipsRightAcrossMonitors() {
        val primary = Rectangle(0, 0, 1440, 900)
        val trayHost = Rectangle(1120, 32, 288, 400)
        val posLeft = computeHoverPreviewPosition(
            hostCardBounds = trayHost,
            previewCardW = 308,
            previewCardH = 260,
            screenBounds = primary,
            shadowPadStart = 18,
            shadowPadTop = 12,
            shadowPadEnd = 18,
            shadowPadBottom = 22,
        )
        // Expected card X = 1120 - 308 - 8 = 804 -> Window X = 804 - 18 = 786
        assertEquals(786f, posLeft.x.value)
        assertEquals(20f, posLeft.y.value)

        // When host sits near the left edge of a negative-X monitor, flip to the right side cleanly
        val leftScreen = Rectangle(-1920, 0, 1920, 1080)
        val nearLeftEdgeHost = Rectangle(-1880, 40, 288, 400)
        val posFlippedRight = computeHoverPreviewPosition(
            hostCardBounds = nearLeftEdgeHost,
            previewCardW = 308,
            previewCardH = 260,
            screenBounds = leftScreen,
            shadowPadStart = 18,
            shadowPadTop = 12,
            shadowPadEnd = 18,
            shadowPadBottom = 22,
        )
        // Right card X = -1880 + 288 + 8 = -1584 -> Window X = -1584 - 18 = -1602
        assertEquals(-1602f, posFlippedRight.x.value)
    }

    @Test
    fun overlayResolvesAllMonitorsAndMapsMixedDpiGlobalRect() {
        val leftScreen = Rectangle(-1920, 0, 1920, 1080)
        val primary = Rectangle(0, 0, 1512, 982)
        val topScreen = Rectangle(120, -1080, 1920, 1080)
        val screens = listOf(leftScreen, primary, topScreen)

        val (resolvedTop, idxTop) = resolveOverlayScreens(screens, Point(500, -500))
        assertEquals(3, resolvedTop.size)
        assertEquals(2, idxTop)

        val (resolvedLeft, idxLeft) = resolveOverlayScreens(screens, Point(-400, 400))
        assertEquals(3, resolvedLeft.size)
        assertEquals(0, idxLeft)

        val (fallbackList, idxFallback) = resolveOverlayScreens(emptyList(), null)
        assertEquals(listOf(Rectangle(0, 0, 1440, 900)), fallbackList)
        assertEquals(0, idxFallback)

        // 2x Retina primary display: pixel drag (200, 100) -> (600, 500) => 100, 50, 200x200 points
        val retinaRect = computeGlobalSelectionRect(
            originX = 0.0,
            originY = 0.0,
            startPx = Offset(200f, 100f),
            endPx = Offset(600f, 500f),
            density = 2.0f,
        )
        assertEquals(100.0, retinaRect[0])
        assertEquals(50.0, retinaRect[1])
        assertEquals(200.0, retinaRect[2])
        assertEquals(200.0, retinaRect[3])

        // 1x secondary display at negative X / negative Y coordinates
        val negRect = computeGlobalSelectionRect(
            originX = -1920.0,
            originY = -1080.0,
            startPx = Offset(420f, 300f),
            endPx = Offset(120f, 100f),
            density = 1.0f,
        )
        assertEquals(-1800.0, negRect[0])
        assertEquals(-980.0, negRect[1])
        assertEquals(300.0, negRect[2])
        assertEquals(200.0, negRect[3])
    }

    @Test
    fun spaceToggleSwitchesBetweenAreaAndWindowWhenIdle() {
        assertEquals(
            SelectionSubMode.WINDOW,
            toggleAreaWindowSubMode(SelectionSubMode.AREA, CaptureOverlayPurpose.SCREENSHOT, isDragging = false),
        )
        assertEquals(
            SelectionSubMode.AREA,
            toggleAreaWindowSubMode(SelectionSubMode.WINDOW, CaptureOverlayPurpose.SCREENSHOT, isDragging = false),
        )
        assertEquals(
            SelectionSubMode.WINDOW,
            toggleAreaWindowSubMode(SelectionSubMode.AREA, CaptureOverlayPurpose.VIDEO, isDragging = false),
        )
        // Must not switch mode mid-drag (Space while dragging pans the selection rectangle)
        assertEquals(
            SelectionSubMode.AREA,
            toggleAreaWindowSubMode(SelectionSubMode.AREA, CaptureOverlayPurpose.SCREENSHOT, isDragging = true),
        )
        // Must not switch mode for area-only capture purposes
        assertEquals(
            SelectionSubMode.AREA,
            toggleAreaWindowSubMode(SelectionSubMode.AREA, CaptureOverlayPurpose.OCR, isDragging = false),
        )
        assertEquals(
            SelectionSubMode.AREA,
            toggleAreaWindowSubMode(SelectionSubMode.AREA, CaptureOverlayPurpose.SCROLL_MANUAL, isDragging = false),
        )
        assertEquals(
            SelectionSubMode.AREA,
            toggleAreaWindowSubMode(SelectionSubMode.AREA, CaptureOverlayPurpose.WEBCLIP_EASEL, isDragging = false),
        )
    }

    @Test
    fun hoverPreviewSizeScalesUpForLongTextAndClampsToScreen() {
        val largeScreen = Rectangle(0, 0, 1440, 900)
        val trayHost = Rectangle(1120, 32, 288, 400)

        val shortEntry = ClipboardEntry(
            id = "s",
            kind = ClipboardItemKind.TEXT,
            contentHash = "hs",
            createdAtMs = 1L,
            text = "Short note",
        )
        val (shortW, shortH) = estimatePreviewSizeDp(shortEntry, largeScreen, trayHost)
        assertEquals(320, shortW)
        assertEquals(112, shortH)

        val mediumEntry = ClipboardEntry(
            id = "m",
            kind = ClipboardItemKind.TEXT,
            contentHash = "hm",
            createdAtMs = 2L,
            text = (1..10).joinToString("\n") { "Line $it with some regular text content inside." },
        )
        val (medW, medH) = estimatePreviewSizeDp(mediumEntry, largeScreen, trayHost)
        assertEquals(420, medW)
        kotlin.test.assertTrue(medH in 240..420, "expected medium height in 240..420, got $medH")

        val longEntry = ClipboardEntry(
            id = "l",
            kind = ClipboardItemKind.TEXT,
            contentHash = "hl",
            createdAtMs = 3L,
            text = (1..50).joinToString("\n") { "Paragraph $it: " + "lorem ipsum dolor sit amet ".repeat(3) },
        )
        val (longW, longH) = estimatePreviewSizeDp(longEntry, largeScreen, trayHost)
        assertEquals(500, longW)
        assertEquals(560, longH)

        val smallScreen = Rectangle(0, 0, 800, 600)
        val smallHost = Rectangle(500, 32, 288, 400)
        val (clampedW, clampedH) = estimatePreviewSizeDp(longEntry, smallScreen, smallHost)
        kotlin.test.assertTrue(clampedW in 308..484, "expected clampedW in 308..484, got $clampedW")
        assertEquals(536, clampedH)
    }

    @Test
    fun hoverPreviewAlignsToRowCenterAndKeepsPointerBridgeAlive() {
        val screen = Rectangle(0, 0, 1440, 900)
        val trayHost = Rectangle(1120, 32, 288, 400)
        val previewW = 320
        val previewH = 112

        val aligned = computeHoverPreviewPosition(
            hostCardBounds = trayHost,
            previewCardW = previewW,
            previewCardH = previewH,
            screenBounds = screen,
            shadowPadStart = 18,
            shadowPadTop = 12,
            shadowPadEnd = 18,
            shadowPadBottom = 22,
            anchorCenterY = 230,
        )
        // Desired card Y = 230 - 56 = 174 -> window Y = 174 - 12 = 162
        assertEquals(774f, aligned.x.value)
        assertEquals(162f, aligned.y.value)

        // Clamps within host bottom when row is near the bottom of host
        val clampedBottom = computeHoverPreviewPosition(
            hostCardBounds = trayHost,
            previewCardW = previewW,
            previewCardH = previewH,
            screenBounds = screen,
            shadowPadStart = 18,
            shadowPadTop = 12,
            shadowPadEnd = 18,
            shadowPadBottom = 22,
            anchorCenterY = 420,
        )
        // Host bottom max card Y = 32 + 400 - 112 = 320 -> window Y = 320 - 12 = 308
        assertEquals(308f, clampedBottom.y.value)

        val previewBounds = Rectangle(792, 174, previewW, previewH)
        assertTrue(isPointerInHoverPreviewOrBridge(Point(850, 220), previewBounds, trayHost))
        // Inside the 8px gap between preview right (1112) and host left (1120)
        assertTrue(isPointerInHoverPreviewOrBridge(Point(1116, 225), previewBounds, trayHost))
        // Diagonal corridor still inside slightly expanded vertical tolerance
        assertTrue(isPointerInHoverPreviewOrBridge(Point(1116, 165), previewBounds, trayHost))
        // Outside bridge & preview
        assertFalse(isPointerInHoverPreviewOrBridge(Point(500, 220), previewBounds, trayHost))
        assertFalse(isPointerInHoverPreviewOrBridge(Point(1116, 350), previewBounds, trayHost))
        assertFalse(isPointerInHoverPreviewOrBridge(null, previewBounds, trayHost))

        // Right-hand placement bridge check
        val rightPreview = Rectangle(300, 120, previewW, previewH)
        val leftHost = Rectangle(4, 32, 288, 400)
        assertTrue(isPointerInHoverPreviewOrBridge(Point(296, 160), rightPreview, leftHost))
    }

    @Test
    fun windowsTraySupportsLeftAndRightClicksAndToolWindowStyles() {
        assertTrue(isWindowsTrayPopoverTrigger(MouseEvent.BUTTON1, isPopupTrigger = false))
        assertTrue(isWindowsTrayPopoverTrigger(MouseEvent.BUTTON3, isPopupTrigger = false))
        assertTrue(isWindowsTrayPopoverTrigger(MouseEvent.BUTTON3, isPopupTrigger = true))
        assertTrue(isWindowsTrayPopoverTrigger(MouseEvent.NOBUTTON, isPopupTrigger = true))
        assertFalse(isWindowsTrayPopoverTrigger(MouseEvent.BUTTON2, isPopupTrigger = false))

        val wsExToolWindow = 0x00000080
        val wsExAppWindow = 0x00040000
        val wsExTopMost = 0x00000008
        val updated = computeWindowsToolWindowExStyle(wsExAppWindow or wsExTopMost)
        assertTrue((updated and wsExToolWindow) != 0)
        assertEquals(0, updated and wsExAppWindow)
        assertTrue((updated and wsExTopMost) != 0)
    }

    @Test
    fun windowsTraySuppressesImmediateReopenAfterFocusLoss() {
        assertFalse(shouldSuppressTrayReopenAfterFocusDismiss(nowMs = 1_000L, lastFocusDismissAtMs = 0L))
        assertTrue(shouldSuppressTrayReopenAfterFocusDismiss(nowMs = 1_100L, lastFocusDismissAtMs = 1_000L))
        assertTrue(shouldSuppressTrayReopenAfterFocusDismiss(nowMs = 1_350L, lastFocusDismissAtMs = 1_000L))
        assertFalse(shouldSuppressTrayReopenAfterFocusDismiss(nowMs = 1_351L, lastFocusDismissAtMs = 1_000L))
        assertFalse(shouldSuppressTrayReopenAfterFocusDismiss(nowMs = 950L, lastFocusDismissAtMs = 1_000L))
    }

    @Test
    fun windowsPopoverPositionsCleanlyAboveBottomTaskbarAndBelowTopTaskbar() {
        val screen = Rectangle(0, 0, 1920, 1080)
        val widthPx = 328
        val heightPx = 428
        val bottomInset = 48

        // Bottom taskbar click: opens above the anchor, clamped cleanly above the taskbar
        val bottomAnchor = TrayAnchorRect(x = 1780.0, y = 1052.0, width = 16.0, height = 16.0)
        val posBottom = computePopoverPositionForBounds(
            anchor = bottomAnchor,
            widthPx = widthPx,
            heightPx = heightPx,
            bounds = screen,
            topInset = 0,
            bottomInset = bottomInset,
            isMacOs = false,
        )
        assertEquals(1584f, posBottom.x.value)
        assertEquals(616f, posBottom.y.value)

        // Very-bottom-edge click (anchor.y = 1075): still clamped to maxY = 1080 - 428 - 48 + 16 = 620
        val bottomEdgeAnchor = TrayAnchorRect(x = 1780.0, y = 1075.0, width = 16.0, height = 16.0)
        val posBottomEdge = computePopoverPositionForBounds(
            anchor = bottomEdgeAnchor,
            widthPx = widthPx,
            heightPx = heightPx,
            bounds = screen,
            topInset = 0,
            bottomInset = bottomInset,
            isMacOs = false,
        )
        assertEquals(620f, posBottomEdge.y.value)

        // Overflow flyout click sitting above the taskbar: opens directly above the flyout icon
        val flyoutAnchor = TrayAnchorRect(x = 1720.0, y = 960.0, width = 16.0, height = 16.0)
        val posFlyout = computePopoverPositionForBounds(
            anchor = flyoutAnchor,
            widthPx = widthPx,
            heightPx = heightPx,
            bounds = screen,
            topInset = 0,
            bottomInset = bottomInset,
            isMacOs = false,
        )
        assertEquals(524f, posFlyout.y.value)

        // Top-edge taskbar click: opens below the anchor instead of off-screen at the top
        val topTaskbarAnchor = TrayAnchorRect(x = 1780.0, y = 12.0, width = 16.0, height = 16.0)
        val posTopTaskbar = computePopoverPositionForBounds(
            anchor = topTaskbarAnchor,
            widthPx = widthPx,
            heightPx = heightPx,
            bounds = screen,
            topInset = 48,
            bottomInset = 0,
            isMacOs = false,
        )
        assertEquals(48f, posTopTaskbar.y.value)
    }

    @Test
    fun windowsPhysicalRectToLogicalHandlesDpiScalesAndDualMonitors() {
        // Single monitor at 100%, 125%, 150%, 200%
        val m100 = listOf(WindowsMonitorTransform(Rectangle(0, 0, 1920, 1080), 1.0, 1.0))
        assertEquals(Rectangle(100, 200, 800, 600), physicalRectToLogical(100, 200, 800, 600, m100))

        val m125 = listOf(WindowsMonitorTransform(Rectangle(0, 0, 1536, 864), 1.25, 1.25))
        assertEquals(Rectangle(100, 200, 800, 600), physicalRectToLogical(125, 250, 1000, 750, m125))

        val m150 = listOf(WindowsMonitorTransform(Rectangle(0, 0, 1280, 720), 1.5, 1.5))
        assertEquals(Rectangle(100, 200, 800, 600), physicalRectToLogical(150, 300, 1200, 900, m150))

        val m200 = listOf(WindowsMonitorTransform(Rectangle(0, 0, 1920, 1080), 2.0, 2.0))
        assertEquals(Rectangle(100, 200, 800, 600), physicalRectToLogical(200, 400, 1600, 1200, m200))

        // Dual monitors: primary 150% at (0,0), secondary 100% at logical (1280,0)
        val dual = listOf(
            WindowsMonitorTransform(Rectangle(0, 0, 1280, 720), 1.5, 1.5),
            WindowsMonitorTransform(Rectangle(1280, 0, 1920, 1080), 1.0, 1.0),
        )
        assertEquals(Rectangle(200, 100, 600, 400), physicalRectToLogical(300, 150, 900, 600, dual))
        // Secondary sits at physical x = 1280 * 1.0 = 1280 in this transform; rect at (1380, 100, 500, 400) -> logical (1380, 100)
        val dualSame = listOf(
            WindowsMonitorTransform(Rectangle(0, 0, 1920, 1080), 1.0, 1.0),
            WindowsMonitorTransform(Rectangle(1920, 0, 1920, 1080), 1.0, 1.0),
        )
        assertEquals(Rectangle(2020, 100, 500, 400), physicalRectToLogical(2020, 100, 500, 400, dualSame))

        // Scroll border exStyle must include WS_EX_TOOLWINDOW (0x80) and WS_EX_TRANSPARENT (0x20) and clear WS_EX_APPWINDOW (0x40000)
        val style = computeWindowsScrollBorderExStyle(0x00040000)
        assertTrue((style and 0x00000080) != 0)
        assertTrue((style and 0x00000020) != 0)
        assertEquals(0, style and 0x00040000)
    }

    @Test
    fun windowsRecordingBarAndScrollOverlaysAreExcludedFromCapture() {
        assertTrue(shouldExcludeWindowsOverlayFromCapture("Enregistrement Noteelus"))
        assertTrue(shouldExcludeWindowsOverlayFromCapture("Noteelus Compte à rebours"))
        assertTrue(shouldExcludeWindowsOverlayFromCapture("Noteelus Scroll Border"))
        assertTrue(shouldExcludeWindowsOverlayFromCapture("Noteelus Scroll Capture"))

        assertFalse(shouldExcludeWindowsOverlayFromCapture("Noteelus"))
        assertFalse(shouldExcludeWindowsOverlayFromCapture("Noteelus Tray"))
        assertFalse(shouldExcludeWindowsOverlayFromCapture("Aperçu capture"))
    }
}
