package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicReadingOrderDtos
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicReadingOrderTest {

    private fun fakeItem(
        storedName: String,
        series: String,
        issue: String,
        title: String,
        isRead: Boolean = false,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = storedName,
        path = "/fake/$storedName.cbz",
        fileName = "$series T.$issue - $title.cbz",
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 1000L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "Local",
        noteTitleForGrouping = series,
        coverPosterPath = null,
        progress = ComicCardProgress(
            seriesOverride = series,
            issueNumberOverride = issue,
            titleOverride = title,
            isRead = isRead,
            pageCount = 56,
        ),
    )

    @Test
    fun resolveTierMatchesAdaptiveSpec() {
        assertEquals(ComicReadingOrderTier.SHORT_SINGLE, resolveReadingOrderTier(seriesCount = 1, totalEntries = 5))
        assertEquals(ComicReadingOrderTier.SHORT_SINGLE, resolveReadingOrderTier(seriesCount = 1, totalEntries = 12))
        assertEquals(ComicReadingOrderTier.LONG_SINGLE, resolveReadingOrderTier(seriesCount = 1, totalEntries = 13))
        assertEquals(ComicReadingOrderTier.MULTI_SERIES, resolveReadingOrderTier(seriesCount = 2, totalEntries = 4))
        assertEquals(ComicReadingOrderTier.MULTI_SERIES, resolveReadingOrderTier(seriesCount = 7, totalEntries = 133))
    }

    @Test
    fun trackLayoutIsStrictlyChronologicalWithZeroSameSeriesOverlap() {
        val seriesNames = listOf("Elfes", "Nains", "Orcs & Gobelins", "Mages", "Guerres d'Arran", "Terres d'Ogon", "Les Terres")
        val entries = (0 until 133).map { i ->
            val s = seriesNames[i % seriesNames.size]
            val t = (i / seriesNames.size) + 1
            ComicReadingOrderEntryDto(
                uid = "e_$i",
                seriesName = s,
                tomeNumber = t.toString(),
                title = "$s Tome $t",
                releaseDateIso = "20${13 + (i / 12)}-${((i % 12) + 1).toString().padStart(2, '0')}-01",
                markedRead = i < 40,
                manualOrder = i,
            )
        }
        val order = ComicReadingOrderDto(id = "arran", title = "Terres d'Arran", entries = entries)
        val resolved = resolveReadingOrderEntries(order, emptyList())
        val layout = computeReadingOrderTrackLayout(resolved)

        assertEquals(133, layout.placements.size)
        assertEquals(7, layout.seriesRows.size)
        // Strict global monotonicity: x[i] < x[i+1]
        for (i in 0 until layout.placements.lastIndex) {
            assertTrue(
                layout.placements[i].xDp < layout.placements[i + 1].xDp,
                "Expected strict chronological increase at $i",
            )
        }
        // Zero overlap inside every series row
        val byRow = layout.placements.groupBy { it.seriesRowIndex }
        for ((rowIdx, placements) in byRow) {
            val sorted = placements.sortedBy { it.xDp }
            for (i in 0 until sorted.lastIndex) {
                val delta = sorted[i + 1].xDp - sorted[i].xDp
                assertTrue(
                    delta >= layout.coverWidthDp,
                    "Overlap detected in row $rowIdx: delta=$delta < coverW=${layout.coverWidthDp}",
                )
            }
        }
        assertEquals(40, findFrontierIndex(resolved))
    }

    @Test
    fun noteTableParserExtractsAndAutoLinksNoteelusMarkdownTable() {
        val markdown = """
            # Terres d'Arran - Ordre de lecture

            Table: Chronologie
            | Couverture | Série | Tome | Titre | Sortie | Lu |
            | --- | --- | --- | --- | --- | --- |
            | ![elf1](img1.jpg) | **Elfes** | 1 | [Le Crystal des Elfes bleus](note://1) {bg=#111} | 20/02/2013 | [x] |
            | ![nai1](img2.jpg) | Nains | 1 | Redwin de la Forge | 10/06/2015 | [ ] |
            | ![orc1](img3.jpg) | Orcs & Gobelins | 1 | Turuk | 05/11/2017 | |
        """.trimIndent()

        val tables = extractMarkdownTablesFromNote(
            noteId = 42L,
            noteUuid = "uuid-arran",
            noteTitle = "Terres d'Arran - Ordre de lecture",
            markdown = markdown,
        )
        assertEquals(1, tables.size)
        val table = tables.single()
        assertEquals("Chronologie", table.tableTitle)
        assertEquals(3, table.rowCount)

        val library = listOf(
            fakeItem("elfes_1", "Elfes", "1", "Le Crystal des Elfes bleus"),
            fakeItem("nains_1", "Nains", "1", "Redwin de la Forge"),
        )
        val parsed = parseReadingOrderTable(table, library, includeReadStatus = true)
        assertEquals(3, parsed.entries.size)
        assertEquals(2, parsed.matchedOwnedCount)
        assertEquals(1, parsed.missingCount)
        assertEquals(1, parsed.readCount)

        assertEquals("elfes_1", parsed.entries[0].comicKey)
        assertEquals("2013-02-20", parsed.entries[0].releaseDateIso)
        assertTrue(parsed.entries[0].markedRead)
        assertEquals("nains_1", parsed.entries[1].comicKey)
        assertNull(parsed.entries[2].comicKey)
        assertNotNull(parsed.entries[0].title)
    }

    @Test
    fun readingOrderLwwMergeHandlesTombstones() {
        val local = listOf(
            ComicReadingOrderDto(id = "a", title = "Old A", updatedAt = 100L, entries = listOf(ComicReadingOrderEntryDto("u1", null, "S", "1", "T"))),
            ComicReadingOrderDto(id = "b", title = "Alive B", updatedAt = 300L),
        )
        val remote = listOf(
            ComicReadingOrderDto(id = "a", title = "Deleted A", updatedAt = 200L, deletedAt = 200L, entries = listOf(ComicReadingOrderEntryDto("u1", null, "S", "1", "T"))),
            ComicReadingOrderDto(id = "b", title = "Old B", updatedAt = 150L, deletedAt = 150L),
        )
        val merged = mergeComicReadingOrderDtos(local, remote)
        assertEquals(2, merged.size)
        val mergedA = merged.first { it.id == "a" }
        assertEquals(200L, mergedA.deletedAt)
        assertTrue(mergedA.entries.isEmpty())
        val mergedB = merged.first { it.id == "b" }
        assertNull(mergedB.deletedAt)
        assertEquals("Alive B", mergedB.title)
    }

    @Test
    fun browseSamplePagesAndAccordionRowWidthsStayExact() {
        val samples60 = selectBrowseSamplePages(60, 24)
        assertEquals(24, samples60.size)
        assertEquals(0, samples60.first())
        assertEquals(59, samples60.last())
        assertEquals(samples60.size, samples60.distinct().size)

        val samples10 = selectBrowseSamplePages(10, 24)
        assertEquals((0 until 10).toList(), samples10)
        assertTrue(selectBrowseSamplePages(0, 24).isEmpty())

        val weights = BROWSE_MOSAIC_ROW_WEIGHTS[0]
        val totalW = 1200f
        val gap = 6f
        val rowH = 380f
        val widthsRest = computeAccordionRowWidths(weights, null, 0.72f, rowH, totalW, gap)
        assertTrue(abs((widthsRest.sum() + (weights.size - 1) * gap) - totalW) < 0.01f)

        val widthsHover = computeAccordionRowWidths(weights, hoveredCol = 2, hoveredNaturalAspect = 0.75f, rowH, totalW, gap)
        assertTrue(abs((widthsHover.sum() + (weights.size - 1) * gap) - totalW) < 0.01f)
        assertTrue(abs(widthsHover[2] - (rowH * 0.75f)) < 0.5f)
        assertTrue(widthsHover.all { it >= 28f })
    }

    @Test
    fun inferIsJapaneseMangaRejectsWesternFalsePositives() {
        // Real Japanese mangas
        assertTrue(inferIsJapaneseManga("Berserk", "Glénat", "Dark fantasy, Manga", "Guts..."))
        assertTrue(inferIsJapaneseManga("Ah! My Goddess", "Pika éd.", "Action", ""))
        assertTrue(inferIsJapaneseManga("City Hunter", "Jump Comics", "Shōnen, Manga", ""))
        assertTrue(inferIsJapaneseManga("Gunnm", "Glénat", "cyberpunk", "Gunnm Mars Chronicle est un seinen manga de Yukito Kishiro"))

        // Western comics / BD that casually mention "manga"
        assertEquals(
            false,
            inferIsJapaneseManga(
                "Empowered",
                "Bragelonne - Milady",
                "Super-héros, Manga",
                "Empowered est un comics américain de style manga écrit par Adam Warren.",
            ),
        )
        assertEquals(
            false,
            inferIsJapaneseManga("The Boys", "Panini Comics", null, "The Boys est une bande dessinée américaine."),
        )
        assertEquals(
            false,
            inferIsJapaneseManga("Mélusine", "Dupuis", "BD et mangas", "Mélusine est une série de bande dessinée."),
        )
        assertEquals(
            false,
            inferIsJapaneseManga("Batman Detective", "Urban Comics", "Super-héros", "Gotham City."),
        )
    }

    private fun fakeExternalItem(
        id: String,
        relativePath: String,
        sourceId: String = "src-1",
        originLabel: String = "Disque BD",
        series: String? = null,
        issue: String? = null,
        isRead: Boolean = false,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = id,
        path = "/fake/$relativePath",
        fileName = relativePath.substringAfterLast('/'),
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 1000L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = originLabel,
        noteTitleForGrouping = series,
        coverPosterPath = null,
        isExternal = true,
        externalSourceId = sourceId,
        externalRelativePath = relativePath,
        progress = ComicCardProgress(
            seriesOverride = series,
            issueNumberOverride = issue,
            isRead = isRead,
            pageCount = 48,
        ),
    )

    @Test
    fun resolveSeriesParentFolderPathResolvesCollectionAncestorsAccurately() {
        val elfes1 = fakeExternalItem("e1", "Terre d'Arran/Elfes T01-T35/Elfes T01.cbz", series = "Elfes")
        val elfes2 = fakeExternalItem("e2", "Terre d'Arran/Elfes T01-T35/Elfes T02.cbz", series = "Elfes")
        val archives = fakeExternalItem("a1", "Terre d'Arran/Archives.cbz")
        val tr1 = fakeExternalItem("tr1", "Tomb Raider/Tomb Raider USA/Journeys/T01.cbz", series = "Journeys")
        val tr2 = fakeExternalItem("tr2", "Tomb Raider/Tomb Raider USA/Journeys/T02.cbz", series = "Journeys")
        val berserk1 = fakeExternalItem("b1", "Berserk/T01.cbz", series = "Berserk")
        val berserk2 = fakeExternalItem("b2", "Berserk/T02.cbz", series = "Berserk")
        val oneShot = fakeExternalItem("os1", "OneShot/OneShot.cbz")

        val singleSourceLibrary = listOf(elfes1, elfes2, archives, tr1, tr2, berserk1, berserk2, oneShot)

        // 1. Nested series inside collection -> ["Terre d'Arran"]
        assertEquals(
            listOf("Terre d'Arran"),
            resolveSeriesParentFolderPath(
                ComicSeriesGroup("Elfes", isStandaloneBucket = false, items = listOf(elfes1, elfes2)),
                singleSourceLibrary,
            ),
        )
        // 2. Standalone album directly inside collection with siblings -> ["Terre d'Arran"]
        assertEquals(
            listOf("Terre d'Arran"),
            resolveSeriesParentFolderPath(
                ComicSeriesGroup("Archives", isStandaloneBucket = false, items = listOf(archives)),
                singleSourceLibrary,
            ),
        )
        // 3. 3-level nesting -> ["Tomb Raider", "Tomb Raider USA"]
        assertEquals(
            listOf("Tomb Raider", "Tomb Raider USA"),
            resolveSeriesParentFolderPath(
                ComicSeriesGroup("Journeys", isStandaloneBucket = false, items = listOf(tr1, tr2)),
                singleSourceLibrary,
            ),
        )
        // 4. Top-level series -> []
        assertEquals(
            emptyList(),
            resolveSeriesParentFolderPath(
                ComicSeriesGroup("Berserk", isStandaloneBucket = false, items = listOf(berserk1, berserk2)),
                singleSourceLibrary,
            ),
        )
        // 5. Isolated 1-item leaf folder -> []
        assertEquals(
            emptyList(),
            resolveSeriesParentFolderPath(
                ComicSeriesGroup("OneShot", isStandaloneBucket = false, items = listOf(oneShot)),
                singleSourceLibrary,
            ),
        )
        // 6. Multi-source library prefixes origin label
        val otherSourceItem = fakeExternalItem(
            id = "o1",
            relativePath = "Autre/T01.cbz",
            sourceId = "src-2",
            originLabel = "NAS",
            series = "Autre",
        )
        val multiSourceLibrary = singleSourceLibrary + otherSourceItem
        assertEquals(
            listOf("Disque BD", "Terre d'Arran"),
            resolveSeriesParentFolderPath(
                ComicSeriesGroup("Elfes", isStandaloneBucket = false, items = listOf(elfes1, elfes2)),
                multiSourceLibrary,
            ),
        )
        assertEquals(
            listOf("Disque BD"),
            resolveSeriesParentFolderPath(
                ComicSeriesGroup("Berserk", isStandaloneBucket = false, items = listOf(berserk1, berserk2)),
                multiSourceLibrary,
            ),
        )
    }

    @Test
    fun resolveCanonicalSemanticSeriesKeyMapsFolderGroupToLargestOverlappingIndexedSeries() {
        val t1 = fakeExternalItem(id = "got1", relativePath = "Game of Thrones/Le Trône de fer (Albums T01-T06)/T01.cbz", series = "A Game of Thrones - Le Trône de fer")
        val t2 = fakeExternalItem(id = "got2", relativePath = "Game of Thrones/Le Trône de fer (Albums T01-T06)/T02.cbz", series = "A Game of Thrones - Le Trône de fer")
        val t3 = fakeExternalItem(id = "got3", relativePath = "Game of Thrones/Le Trône de fer (Albums T01-T06)/T03.cbz", series = "A Game of Thrones - Le Trône de fer")
        val t4 = fakeExternalItem(id = "got4", relativePath = "Game of Thrones/Le Trône de fer (Albums T01-T06)/T04.cbz", series = "A Game of Thrones - Le Trône de fer")
        val t5 = fakeExternalItem(id = "got5", relativePath = "Game of Thrones/Le Trône de fer (Albums T01-T06)/T05.cbz", series = "A Game of Thrones Le Trone de fer")
        val t6 = fakeExternalItem(id = "got6", relativePath = "Game of Thrones/Le Trône de fer (Albums T01-T06)/T06.cbz", series = "A Game of Thrones Le Trone de fer")

        val folderGroup = ComicSeriesGroup(
            seriesName = "Le Trône de fer (Albums T01-T06)",
            isStandaloneBucket = false,
            items = listOf(t1, t2, t3, t4, t5, t6),
        )
        val canonicalMain = ComicSeriesGroup(
            seriesName = "A Game of Thrones - Le Trône de fer",
            isStandaloneBucket = false,
            items = listOf(t1, t2, t3, t4),
        )
        val canonicalAlt = ComicSeriesGroup(
            seriesName = "A Game of Thrones Le Trone de fer",
            isStandaloneBucket = false,
            items = listOf(t5, t6),
        )

        assertEquals(
            "series|A Game of Thrones - Le Trône de fer",
            resolveCanonicalSemanticSeriesKey(folderGroup, listOf(canonicalAlt, canonicalMain)),
        )
    }

    @Test
    fun findFolderReadingOrdersMatchesCollectionFolderAndPicksFrontierCover() {
        val elfes1 = fakeExternalItem(id = "e1", relativePath = "Terre d'Arran/Elfes T01-T35/Elfes T01.cbz", series = "Elfes", issue = "01", isRead = true)
        val nains1 = fakeExternalItem(id = "n1", relativePath = "Terre d'Arran/Nains T01-T25/Nains T01.cbz", series = "Nains", issue = "01", isRead = false)
        val other = fakeExternalItem(id = "o1", relativePath = "Autre/Berserk/Berserk T01.cbz", series = "Berserk", issue = "01", isRead = false)
        val all = listOf(elfes1, nains1, other)

        val arranOrder = ComicReadingOrderDto(
            id = "ro_arran",
            title = "Les Terres d'Arran",
            sortRule = ComicReadingOrderDto.SORT_RULE_MANUAL,
            entries = listOf(
                ComicReadingOrderEntryDto(uid = "1", comicKey = elfes1.storedName, seriesName = "Elfes", tomeNumber = "01", title = "Elfes T01", manualOrder = 0),
                ComicReadingOrderEntryDto(uid = "2", comicKey = nains1.storedName, seriesName = "Nains", tomeNumber = "01", title = "Nains T01", manualOrder = 1),
            ),
        )

        val inArran = findFolderReadingOrders(listOf(arranOrder), itemsInsideComicFolder(all, listOf("Terre d'Arran")), all)
        assertEquals(1, inArran.size)
        assertEquals("ro_arran", inArran.single().order.id)
        assertEquals(1, inArran.single().readCount)
        assertEquals(2, inArran.single().totalCount)
        assertEquals(nains1.uniqueKey, inArran.single().coverItems.first().uniqueKey)

        assertTrue(findFolderReadingOrders(listOf(arranOrder), itemsInsideComicFolder(all, emptyList()), all).isEmpty())
        assertTrue(findFolderReadingOrders(listOf(arranOrder), itemsInsideComicFolder(all, listOf("Autre")), all).isEmpty())
    }

    @Test
    fun resolveCanonicalSemanticSeriesKeyDistinguishesNonStandaloneSingleAlbumFromStandaloneBucket() {
        val cellulePoison = fakeExternalItem(
            id = "cp1",
            relativePath = "Cellule Poison Integrale 2023.cbz",
            series = "Cellule Poison Integrale",
        )
        val standaloneAlbum = fakeExternalItem(
            id = "sa1",
            relativePath = "Divers/One Shot.cbz",
            series = null,
        )
        val cpGroup = ComicSeriesGroup(
            seriesName = "Cellule Poison Integrale",
            isStandaloneBucket = false,
            items = listOf(cellulePoison),
        )
        val standaloneBucket = ComicSeriesGroup(
            seriesName = "Albums indépendants",
            isStandaloneBucket = true,
            items = listOf(standaloneAlbum),
        )
        val allGroups = listOf(cpGroup, standaloneBucket)

        assertEquals(
            "series|Cellule Poison Integrale",
            resolveCanonicalSemanticSeriesKey(cpGroup, allGroups),
        )
        assertEquals(
            "series|Cellule Poison Integrale",
            resolveCanonicalSemanticSeriesKey(
                ComicSeriesGroup("Cellule Poison Integrale 2023", isStandaloneBucket = false, items = listOf(cellulePoison)),
                allGroups,
                expandedAlbumItem = cellulePoison,
            ),
        )
        assertEquals(
            "album|${standaloneAlbum.uniqueKey}",
            resolveCanonicalSemanticSeriesKey(
                ComicSeriesGroup("One Shot", isStandaloneBucket = false, items = listOf(standaloneAlbum)),
                allGroups,
                expandedAlbumItem = standaloneAlbum,
            ),
        )
        assertEquals(
            "album|${standaloneAlbum.uniqueKey}",
            resolveCanonicalSemanticSeriesKey(
                ComicSeriesGroup("One Shot", isStandaloneBucket = false, items = listOf(standaloneAlbum)),
                allGroups,
            ),
        )
    }

    @Test
    fun selectFolderBannerWindowCentersAroundFrontierAndClampsBounds() {
        val items = (1..20).map { n ->
            fakeItem(storedName = "it_$n", series = "Elfes", issue = n.toString().padStart(2, '0'), title = "Tome $n", isRead = n <= 10)
        }
        val order = ComicReadingOrderDto(
            id = "ro_win",
            title = "Saga",
            sortRule = ComicReadingOrderDto.SORT_RULE_MANUAL,
            entries = items.mapIndexed { idx, it ->
                ComicReadingOrderEntryDto(
                    uid = "u_${idx + 1}",
                    comicKey = it.storedName,
                    seriesName = "Elfes",
                    tomeNumber = (idx + 1).toString().padStart(2, '0'),
                    title = "Tome ${idx + 1}",
                    manualOrder = idx,
                )
            },
        )
        val resolved = resolveReadingOrderEntries(order, items)

        // Frontier at #11 (index 10): 3 prior items (#8, #9, #10) + #11 + 5 next (#12..#16)
        val midWindow = selectFolderBannerWindow(resolved, resolved[10], maxItems = 9)
        assertEquals((8..16).toList(), midWindow.map { it.position })

        // Frontier near start (#2): clamped to 1..9
        val startWindow = selectFolderBannerWindow(resolved, resolved[1], maxItems = 9)
        assertEquals((1..9).toList(), startWindow.map { it.position })

        // Frontier near end (#19): clamped to 12..20
        val endWindow = selectFolderBannerWindow(resolved, resolved[18], maxItems = 9)
        assertEquals((12..20).toList(), endWindow.map { it.position })
    }

    @Test
    fun shouldTriggerComicCoverLoadAllowsLanRemoteWithoutLocalPath() {
        val lanItem = fakeExternalItem(
            id = "lan_1",
            relativePath = "Elfes/T01.cbz",
            series = "Elfes",
        ).copy(path = "", isOfflineUnavailable = false, coverPosterPath = null)
        assertTrue(shouldTriggerComicCoverLoad(lanItem))

        val offlineItem = lanItem.copy(isOfflineUnavailable = true)
        assertEquals(false, shouldTriggerComicCoverLoad(offlineItem))

        val cachedItem = lanItem.copy(coverPosterPath = "/tmp/cover.jpg")
        assertEquals(false, shouldTriggerComicCoverLoad(cachedItem))

        val localItem = lanItem.copy(isExternal = false, path = "/local/T01.cbz")
        assertTrue(shouldTriggerComicCoverLoad(localItem))
    }

    @Test
    fun findFolderReadingOrdersMatchesCarmenAndTravisAndSingleSpinoff() {
        val carmen1 = fakeExternalItem("fp_c1", "Carmen & Travis/Carmen Mc Callum/Carmen Mc Callum - T01 - Jukurpa.cbz", "Carmen Mc Callum")
        val travis1 = fakeExternalItem("fp_t1", "Carmen & Travis/Travis/T01 - Huracan.pdf", "Travis")
        val karma1 = fakeExternalItem("fp_k1", "Carmen & Travis/Travis Karmatronics/T01 - Neolibertalia.pdf", "Travis Karmatronics")
        val all = listOf(carmen1, travis1, karma1)
        val order = ComicReadingOrderDto(
            id = "carmen-mc-callum-travis",
            title = "Carmen Mc Callum & Travis",
            entries = listOf(
                ComicReadingOrderEntryDto("e1", "fp_c1", "Carmen Mc Callum", "T01", "Jukurpa", releaseDateIso = "1995-03"),
                ComicReadingOrderEntryDto("e2", "fp_t1", "Travis", "T01", "Huracan", releaseDateIso = "1997-07"),
                ComicReadingOrderEntryDto("e3", "fp_k1", "Travis Karmatronics", "T01", "Néolibertalia", releaseDateIso = "2005-05"),
            ),
        )
        val matched = findFolderReadingOrders(listOf(order), all, all)
        assertEquals(1, matched.size)
        assertEquals("carmen-mc-callum-travis", matched.single().order.id)
        assertEquals(3, matched.single().totalCount)
        assertTrue(order.entries.any { it.comicKey == karma1.storedName })
    }

    @Test
    fun findMatchingSavedReadingOrderMatchesByKeyOrSeriesAndIgnoresDeleted() {
        val carmen1 = fakeItem(storedName = "fp_c1", series = "Carmen Mc Callum", issue = "01", title = "Jukurpa")
        val travis1 = fakeItem(storedName = "fp_t1", series = "Travis", issue = "01", title = "Huracan")
        val other = fakeItem(storedName = "fp_o1", series = "Autre", issue = "01", title = "Autre T01")

        val deletedOrder = ComicReadingOrderDto(
            id = "deleted-order",
            title = "Deleted Order",
            deletedAt = 1234L,
            entries = listOf(
                ComicReadingOrderEntryDto("d1", carmen1.storedName, "Carmen Mc Callum", "T01", "Jukurpa"),
            ),
        )
        val byKeyOrder = ComicReadingOrderDto(
            id = "by-key",
            title = "By Key",
            entries = listOf(
                ComicReadingOrderEntryDto("k1", carmen1.storedName, "Carmen Mc Callum", "T01", "Jukurpa"),
            ),
        )
        val bySeriesOrder = ComicReadingOrderDto(
            id = "by-series",
            title = "By Series",
            entries = listOf(
                ComicReadingOrderEntryDto("s1", null, "Travis", "T01", "Huracan"),
            ),
        )

        val orders = listOf(deletedOrder, byKeyOrder, bySeriesOrder)

        assertEquals("by-key", findMatchingSavedReadingOrder(orders, listOf(carmen1))?.id)
        assertEquals("by-series", findMatchingSavedReadingOrder(orders, listOf(travis1))?.id)
        assertEquals(null, findMatchingSavedReadingOrder(listOf(deletedOrder), listOf(carmen1)))
        assertEquals(null, findMatchingSavedReadingOrder(orders, listOf(other)))
    }

    @Test
    fun buildReadingOrderAutoDetectsMissingGapsWithoutDuplicatingPreservedEntries() {
        val group = ComicSeriesGroup(
            seriesName = "Janice",
            isStandaloneBucket = false,
            items = listOf(
                fakeItem("j2", "Janice", "2", "Tome 2"),
                fakeItem("j3", "Janice", "3", "Tome 3"),
                fakeItem("j4", "Janice", "4", "Tome 4"),
            ),
        )

        val adHoc = buildAdHocSeriesReadingOrder(group)
        val missingAdHoc = adHoc.entries.filter { it.comicKey == null }
        assertEquals(listOf("1"), missingAdHoc.map { it.tomeNumber })

        val preserved = ComicReadingOrderEntryDto(
            uid = "manual_1",
            comicKey = null,
            seriesName = "Janice",
            tomeNumber = "1",
            title = "Tome 1 (Edition originale)",
        )
        val rebuilt = buildReadingOrderFromSeriesGroups(
            id = "ro_janice",
            title = "Janice",
            groups = listOf(group),
            sortRule = ComicReadingOrderDto.SORT_RULE_SERIES,
            includeMissing = true,
            preservedMissing = listOf(preserved),
        )
        val missingRebuilt = rebuilt.entries.filter { it.comicKey == null }
        assertEquals(1, missingRebuilt.size)
        assertEquals("manual_1", missingRebuilt.single().uid)
    }

    @Test
    fun publicationAndChronologicalModesReorderDistinctUniverseTimelines() {
        val order = ComicReadingOrderDto(
            id = "druuna_test",
            title = "Druuna",
            sortRule = ComicReadingOrderDto.SORT_RULE_DATE,
            entries = listOf(
                ComicReadingOrderEntryDto(
                    uid = "e1",
                    seriesName = "Druuna",
                    tomeNumber = "INT1",
                    title = "Morbus Gravis",
                    releaseDateIso = "1985-01-01",
                    manualOrder = 0,
                    timelineOrder = 3,
                    eraLabel = "Cycle principal",
                ),
                ComicReadingOrderEntryDto(
                    uid = "e2",
                    seriesName = "Druuna : Au commencement",
                    tomeNumber = "T01",
                    title = "Espoirs",
                    releaseDateIso = "2022-01-01",
                    manualOrder = 1,
                    timelineOrder = 1,
                    eraLabel = "Avant le virus",
                ),
                ComicReadingOrderEntryDto(
                    uid = "e3",
                    seriesName = "Druuna",
                    tomeNumber = "T00",
                    title = "Anima",
                    releaseDateIso = "2016-01-01",
                    manualOrder = 2,
                    timelineOrder = 2,
                    eraLabel = "Origines",
                ),
            ),
        )
        assertTrue(hasDistinctChronologicalOrder(order))
        val pub = resolveReadingOrderEntries(order, emptyList(), orderMode = ComicReadingOrderMode.PUBLICATION)
        val chr = resolveReadingOrderEntries(order, emptyList(), orderMode = ComicReadingOrderMode.CHRONOLOGICAL)
        assertEquals(listOf("e1", "e3", "e2"), pub.map { it.entry.uid })
        assertEquals(listOf("e2", "e3", "e1"), chr.map { it.entry.uid })

        val legacyOrder = ComicReadingOrderDto(
            id = "legacy",
            title = "Legacy",
            sortRule = ComicReadingOrderDto.SORT_RULE_DATE,
            entries = listOf(
                ComicReadingOrderEntryDto("l1", seriesName = "A", tomeNumber = "1", title = "One", releaseDateIso = "2000-01-01", manualOrder = 0),
                ComicReadingOrderEntryDto("l2", seriesName = "A", tomeNumber = "2", title = "Two", releaseDateIso = "2001-01-01", manualOrder = 1),
            ),
        )
        assertEquals(false, hasDistinctChronologicalOrder(legacyOrder))
        val legacyChr = resolveReadingOrderEntries(legacyOrder, emptyList(), orderMode = ComicReadingOrderMode.CHRONOLOGICAL)
        assertEquals(listOf("l1", "l2"), legacyChr.map { it.entry.uid })
    }
}
