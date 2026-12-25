package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.ComicFormat
import kotlin.test.Test
import kotlin.test.assertEquals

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
