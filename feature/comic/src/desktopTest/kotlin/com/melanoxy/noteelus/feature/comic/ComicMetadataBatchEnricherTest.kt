package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.ComicFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicMetadataBatchEnricherTest {

    private fun comic(
        storedName: String,
        fileName: String,
        series: String? = null,
        summary: String? = null,
        writer: String? = null,
        penciller: String? = null,
        publisher: String? = null,
        year: Int? = null,
        isFavorite: Boolean = false,
        lastReadAt: Long = 0L,
    ) = ComicLibraryItem(
        storedName = storedName,
        path = "/bd/$fileName",
        fileName = fileName,
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 10_000L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "BD",
        noteTitleForGrouping = series,
        noteId = null,
        coverPosterPath = null,
        progress = ComicCardProgress(
            isFavorite = isFavorite,
            seriesOverride = series,
            summaryOverride = summary,
            writerOverride = writer,
            pencillerOverride = penciller,
            publisherOverride = publisher,
            yearOverride = year,
        ),
        lastReadAt = lastReadAt,
        updatedAtMillis = 0L,
    )

    @Test
    fun selectsOneTargetPerIncompleteSeriesAndPrioritizesFavoritesAndRecent() {
        val items = listOf(
            comic("complete-1", "Complete T01.cbz", series = "Complete", summary = "Already filled", writer = "Author A"),
            comic("alpha-1", "Alpha T01.cbz", series = "Alpha"),
            comic("alpha-2", "Alpha T02.cbz", series = "Alpha"),
            comic("recent-1", "Recent T01.cbz", series = "Recent", writer = "Author B", lastReadAt = 500L),
            comic("fav-1", "Fav T01.cbz", series = "Fav", isFavorite = true),
        )

        val targets = selectSeriesNeedingMetadata(items, "Standalone")
        assertEquals(listOf("Fav", "Recent", "Alpha"), targets.map { it.seriesName })

        val resumed = selectSeriesNeedingMetadata(
            items,
            "Standalone",
            alreadyCheckedKeys = setOf(comicMetadataCheckedKey("Fav"), comicMetadataCheckedKey("Alpha")),
        )
        assertEquals(listOf("Recent"), resumed.map { it.seriesName })
    }

    @Test
    fun picksExactRichCandidateAndRejectsUnrelatedBooks() {
        val candidates = listOf(
            ComicMetadataCandidate(
                provider = ComicLookupProvider.OPEN_LIBRARY,
                title = "Unrelated Cookbook",
                summary = "A very long cookbook summary.",
                writer = "Someone Else",
            ),
            ComicMetadataCandidate(
                provider = ComicLookupProvider.BNF,
                title = "Angel Wings",
                series = "Angel Wings",
                writer = "Yann",
                penciller = "Romain Hugault",
                publisher = "Paquet",
            ),
            ComicMetadataCandidate(
                provider = ComicLookupProvider.WIKIPEDIA_FR,
                title = "Angel Wings",
                series = "Angel Wings",
                writer = "Yann",
                summary = "Une série d'aviation pendant la Seconde Guerre mondiale.",
                publisher = "Paquet",
                year = 2014,
            ),
        )

        val best = pickBestAutoMetadataCandidate("Angel Wings", candidates)
        assertNotNull(best)
        assertEquals(ComicLookupProvider.WIKIPEDIA_FR, best.provider)

        val rejected = pickBestAutoMetadataCandidate("Djinn", candidates)
        assertNull(rejected)
    }

    @Test
    fun mergePreservesExistingUserOverridesAndFillsOnlyMissingFields() {
        val item = comic(
            storedName = "aw-1",
            fileName = "Angel Wings T01.cbz",
            series = "Angel Wings",
            writer = "Custom Writer",
            year = 2015,
            isFavorite = true,
        )
        val cand = ComicMetadataCandidate(
            provider = ComicLookupProvider.WIKIPEDIA_FR,
            title = "Burma Banshees",
            series = "Different Series",
            writer = "Other Writer",
            penciller = "Romain Hugault",
            publisher = "Paquet",
            year = 2014,
            genre = "Aviation",
            summary = "Résumé trouvé en ligne.",
        )

        val merged = mergeEnrichedMetadata(item, cand)
        assertEquals("Angel Wings", merged.series)
        assertEquals("Custom Writer", merged.writer)
        assertEquals(2015, merged.year)
        assertTrue(merged.isFavorite)
        assertEquals("Romain Hugault", merged.penciller)
        assertEquals("Paquet", merged.publisher)
        assertEquals("Aviation", merged.genre)
        assertEquals("Résumé trouvé en ligne.", merged.summary)
    }
}
