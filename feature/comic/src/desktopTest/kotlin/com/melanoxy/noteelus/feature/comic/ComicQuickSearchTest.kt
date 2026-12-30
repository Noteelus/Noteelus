package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicQuickSearchTest {

    private val onlineSource = ComicExternalSource(
        id = "src-1",
        displayName = "BD",
        path = "/Volumes/BD/BD",
        isAccessible = true,
    )
    private val offlineSource = ComicExternalSource(
        id = "src-2",
        displayName = "Archive",
        path = "/Volumes/Archive",
        isAccessible = false,
    )

    private fun entry(
        key: String,
        fileName: String,
        sourceId: String = "src-1",
        relativePath: String = fileName,
        parentFolderName: String? = null,
        pageCount: Int = 54,
        meta: ComicExternalMetadataDto? = null,
    ) = ComicExternalIndexEntry(
        key = key,
        sourceId = sourceId,
        relativePath = relativePath,
        uriOrPath = "/Volumes/BD/BD/$relativePath",
        fileName = fileName,
        formatName = "CBZ",
        pageCount = pageCount,
        metadata = meta,
        parentFolderName = parentFolderName,
    )

    @Test
    fun matchesAccentInsensitivelyAcrossTitleAuthorAndFolder() {
        val entries = listOf(
            entry(
                key = "djinn-6",
                fileName = "Djinn T06 Reedition 2021.cbz",
                relativePath = "Djinn/Djinn T06 Reedition 2021.cbz",
                parentFolderName = "Djinn",
                meta = ComicExternalMetadataDto(series = "Djinn", writer = "Jean Dufaux", penciller = "Ana Mirallès"),
            ),
            entry(
                key = "mages-3",
                fileName = "Mages T03 Altherat.cbz",
                relativePath = "Terres d'Arran/Mages/Mages T03 Altherat.cbz",
                parentFolderName = "Mages",
                meta = ComicExternalMetadataDto(series = "Mages", writer = "Jean-Luc Istin"),
            ),
            entry(
                key = "ballistic",
                fileName = "Ballistic.cbr",
                relativePath = "Comics/Ballistic.cbr",
                parentFolderName = "Comics",
            ),
        )
        val states = mapOf(
            "djinn-6" to ComicReadingStateEntity(
                storedName = "djinn-6",
                currentPage = 46,
                pageCount = 54,
                isRead = false,
            ),
        )
        val sources = mapOf("src-1" to onlineSource)

        val djinn = rankExternalComicsForQuickSearch(entries, sources, emptyMap(), states, "djinn t06")
        assertEquals(1, djinn.size)
        assertEquals("p. 47/54", djinn.first().pageBadge)
        assertFalse(djinn.first().isRead)
        assertFalse(djinn.first().isOffline)

        val author = rankExternalComicsForQuickSearch(entries, sources, emptyMap(), states, "miralles")
        assertEquals(1, author.size)
        assertEquals(entries.first().uniqueKey, author.first().uniqueKey)

        val folder = rankExternalComicsForQuickSearch(entries, sources, emptyMap(), states, "terres arran")
        assertEquals(1, folder.size)
        assertEquals(entries[1].uniqueKey, folder.first().uniqueKey)
        assertNull(folder.first().pageBadge)
    }

    @Test
    fun prioritizesTitlePrefixAndMarksReadAndOfflineState() {
        val entries = listOf(
            entry(
                key = "path-only",
                fileName = "Alpha.cbz",
                relativePath = "Djinn Specials/Alpha.cbz",
                parentFolderName = "Djinn Specials",
            ),
            entry(
                key = "title-prefix-offline",
                fileName = "Djinn T01.cbz",
                sourceId = "src-2",
                relativePath = "Djinn/Djinn T01.cbz",
                parentFolderName = "Djinn",
            ),
            entry(
                key = "title-prefix-online-read",
                fileName = "Djinn T02.cbz",
                relativePath = "Djinn/Djinn T02.cbz",
                parentFolderName = "Djinn",
            ),
        )
        val states = mapOf(
            "title-prefix-online-read" to ComicReadingStateEntity(
                storedName = "title-prefix-online-read",
                currentPage = 53,
                pageCount = 54,
                isRead = true,
            ),
        )
        val sources = mapOf("src-1" to onlineSource, "src-2" to offlineSource)

        val results = rankExternalComicsForQuickSearch(entries, sources, mapOf("title-prefix-online-read" to "/tmp/c.jpg"), states, "djinn")
        assertEquals(3, results.size)
        assertEquals(entries[2].uniqueKey, results[0].uniqueKey)
        assertTrue(results[0].isRead)
        assertEquals("/tmp/c.jpg", results[0].coverPath)
        assertFalse(results[0].isOffline)
        assertEquals(entries[1].uniqueKey, results[1].uniqueKey)
        assertTrue(results[1].isOffline)
        assertEquals(entries[0].uniqueKey, results[2].uniqueKey)
    }
}
