package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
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
        // Null title/series/issue overrides must stay null so auto-enrichment never hijacks display titles.
        assertNull(merged.title)
        assertNull(merged.issueNumber)
        val bareItem = comic(storedName = "bare-1", fileName = "Balthazar Picsou - L'Encyclopédie.cbz")
        val bareMerged = mergeEnrichedMetadata(
            bareItem,
            ComicMetadataCandidate(
                provider = ComicLookupProvider.MANGADEX,
                title = "BDSM Boys",
                series = "BDSM Boys",
                issueNumber = "99",
                summary = "Bogus summary",
            ),
        )
        assertNull(bareMerged.title)
        assertNull(bareMerged.series)
        assertNull(bareMerged.issueNumber)
    }

    @Test
    fun cleansNoisyPackSeriesNamesAndMatchesCleanCandidate() {
        assertEquals("Quetzalcoatl", cleanSeriesNameForLookup("Quetzalcoatl (T01-T07)"))
        assertEquals("Blanche Neige", cleanSeriesNameForLookup("(BDX) Blanche Neige Intégrale 3 Tomes (Triff-Celestini) FR"))
        assertEquals("TOUNGA", cleanSeriesNameForLookup("TOUNGA - 17 Tomes"))
        assertEquals("Wolverine", cleanSeriesNameForLookup("Wolverine (#209 + 1HS)"))
        assertEquals("Nancy in Hell", cleanSeriesNameForLookup("Nancy in Hell - Tomes 1 et 2 - ... [CBZ CBR PDF]"))
        assertEquals("Les Amis de Spirou", cleanSeriesNameForLookup("Amis de Spirou (Les)"))
        assertEquals("Aspen", cleanSeriesNameForLookup("Aspen.[INTEGRALE].FR"))
        assertEquals("BATMAN & DRACULA", cleanSeriesNameForLookup("B A T M A N & D R A C U L A (Comics) - Intégrale - 3 Tomes - [1600}"))
        assertEquals("Aryanne", cleanSeriesNameForLookup("Aryanne (INT-T01-T09) FR CBZ & PDF⁄Aryanne (INT-T01-T09)"))
        // macOS NFD decomposed accents, comma-inverted articles, and "<Author> Présente" prefixes.
        assertEquals("Descender", cleanSeriesNameForLookup("Descender L'Inte\u0301grale"))
        assertEquals("La Quête De L'Oiseau Du Temps", cleanSeriesNameForLookup("Que\u0302te De L'Oiseau Du Temps ,La - 01 a\u0300 07 - Le Tendre & Loisel"))
        assertEquals("Swamp Thing", cleanSeriesNameForLookup("Alan Moore Pre\u0301sente Swamp Thing - 3 Tomes"))
        assertEquals("Cañari", cleanSeriesNameForLookup("Can\u0303ari"))

        val matched = pickBestAutoMetadataCandidate(
            "Quetzalcoatl (T01-T07)",
            listOf(
                ComicMetadataCandidate(
                    provider = ComicLookupProvider.WIKIPEDIA_FR,
                    title = "Quetzalcoatl",
                    series = "Quetzalcoatl",
                    summary = "Série historique de Jean-Yves Mitton.",
                ),
            ),
        )
        assertNotNull(matched)
        assertEquals("Quetzalcoatl", matched.title)

        // Series with both author and publisher are treated as already covered.
        val items = listOf(
            comic("covered-1", "Covered T01.cbz", series = "Covered", writer = "Author", publisher = "Dargaud"),
            comic("missing-pub", "MissingPub T01.cbz", series = "MissingPub", writer = "Author"),
        )
        assertEquals(listOf("MissingPub"), selectSeriesNeedingMetadata(items, "Standalone").map { it.seriesName })

        // Cross-group deduplication and already-covered cleaned-key skip.
        assertEquals("Hulk", cleanSeriesNameForLookup("Hulk V6"))
        val variantItems = listOf(
            comic("sp-cov", "Spirou T01.cbz", series = "SPIROU ET FANTASIO", summary = "Classique franco-belge."),
            comic("sp-int", "Spirou Int T01.cbz", series = "Spirou et Fantasio (Intégrale Dupuis)"),
            comic("g1", "Gaston T01.cbz", series = "Gaston (2018)"),
            comic("g2", "Gaston R T01.cbz", series = "Gaston (Rombaldi)"),
        )
        val dedupedTargets = selectSeriesNeedingMetadata(variantItems, "Standalone")
        assertEquals(1, dedupedTargets.size)
        assertEquals("Gaston", dedupedTargets.single().query)

        // Generic non-series folders and 1-char names are skipped without network calls.
        val genericItems = listOf(
            comic("gen-1", "Bonus 01.cbz", series = "Bonus"),
            comic("gen-2", "HS 01.cbz", series = "Hors série"),
            comic("gen-3", "Art 01.cbz", series = "Artbooks"),
            comic("gen-4", "G 01.cbz", series = "Goodies"),
            comic("gen-5", "ST 01.cbz", series = "ScanTrad"),
            comic("gen-6", "C1 01.cbz", series = "Cycle 1"),
            comic("gen-7", "s 01.cbz", series = "s"),
            comic("real-1", "Thorgal T01.cbz", series = "Thorgal"),
        )
        assertEquals(listOf("Thorgal"), selectSeriesNeedingMetadata(genericItems, "Standalone").map { it.seriesName })
    }

    @Test
    fun rejectsShortTitleHijacksFolderTrapsAndPrefersNonMangaForWesternBd() {
        val genericTraps = listOf(
            comic("t1", "a.cbz", series = "Saison 1"),
            comic("t2", "b.cbz", series = "Best Of"),
            comic("t3", "c.cbz", series = "OneShot"),
            comic("t4", "d.cbz", series = "Doc"),
            comic("t5", "e.cbz", series = "2099"),
            comic("t6", "f.cbz", series = "Urban"),
        )
        assertEquals(listOf("Urban"), selectSeriesNeedingMetadata(genericTraps, "Standalone").map { it.seriesName })

        // "Miss" must not match "Miss 130" (candTokens 1 < 2 * 0.6)
        assertNull(
            pickBestAutoMetadataCandidate(
                "Miss 130",
                listOf(
                    ComicMetadataCandidate(
                        provider = ComicLookupProvider.WIKIPEDIA_FR,
                        title = "Miss",
                        summary = "Shojo manga.",
                    ),
                ),
            ),
        )

        // "Hustler's Taboo Illustrated" must not match "Taboo Tattoo"
        assertNull(
            pickBestAutoMetadataCandidate(
                "Hustler's Taboo Illustrated",
                listOf(
                    ComicMetadataCandidate(
                        provider = ComicLookupProvider.MANGADEX,
                        title = "Taboo Tattoo",
                        summary = "Action manga.",
                        isManga = true,
                    ),
                ),
            ),
        )

        // Western BD prefers BnF/Wikipedia FR over MangaDex homonym with identical title
        val homonymCandidates = listOf(
            ComicMetadataCandidate(
                provider = ComicLookupProvider.MANGADEX,
                title = "Urban",
                summary = "Chinese manhua.",
                writer = "Island Project",
                isManga = true,
            ),
            ComicMetadataCandidate(
                provider = ComicLookupProvider.BNF,
                title = "Urban",
                series = "Urban",
                writer = "Luc Brunschwig",
                publisher = "Futuropolis",
                summary = "Science-fiction BD.",
            ),
        )
        assertEquals(
            ComicLookupProvider.BNF,
            pickBestAutoMetadataCandidate("Urban", homonymCandidates, preferManga = false)?.provider,
        )
    }

    @Test
    fun contentSignatureIgnoresReadingProgressButDetectsMetadataAndFileChanges() {
        val ext1 = ComicExternalIndexEntry(
            key = "fp_av1",
            sourceId = "src1",
            relativePath = "Avatar/Avatar - 1.cbr",
            uriOrPath = "/Volumes/BD/BD/Avatar/Avatar - 1.cbr",
            fileName = "Avatar - 1.cbr",
            formatName = ComicFormat.CBR.name,
            sizeBytes = 1000L,
            lastModifiedMillis = 100L,
        )
        val baseState = ComicReadingStateEntity(
            storedName = "fp_av1",
            currentPage = 1,
            pageCount = 50,
            isRead = false,
            lastReadAt = 1000L,
            bookmarksJson = "[]",
            isFavorite = false,
            writerOverride = "Jeremy Barlow",
            summaryOverride = "Old summary",
            updatedAt = 1000L,
        )
        val sigBase = computeComicLibraryContentSignature(listOf(ext1), emptyList(), 1, mapOf("fp_av1" to baseState), false)

        // Reading progress changes must NOT alter the signature.
        val afterReading = baseState.copy(
            currentPage = 42,
            isRead = true,
            lastReadAt = 9999L,
            bookmarksJson = "[10,20]",
            isFavorite = true,
            updatedAt = 9999L,
        )
        assertEquals(
            sigBase,
            computeComicLibraryContentSignature(listOf(ext1), emptyList(), 1, mapOf("fp_av1" to afterReading), false),
        )

        // Metadata, path, cover count, or interior-pages toggle MUST alter the signature.
        assertNotEquals(
            sigBase,
            computeComicLibraryContentSignature(listOf(ext1), emptyList(), 1, mapOf("fp_av1" to baseState.copy(summaryOverride = "New summary")), false),
        )
        assertNotEquals(
            sigBase,
            computeComicLibraryContentSignature(listOf(ext1.copy(relativePath = "AVATAR/Avatar - 1.cbr")), emptyList(), 1, mapOf("fp_av1" to baseState), false),
        )
        assertNotEquals(
            sigBase,
            computeComicLibraryContentSignature(listOf(ext1), emptyList(), 2, mapOf("fp_av1" to baseState), false),
        )
        assertNotEquals(
            sigBase,
            computeComicLibraryContentSignature(listOf(ext1), emptyList(), 1, mapOf("fp_av1" to baseState), true),
        )
    }

    @Test
    fun selectsRootOneShotsAndOneShotFoldersIndividually() {
        val items = listOf(
            comic("os-root-1", "Le Circuit Mandelberg.cbz", series = null),
            comic("os-root-done", "Already Done.cbz", series = null, summary = "Existing synopsis"),
            comic("os-folder-1", "Blast.cbz", series = "One-Shots"),
            comic("os-folder-dup", "Le Circuit Mandelberg.cbz", series = "OneShot"),
            comic("os-folder-2", "Shangri-La.cbz", series = "OneShot", isFavorite = true),
        )

        val targets = selectSeriesNeedingMetadata(items, "Standalone")
        assertEquals(
            listOf("Shangri-La", "Blast", "Le Circuit Mandelberg"),
            targets.map { it.seriesName },
        )
        assertEquals(
            listOf("shangri la", "blast", "le circuit mandelberg"),
            targets.map { it.checkedKey },
        )
        assertEquals(
            listOf("Shangri-La", "Blast", "Le Circuit Mandelberg"),
            targets.map { it.query },
        )

        val resumed = selectSeriesNeedingMetadata(
            items,
            "Standalone",
            alreadyCheckedKeys = setOf("blast"),
        )
        assertEquals(
            listOf("Shangri-La", "Le Circuit Mandelberg"),
            resumed.map { it.seriesName },
        )

        val bnfAppleCandidate = ComicMetadataCandidate(
            provider = ComicLookupProvider.BNF,
            title = "Le Circuit Mandelberg",
            series = null,
            writer = "Denis Robert",
            penciller = "Franck Biancarelli",
            publisher = "Dargaud",
            year = 2015,
            summary = "Comment un homme très vieux peut-il devenir immortel ?",
        )
        val best = pickBestAutoMetadataCandidate("Le Circuit Mandelberg", listOf(bnfAppleCandidate))
        assertNotNull(best)
        assertEquals("Le Circuit Mandelberg", best.title)
        assertEquals("Dargaud", best.publisher)
    }
}
