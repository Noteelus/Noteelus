package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticCorpusSnapshot
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticEngine
import com.melanoxy.noteelus.data.search.semantic.ComicVectorEntry
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticVectorCodec
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ComicLibraryStatsEngineTest {

    private fun unitVec(vararg values: Float): FloatArray {
        val arr = values.copyOf()
        var sumSq = 0.0
        for (v in arr) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq).toFloat()
        if (norm > 1e-6f) for (i in arr.indices) arr[i] /= norm
        return arr
    }

    private fun makeItem(
        key: String,
        series: String,
        issue: String = "1",
        genre: String? = null,
        writer: String? = null,
        publisher: String? = null,
        year: Int? = null,
        pageCount: Int = 48,
        currentPage: Int = 0,
        isRead: Boolean = false,
        isFavorite: Boolean = false,
        isManga: Boolean = false,
        lastReadAt: Long = 0L,
        sizeBytes: Long = 20L * 1024L * 1024L,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = key,
        path = "/comics/$key.cbz",
        fileName = "$series $issue.cbz",
        displayCaption = "$series T$issue",
        format = ComicFormat.CBZ,
        sizeBytes = sizeBytes,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "Shelf",
        noteTitleForGrouping = null,
        coverPosterPath = null,
        progress = ComicCardProgress(
            currentPage = currentPage,
            pageCount = pageCount,
            isRead = isRead,
            isFavorite = isFavorite,
        ),
        lastReadAt = lastReadAt,
        comicInfo = ComicBookMetadata(
            title = "$series $issue",
            series = series,
            number = issue,
            writer = writer,
            publisher = publisher,
            year = year,
            genre = genre,
            manga = if (isManga) ComicMangaMode.YES_RIGHT_TO_LEFT else ComicMangaMode.NO,
        ),
    )

    @Test
    fun computesOverviewKpisActivityHeatmapAndStreaks() {
        val items = listOf(
            makeItem("k1", "Blacksad", "1", genre = "Polar", writer = "Canales", publisher = "Dargaud", year = 2000, isRead = true, isFavorite = true, pageCount = 48),
            makeItem("k2", "Blacksad", "2", genre = "Polar", writer = "Canales", publisher = "Dargaud", year = 2003, isRead = false, currentPage = 23, pageCount = 56),
            makeItem("k3", "Akira", "1", genre = "SF", writer = "Otomo", publisher = "Glénat", year = 1988, isRead = false, isManga = true, pageCount = 300),
        )
        val groups = groupComicsIntoSeries(items, "Standalone")
        val activity = listOf(
            ComicReadingActivityEntity("2027-01-02", "mac", pagesRead = 15, volumesFinished = 1, updatedAt = 1L),
            ComicReadingActivityEntity("2027-01-02", "ipad", pagesRead = 10, volumesFinished = 0, updatedAt = 2L),
            ComicReadingActivityEntity("2027-01-01", "mac", pagesRead = 12, volumesFinished = 0, updatedAt = 3L),
            ComicReadingActivityEntity("2026-12-30", "mac", pagesRead = 8, volumesFinished = 0, updatedAt = 4L),
        )

        val report = ComicLibraryStatsEngine.compute(
            items = items,
            allSeriesGroups = groups,
            readingActivity = activity,
            snapshot = ComicSemanticCorpusSnapshot.EMPTY,
            todayIso = "2027-01-02",
        )

        assertEquals(3, report.overview.totalVolumes)
        assertEquals(2, report.overview.totalSeries)
        assertEquals(1, report.overview.readVolumes)
        assertEquals(1, report.overview.readingVolumes)
        assertEquals(1, report.overview.unreadVolumes)
        assertEquals(1, report.overview.favoriteVolumes)
        assertEquals(48 + 24, report.overview.estimatedPagesRead)
        assertEquals(1, report.overview.mangaSeriesCount)
        assertEquals(1, report.overview.bdSeriesCount)

        assertEquals(16 * 7, report.activity.days.size)
        assertEquals(2, report.activity.currentStreakDays)
        assertEquals(2, report.activity.longestStreakDays)
        assertEquals(45, report.activity.pagesLast7Days)
        assertEquals(1, report.activity.volumesLast30Days)
        assertTrue(report.activity.hasAnyRecordedActivity)
    }

    @Test
    fun hybridMultiLabelGenresVisualStylesUniversesAndTastePicksWorkTogether() {
        val items = listOf(
            makeItem("s1", "Blacksad", genre = "Polar, Animalier", writer = "Canales", isRead = true, isFavorite = true, lastReadAt = 100L),
            makeItem("s2", "Mages Noir", genre = null, writer = "Dufaux", isRead = false),
            makeItem("s3", "Star Odyssey", genre = "SF", writer = "Leo", isRead = false),
            makeItem("s4", "Cyber Dawn", genre = null, writer = "Otomo", isRead = false),
            makeItem("s5", "Sunny Gag", genre = "Humour", writer = "Zep", isRead = false),
        )
        val groups = groupComicsIntoSeries(items, "Standalone")
        val keyByName = groups.associate { it.seriesName to it.uniqueKey }

        // 4D toy embedding space:
        // dim0 = noir/detective, dim1 = scifi/space, dim2 = humor, dim3 = baseline offset
        val textEntries = listOf(
            ComicVectorEntry(keyByName.getValue("Blacksad"), SemanticModality.TEXT, SemanticVectorCodec.quantizeInt8(unitVec(0.95f, 0.05f, 0.05f, 0.3f))),
            ComicVectorEntry(keyByName.getValue("Mages Noir"), SemanticModality.TEXT, SemanticVectorCodec.quantizeInt8(unitVec(0.92f, 0.08f, 0.05f, 0.3f))),
            ComicVectorEntry(keyByName.getValue("Star Odyssey"), SemanticModality.TEXT, SemanticVectorCodec.quantizeInt8(unitVec(0.05f, 0.95f, 0.05f, 0.3f))),
            ComicVectorEntry(keyByName.getValue("Cyber Dawn"), SemanticModality.TEXT, SemanticVectorCodec.quantizeInt8(unitVec(0.08f, 0.92f, 0.05f, 0.3f))),
            ComicVectorEntry(keyByName.getValue("Sunny Gag"), SemanticModality.TEXT, SemanticVectorCodec.quantizeInt8(unitVec(0.05f, 0.05f, 0.95f, 0.3f))),
        )
        val visualEntries = listOf(
            ComicVectorEntry(keyByName.getValue("Blacksad"), SemanticModality.IMAGE, SemanticVectorCodec.quantizeInt8(unitVec(0.9f, 0.1f, 0.0f, 0.2f))),
            ComicVectorEntry(keyByName.getValue("Mages Noir"), SemanticModality.IMAGE, SemanticVectorCodec.quantizeInt8(unitVec(0.88f, 0.12f, 0.0f, 0.2f))),
            ComicVectorEntry(keyByName.getValue("Star Odyssey"), SemanticModality.IMAGE, SemanticVectorCodec.quantizeInt8(unitVec(0.1f, 0.9f, 0.0f, 0.2f))),
            ComicVectorEntry(keyByName.getValue("Cyber Dawn"), SemanticModality.IMAGE, SemanticVectorCodec.quantizeInt8(unitVec(0.1f, 0.85f, 0.1f, 0.2f))),
            ComicVectorEntry(keyByName.getValue("Sunny Gag"), SemanticModality.IMAGE, SemanticVectorCodec.quantizeInt8(unitVec(0.0f, 0.1f, 0.9f, 0.2f))),
        )
        val snapshot = ComicSemanticCorpusSnapshot(
            storyCorpus = ComicSemanticEngine.buildSimilarityCorpus(textEntries, SemanticModality.TEXT),
            visualCorpus = ComicSemanticEngine.buildSimilarityCorpus(visualEntries, SemanticModality.IMAGE),
            genreAnchors = mapOf(
                "thriller_noir" to unitVec(0.95f, 0.05f, 0.05f, 0.3f),
                "scifi" to unitVec(0.05f, 0.95f, 0.05f, 0.3f),
                "humor" to unitVec(0.05f, 0.05f, 0.95f, 0.3f),
            ),
            visualAnchors = mapOf(
                "dark_gothic" to unitVec(0.95f, 0.05f, 0.0f, 0.2f),
                "vibrant_comics" to unitVec(0.05f, 0.95f, 0.0f, 0.2f),
                "cartoon_expressive" to unitVec(0.0f, 0.05f, 0.95f, 0.2f),
            ),
        )

        val report = ComicLibraryStatsEngine.compute(
            items = items,
            allSeriesGroups = groups,
            readingActivity = emptyList(),
            snapshot = snapshot,
            todayIso = "2027-01-02",
        )

        // Primary genre shares sum to 100%
        val shareSum = report.genres.sumOf { it.primaryShareFraction.toDouble() }
        assertTrue(shareSum in 0.99..1.01, "Expected primary genre shares to sum to 1.0, got $shareSum")

        // Blacksad has both Polar & Animalier -> appears in animals_fable drill-down too
        val animals = report.genres.firstOrNull { it.genreId == "animals_fable" }
        assertNotNull(animals)
        assertTrue(keyByName.getValue("Blacksad") in animals.allSeriesKeys)

        // Untagged Mages Noir should be auto-classified by embeddings into thriller_noir
        val noir = report.genres.firstOrNull { it.genreId == "thriller_noir" }
        assertNotNull(noir)
        assertTrue(keyByName.getValue("Mages Noir") in noir.allSeriesKeys)
        assertEquals(2, report.aiClassifiedGenreSeriesCount)

        // Visual styles populated
        assertTrue(report.visualStyles.isNotEmpty())
        assertTrue(report.visualStyles.any { it.styleId == "dark_gothic" && keyByName.getValue("Blacksad") in it.seriesKeys })

        // Universes discovered (Noir pair + Sci-Fi pair)
        assertTrue(report.universes.isNotEmpty())

        // Taste recommendations: nearest unread to Blacksad should be Mages Noir
        assertTrue(report.taste.hasStoryVectors && report.taste.hasTasteSeeds)
        assertEquals("Mages Noir", report.taste.inYourStyle.first().series.seriesName)
        assertEquals("Blacksad", report.taste.inYourStyle.first().nearestSeedTitle)
    }

    @Test
    fun degradesGracefullyWhenSemanticSnapshotIsEmpty() {
        val items = listOf(
            makeItem("a1", "Thorgal", genre = "Fantasy", writer = "Van Hamme", publisher = "Le Lombard", year = 1980, isRead = false),
        )
        val report = ComicLibraryStatsEngine.compute(
            items = items,
            allSeriesGroups = groupComicsIntoSeries(items, "Standalone"),
            readingActivity = emptyList(),
            snapshot = ComicSemanticCorpusSnapshot.EMPTY,
            todayIso = "2027-01-02",
        )
        assertEquals(1, report.genres.size)
        assertEquals("fantasy", report.genres.first().genreId)
        assertTrue(report.visualStyles.isEmpty())
        assertTrue(report.universes.isEmpty())
        assertTrue(!report.taste.hasStoryVectors)
        assertEquals(1, report.topAuthors.size)
        assertEquals(1, report.topPublishers.size)
        assertEquals("1980s", report.decades.first().label)
    }
}
