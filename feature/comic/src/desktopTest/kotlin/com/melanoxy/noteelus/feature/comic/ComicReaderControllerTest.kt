package com.melanoxy.noteelus.feature.comic

import androidx.compose.ui.geometry.Offset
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

    @Test
    fun computeDoubleTapZoomPanCentersTappedPointAndClampsEdges() {
        val stageW = 1000f
        val stageH = 1200f
        val center = Offset(stageW / 2f, stageH / 2f)

        // Center tap stays centered
        val centerPan = computeDoubleTapZoomPan(
            tapInStage = center,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            targetScale = 2f,
        )
        assertEquals(0f, centerPan.x, 0.001f)
        assertEquals(0f, centerPan.y, 0.001f)

        // Interior tap lands exactly at viewport center after transform: C + s*(tap - C) + pan == V
        val tap = Offset(620f, 480f)
        val interiorPan = computeDoubleTapZoomPan(
            tapInStage = tap,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            targetScale = 2f,
        )
        val mapped = center + (tap - center) * 2f + interiorPan
        assertEquals(center.x, mapped.x, 0.001f)
        assertEquals(center.y, mapped.y, 0.001f)

        // Far top-left corner clamps flush to viewport origin (no blank space)
        val topLeftPan = computeDoubleTapZoomPan(
            tapInStage = Offset(10f, 20f),
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            targetScale = 2f,
        )
        assertEquals(stageW / 2f, topLeftPan.x, 0.001f)
        assertEquals(stageH / 2f, topLeftPan.y, 0.001f)

        // Scrolled FIT_WIDTH (content center below viewport center) centers interior tap and clamps top flush
        val tallCenter = Offset(stageW / 2f, 900f)
        val tallTap = Offset(550f, 650f)
        val tallPan = computeDoubleTapZoomPan(
            tapInStage = tallTap,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = 2000f,
            contentCenterInStage = tallCenter,
            targetScale = 2f,
        )
        val tallMapped = tallCenter + (tallTap - tallCenter) * 2f + tallPan
        assertEquals(center.x, tallMapped.x, 0.001f)
        assertEquals(center.y, tallMapped.y, 0.001f)

        val tallTopPan = computeDoubleTapZoomPan(
            tapInStage = Offset(500f, 0f),
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = 2000f,
            contentCenterInStage = tallCenter,
            targetScale = 2f,
        )
        // Top edge of scaled tall content: tallCenter.y - (2000*2)/2 + pan.y == 0 => pan.y == 1100
        assertEquals(1100f, tallTopPan.y, 0.001f)

        // Narrow page that still fits horizontally after 2x zoom stays horizontally centered
        val narrowPan = computeDoubleTapZoomPan(
            tapInStage = Offset(400f, 600f),
            stageWidth = 1000f,
            stageHeight = 1200f,
            contentWidth = 400f,
            contentHeight = 1200f,
            contentCenterInStage = center,
            targetScale = 2f,
        )
        assertEquals(0f, narrowPan.x, 0.001f)

        // 90° rotation swaps width and height for clamping
        val rotPan = computeDoubleTapZoomPan(
            tapInStage = Offset(0f, 0f),
            stageWidth = 1000f,
            stageHeight = 1200f,
            contentWidth = 400f,
            contentHeight = 900f,
            contentCenterInStage = center,
            targetScale = 2f,
            rotationDegrees = 90,
        )
        // Effective width = 900 * 2 = 1800 -> maxX = 900 - 500 = 400
        // Effective height = 400 * 2 = 800 <= 1200 -> clampedY = 0
        assertEquals(400f, rotPan.x, 0.001f)
        assertEquals(0f, rotPan.y, 0.001f)
    }

    @Test
    fun clampManualPanOffsetAllowsFreePlacementAndKeepsVisibleMinimum() {
        val stageW = 1000f
        val stageH = 1200f
        val center = Offset(stageW / 2f, stageH / 2f)

        // Even at scale <= 1.0, user can freely position horizontally and vertically
        val freePan = clampManualPanOffset(
            pan = Offset(120f, -90f),
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = 600f,
            contentHeight = 800f,
            contentCenterInStage = center,
            scale = 0.8f,
        )
        assertEquals(120f, freePan.x, 0.001f)
        assertEquals(-90f, freePan.y, 0.001f)

        // Extreme pan stops so at least minVis remains inside stage
        val clampedHigh = clampManualPanOffset(
            pan = Offset(5000f, -5000f),
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = 800f,
            contentHeight = 1000f,
            contentCenterInStage = center,
            scale = 2.0f,
        )
        // effW*scale = 1600 -> half=800, minVisX=min(400,250)=250 => maxX = 1000-250-500+800 = 1050
        // effH*scale = 2000 -> half=1000, minVisY=min(500,300)=300 => minY = 300-600-1000 = -1300
        assertEquals(1050f, clampedHigh.x, 0.001f)
        assertEquals(-1300f, clampedHigh.y, 0.001f)

        // 90° rotation swaps width and height for clamping
        val rotClamped = clampManualPanOffset(
            pan = Offset(5000f, 5000f),
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = 400f,
            contentHeight = 1000f,
            contentCenterInStage = center,
            scale = 1.0f,
            rotationDegrees = 90,
        )
        // effW=1000, half=500, minVisX=250 => maxX = 1000-250-500+500 = 750
        // effH=400, half=200, minVisY=100 => maxY = 1200-100-600+200 = 700
        assertEquals(750f, rotClamped.x, 0.001f)
        assertEquals(700f, rotClamped.y, 0.001f)
    }

    @Test
    fun applyManualGestureDeltaZoomsAroundCentroidPansAndClampsScale() {
        val stageW = 1000f
        val stageH = 1200f
        val center = Offset(stageW / 2f, stageH / 2f)
        val centroid = Offset(720f, 420f)
        val initial = ComicManualViewTransform(scale = 1.2f, offsetXNorm = 0.05f, offsetYNorm = -0.04f)
        val oldPan = Offset(initial.offsetXNorm * stageW, initial.offsetYNorm * stageH)
        val localBefore = center + (centroid - center - oldPan) / initial.scale

        val zoomed = applyManualGestureDelta(
            current = initial,
            zoomChange = 1.5f,
            panDeltaPx = Offset.Zero,
            centroidInStage = centroid,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
        )
        val newPan = Offset(zoomed.offsetXNorm * stageW, zoomed.offsetYNorm * stageH)
        val localAfter = center + (centroid - center - newPan) / zoomed.scale
        assertEquals(1.8f, zoomed.scale, 0.001f)
        assertEquals(localBefore.x, localAfter.x, 0.01f)
        assertEquals(localBefore.y, localAfter.y, 0.01f)

        // Pan delta accuracy
        val panned = applyManualGestureDelta(
            current = ComicManualViewTransform(scale = 1.0f, offsetXNorm = 0f, offsetYNorm = 0f),
            zoomChange = 1f,
            panDeltaPx = Offset(100f, -60f),
            centroidInStage = center,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
        )
        assertEquals(0.1f, panned.offsetXNorm, 0.0001f)
        assertEquals(-0.05f, panned.offsetYNorm, 0.0001f)

        // Bounds clamping
        val tooSmall = applyManualGestureDelta(
            current = ComicManualViewTransform(scale = 0.6f),
            zoomChange = 0.1f,
            panDeltaPx = Offset.Zero,
            centroidInStage = center,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
        )
        assertEquals(COMIC_MANUAL_MIN_ZOOM, tooSmall.scale, 0.0001f)

        val tooLarge = applyManualGestureDelta(
            current = ComicManualViewTransform(scale = 4.0f),
            zoomChange = 3.0f,
            panDeltaPx = Offset.Zero,
            centroidInStage = center,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
        )
        assertEquals(COMIC_MANUAL_MAX_ZOOM, tooLarge.scale, 0.0001f)
    }

    @Test
    fun computeManualDoubleTapZoomPanCentersPointAndClampsEdges() {
        val stageW = 1000f
        val stageH = 1200f
        val center = Offset(stageW / 2f, stageH / 2f)
        val baseScale = 1.5f
        val basePan = Offset(-80f, 60f)
        val tap = Offset(620f, 520f)
        val targetTotal = 3.0f

        val extraPan = computeManualDoubleTapZoomPan(
            tapInStage = tap,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            baseScale = baseScale,
            basePan = basePan,
            targetTotalScale = targetTotal,
        )
        val localTapped = center + (tap - center - basePan) / baseScale
        val mappedAfter = center + (localTapped - center) * targetTotal + (basePan + extraPan)
        assertEquals(center.x, mappedAfter.x, 0.01f)
        assertEquals(center.y, mappedAfter.y, 0.01f)

        // Far outside top-left clamps flush to viewport origin
        val cornerExtra = computeManualDoubleTapZoomPan(
            tapInStage = Offset(-500f, -500f),
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            baseScale = baseScale,
            basePan = basePan,
            targetTotalScale = targetTotal,
        )
        val totalCorner = basePan + cornerExtra
        // halfScaledW = 1500 -> maxX = 1500 - 500 = 1000; halfScaledH = 1800 -> maxY = 1800 - 600 = 1200
        assertEquals(1000f, totalCorner.x, 0.01f)
        assertEquals(1200f, totalCorner.y, 0.01f)
    }

    @Test
    fun controllerManualWorkflowLocksPersistsAndHoldsAcrossPages() = runTest {
        val prefs = ComicReaderPreferences(InMemoryDeviceSettings())
        val controller = ComicReaderController(
            scope = this,
            preferences = prefs,
            comicKey = "comic-a",
        )
        controller.viewportWidthPx = 1000f
        controller.viewportHeightPx = 1200f
        controller.pageScrollY = 0f
        controller.pageMaxScrollY = 1800f
        controller.attachSession(FakeComicSession(pageCount = 5, manga = ComicMangaMode.NO))
        testScheduler.advanceUntilIdle()

        // First-time switch to MANUAL opens adjustment mode; cancelling reverts fit mode
        controller.setFit(ComicFitMode.MANUAL)
        assertEquals(ComicFitMode.MANUAL, controller.fitMode)
        assertTrue(controller.isManualAdjusting)
        controller.cancelManualAdjust()
        assertFalse(controller.isManualAdjusting)
        assertEquals(ComicFitMode.FIT_PAGE, controller.fitMode)

        // Switching from zoomed FIT_PAGE seeds draft from current zoom & pan
        controller.zoomScale = 1.8f
        controller.panOffset = Offset(120f, -60f)
        controller.setFit(ComicFitMode.MANUAL)
        assertTrue(controller.isManualAdjusting)
        assertEquals(1.8f, controller.manualAdjustDraft.scale, 0.001f)
        assertEquals(0.12f, controller.manualAdjustDraft.offsetXNorm, 0.001f)
        assertEquals(-0.05f, controller.manualAdjustDraft.offsetYNorm, 0.001f)

        // Confirm persists & locks; turning pages keeps transform intact and bypasses smart-scroll
        controller.nudgeManualDraft(dxNorm = 0.03f, dyNorm = 0.02f)
        controller.confirmManualAdjust()
        assertFalse(controller.isManualAdjusting)
        val saved = controller.manualTransform
        assertEquals(1.8f, saved.scale, 0.001f)
        assertEquals(0.15f, saved.offsetXNorm, 0.001f)
        assertEquals(-0.03f, saved.offsetYNorm, 0.001f)
        assertEquals(saved, prefs.loadManualTransform("comic-a"))
        assertEquals(ComicFitMode.MANUAL, prefs.loadFitMode("comic-a"))
        assertEquals(ComicFitMode.FIT_PAGE, prefs.loadFitMode("comic-b"))
        assertTrue(prefs.loadManualTransform("comic-b").isIdentity)

        assertTrue(controller.stepForward(useSmartScroll = true))
        assertEquals(1, controller.currentPageIndex)
        assertEquals(saved, controller.manualTransform)
        assertEquals(0f, controller.pageScrollY)

        assertTrue(controller.stepBackward(useSmartScroll = true))
        assertEquals(0, controller.currentPageIndex)
        assertEquals(saved, controller.manualTransform)
        assertEquals(0f, controller.pageScrollY)

        controller.goToPage(3)
        assertEquals(3, controller.currentPageIndex)
        assertEquals(saved, controller.manualTransform)

        // Re-adjusting and cancelling keeps locked transform
        controller.beginManualAdjust()
        assertTrue(controller.isManualAdjusting)
        controller.adjustManualDraftZoom(1.5f)
        assertTrue(controller.dismissOverlays())
        assertFalse(controller.isManualAdjusting)
        assertEquals(saved, controller.manualTransform)

        // Switching MANUAL -> FIT_PAGE -> MANUAL restores saved locked framing without re-entering adjust
        controller.setFit(ComicFitMode.FIT_PAGE)
        assertEquals(ComicFitMode.FIT_PAGE, controller.fitMode)
        assertFalse(controller.isManualAdjusting)
        controller.setFit(ComicFitMode.MANUAL)
        assertEquals(ComicFitMode.MANUAL, controller.fitMode)
        assertFalse(controller.isManualAdjusting)
        assertEquals(saved, controller.manualTransform)

        // Opening a different comic starts cleanly at FIT_PAGE + identity transform
        val otherController = ComicReaderController(
            scope = this,
            preferences = prefs,
            comicKey = "comic-b",
        )
        assertEquals(ComicFitMode.FIT_PAGE, otherController.fitMode)
        assertTrue(otherController.manualTransform.isIdentity)
        otherController.close()

        // Reopening comic-a restores its MANUAL mode and saved framing
        val reopenedA = ComicReaderController(
            scope = this,
            preferences = prefs,
            comicKey = "comic-a",
        )
        assertEquals(ComicFitMode.MANUAL, reopenedA.fitMode)
        assertEquals(saved, reopenedA.manualTransform)
        reopenedA.close()

        controller.close()
        testScheduler.advanceUntilIdle()
    }

    @Test
    fun applyEphemeralPinchDeltaZoomsAroundCentroidInManualAndStandardModes() {
        val stageW = 1000f
        val stageH = 1200f
        val center = Offset(stageW / 2f, stageH / 2f)
        val baseScale = 1.5f
        val basePan = Offset(-80f, 60f)
        val centroid = Offset(680f, 440f)

        // Manual mode: pinch anchors the point under the centroid and preserves base transform
        val localBefore = center + (centroid - center - basePan) / baseScale
        val (relScale, relPan) = applyEphemeralPinchDelta(
            currentZoomScale = 1f,
            currentPanOffset = Offset.Zero,
            zoomChange = 1.6f,
            panDeltaPx = Offset.Zero,
            centroidInStage = centroid,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            baseScale = baseScale,
            basePan = basePan,
            isManualBase = true,
        )
        val totalScaleAfter = baseScale * relScale
        val totalPanAfter = basePan + relPan
        val mappedAfter = center + (localBefore - center) * totalScaleAfter + totalPanAfter
        assertEquals(1.6f, relScale, 0.001f)
        assertEquals(centroid.x, mappedAfter.x, 0.05f)
        assertEquals(centroid.y, mappedAfter.y, 0.05f)

        // Small 120 Hz pinch increments must accumulate past 1.02f instead of getting stuck at 1.0f
        var accScale = 1f
        var accPan = Offset.Zero
        repeat(3) {
            val step = applyEphemeralPinchDelta(
                currentZoomScale = accScale,
                currentPanOffset = accPan,
                zoomChange = 1.01f,
                panDeltaPx = Offset.Zero,
                centroidInStage = centroid,
                stageWidth = stageW,
                stageHeight = stageH,
                contentWidth = stageW,
                contentHeight = stageH,
                contentCenterInStage = center,
                baseScale = baseScale,
                basePan = basePan,
                isManualBase = true,
            )
            accScale = step.first
            accPan = step.second
        }
        assertTrue(accScale > 1.02f, "Expected accumulated pinch scale > 1.02f, got $accScale")

        // Pinching out returns cleanly to 1.0x and Offset.Zero
        val (resetScale, resetPan) = applyEphemeralPinchDelta(
            currentZoomScale = 2.0f,
            currentPanOffset = Offset(-120f, 80f),
            zoomChange = 0.2f,
            panDeltaPx = Offset.Zero,
            centroidInStage = center,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            baseScale = baseScale,
            basePan = basePan,
            isManualBase = true,
        )
        assertEquals(1f, resetScale, 0.0001f)
        assertEquals(Offset.Zero, resetPan)

        // Zoomed-out manual base (0.6f) pinched to 1.4f (total 0.84f <= 1.01f) must not jump to Offset.Zero
        val lowBasePan = Offset(80f, 40f)
        val (lowRelScale, lowRelPan) = applyEphemeralPinchDelta(
            currentZoomScale = 1f,
            currentPanOffset = Offset.Zero,
            zoomChange = 1.4f,
            panDeltaPx = Offset.Zero,
            centroidInStage = center,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            baseScale = 0.6f,
            basePan = lowBasePan,
            isManualBase = true,
        )
        assertEquals(1.4f, lowRelScale, 0.001f)
        assertEquals(0.6f * 1.4f, (lowBasePan + lowRelPan).x / (80f / 0.6f), 0.01f)
        assertEquals(0.6f * 1.4f, (lowBasePan + lowRelPan).y / (40f / 0.6f), 0.01f)

        // Standard mode: anchors centroid and clamps to [1f, 5f]
        val stdCentroid = Offset(620f, 500f)
        val stdLocalBefore = center + (stdCentroid - center) / 1f
        val (stdScale, stdPan) = applyEphemeralPinchDelta(
            currentZoomScale = 1f,
            currentPanOffset = Offset.Zero,
            zoomChange = 2.0f,
            panDeltaPx = Offset.Zero,
            centroidInStage = stdCentroid,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            isManualBase = false,
        )
        val stdMapped = center + (stdLocalBefore - center) * stdScale + stdPan
        assertEquals(2.0f, stdScale, 0.001f)
        assertEquals(stdCentroid.x, stdMapped.x, 0.05f)
        assertEquals(stdCentroid.y, stdMapped.y, 0.05f)

        val (clampedStdScale, _) = applyEphemeralPinchDelta(
            currentZoomScale = 4.0f,
            currentPanOffset = Offset.Zero,
            zoomChange = 3.0f,
            panDeltaPx = Offset.Zero,
            centroidInStage = center,
            stageWidth = stageW,
            stageHeight = stageH,
            contentWidth = stageW,
            contentHeight = stageH,
            contentCenterInStage = center,
            isManualBase = false,
        )
        assertEquals(5f, clampedStdScale, 0.0001f)
    }

    @Test
    fun ephemeralZoomInManualModeResetsOnPageTurnWithoutAlteringManualTransform() = runTest {
        val prefs = ComicReaderPreferences(InMemoryDeviceSettings())
        val controller = ComicReaderController(
            scope = this,
            preferences = prefs,
            comicKey = "comic-manual-ephemeral",
        )
        controller.viewportWidthPx = 1000f
        controller.viewportHeightPx = 1200f
        controller.attachSession(FakeComicSession(pageCount = 5, manga = ComicMangaMode.NO))
        testScheduler.advanceUntilIdle()

        val locked = ComicManualViewTransform(scale = 1.6f, offsetXNorm = 0.12f, offsetYNorm = -0.08f)
        controller.setFit(ComicFitMode.MANUAL)
        controller.updateManualAdjustDraft(locked)
        controller.confirmManualAdjust()
        assertFalse(controller.isManualAdjusting)
        assertEquals(locked, controller.manualTransform)

        // Apply ephemeral zoom on the current page, then turn via stepForward()
        controller.zoomScale = 2.2f
        controller.panOffset = Offset(-90f, 45f)
        assertTrue(controller.stepForward())
        assertEquals(1, controller.currentPageIndex)
        assertEquals(1f, controller.zoomScale, 0.0001f)
        assertEquals(Offset.Zero, controller.panOffset)
        assertEquals(ComicFitMode.MANUAL, controller.fitMode)
        assertEquals(locked, controller.manualTransform)

        // Apply ephemeral zoom again, then jump via goToPage()
        controller.zoomScale = 2.2f
        controller.panOffset = Offset(-90f, 45f)
        controller.goToPage(3)
        assertEquals(3, controller.currentPageIndex)
        assertEquals(1f, controller.zoomScale, 0.0001f)
        assertEquals(Offset.Zero, controller.panOffset)
        assertEquals(ComicFitMode.MANUAL, controller.fitMode)
        assertEquals(locked, controller.manualTransform)

        controller.close()
        testScheduler.advanceUntilIdle()
    }

    @Test
    fun spreadsAreCachedAcrossReadsAndInvalidateOnLayoutOrDimensionChange() = runTest {
        val controller = ComicReaderController(
            scope = this,
            preferences = ComicReaderPreferences(InMemoryDeviceSettings()),
        )
        controller.attachSession(FakeComicSession(pageCount = 6, manga = ComicMangaMode.NO))
        testScheduler.advanceUntilIdle()

        val singleFirst = controller.spreads
        val singleSecond = controller.spreads
        assertTrue(singleFirst === singleSecond, "Repeated reads must return cached spreads list")
        assertEquals(6, singleFirst.size)

        // Switching layout mode invalidates spreads cache
        controller.setLayout(ComicLayoutMode.DOUBLE_SMART)
        val doubleFirst = controller.spreads
        val doubleSecond = controller.spreads
        assertTrue(doubleFirst === doubleSecond)
        // cover [0], [1,2], [3,4], [5] -> 4 spreads
        assertEquals(4, doubleFirst.size)

        // Changing coverPageAlone invalidates spreads cache
        controller.setCoverAlone(false)
        val noSoloFirst = controller.spreads
        assertEquals(3, noSoloFirst.size) // [0,1], [2,3], [4,5]

        // Marking a page as landscape invalidates spreads cache and isolates it
        controller.pageDimensions[2] = 2400 to 1600
        val withLandscape = controller.spreads
        assertTrue(withLandscape !== noSoloFirst)
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3, 4), listOf(5)), withLandscape.map { it.pageIndices })

        controller.close()
        testScheduler.advanceUntilIdle()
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

    @Test
    fun pageCacheAvoidsRedundantProbeCallsAfterRenderAndWhenSingleMode() = runBlocking {
        val sampleImg = requireNotNull(
            decodeComicImageBitmap(
                java.io.ByteArrayOutputStream().also { out ->
                    val bi = java.awt.image.BufferedImage(64, 96, java.awt.image.BufferedImage.TYPE_INT_RGB)
                    javax.imageio.ImageIO.write(bi, "png", out)
                }.toByteArray(),
            ),
        )
        var probeCalls = 0
        val session = object : ComicBookSession {
            override val format: ComicFormat = ComicFormat.CBZ
            override val pageCount: Int = 10
            override val pages: List<ComicPageEntry> = List(10) { idx ->
                ComicPageEntry(idx, "p${idx + 1}.png", ComicPageType.STORY, false, null, null)
            }
            override val metadata = ComicBookMetadata(title = "Probe Test", manga = ComicMangaMode.NO)
            override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
            override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? = sampleImg
            override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? {
                probeCalls++
                return 64 to 96
            }
            override fun close() = Unit
        }
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val cache = ComicPageCache(session, testScope)
            assertNotNull(cache.getFullPage(2))
            assertEquals(0, probeCalls, "getFullPage must reuse decoded/declared dimensions without probing")

            cache.prefetchAround(2, probeAheadDimensions = false)
            kotlinx.coroutines.delay(150L)
            assertEquals(0, probeCalls, "prefetchAround with probeAheadDimensions=false must not probe upcoming pages")

            cache.prefetchAround(2, probeAheadDimensions = true)
            kotlinx.coroutines.delay(150L)
            assertTrue(probeCalls > 0, "prefetchAround with probeAheadDimensions=true should probe undeclared pages for DOUBLE_SMART")
            cache.clear()
        } finally {
            testScope.cancel()
        }
    }

    @Test
    fun canNavigateBoundsMatchSpreadPositionAndReadingDirection() = runTest {
        val prefs = ComicReaderPreferences(InMemoryDeviceSettings())
        val controller = ComicReaderController(
            scope = this,
            preferences = prefs,
        )

        // 1-page comic: cannot navigate in either direction in LTR or RTL
        controller.attachSession(FakeComicSession(pageCount = 1, manga = ComicMangaMode.NO))
        testScheduler.advanceUntilIdle()
        controller.setLayout(ComicLayoutMode.SINGLE)
        assertFalse(controller.canStepBackward)
        assertFalse(controller.canStepForward)
        assertFalse(controller.canNavigateVisualLeft)
        assertFalse(controller.canNavigateVisualRight)
        controller.toggleReadingDirection()
        assertFalse(controller.canNavigateVisualLeft)
        assertFalse(controller.canNavigateVisualRight)

        // Multi-page comic (5 pages): SINGLE mode LTR
        controller.attachSession(FakeComicSession(pageCount = 5, manga = ComicMangaMode.NO))
        testScheduler.advanceUntilIdle()
        controller.setLayout(ComicLayoutMode.SINGLE)
        if (controller.readingDirection != ComicReadingDirection.LTR) controller.toggleReadingDirection()
        controller.goToPage(0)
        assertFalse(controller.canStepBackward)
        assertTrue(controller.canStepForward)
        assertFalse(controller.canNavigateVisualLeft)
        assertTrue(controller.canNavigateVisualRight)

        controller.goToPage(2)
        assertTrue(controller.canStepBackward)
        assertTrue(controller.canStepForward)
        assertTrue(controller.canNavigateVisualLeft)
        assertTrue(controller.canNavigateVisualRight)

        controller.goToPage(4)
        assertTrue(controller.canStepBackward)
        assertFalse(controller.canStepForward)
        assertTrue(controller.canNavigateVisualLeft)
        assertFalse(controller.canNavigateVisualRight)

        // SINGLE mode RTL reverses visual left/right bounds
        controller.toggleReadingDirection()
        controller.goToPage(0)
        assertFalse(controller.canStepBackward)
        assertTrue(controller.canStepForward)
        assertTrue(controller.canNavigateVisualLeft)
        assertFalse(controller.canNavigateVisualRight)

        controller.goToPage(2)
        assertTrue(controller.canNavigateVisualLeft)
        assertTrue(controller.canNavigateVisualRight)

        controller.goToPage(4)
        assertTrue(controller.canStepBackward)
        assertFalse(controller.canStepForward)
        assertFalse(controller.canNavigateVisualLeft)
        assertTrue(controller.canNavigateVisualRight)

        // DOUBLE_SMART mode: spreads [0], [1,2], [3,4]
        controller.toggleReadingDirection()
        controller.setLayout(ComicLayoutMode.DOUBLE_SMART)
        controller.goToPage(0)
        assertFalse(controller.canNavigateVisualLeft)
        assertTrue(controller.canNavigateVisualRight)

        controller.goToPage(1)
        assertTrue(controller.canNavigateVisualLeft)
        assertTrue(controller.canNavigateVisualRight)

        controller.goToPage(3)
        assertTrue(controller.canNavigateVisualLeft)
        assertFalse(controller.canNavigateVisualRight)

        controller.close()
        testScheduler.advanceUntilIdle()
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
