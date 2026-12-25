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
        assertEquals(null to null, inferComicSeriesAndIssue("Le Chateau des etoiles.cbt"))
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
