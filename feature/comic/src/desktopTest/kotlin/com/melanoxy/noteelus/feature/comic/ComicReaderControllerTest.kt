package com.melanoxy.noteelus.feature.comic

import androidx.compose.ui.geometry.Rect
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.core.platform.ComicPageEntry
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.ComicPageType
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicReaderControllerTest {

    @Test
    fun smartVerticalScrollStepsBeforeTurningPage() {
        // Tall page (maxScroll = 1500, viewport = 800 -> step = 624)
        val s1 = computeSmartVerticalStep(currentScrollY = 0f, maxScrollY = 1500f, viewportHeight = 800f, forward = true)
        assertEquals(0, s1.turnPageDelta)
        assertTrue(s1.nextScrollY > 500f && s1.nextScrollY < 1500f)

        // At bottom -> turns page forward
        val s2 = computeSmartVerticalStep(currentScrollY = 1498f, maxScrollY = 1500f, viewportHeight = 800f, forward = true)
        assertEquals(1, s2.turnPageDelta)
        assertEquals(0f, s2.nextScrollY)

        // At top going backward -> turns page backward and scrolls to bottom
        val s3 = computeSmartVerticalStep(currentScrollY = 2f, maxScrollY = 1500f, viewportHeight = 800f, forward = false)
        assertEquals(-1, s3.turnPageDelta)
        assertEquals(Float.MAX_VALUE, s3.nextScrollY)

        // Fitted page (maxScroll = 0) -> turns page immediately
        val s4 = computeSmartVerticalStep(currentScrollY = 0f, maxScrollY = 0f, viewportHeight = 800f, forward = true)
        assertEquals(1, s4.turnPageDelta)
    }

    @Test
    fun colorFilterIsNullAtIdentityAndActiveWhenAdjusted() {
        assertNull(buildComicColorFilter(ComicImageAdjustments()))
        assertNotNull(buildComicColorFilter(ComicImageAdjustments(brightness = 1.2f)))
        assertNotNull(buildComicColorFilter(ComicImageAdjustments(contrast = 1.3f)))
        assertNotNull(buildComicColorFilter(ComicImageAdjustments(gamma = 0.85f)))
    }

    @Test
    fun cropAndEncodeComicBitmapProducesValidCroppedJpeg() {
        val img = BufferedImage(400, 600, BufferedImage.TYPE_INT_RGB)
        val raw = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        val decoded = decodeComicImageBitmap(raw)
        assertNotNull(decoded)

        val croppedJpeg = encodeComicBitmapToJpeg(decoded.picture, Rect(0.25f, 0.25f, 0.75f, 0.75f), quality = 88)
        assertNotNull(croppedJpeg)
        val reDecoded = decodeComicImageBitmap(croppedJpeg)
        assertNotNull(reDecoded)
        assertEquals(200, reDecoded.width)
        assertEquals(300, reDecoded.height)
    }

    @Test
    fun controllerAutoDetectsMangaNavigationBookmarksAndOverlays() = runTest {
        val prefs = ComicReaderPreferences(InMemoryDeviceSettings())
        var lastReportedPage = -1
        var lastReportedRead = false
        var lastReportedBookmarks = emptyList<Int>()
        val controller = ComicReaderController(
            scope = this,
            preferences = prefs,
            onProgressChanged = { page, _, isRead, bm, _, _ ->
                lastReportedPage = page
                lastReportedRead = isRead
                lastReportedBookmarks = bm
            },
        )
        val fakeSession = FakeComicSession(pageCount = 5, manga = ComicMangaMode.YES_RIGHT_TO_LEFT)
        controller.attachSession(fakeSession)
        testScheduler.advanceUntilIdle()

        assertEquals(ComicReadingDirection.RTL, controller.readingDirection)
        assertEquals(0, controller.currentPageIndex)
        assertFalse(lastReportedRead)

        // In Manga RTL, visual left advances forward!
        assertTrue(controller.navigateVisualLeft())
        assertEquals(1, controller.currentPageIndex)
        assertEquals(1, lastReportedPage)

        // Bookmarks toggle cleanly
        controller.toggleBookmark()
        assertTrue(controller.isCurrentPageBookmarked)
        assertEquals(listOf(1), lastReportedBookmarks)

        // Loupe & Grid dismiss via dismissOverlays()
        controller.toggleLoupe()
        assertTrue(controller.isLoupeActive)
        assertTrue(controller.dismissOverlays())
        assertFalse(controller.isLoupeActive)

        // Reaching final page marks comic as read
        controller.goToPage(4)
        assertTrue(lastReportedRead)
        controller.close()
        testScheduler.advanceUntilIdle()
    }

    @Test
    fun reachingEndAutoMarksReadInSingleDoubleAndWebtoonModes() = runTest {
        val prefs = ComicReaderPreferences(InMemoryDeviceSettings())
        var lastRead = false
        val controller = ComicReaderController(
            scope = this,
            preferences = prefs,
            onProgressChanged = { _, _, isRead, _, _, _ -> lastRead = isRead },
        )
        // 5 pages: cover [0], spreads [1,2], [3,4]
        controller.attachSession(FakeComicSession(pageCount = 5, manga = ComicMangaMode.NO))
        testScheduler.advanceUntilIdle()

        // Single mode via stepForward to final page
        controller.setLayout(ComicLayoutMode.SINGLE)
        controller.goToPage(3)
        assertFalse(lastRead)
        assertTrue(controller.stepForward())
        assertTrue(lastRead)
        // Advancing past end still keeps isRead = true
        assertFalse(controller.stepForward())
        assertTrue(lastRead)

        // Switching to DOUBLE_SMART on penultimate page (spread [3,4]) immediately marks read
        controller.goToPage(3)
        assertFalse(lastRead)
        controller.setLayout(ComicLayoutMode.DOUBLE_SMART)
        assertTrue(lastRead)

        // Webtoon mode marks read when last page becomes visible
        controller.setLayout(ComicLayoutMode.WEBTOON)
        controller.goToPage(0)
        assertFalse(lastRead)
        controller.onWebtoonPageVisible(4)
        assertTrue(lastRead)

        controller.close()
        testScheduler.advanceUntilIdle()
    }

    @Test
    fun decideComicSwipeDirectionHandlesDistanceFlickVerticalAndJitter() {
        val threshold = 48f
        val flickDelta = 12f
        val minFlickDist = 20f

        // Swipe left past threshold -> -1 (visual right)
        assertEquals(-1, decideComicSwipeDirection(-60f, 5f, -4f, threshold, flickDelta, minFlickDist))
        // Swipe right past threshold -> +1 (visual left)
        assertEquals(1, decideComicSwipeDirection(60f, -8f, 3f, threshold, flickDelta, minFlickDist))

        // Fast flick below distance threshold still turns page
        assertEquals(-1, decideComicSwipeDirection(-28f, 2f, -15f, threshold, flickDelta, minFlickDist))
        assertEquals(1, decideComicSwipeDirection(28f, 3f, 14f, threshold, flickDelta, minFlickDist))

        // Vertical scroll drag does not turn page
        assertEquals(0, decideComicSwipeDirection(-60f, 55f, -10f, threshold, flickDelta, minFlickDist))
        assertEquals(0, decideComicSwipeDirection(10f, 120f, 2f, threshold, flickDelta, minFlickDist))

        // Small tap jitter below threshold does not turn page
        assertEquals(0, decideComicSwipeDirection(-12f, 2f, -4f, threshold, flickDelta, minFlickDist))
        assertEquals(0, decideComicSwipeDirection(8f, -1f, 3f, threshold, flickDelta, minFlickDist))

        // Reversed last delta does not count as a flick
        assertEquals(0, decideComicSwipeDirection(-28f, 2f, 15f, threshold, flickDelta, minFlickDist))
    }

    @Test
    fun applyComicEdgeRubberBandPreservesSignAndBoundsResistance() {
        val maxOver = 180f
        assertEquals(0f, applyComicEdgeRubberBand(0f, maxOver))
        val rSmallPos = applyComicEdgeRubberBand(80f, maxOver)
        val rLargePos = applyComicEdgeRubberBand(500f, maxOver)
        val rHugePos = applyComicEdgeRubberBand(5000f, maxOver)
        assertTrue(rSmallPos > 0f && rSmallPos < 80f)
        assertTrue(rLargePos > rSmallPos && rLargePos < maxOver)
        assertTrue(rHugePos > rLargePos && rHugePos < maxOver)
        assertEquals(-rSmallPos, applyComicEdgeRubberBand(-80f, maxOver), 0.001f)
        assertEquals(-rLargePos, applyComicEdgeRubberBand(-500f, maxOver), 0.001f)
    }

    @Test
    fun decideComicPageTurnHandlesDistanceVelocityEdgesAndCancellation() {
        val width = 1000f
        val flickVel = 1200f
        val minFlickDrag = 40f

        // Drag past 22% with neighbor commits
        assertEquals(-1, decideComicPageTurn(-240f, 0f, width, true, true, flickVel, minFlickDrag))
        assertEquals(1, decideComicPageTurn(240f, 0f, width, true, true, flickVel, minFlickDrag))

        // Drag past 22% without neighbor does not turn
        assertEquals(0, decideComicPageTurn(-300f, -1500f, width, true, false, flickVel, minFlickDrag))
        assertEquals(0, decideComicPageTurn(300f, 1500f, width, false, true, flickVel, minFlickDrag))

        // Drag past 22% but flicked back in opposite direction cancels
        assertEquals(0, decideComicPageTurn(-260f, 600f, width, true, true, flickVel, minFlickDrag))
        assertEquals(0, decideComicPageTurn(260f, -600f, width, true, true, flickVel, minFlickDrag))

        // Fast short flick commits below 22% distance threshold
        assertEquals(-1, decideComicPageTurn(-60f, -1500f, width, true, true, flickVel, minFlickDrag))
        assertEquals(1, decideComicPageTurn(60f, 1500f, width, true, true, flickVel, minFlickDrag))

        // Slow short drag snaps back
        assertEquals(0, decideComicPageTurn(-100f, -300f, width, true, true, flickVel, minFlickDrag))
        assertEquals(0, decideComicPageTurn(100f, 300f, width, true, true, flickVel, minFlickDrag))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun loadVisiblePagesPrepopulatesAdjacentSpreadsForInstantSwipe(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        var controller: ComicReaderController? = null
        try {
            val samplePng = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(64, 96, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            val sampleImg = decodeComicImageBitmap(samplePng, 64)!!
            val created = ComicReaderController(
                scope = testScope,
                preferences = null,
                initialPage = 2,
            )
            controller = created
            created.setLayout(ComicLayoutMode.SINGLE)
            created.attachSession(RenderingFakeComicSession(pageCount = 6, sample = sampleImg))
            withTimeout(5_000L) {
                while (created.renderedPages[1] == null ||
                    created.renderedPages[2] == null ||
                    created.renderedPages[3] == null
                ) {
                    delay(10L)
                }
            }

            assertNotNull(created.renderedPages[2], "Active page must be rendered")
            assertNotNull(created.renderedPages[3], "Next spread page must be pre-populated for live swipe")
            assertNotNull(created.renderedPages[1], "Previous spread page must be pre-populated for live swipe")
        } finally {
            controller?.close()
            testScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private class RenderingFakeComicSession(
        override val pageCount: Int,
        private val sample: ComicPageImage,
    ) : ComicBookSession {
        override val format: ComicFormat = ComicFormat.CBZ
        override val pages: List<ComicPageEntry> = List(pageCount) { idx ->
            ComicPageEntry(idx, "p${idx + 1}.png", if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY, false, 64, 96)
        }
        override val metadata = ComicBookMetadata(title = "Pager Test", manga = ComicMangaMode.NO)
        override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
        override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? = sample
        override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? = 64 to 96
        override fun close() {}
    }

    private class FakeComicSession(
        override val pageCount: Int,
        manga: ComicMangaMode,
    ) : ComicBookSession {
        override val format: ComicFormat = ComicFormat.CBZ
        override val pages: List<ComicPageEntry> = List(pageCount) { idx ->
            ComicPageEntry(idx, "p${idx + 1}.png", if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY, false, 100, 150)
        }
        override val metadata = ComicBookMetadata(title = "Manga Test", manga = manga)
        override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
        override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? = null
        override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int> = 100 to 150
        override fun close() = Unit
    }
}
