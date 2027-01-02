package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.core.platform.ComicPageEntry
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.ComicPageType
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.testing.core.TestScene
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ComicReaderKeyboardTest {

    private fun renderFrames(scene: ImageComposeScene, count: Int = 4, stepMs: Long = 16L) {
        var nowMs = 0L
        repeat(count) {
            SwingUtilities.invokeAndWait { scene.render(nowMs * 1_000_000L) }
            nowMs += stepMs
        }
    }

    private fun sendKey(scene: ImageComposeScene, key: Key, shift: Boolean = false) {
        SwingUtilities.invokeAndWait {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isShiftPressed = shift))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isShiftPressed = shift))
        }
        renderFrames(scene, count = 3)
    }

    private fun createPageImage(): ComicPageImage {
        val img = BufferedImage(120, 180, BufferedImage.TYPE_INT_RGB)
        val raw = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        return requireNotNull(decodeComicImageBitmap(raw))
    }

    private fun withReaderScene(
        useDialog: Boolean = false,
        pageCount: Int = 5,
        onProgress: (Int) -> Unit,
        onDirection: (ComicReadingDirection?) -> Unit = {},
        onNextIssue: () -> Unit = {},
        onPrevIssue: () -> Unit = {},
        onClose: () -> Unit = {},
        block: (ImageComposeScene) -> Unit,
    ) {
        val pageImg = createPageImage()
        val fakeSession = FakeComicSession(pageCount = pageCount, pageImg = pageImg)
        val prefs = ComicReaderPreferences(InMemoryDeviceSettings())
        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
        lateinit var scene: ImageComposeScene
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(width = 1000, height = 720, density = Density(1f)) {
                NoteeTheme {
                    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                        val content = @androidx.compose.runtime.Composable {
                            ComicReaderOverlay(
                                title = "Test BD",
                                format = ComicFormat.CBZ,
                                openSession = { fakeSession },
                                sessionKey = "kb-test-session",
                                preferences = prefs,
                                isTouch = false,
                                isFullScreen = false,
                                onToggleFullScreen = null,
                                onClose = onClose,
                                initialPage = 0,
                                onProgressChanged = { page, _, _, _, dir, _ ->
                                    onProgress(page)
                                    onDirection(dir)
                                },
                                previousIssueTitle = "T00",
                                nextIssueTitle = "T02",
                                onOpenPreviousIssue = onPrevIssue,
                                onOpenNextIssue = onNextIssue,
                            )
                        }
                        if (useDialog) {
                            Dialog(
                                onDismissRequest = onClose,
                                properties = DialogProperties(
                                    dismissOnBackPress = true,
                                    dismissOnClickOutside = false,
                                    usePlatformDefaultWidth = false,
                                    usePlatformInsets = false,
                                ),
                                content = content,
                            )
                        } else {
                            content()
                        }
                    }
                }
            }
        }
        try {
            // Allow initial frame, LaunchedEffect session attach, and focus request to settle.
            repeat(6) {
                Thread.sleep(20L)
                renderFrames(scene, count = 2)
            }
            block(scene)
        } finally {
            SwingUtilities.invokeAndWait { scene.close() }
        }
    }

    @Test
    fun arrowPageSpaceHomeEndMangaIssueAndEscapeKeysWorkWithoutClicking() {
        var currentPage = -1
        var lastDir: ComicReadingDirection? = null
        var nextIssueCount = 0
        var prevIssueCount = 0
        var closeCount = 0

        withReaderScene(
            useDialog = true,
            pageCount = 5,
            onProgress = { currentPage = it },
            onDirection = { lastDir = it },
            onNextIssue = { nextIssueCount++ },
            onPrevIssue = { prevIssueCount++ },
            onClose = { closeCount++ },
        ) { scene ->
            // 1. Initial focus acquired automatically; Left/Right navigate
            assertEquals(0, currentPage)
            sendKey(scene, Key.DirectionRight)
            assertEquals(1, currentPage)
            sendKey(scene, Key.DirectionLeft)
            assertEquals(0, currentPage)

            // 2. PageDown, PageUp, Spacebar, End, Home
            sendKey(scene, Key.PageDown)
            assertEquals(1, currentPage)
            sendKey(scene, Key.Spacebar)
            assertEquals(2, currentPage)
            sendKey(scene, Key.PageUp)
            assertEquals(1, currentPage)
            sendKey(scene, Key.MoveEnd)
            assertEquals(4, currentPage)
            sendKey(scene, Key.MoveHome)
            assertEquals(0, currentPage)

            // 3. Manga RTL toggle reverses left/right arrows
            sendKey(scene, Key.M)
            assertEquals(ComicReadingDirection.RTL, lastDir)
            sendKey(scene, Key.DirectionLeft)
            assertEquals(1, currentPage)
            sendKey(scene, Key.DirectionRight)
            assertEquals(0, currentPage)

            // 4. Issue switching via Shift+Arrow and Brackets
            sendKey(scene, Key.DirectionRight, shift = true)
            assertEquals(1, nextIssueCount)
            sendKey(scene, Key.RightBracket)
            assertEquals(2, nextIssueCount)
            sendKey(scene, Key.DirectionLeft, shift = true)
            assertEquals(1, prevIssueCount)
            sendKey(scene, Key.LeftBracket)
            assertEquals(2, prevIssueCount)

            // 5. Enter opens next issue on last spread
            sendKey(scene, Key.MoveEnd)
            assertEquals(4, currentPage)
            sendKey(scene, Key.Enter)
            assertEquals(3, nextIssueCount)

            // 6. G opens Page Grid, first Escape closes Page Grid, second Escape closes reader
            sendKey(scene, Key.G)
            sendKey(scene, Key.Escape)
            assertEquals(0, closeCount)
            sendKey(scene, Key.Escape)
            assertEquals(1, closeCount)
        }
    }

    @Test
    fun keyFiveEntersManualAdjustKeyboardControlsLockAndKeepNavigationWorking() {
        var currentPage = -1
        var closeCount = 0

        withReaderScene(
            useDialog = true,
            pageCount = 5,
            onProgress = { currentPage = it },
            onClose = { closeCount++ },
        ) { scene ->
            assertEquals(0, currentPage)

            // Press 5 to enter manual adjustment mode (first time opens adjust automatically)
            sendKey(scene, Key.Five)
            // Adjust zoom and position with keyboard; arrows must NOT turn page while adjusting
            sendKey(scene, Key.Plus)
            sendKey(scene, Key.Minus)
            sendKey(scene, Key.DirectionRight)
            sendKey(scene, Key.DirectionDown)
            assertEquals(0, currentPage)

            // Enter locks manual framing and exits adjust mode
            sendKey(scene, Key.Enter)
            assertEquals(0, closeCount)

            // Subsequent Left/Right navigation works normally with locked manual framing
            sendKey(scene, Key.DirectionRight)
            assertEquals(1, currentPage)
            sendKey(scene, Key.DirectionLeft)
            assertEquals(0, currentPage)
            assertEquals(0, closeCount)

            // Escape closes reader normally once unlocked
            sendKey(scene, Key.Escape)
            assertEquals(1, closeCount)
        }
    }

    @Test
    fun sideNavigationArrowsHideWhenBoundaryReachedInLtrRtlAndSinglePage() {
        fun navBounds(scene: TestScene, tag: String) = scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.TestTag) == tag
        }

        fun advance(scene: TestScene, frames: Int = 25, stepMs: Long = 20L) {
            repeat(frames) {
                scene.clockMillis += stepMs
                scene.renderFrame()
            }
        }

        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }

        // Multi-page comic
        val pageImg = createPageImage()
        val multiSession = FakeComicSession(pageCount = 5, pageImg = pageImg)
        val multiPrefs = ComicReaderPreferences(InMemoryDeviceSettings())
        TestScene(width = 1000, height = 720, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicReaderOverlay(
                        title = "Multi BD",
                        format = ComicFormat.CBZ,
                        openSession = { multiSession },
                        sessionKey = "nav-arrows-multi",
                        preferences = multiPrefs,
                        isTouch = false,
                        isFullScreen = false,
                        onToggleFullScreen = null,
                        onClose = {},
                        initialPage = 0,
                    )
                }
            }
        }.use { scene ->
            repeat(6) {
                Thread.sleep(20L)
                advance(scene, frames = 2, stepMs = 16L)
            }

            // LTR page 0: left absent, right present
            assertNull(navBounds(scene, "comic_reader_nav_left"), "Left arrow must be hidden on first page (LTR)")
            assertNotNull(navBounds(scene, "comic_reader_nav_right"), "Right arrow must be visible on first page (LTR)")

            // Advance to middle page (page 1): both arrows present
            scene.pressKey(Key.DirectionRight)
            advance(scene, frames = 15, stepMs = 20L)
            assertNotNull(navBounds(scene, "comic_reader_nav_left"), "Left arrow must be visible on middle page")
            assertNotNull(navBounds(scene, "comic_reader_nav_right"), "Right arrow must be visible on middle page")

            // Jump to last page (page 4): left present, right absent
            scene.pressKey(Key.MoveEnd)
            advance(scene, frames = 25, stepMs = 20L)
            assertNotNull(navBounds(scene, "comic_reader_nav_left"), "Left arrow must be visible on last page (LTR)")
            assertNull(navBounds(scene, "comic_reader_nav_right"), "Right arrow must be hidden on last page (LTR)")

            // Toggle RTL on last page: left absent (no next page), right present (can go back)
            scene.pressKey(Key.M)
            advance(scene, frames = 25, stepMs = 20L)
            assertNull(navBounds(scene, "comic_reader_nav_left"), "Left arrow must be hidden on last page (RTL)")
            assertNotNull(navBounds(scene, "comic_reader_nav_right"), "Right arrow must be visible on last page (RTL)")
        }

        // Single-page comic: neither arrow present
        val singleSession = FakeComicSession(pageCount = 1, pageImg = pageImg)
        val singlePrefs = ComicReaderPreferences(InMemoryDeviceSettings())
        TestScene(width = 1000, height = 720, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicReaderOverlay(
                        title = "Single BD",
                        format = ComicFormat.CBZ,
                        openSession = { singleSession },
                        sessionKey = "nav-arrows-single",
                        preferences = singlePrefs,
                        isTouch = false,
                        isFullScreen = false,
                        onToggleFullScreen = null,
                        onClose = {},
                        initialPage = 0,
                    )
                }
            }
        }.use { scene ->
            repeat(6) {
                Thread.sleep(20L)
                advance(scene, frames = 2, stepMs = 16L)
            }
            assertNull(navBounds(scene, "comic_reader_nav_left"), "Left arrow must be hidden for 1-page comic")
            assertNull(navBounds(scene, "comic_reader_nav_right"), "Right arrow must be hidden for 1-page comic")
        }
    }

    private class FakeComicSession(
        override val pageCount: Int,
        private val pageImg: ComicPageImage,
    ) : ComicBookSession {
        override val format: ComicFormat = ComicFormat.CBZ
        override val pages: List<ComicPageEntry> = List(pageCount) { idx ->
            ComicPageEntry(idx, "p${idx + 1}.png", if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY, false, 120, 180)
        }
        override val metadata = ComicBookMetadata(title = "Test BD", manga = ComicMangaMode.NO)
        override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
        override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? = pageImg
        override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int> = 120 to 180
        override fun close() = Unit
    }
}
