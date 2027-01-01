package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.ComicPageEntry
import com.melanoxy.noteelus.core.platform.ComicPageType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComicSpreadLayoutTest {

    private fun portraitPages(count: Int): List<ComicPageEntry> = List(count) { idx ->
        ComicPageEntry(
            index = idx,
            entryName = "p${idx + 1}.jpg",
            pageType = if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY,
            imageWidth = 1000,
            imageHeight = 1450,
        )
    }

    @Test
    fun singlePageLayoutProducesOneSpreadPerPage() {
        val spreads = computeComicSpreads(portraitPages(5), ComicLayoutMode.SINGLE)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2), listOf(3), listOf(4)), spreads.map { it.pageIndices })
    }

    @Test
    fun doubleSmartKeepsCoverAloneAndPairsFollowingPages() {
        val spreads = computeComicSpreads(portraitPages(6), ComicLayoutMode.DOUBLE_SMART, coverPageAlone = true, spreadOffset = 0)
        assertEquals(
            listOf(listOf(0), listOf(1, 2), listOf(3, 4), listOf(5)),
            spreads.map { it.pageIndices },
        )
        // Manga RTL reverses visual order of facing pages
        assertEquals(listOf(1, 2), spreads[1].displayOrder(ComicReadingDirection.LTR))
        assertEquals(listOf(2, 1), spreads[1].displayOrder(ComicReadingDirection.RTL))
    }

    @Test
    fun doubleSmartIsolatesLandscapeDoubleSpreadWithoutBreakingPairing() {
        val pages = portraitPages(7).toMutableList()
        // Page 3 is a landscape double-page spread (2400x1600)
        pages[3] = pages[3].copy(imageWidth = 2400, imageHeight = 1600)
        val spreads = computeComicSpreads(pages, ComicLayoutMode.DOUBLE_SMART, coverPageAlone = true)
        assertEquals(
            listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4, 5), listOf(6)),
            spreads.map { it.pageIndices },
        )
        assertEquals(2, findSpreadIndexForPage(spreads, 3))
        assertEquals(3, findSpreadIndexForPage(spreads, 5))
    }

    @Test
    fun doubleSmartOffsetShiftFlipsCoverPairing() {
        val spreads = computeComicSpreads(portraitPages(5), ComicLayoutMode.DOUBLE_SMART, coverPageAlone = true, spreadOffset = 1)
        assertEquals(
            listOf(listOf(0, 1), listOf(2, 3), listOf(4)),
            spreads.map { it.pageIndices },
        )
    }

    @Test
    fun preferencesPersistLocalScreenSettingsAndHashedExternalProgress() {
        val settings = InMemoryDeviceSettings()
        val prefs = ComicReaderPreferences(settings)
        assertEquals(ComicLayoutMode.SINGLE, prefs.loadLayoutMode())
        assertEquals(ComicFitMode.FIT_PAGE, prefs.loadFitMode("comic-a"))
        assertTrue(prefs.loadCoverAlone())

        prefs.saveLayoutMode(ComicLayoutMode.DOUBLE_SMART)
        prefs.saveFitMode("comic-a", ComicFitMode.FIT_WIDTH)
        prefs.saveBackdrop(ComicBackdropPreset.PURE_BLACK)
        prefs.saveCoverAlone(false)
        prefs.saveLoupeConfig(ComicLoupeConfig(zoom = 3.0f, widthDp = 280, heightDp = 190))
        prefs.saveLocalExternalPage("/secret/comic.cbz", 17)
        prefs.saveLocalExternalBookmarks("/secret/comic.cbz", listOf(5, 17, 5))

        assertEquals(ComicLayoutMode.DOUBLE_SMART, prefs.loadLayoutMode())
        assertEquals(ComicFitMode.FIT_WIDTH, prefs.loadFitMode("comic-a"))
        assertEquals(ComicFitMode.FIT_PAGE, prefs.loadFitMode("comic-b"))
        assertEquals(ComicBackdropPreset.PURE_BLACK, prefs.loadBackdrop())
        assertFalse(prefs.loadCoverAlone())
        assertEquals(3.0f, prefs.loadLoupeConfig().zoom)
        assertEquals(17, prefs.loadLocalExternalPage("/secret/comic.cbz"))
        assertEquals(listOf(5, 17), prefs.loadLocalExternalBookmarks("/secret/comic.cbz"))

        // Manual fit mode and transform persist per comic and clamp out-of-bounds values
        assertTrue(prefs.loadManualTransform("comic-a").isIdentity)
        prefs.saveFitMode("comic-a", ComicFitMode.MANUAL)
        prefs.saveManualTransform("comic-a", ComicManualViewTransform(scale = 1.65f, offsetXNorm = -0.18f, offsetYNorm = 0.24f))
        assertEquals(ComicFitMode.MANUAL, prefs.loadFitMode("comic-a"))
        assertEquals(ComicFitMode.FIT_PAGE, prefs.loadFitMode("comic-b"))
        assertTrue(prefs.loadManualTransform("comic-b").isIdentity)
        val loadedManual = prefs.loadManualTransform("comic-a")
        assertFalse(loadedManual.isIdentity)
        assertEquals(1.65f, loadedManual.scale, 0.0001f)
        assertEquals(-0.18f, loadedManual.offsetXNorm, 0.0001f)
        assertEquals(0.24f, loadedManual.offsetYNorm, 0.0001f)

        prefs.saveManualTransform("comic-a", ComicManualViewTransform(scale = 99f, offsetXNorm = -12f, offsetYNorm = Float.NaN))
        val clampedHigh = prefs.loadManualTransform("comic-a")
        assertEquals(COMIC_MANUAL_MAX_ZOOM, clampedHigh.scale, 0.0001f)
        assertEquals(-4f, clampedHigh.offsetXNorm, 0.0001f)
        assertEquals(0f, clampedHigh.offsetYNorm, 0.0001f)

        prefs.saveManualTransform("comic-a", ComicManualViewTransform(scale = 0.05f, offsetXNorm = 8f, offsetYNorm = Float.POSITIVE_INFINITY))
        val clampedLow = prefs.loadManualTransform("comic-a")
        assertEquals(COMIC_MANUAL_MIN_ZOOM, clampedLow.scale, 0.0001f)
        assertEquals(4f, clampedLow.offsetXNorm, 0.0001f)
        assertEquals(0f, clampedLow.offsetYNorm, 0.0001f)

        // Resetting a comic back to FIT_PAGE + identity removes its stored entry cleanly
        prefs.saveFitMode("comic-a", ComicFitMode.FIT_PAGE)
        prefs.saveManualTransform("comic-a", ComicManualViewTransform())
        assertEquals(ComicFitMode.FIT_PAGE, prefs.loadFitMode("comic-a"))
        assertTrue(prefs.loadManualTransform("comic-a").isIdentity)
        assertEquals("", settings.string("comic.reader.per_comic_view_modes"))
    }
}
