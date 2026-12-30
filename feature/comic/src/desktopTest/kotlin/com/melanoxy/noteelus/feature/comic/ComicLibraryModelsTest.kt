package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.ComicFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComicLibraryModelsTest {

    @Test
    fun infersSeriesAndIssueFromCommonFrenchAndEnglishNames() {
        assertEquals("Elfes" to "1", inferComicSeriesAndIssue("Elfes - T01 - Le Crystal des Elfes bleus.cbz"))
        assertEquals("Blacksad" to "2", inferComicSeriesAndIssue("Blacksad_T.02_Arctic_Nation.cbr"))
        assertEquals("Akira" to "3", inferComicSeriesAndIssue("Akira Vol. 3.cbz"))
        assertEquals("One Piece" to "12", inferComicSeriesAndIssue("One Piece #012.cb7"))
        assertEquals("Pepper & Carrot" to "1", inferComicSeriesAndIssue("Pepper & Carrot · Tome 1 — Potion d'envol.cbz"))
        assertEquals(null to null, inferComicSeriesAndIssue("Le Chateau des etoiles.cbt"))

        assertEquals(
            "Contes d'Hereva · Coup de génie",
            cleanComicDisplayTitle("Contes d'Hereva · Coup de génie (CBZ)"),
        )
        assertEquals(
            "Pepper & Carrot · Tome 4",
            cleanComicDisplayTitle("Pepper & Carrot · Tome 4 (CBT TAR) · "),
        )
    }

    @Test
    fun sortsSeriesGroupsAndComputesMergedMetadataAndNextToRead() {
        val e1 = comic("e1.cbz", "Elfes - T01 - Bleus.cbz", currentPage = 56, pageCount = 56, isRead = true, lastReadAt = 100L).copy(
            progress = ComicCardProgress(
                currentPage = 56,
                pageCount = 56,
                isRead = true,
                writerOverride = "Jean-Luc Istin",
                publisherOverride = "Soleil",
                yearOverride = 2013,
                summaryOverride = "Le peuple des Elfes bleus est menacé.",
            ),
        )
        val e2 = comic("e2.cbz", "Elfes - T02 - Sylvains.cbz", currentPage = 12, pageCount = 54, isRead = false, lastReadAt = 400L)
        val b1 = comic("b1.cbr", "Blacksad T01.cbr", currentPage = 48, pageCount = 48, isRead = true, lastReadAt = 200L)
        val groups = groupComicsIntoSeries(listOf(e1, e2, b1), standaloneLabel = "Albums seuls")

        assertEquals(listOf("Elfes", "Blacksad"), sortComicSeriesGroups(groups, ComicLibrarySort.RECENT).map { it.seriesName })
        assertEquals(listOf("Blacksad", "Elfes"), sortComicSeriesGroups(groups, ComicLibrarySort.TITLE_AZ).map { it.seriesName })
        assertEquals(listOf("Blacksad", "Elfes"), sortComicSeriesGroups(groups, ComicLibrarySort.PROGRESS).map { it.seriesName })

        val elfes = groups.first { it.seriesName == "Elfes" }
        assertEquals("e2.cbz", elfes.nextToReadItem.storedName)
        assertEquals("Jean-Luc Istin", elfes.mergedMetadata?.writer)
        assertEquals("Soleil", elfes.mergedMetadata?.publisher)
        assertEquals(2013, elfes.mergedMetadata?.year)
        assertEquals("Le peuple des Elfes bleus est menacé.", elfes.mergedMetadata?.summary)
    }

    @Test
    fun groupsComicsIntoSortedSeriesAndTracksContinueReading() {
        val items = listOf(
            comic("e2.cbz", "Elfes - T02 - Sylvains.cbz", currentPage = 0, pageCount = 54, isRead = false, lastReadAt = 0L),
            comic("e1.cbz", "Elfes - T01 - Bleus.cbz", currentPage = 21, pageCount = 56, isRead = false, lastReadAt = 200L),
            comic("b1.cbr", "Blacksad T01.cbr", currentPage = 47, pageCount = 48, isRead = true, lastReadAt = 100L),
            comic("os.cbt", "One Shot.cbt", currentPage = 10, pageCount = 60, isRead = false, lastReadAt = 500L),
        )

        val groups = groupComicsIntoSeries(items, standaloneLabel = "Albums seuls")
        assertEquals(listOf("Blacksad", "Elfes", "Albums seuls"), groups.map { it.seriesName })
        assertEquals(listOf("e1.cbz", "e2.cbz"), groups[1].items.map { it.storedName })

        val cont = continueReadingComics(items)
        assertEquals(listOf("os.cbt", "e1.cbz"), cont.map { it.storedName })

        assertEquals(1, filterComicLibrary(items, ComicLibraryFilter.READ, "").size)
        assertEquals(2, filterComicLibrary(items, ComicLibraryFilter.READING, "").size)
        assertEquals(1, filterComicLibrary(items, ComicLibraryFilter.UNREAD, "").size)
        assertEquals(2, filterComicLibrary(items, ComicLibraryFilter.ALL, "elfes").size)

        val playlist = orderedPlaylistForComic(items[0], items)
        assertEquals(listOf("e1.cbz", "e2.cbz"), playlist.map { it.storedName })
    }

    @Test
    fun floatingIslandStateHandlesScrollHysteresisAndModeTransitions() {
        val state = ComicLibraryFloatingIslandState()
        assertEquals(ComicIslandMode.Compact, state.mode)
        assertFalse(state.isHiddenByScroll)

        // Small downward scroll stays visible (below 28px threshold)
        state.onScrollDelta(deltaY = -20f, isAtTop = false, isAtBottom = false)
        assertFalse(state.isHiddenByScroll)

        // Additional downward scroll crosses hide threshold
        state.onScrollDelta(deltaY = -12f, isAtTop = false, isAtBottom = false)
        assertTrue(state.isHiddenByScroll)

        // Small upward scroll stays hidden (below 14px threshold)
        state.onScrollDelta(deltaY = 10f, isAtTop = false, isAtBottom = false)
        assertTrue(state.isHiddenByScroll)

        // Additional upward scroll crosses show threshold
        state.onScrollDelta(deltaY = 8f, isAtTop = false, isAtBottom = false)
        assertFalse(state.isHiddenByScroll)

        // Hide again, then hitting top or bottom immediately reveals
        state.onScrollDelta(deltaY = -40f, isAtTop = false, isAtBottom = false)
        assertTrue(state.isHiddenByScroll)
        state.onScrollDelta(deltaY = -10f, isAtTop = true, isAtBottom = false)
        assertFalse(state.isHiddenByScroll)

        state.onScrollDelta(deltaY = -40f, isAtTop = false, isAtBottom = false)
        assertTrue(state.isHiddenByScroll)
        state.onScrollDelta(deltaY = -10f, isAtTop = false, isAtBottom = true)
        assertFalse(state.isHiddenByScroll)

        // keepVisible prevents hiding (e.g. active search query)
        state.onScrollDelta(deltaY = -50f, isAtTop = false, isAtBottom = false, keepVisible = true)
        assertFalse(state.isHiddenByScroll)

        // openSearch / openActions reveal and block hiding; collapse returns to Compact
        state.onScrollDelta(deltaY = -40f, isAtTop = false, isAtBottom = false)
        assertTrue(state.isHiddenByScroll)
        state.openSearch()
        assertEquals(ComicIslandMode.Search, state.mode)
        assertFalse(state.isHiddenByScroll)
        state.onScrollDelta(deltaY = -50f, isAtTop = false, isAtBottom = false)
        assertFalse(state.isHiddenByScroll)

        state.openActions()
        assertEquals(ComicIslandMode.Actions, state.mode)
        assertFalse(state.isHiddenByScroll)
        state.onScrollDelta(deltaY = -50f, isAtTop = false, isAtBottom = false)
        assertFalse(state.isHiddenByScroll)

        state.collapse()
        assertEquals(ComicIslandMode.Compact, state.mode)
    }

    @Test
    fun groupsSeriesCaseInsensitivelySeparatesStandaloneKeyAndCountsInOnePass() {
        val a = comic("fp_dup", "Elfes - T01.cbz", currentPage = 10, pageCount = 50, isRead = false, lastReadAt = 100L).copy(
            isExternal = true,
            externalSourceId = "src_1",
            externalRelativePath = "Elfes/T01.cbz",
            progress = ComicCardProgress(currentPage = 10, pageCount = 50, isFavorite = true),
        )
        val b = comic("fp_dup", "elfes - T02.cbz", currentPage = 50, pageCount = 50, isRead = true, lastReadAt = 200L).copy(
            isExternal = true,
            externalSourceId = "src_1",
            externalRelativePath = "elfes/T02.cbz",
        )
        val c = comic("solo.cbz", "Solo.cbz", currentPage = 0, pageCount = 40, isRead = false, lastReadAt = 0L)
        val namedStandalone = comic("ns.cbz", "Sans serie.cbz", currentPage = 0, pageCount = 30, isRead = false, lastReadAt = 0L).copy(
            noteTitleForGrouping = "Sans série",
        )

        // Duplicate fp_ files produce distinct UI uniqueKeys
        assertTrue(a.uniqueKey != b.uniqueKey)

        // Case-insensitive series grouping merges "Elfes" and "elfes"
        val groups = groupComicsIntoSeries(listOf(a, b, c, namedStandalone), standaloneLabel = "Sans série")
        val elfes = groups.first { it.seriesName.equals("Elfes", ignoreCase = true) }
        assertEquals("Elfes", elfes.seriesName)
        assertEquals(2, elfes.items.size)

        // Named series colliding with standalone label gets distinct ComicSeriesGroup.uniqueKey
        val namedGroup = groups.first { !it.isStandaloneBucket && it.seriesName == "Sans série" }
        val standaloneGroup = groups.first { it.isStandaloneBucket }
        assertTrue(namedGroup.uniqueKey != standaloneGroup.uniqueKey)

        // Single-pass counts match
        val counts = computeComicLibraryCounts(listOf(a, b, c, namedStandalone))
        assertEquals(ComicLibraryCounts(all = 4, favorites = 1, reading = 1, unread = 2, read = 1), counts)
    }

    private fun comic(
        storedName: String,
        fileName: String,
        currentPage: Int,
        pageCount: Int,
        isRead: Boolean,
        lastReadAt: Long,
    ) = ComicLibraryItem(
        storedName = storedName,
        path = "/tmp/$storedName",
        fileName = fileName,
        displayCaption = null,
        format = ComicFormat.fromFileName(fileName) ?: ComicFormat.CBZ,
        sizeBytes = 1024L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "Dans Médias",
        noteTitleForGrouping = null,
        coverPosterPath = null,
        progress = ComicCardProgress(currentPage = currentPage, pageCount = pageCount, isRead = isRead),
        lastReadAt = lastReadAt,
    )
}
