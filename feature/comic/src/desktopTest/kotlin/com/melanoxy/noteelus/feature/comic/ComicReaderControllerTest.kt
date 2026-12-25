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
import kotlinx.coroutines.test.runTest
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
