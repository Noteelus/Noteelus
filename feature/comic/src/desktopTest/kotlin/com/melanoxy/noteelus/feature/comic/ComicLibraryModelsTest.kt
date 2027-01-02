package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryKind
import com.melanoxy.noteelus.data.notes.services.GalleryNote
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

    @Test
    fun searchesAccentInsensitivelyMultiWordFuzzyAndRanksByRelevance() {
        val exactSeries = comic("arctica.cbz", "Arctica - T01 - Terres gelées.cbz", 0, 48, false, 10L)
        val prefixSeries = comic("arctique.cbz", "Arctique Nord - T01.cbz", 0, 48, false, 10L)
        val summaryMention = comic("other.cbz", "Chroniques d'ailleurs.cbz", 0, 48, false, 100L).copy(
            progress = ComicCardProgress(summaryOverride = "Une aventure en Arctica lointaine et sur la Planète Des Cyborgs."),
        )
        val heroic = comic("heroic.cbz", "Héroïc Fantasy - T01.cbz", 0, 48, false, 10L)
        val blacksad2 = comic("b2.cbr", "Blacksad - T02 - Arctic-Nation.cbr", 0, 56, false, 10L)
        val blacksad1 = comic("b1.cbr", "Blacksad - T01 - Quelque part entre les ombres.cbr", 0, 56, false, 10L)
        val appEspion = comic("008.cbz", "008 Apprenti espion T01 (Matsuena) (2021).cbz", 0, 190, false, 10L)
        val all = listOf(summaryMention, prefixSeries, exactSeries, heroic, blacksad1, blacksad2, appEspion)

        // Accent-insensitive matching
        assertEquals(listOf("other.cbz"), filterComicLibrary(all, ComicLibraryFilter.ALL, "planete").map { it.storedName })
        assertEquals(listOf("heroic.cbz"), filterComicLibrary(all, ComicLibraryFilter.ALL, "heroic").map { it.storedName })

        // Out-of-order multi-word + numeric issue matching
        assertEquals(listOf("b2.cbr"), filterComicLibrary(all, ComicLibraryFilter.ALL, "blacksad 2").map { it.storedName })
        assertEquals(listOf("008.cbz"), filterComicLibrary(all, ComicLibraryFilter.ALL, "2021 matsuena").map { it.storedName })

        // Typo-tolerant fuzzy matching (missing letter & adjacent transposition)
        assertEquals(setOf("b1.cbr", "b2.cbr"), filterComicLibrary(all, ComicLibraryFilter.ALL, "blaksad").map { it.storedName }.toSet())
        assertEquals(setOf("b1.cbr", "b2.cbr"), filterComicLibrary(all, ComicLibraryFilter.ALL, "blakcsad").map { it.storedName }.toSet())
        assertTrue("arctica.cbz" in filterComicLibrary(all, ComicLibraryFilter.ALL, "arctcia").map { it.storedName })
        assertTrue(filterComicLibrary(all, ComicLibraryFilter.ALL, "zzzznonexistent").isEmpty())

        // Relevance ranking: exact series > summary mention > fuzzy match ("arctic" ~ "arctica")
        val res = searchComicLibrary(all, ComicLibraryFilter.ALL, "arctica")
        val rankedItems = sortComicItemsByRelevance(res.items, ComicLibrarySort.RECENT, res.scoresByUniqueKey)
        assertEquals(listOf("arctica.cbz", "other.cbz", "b2.cbr"), rankedItems.map { it.storedName })

        val prefixRes = searchComicLibrary(all, ComicLibraryFilter.ALL, "arcti")
        val rankedPrefix = sortComicItemsByRelevance(prefixRes.items, ComicLibrarySort.RECENT, prefixRes.scoresByUniqueKey)
        assertEquals("arctica.cbz", rankedPrefix.first().storedName)
        assertEquals("other.cbz", rankedPrefix.last().storedName)

        // Group relevance ranking also promotes exact series over summary match
        val groups = groupComicsIntoSeries(res.items, standaloneLabel = "Albums seuls")
        val rankedGroups = sortComicSeriesGroupsByRelevance(groups, ComicLibrarySort.RECENT, res.scoresByUniqueKey)
        assertEquals("Arctica", rankedGroups.first().seriesName)
    }

    @Test
    fun sortsItemsAndSeriesByRecentlyAddedOrUpdated() {
        val oldReadRecently = comic("a.cbz", "Alpha - T01.cbz", 10, 40, false, lastReadAt = 900L).copy(updatedAtMillis = 100L)
        val newest = comic("b.cbz", "Beta - T01.cbz", 0, 40, false, lastReadAt = 0L).copy(updatedAtMillis = 500L)
        val mid = comic("g.cbz", "Gamma - T01.cbz", 0, 40, false, lastReadAt = 50L).copy(updatedAtMillis = 300L)
        val items = listOf(oldReadRecently, newest, mid)

        assertEquals(listOf("b.cbz", "g.cbz", "a.cbz"), sortComicItems(items, ComicLibrarySort.UPDATED).map { it.storedName })

        val groups = groupComicsIntoSeries(items, standaloneLabel = "Albums seuls")
        assertEquals(listOf("Beta", "Gamma", "Alpha"), sortComicSeriesGroups(groups, ComicLibrarySort.UPDATED).map { it.seriesName })
    }

    @Test
    fun buildsHierarchicalSubfolderTreeWithoutFlattening() {
        fun extComic(key: String, relPath: String, updated: Long = 0L) = comic(
            storedName = key,
            fileName = relPath.substringAfterLast('/'),
            currentPage = 0,
            pageCount = 48,
            isRead = false,
            lastReadAt = 0L,
        ).copy(
            isExternal = true,
            externalSourceId = "src_1",
            externalRelativePath = relPath,
            updatedAtMillis = updated,
        )

        val items = listOf(
            extComic("root.cbz", "OneShotRoot.cbz", updated = 50L),
            extComic("b1.cbz", "Batman/Batman - T01.cbz", updated = 10L),
            extComic("b2.cbz", "Batman/Batman - T02.cbz", updated = 20L),
            extComic("solo.cbz", "SingleFolder/Solo.cbz", updated = 30L),
            extComic("a1.cbz", "ALIENS/OneShot.cbz", updated = 40L),
            extComic("a2.cbz", "ALIENS/Bonus/ScanTrad/Overkill/T01.cbz", updated = 60L),
            extComic("a3.cbz", "ALIENS/Bonus/ScanTrad/Overkill/T02.cbz", updated = 70L),
            extComic("a4.cbz", "ALIENS/Bonus/Artbooks/Art01.cbz", updated = 80L),
        )

        // Root level distinguishes Subfolder (ALIENS), Series (Batman, 2 comics), and Albums (OneShotRoot, Solo)
        val root = buildComicFolderView(items, emptyList(), ComicLibrarySort.TITLE_AZ)
        assertEquals(4, root.size)
        val aliens = root[0] as ComicBrowseEntry.Subfolder
        assertEquals("ALIENS", aliens.node.name)
        assertEquals(1, aliens.node.directSubfolderCount)
        assertEquals(4, aliens.node.items.size)
        assertTrue(root[1] is ComicBrowseEntry.Series)
        assertEquals("Batman", root[1].sortTitle)
        assertTrue(root[2] is ComicBrowseEntry.Album)
        assertEquals("OneShotRoot", root[2].sortTitle)
        assertTrue(root[3] is ComicBrowseEntry.Album)
        assertEquals("Solo", root[3].sortTitle)

        // Drilling into ALIENS shows BOTH subfolder Bonus AND direct album OneShot.cbz
        val inAliens = buildComicFolderView(items, listOf("ALIENS"), ComicLibrarySort.TITLE_AZ)
        assertEquals(2, inAliens.size)
        val bonus = inAliens[0] as ComicBrowseEntry.Subfolder
        assertEquals("Bonus", bonus.node.name)
        assertEquals(2, bonus.node.directSubfolderCount)
        assertTrue(inAliens[1] is ComicBrowseEntry.Album)
        assertEquals("OneShot", inAliens[1].sortTitle)

        // Drilling into ALIENS/Bonus shows Subfolder ScanTrad + Album Artbooks (1 file)
        val inBonus = buildComicFolderView(items, listOf("ALIENS", "Bonus"), ComicLibrarySort.TITLE_AZ)
        assertEquals(2, inBonus.size)
        assertTrue(inBonus[0] is ComicBrowseEntry.Subfolder)
        assertEquals("ScanTrad", inBonus[0].sortTitle)
        assertTrue(inBonus[1] is ComicBrowseEntry.Album)
        assertEquals("Art01", inBonus[1].sortTitle)

        // Leaf folder with 2 comics becomes a 3D Series stack
        val inScanTrad = buildComicFolderView(items, listOf("ALIENS", "Bonus", "ScanTrad"), ComicLibrarySort.TITLE_AZ)
        assertEquals(1, inScanTrad.size)
        val overkill = inScanTrad[0] as ComicBrowseEntry.Series
        assertEquals("Overkill", overkill.group.seriesName)
        assertEquals(2, overkill.group.items.size)

        // UPDATED sort orders root entries by latest update descending
        val rootUpdated = buildComicFolderView(items, emptyList(), ComicLibrarySort.UPDATED)
        assertEquals("ALIENS", rootUpdated.first().sortTitle)
    }

    @Test
    fun extractsYearSpanAndBuildsDeduplicatedVolumeCaptions() {
        val t1 = comic("t1.cbz", "008 Apprenti espion T01 (Matsuena) (2021).cbz", currentPage = 209, pageCount = 209, isRead = true, lastReadAt = 10L)
        val t11 = comic("t11.cbz", "008 Apprenti espion - T11.cbz", currentPage = 0, pageCount = 200, isRead = false, lastReadAt = 0L)
        val t9 = comic("t9.cbz", "008 Apprenti espion T09 (Matsuena) (2023).cbz", currentPage = 0, pageCount = 200, isRead = false, lastReadAt = 0L)
        val b2 = comic("b2.cbr", "Blacksad - T02 - Arctic-Nation.cbr", currentPage = 0, pageCount = 56, isRead = false, lastReadAt = 0L)
        val e1 = comic("e1.cbz", "Elfes - T01 - Le Crystal des Elfes bleus.cbz", currentPage = 0, pageCount = 56, isRead = false, lastReadAt = 0L)

        val fallback: (String) -> String = { "Tome $it" }

        assertEquals(ComicVolumeCaption("Tome 1", 2021), buildSeriesVolumeCaption(t1, "008 Apprenti espion", fallback))
        assertEquals(ComicVolumeCaption("Tome 11", null), buildSeriesVolumeCaption(t11, "008 Apprenti espion", fallback))
        assertEquals(ComicVolumeCaption("Arctic-Nation", null), buildSeriesVolumeCaption(b2, "Blacksad", fallback))
        assertEquals(ComicVolumeCaption("Le Crystal des Elfes bleus", null), buildSeriesVolumeCaption(e1, "Elfes", fallback))

        val group = ComicSeriesGroup(
            seriesName = "008 Apprenti espion",
            isStandaloneBucket = false,
            items = listOf(t1, t9, t11),
        )
        assertEquals(609, group.totalPageCount)
        assertEquals("2021–2023", group.yearSpanLabel)
        assertEquals("2\u202F251", formatGroupedInt(2251))
    }

    @Test
    fun filtersOrphanedAndTrashedDriveComicRemnantsWhileKeepingLiveAndNamedStandalone() {
        fun galleryComic(
            storedName: String,
            notes: List<GalleryNote> = emptyList(),
            trashNoteCount: Int = 0,
            isLocal: Boolean = false,
            isStandalone: Boolean = false,
            driveCopyCount: Int = 1,
        ) = GalleryFile(
            storedName = storedName,
            path = if (isLocal) "/tmp/$storedName" else "",
            kind = GalleryKind.Other,
            name = null,
            description = null,
            legends = emptyList(),
            size = 1024L,
            noteCount = notes.size,
            addedAtMillis = 100L,
            isSealed = false,
            notes = notes,
            trashNoteCount = trashNoteCount,
            isLocal = isLocal,
            driveCopyCount = driveCopyCount,
            isStandalone = isStandalone,
        )

        val orphanRemnant = galleryComic("c7b3ea22-0474-4310-b7c8-2dea5a1f9826.cbr")
        val trashedOnly = galleryComic("11111111-1111-1111-1111-111111111111.cbz", trashNoteCount = 1)
        val liveNoteComic = galleryComic(
            "22222222-2222-2222-2222-222222222222.cbz",
            notes = listOf(GalleryNote(id = 42L, title = "Lectures")),
            isLocal = true,
        )
        val localStandalone = galleryComic(
            "33333333-3333-3333-3333-333333333333.cbz",
            isLocal = true,
            isStandalone = true,
        )
        val syncedNamedStandalone = galleryComic(
            "7fa8a024-b501-4f25-98e0-59bec1b89b05.cbz",
            isLocal = false,
            isStandalone = false,
            driveCopyCount = 1,
        )

        val snapshot = buildLibraryWorkspaceSnapshot(
            libraryFiles = listOf(orphanRemnant, trashedOnly, liveNoteComic, localStandalone, syncedNamedStandalone),
            externalEntries = emptyList(),
            externalSourceById = emptyMap(),
            externalCoverPaths = emptyMap(),
            comicStates = mapOf(
                orphanRemnant.storedName to ComicReadingStateEntity(storedName = orphanRemnant.storedName, titleOverride = null),
                trashedOnly.storedName to ComicReadingStateEntity(storedName = trashedOnly.storedName, titleOverride = "Trashed Comic"),
                syncedNamedStandalone.storedName to ComicReadingStateEntity(storedName = syncedNamedStandalone.storedName, titleOverride = "Pepper & Carrot"),
            ),
            comicPosterPaths = emptyMap(),
            standaloneOriginLabel = "Dans Médias",
        )

        assertEquals(
            setOf(liveNoteComic.storedName, localStandalone.storedName, syncedNamedStandalone.storedName),
            snapshot.items.map { it.storedName }.toSet(),
        )
        assertEquals(
            "Pepper & Carrot",
            snapshot.items.first { it.storedName == syncedNamedStandalone.storedName }.effectiveTitle,
        )
    }

    @Test
    fun cleansContinueSeriesTitlesAndBuildsCarouselWithAutoAdvanceAndDismiss() {
        assertEquals("Djinn", cleanContinueSeriesTitle("Djinn - Collection (Dufaux-Miralles) FR"))
        assertEquals("Elfes", cleanContinueSeriesTitle("Elfes T01-T35"))
        assertEquals("City Hunter", cleanContinueSeriesTitle("City Hunter - Édition de luxe (01-32) (Hojo) (2005)"))
        assertEquals("Torpedo", cleanContinueSeriesTitle("Torpedo (T01-T15+01HS)"))

        val djinn1 = externalComic("dj1", "Djinn - Collection (Dufaux-Miralles) FR/Djinn T01.cbz", page = 53, total = 54, isRead = true, lastReadAt = 100L)
        val djinn6 = externalComic("dj6", "Djinn - Collection (Dufaux-Miralles) FR/Djinn T06 Reedition 2021.cbz", page = 46, total = 54, isRead = false, lastReadAt = 500L)
        val djinn7 = externalComic("dj7", "Djinn - Collection (Dufaux-Miralles) FR/Djinn T07.cbz", page = 0, total = 54, isRead = false, lastReadAt = 0L)
        val mages1 = externalComic("mg1", "Mages T01-T13/Mages T01.cbz", page = 50, total = 50, isRead = true, lastReadAt = 200L)
        val mages2 = externalComic("mg2", "Mages T01-T13/Mages T02.cbz", page = 50, total = 50, isRead = true, lastReadAt = 300L)
        val mages3 = externalComic("mg3", "Mages T01-T13/Mages T03 Altherat.cbz", page = 0, total = 50, isRead = false, lastReadAt = 0L)
        val unreadSeries1 = externalComic("us1", "Thorgal T01-T10/Thorgal T01.cbz", page = 0, total = 48, isRead = false, lastReadAt = 0L)
        val unreadSeries2 = externalComic("us2", "Thorgal T01-T10/Thorgal T02.cbz", page = 0, total = 48, isRead = false, lastReadAt = 0L)

        val initial = buildContinueReadingCarousel(
            listOf(djinn1, djinn6, djinn7, mages1, mages2, mages3, unreadSeries1, unreadSeries2),
        )
        assertEquals(2, initial.size)
        // READING entry comes first and suppresses duplicate NEXT_IN_SERIES for the same series
        assertEquals(ComicContinueKind.READING, initial[0].kind)
        assertEquals("dj6", initial[0].item.storedName)
        assertEquals("Djinn", initial[0].seriesTitle)
        assertEquals("T06", initial[0].tomeBadge)
        assertEquals(1, initial[0].seriesReadCount)
        assertEquals(3, initial[0].seriesTotalCount)

        // Partially read series emits next unread issue
        assertEquals(ComicContinueKind.NEXT_IN_SERIES, initial[1].kind)
        assertEquals("mg3", initial[1].item.storedName)
        assertEquals("Mages", initial[1].seriesTitle)
        assertEquals("T03", initial[1].tomeBadge)
        assertEquals(2, initial[1].seriesReadCount)
        assertEquals(3, initial[1].seriesTotalCount)

        // Marking Djinn T06 read advances Djinn automatically to T07 (2/3 read)
        val djinn6Read = djinn6.copy(
            progress = djinn6.progress.copy(currentPage = 53, isRead = true),
            lastReadAt = 800L,
        )
        val advanced = buildContinueReadingCarousel(
            listOf(djinn1, djinn6Read, djinn7, mages1, mages2, mages3),
        )
        assertEquals(listOf("dj7", "mg3"), advanced.map { it.item.storedName })
        assertEquals(ComicContinueKind.NEXT_IN_SERIES, advanced[0].kind)
        assertEquals(2, advanced[0].seriesReadCount)

        // Dismiss hides an item until a strictly newer lastReadAt occurs
        val dismissed = mapOf(initial[0].id to 500L, initial[1].id to 300L)
        assertTrue(buildContinueReadingCarousel(listOf(djinn1, djinn6, djinn7, mages1, mages2, mages3), dismissed).isEmpty())

        val djinn6Reopened = djinn6.copy(lastReadAt = 900L)
        val restored = buildContinueReadingCarousel(listOf(djinn1, djinn6Reopened, djinn7, mages1, mages2, mages3), dismissed)
        assertEquals(listOf("dj6"), restored.map { it.item.storedName })

        // Permanent ignore hides the whole series even when a strictly newer read occurs
        val ignoredSeries = setOf(initial[0].ignoreKey)
        val afterIgnore = buildContinueReadingCarousel(
            listOf(djinn1, djinn6Reopened, djinn7, mages1, mages2, mages3),
            ignoredKeys = ignoredSeries,
        )
        assertEquals(listOf("mg3"), afterIgnore.map { it.item.storedName })
    }

    private fun externalComic(
        storedName: String,
        relativePath: String,
        page: Int,
        total: Int,
        isRead: Boolean,
        lastReadAt: Long,
    ) = ComicLibraryItem(
        storedName = storedName,
        path = "/Volumes/BD/BD/$relativePath",
        fileName = relativePath.substringAfterLast('/'),
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 1024L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "BD",
        noteTitleForGrouping = null,
        coverPosterPath = null,
        progress = ComicCardProgress(currentPage = page, pageCount = total, isRead = isRead),
        lastReadAt = lastReadAt,
        isExternal = true,
        externalSourceId = "src_test",
        externalRelativePath = relativePath,
    )

    @Test
    fun infersLeadingIssuesAndSortsAlbumsNumericallyInFolderView() {
        assertEquals(null to "25", inferComicSeriesAndIssue("T25 - La Guerre des ombres.pdf"))
        assertEquals(null to "23", inferComicSeriesAndIssue("T23.pdf"))
        assertEquals(null to "6", inferComicSeriesAndIssue("06 Le sixième doigt du Pendjab.cbz"))
        assertEquals(null to "1", inferComicSeriesAndIssue("01 - Nécron.cbr"))

        val t32 = externalComic("g32", "La Geste/La geste - 32 - Et la Hache.cbz", 0, 56, false, 0L).copy(
            comicInfo = com.melanoxy.noteelus.core.platform.ComicBookMetadata(
                title = "Et La Hache Passe",
                series = "Geste Des Chevaliers Dragons (La)",
                number = "32",
            ),
        )
        val t29 = externalComic("g29", "La Geste/La Geste - T29 - Les Soeurs.cbz", 0, 56, false, 0L)
        val t25 = externalComic("g25", "La Geste/T25 - La Guerre des ombres.pdf", 0, 56, false, 0L)
        val t30 = externalComic("g30", "La Geste/T30 - L'Ancienne.pdf", 0, 56, false, 0L)
        val t26 = externalComic("g26", "La Geste/T26 - Nous ne nous reverrons jamais.pdf", 0, 56, false, 0L)

        val entries = buildComicFolderView(
            items = listOf(t32, t29, t25, t30, t26),
            currentPath = listOf("La Geste"),
            sort = ComicLibrarySort.RECENT,
        )
        assertEquals(
            listOf("g25", "g26", "g29", "g30", "g32"),
            entries.map { (it as ComicBrowseEntry.Album).item.storedName },
        )
    }

    @Test
    fun folderViewSortingSatisfiesTimSortContractAcrossMixedEntries() {
        val mixed = buildList {
            // Mix of Subfolders, Series (2+ items), numbered Albums, and unnumbered Albums
            repeat(15) { i ->
                add(externalComic("sub_${i}_a", "Folder_$i/Sub/T01.cbz", 0, 48, false, 0L))
                add(externalComic("sub_${i}_b", "Folder_$i/Sub/T02.cbz", 0, 48, false, 0L))
                add(externalComic("ser_${i}_a", "Series_${('A' + (i % 26))}$i/T01.cbz", 0, 48, false, 0L))
                add(externalComic("ser_${i}_b", "Series_${('A' + (i % 26))}$i/T02.cbz", 0, 48, false, 0L))
                add(externalComic("num_$i", "Zebra_$i - T${(i + 1).toString().padStart(2, '0')}.cbz", 0, 48, false, 0L))
                add(externalComic("unnum_$i", "Alpha_$i OneShot.cbz", 0, 48, false, 0L))
                // Also inside a shared subfolder
                add(externalComic("in_sub_$i", "Mixed/Sub_$i/Deep/T01.cbz", 0, 48, false, 0L))
                add(externalComic("in_ser_${i}_a", "Mixed/Ser_$i/T01.cbz", 0, 48, false, 0L))
                add(externalComic("in_ser_${i}_b", "Mixed/Ser_$i/T02.cbz", 0, 48, false, 0L))
                add(externalComic("in_num_$i", "Mixed/Zebra_$i - T${(i + 1).toString().padStart(2, '0')}.cbz", 0, 48, false, 0L))
                add(externalComic("in_unnum_$i", "Mixed/Alpha_$i OneShot.cbz", 0, 48, false, 0L))
            }
        }
        val rng = kotlin.random.Random(42)
        val shuffled = mixed.shuffled(rng)
        for (sort in ComicLibrarySort.entries) {
            val root = buildComicFolderView(shuffled, emptyList(), sort)
            assertTrue(root.isNotEmpty())
            val sub = buildComicFolderView(shuffled, listOf("Mixed"), sort)
            assertTrue(sub.isNotEmpty())
        }
    }

    @Test
    fun continueCarouselSelectionFollowsExactIdStoredNameAndSeries() {
        val alpha1 = comic("a1", "Alpha T01.cbz", 0, 50, false, 100L).copy(
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = "Alpha/Alpha T01.cbz",
        )
        val beta1 = comic("b1", "Beta T01.cbz", 0, 50, false, 100L).copy(
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = "Beta/Beta T01.cbz",
        )
        val nains16 = comic("n16", "Nains T16.cbz", 0, 56, false, 100L).copy(
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = "Nains/Nains T16.cbz",
        )
        val nains17 = comic("n17", "Nains T17.cbz", 0, 56, false, 100L).copy(
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = "Nains/Nains T17.cbz",
        )

        val eAlpha = ComicContinueEntry("item:a1", alpha1, ComicContinueKind.READING, "Alpha", "T1", 0, 1, 100L, listOf(alpha1), "item:a1")
        val eBeta = ComicContinueEntry("item:b1", beta1, ComicContinueKind.READING, "Beta", "T1", 0, 1, 90L, listOf(beta1), "item:b1")
        val eNainsNext = ComicContinueEntry("series:src1|nains", nains16, ComicContinueKind.NEXT_IN_SERIES, "Nains", "T16", 4, 25, 80L, listOf(nains16, nains17), "series:src1|nains")

        // 1. Exact entryId keeps index 2 when returning with unchanged list.
        val sel = eNainsNext.toSelection()
        assertEquals(2, resolveContinueCarouselIndex(listOf(eAlpha, eBeta, eNainsNext), sel))

        // 2. storedName fallback follows NEXT_IN_SERIES promoted to READING at index 0.
        val eNainsReading = eNainsNext.copy(id = "item:n16", kind = ComicContinueKind.READING, lastReadAt = 200L)
        assertEquals(0, resolveContinueCarouselIndex(listOf(eNainsReading, eAlpha, eBeta), sel))

        // 3. ignoreKey fallback follows the same series after tome is marked read and next tome takes index 0.
        val eNains17 = eNainsNext.copy(item = nains17, tomeBadge = "T17", seriesReadCount = 5, lastReadAt = 250L)
        assertEquals(0, resolveContinueCarouselIndex(listOf(eNains17, eAlpha, eBeta), sel))

        // 4. Returns -1 when selected entry is absent (dismissed/ignored).
        assertEquals(-1, resolveContinueCarouselIndex(listOf(eAlpha, eBeta), sel))

        // 5. continueSelectionForItem produces matching storedName & ignoreKey for external series items.
        val fromGrid = continueSelectionForItem(nains16)
        assertEquals("n16", fromGrid.storedName)
        assertEquals("series:src1|nains", fromGrid.ignoreKey)
        assertEquals(2, resolveContinueCarouselIndex(listOf(eAlpha, eBeta, eNainsNext), fromGrid))
    }

    @Test
    fun inProgressFilterAndCountsIncludePartiallyReadSeries() {
        val djinn1 = comic("d1", "Djinn T01.cbz", 50, 50, true, 100L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Djinn/Djinn T01.cbz")
        val djinn6 = comic("d6", "Djinn T06.cbz", 20, 54, false, 300L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Djinn/Djinn T06.cbz")
        val djinn7 = comic("d7", "Djinn T07.cbz", 0, 54, false, 0L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Djinn/Djinn T07.cbz")

        val nains1 = comic("n1", "Nains T01.cbz", 56, 56, true, 200L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Nains/Nains T01.cbz")
        val nains2 = comic("n2", "Nains T02.cbz", 0, 56, false, 0L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Nains/Nains T02.cbz")
        val nains3 = comic("n3", "Nains T03.cbz", 0, 56, false, 0L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Nains/Nains T03.cbz")

        val blacksad1 = comic("b1", "Blacksad T01.cbz", 48, 48, true, 50L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Blacksad/Blacksad T01.cbz")
        val blacksad2 = comic("b2", "Blacksad T02.cbz", 48, 48, true, 60L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Blacksad/Blacksad T02.cbz")

        val thorgal1 = comic("t1", "Thorgal T01.cbz", 0, 48, false, 0L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Thorgal/Thorgal T01.cbz")
        val thorgal2 = comic("t2", "Thorgal T02.cbz", 0, 48, false, 0L).copy(isExternal = true, externalSourceId = "s", externalRelativePath = "Thorgal/Thorgal T02.cbz")

        val all = listOf(djinn1, djinn6, djinn7, nains1, nains2, nains3, blacksad1, blacksad2, thorgal1, thorgal2)

        assertEquals(2, computeComicLibraryCounts(all).reading)
        val inProg = inProgressComicItems(all)
        assertEquals(listOf("d6", "n2"), inProg.map { it.storedName })
        assertEquals(listOf("d6", "n2"), filterComicLibrary(all, ComicLibraryFilter.READING, "").map { it.storedName })

        val seriesItems = inProgressSeriesItems(all)
        assertEquals(setOf("d1", "d6", "d7", "n1", "n2", "n3"), seriesItems.map { it.storedName }.toSet())
    }

    @Test
    fun resolvesIgnoredContinueEntriesForSeriesItemsAndMissingKeys() {
        val nains1 = comic("n1", "Nains T01.cbz", 55, 56, true, 100L).copy(
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = "Nains/Nains T01.cbz",
            coverPosterPath = "/tmp/n1.jpg",
        )
        val nains2 = comic("n2", "Nains T02.cbz", 10, 56, false, 200L).copy(
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = "Nains/Nains T02.cbz",
        )
        val solo = comic("solo1", "Blacksad One Shot.cbz", 12, 48, false, 300L).copy(
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = "Blacksad One Shot.cbz",
            coverPosterPath = "/tmp/solo.jpg",
        )

        val resolved = resolveIgnoredContinueEntries(
            ignoredKeys = setOf("series:src1|nains", "item:solo1", "series:src1|deleted_series"),
            items = listOf(nains1, nains2, solo),
        )
        assertEquals(3, resolved.size)
        val soloRow = resolved.first { it.ignoreKey == "item:solo1" }
        assertEquals("Blacksad One Shot", soloRow.title)
        assertEquals("/tmp/solo.jpg", soloRow.coverPosterPath)
        assertFalse(soloRow.isMissing)

        val seriesRow = resolved.first { it.ignoreKey == "series:src1|nains" }
        assertEquals("Nains", seriesRow.title)
        assertEquals("1 / 2", seriesRow.subtitle)
        assertEquals("/tmp/n1.jpg", seriesRow.coverPosterPath)
        assertFalse(seriesRow.isMissing)

        val missingRow = resolved.first { it.ignoreKey == "series:src1|deleted_series" }
        assertTrue(missingRow.isMissing)
    }

    @Test
    fun buildsIndividualSemanticInputsForStandaloneAlbums() {
        val soloA = comic("sa", "Reborn (Mark Millar).cbr", 0, 120, false, 0L)
        val soloB = comic("sb", "Shibumi.cbz", 0, 80, false, 0L)
        val s1 = comic("s1", "Elfes T01.cbz", 0, 56, false, 0L)
        val s2 = comic("s2", "Elfes T02.cbz", 0, 56, false, 0L)

        val inputs = buildComicSemanticSeriesInputs(
            items = listOf(soloA, soloB, s1, s2),
            standaloneLabel = "Albums seuls",
            includeInteriorPages = false,
            comicOpener = com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener,
            externalAccess = com.melanoxy.noteelus.core.platform.UnsupportedComicExternalFolderAccess,
            externalEntryByUniqueKey = emptyMap(),
            externalSourceById = emptyMap(),
        )
        val keys = inputs.map { it.seriesKey }.toSet()
        assertEquals(
            setOf("series|Elfes", "album|${soloA.uniqueKey}", "album|${soloB.uniqueKey}"),
            keys,
        )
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

    @Test
    fun matchesIgnoredExternalSeriesAcrossDifferentSourceIds() {
        val ignored = setOf("series:src_mac_usb|bd/adulte/compilation")
        assertTrue(isContinueKeyIgnored("series:src_mac_usb|bd/adulte/compilation", ignored))
        assertTrue(isContinueKeyIgnored("series:src_ipad_cloud|bd/adulte/compilation", ignored))
        assertTrue(!isContinueKeyIgnored("series:src_ipad_cloud|bd/autre", ignored))
        assertTrue(!isContinueKeyIgnored("series:int|compilation", ignored))
    }

    @Test
    fun treatsFolderWithOnlySingleComicSubfoldersAsSeriesAndMultiComicSubfolderAsCollection() {
        fun extComic(id: String, relPath: String) = ComicLibraryItem(
            storedName = id,
            path = "/bd/$relPath",
            fileName = relPath.substringAfterLast('/'),
            displayCaption = null,
            format = ComicFormat.CBZ,
            sizeBytes = 1024L,
            isOnlineOnly = false,
            isSealed = false,
            sealedContainerUuid = null,
            originLabel = "BD",
            noteTitleForGrouping = null,
            coverPosterPath = null,
            progress = ComicCardProgress(),
            lastReadAt = 0L,
            isExternal = true,
            externalSourceId = "src1",
            externalRelativePath = relPath,
        )

        val talion = listOf(
            extComic("t1", "Talion.T01.T02.T03/Talion.T01.Racine.2022.cbz"),
            extComic("t2", "Talion.T01.T02.T03/Talion.T02.Veines.2022.cbz"),
            extComic("t3", "Talion.T01.T02.T03/Talion T03 Coeur 2023/Talion.T03.Coeur.2023.cbz"),
        )
        val collection = listOf(
            extComic("b1", "Batman/Year One/01.cbz"),
            extComic("b2", "Batman/Year One/02.cbz"),
            extComic("b3", "Batman/Long Halloween/Single/01.cbz"),
        )

        val entries = buildComicFolderView(talion + collection, currentPath = emptyList(), sort = ComicLibrarySort.TITLE_AZ)

        val talionEntry = entries.first { it.sortTitle == "Talion.T01.T02.T03" }
        assertTrue(talionEntry is ComicBrowseEntry.Series, "Expected Series for Talion, got $talionEntry")
        assertEquals(3, talionEntry.group.items.size)

        val batmanEntry = entries.first { it.sortTitle == "Batman" }
        assertTrue(batmanEntry is ComicBrowseEntry.Subfolder, "Expected Subfolder for Batman, got $batmanEntry")
        assertEquals(2, batmanEntry.node.directSubfolderCount)
    }

    @Test
    fun buildsSeriesVolumeEntriesWithGapDetectionAndEdgeCases() {
        fun vol(id: String, fileName: String, series: String = "Test", issue: String? = null, title: String? = null) =
            ComicLibraryItem(
                storedName = id,
                path = "/bd/$fileName",
                fileName = fileName,
                displayCaption = null,
                format = ComicFormat.CBZ,
                sizeBytes = 1024L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "BD",
                noteTitleForGrouping = series,
                coverPosterPath = null,
                progress = ComicCardProgress(
                    titleOverride = title,
                    seriesOverride = series,
                    issueNumberOverride = issue,
                ),
            )

        fun keys(entries: List<ComicSeriesVolumeEntry>) = entries.map {
            when (it) {
                is ComicSeriesVolumeEntry.Owned -> "owned:${it.item.storedName}"
                is ComicSeriesVolumeEntry.Missing -> "missing:${it.issueNumber}:${it.titleHint.orEmpty()}"
            }
        }

        // 1. Leading gap (#2, #3, #4, HS -> Missing(1) before #2, HS stays at end)
        val leadingGroup = groupComicsIntoSeries(
            listOf(
                vol("v2", "Janice T02.cbz", "Janice", issue = "2"),
                vol("v3", "Janice T03.cbz", "Janice", issue = "3"),
                vol("v4", "Janice T04.cbz", "Janice", issue = "4"),
                vol("hs", "Janice HS.cbz", "Janice", issue = null, title = "HS - Les Carnets secrets"),
            ),
            "Standalone",
        ).single()
        assertEquals(
            listOf("missing:1:", "owned:v2", "owned:v3", "owned:v4", "owned:hs"),
            keys(buildSeriesVolumeEntries(leadingGroup)),
        )

        // 2. Interior gap (#1, #2, #4, #5 -> Missing(3) between #2 and #4)
        val interiorGroup = groupComicsIntoSeries(
            listOf(
                vol("v1", "S T01.cbz", "S", issue = "1"),
                vol("v2", "S T02.cbz", "S", issue = "2"),
                vol("v4", "S T04.cbz", "S", issue = "4"),
                vol("v5", "S T05.cbz", "S", issue = "5"),
            ),
            "Standalone",
        ).single()
        assertEquals(
            listOf("owned:v1", "owned:v2", "missing:3:", "owned:v4", "owned:v5"),
            keys(buildSeriesVolumeEntries(interiorGroup)),
        )

        // 3. Complete series (#1, #2, #3 -> no missing entries)
        val completeGroup = groupComicsIntoSeries(
            listOf(
                vol("v1", "C T01.cbz", "C", issue = "1"),
                vol("v2", "C T02.cbz", "C", issue = "2"),
                vol("v3", "C T03.cbz", "C", issue = "3"),
            ),
            "Standalone",
        ).single()
        assertEquals(
            listOf("owned:v1", "owned:v2", "owned:v3"),
            keys(buildSeriesVolumeEntries(completeGroup)),
        )

        // 4. Tome 0 & fractional (#0, #1.5, #3 -> #0, Missing(1), #1.5, Missing(2), #3)
        val fracGroup = groupComicsIntoSeries(
            listOf(
                vol("v0", "F T00.cbz", "F", issue = "0"),
                vol("v15", "F T01.5.cbz", "F", issue = "1.5"),
                vol("v3", "F T03.cbz", "F", issue = "3"),
            ),
            "Standalone",
        ).single()
        assertEquals(
            listOf("owned:v0", "missing:1:", "owned:v15", "missing:2:", "owned:v3"),
            keys(buildSeriesVolumeEntries(fracGroup)),
        )

        // 5. Letter suffixes (#1, #2a, #2b, #3 -> no Missing(2))
        val suffixGroup = groupComicsIntoSeries(
            listOf(
                vol("v1", "L T01.cbz", "L", issue = "1"),
                vol("v2a", "L T02a.cbz", "L", issue = "2a"),
                vol("v2b", "L T02b.cbz", "L", issue = "2b"),
                vol("v3", "L T03.cbz", "L", issue = "3"),
            ),
            "Standalone",
        ).single()
        assertTrue(buildSeriesVolumeEntries(suffixGroup).none { it is ComicSeriesVolumeEntry.Missing })

        // 6. Omnibus/Integrale range (T01-T03, T04 -> no Missing(2) or Missing(3))
        val omnibusGroup = groupComicsIntoSeries(
            listOf(
                vol("int13", "O Integrale T01-T03.cbz", "O", issue = "1", title = "Integrale T01-T03"),
                vol("v4", "O T04.cbz", "O", issue = "4"),
            ),
            "Standalone",
        ).single()
        assertEquals(
            listOf("owned:int13", "owned:v4"),
            keys(buildSeriesVolumeEntries(omnibusGroup)),
        )

        // 7. High-number partial run (#500, #501, #503 -> skips 1..499, emits Missing(502))
        val highGroup = groupComicsIntoSeries(
            listOf(
                vol("v500", "H T500.cbz", "H", issue = "500"),
                vol("v501", "H T501.cbz", "H", issue = "501"),
                vol("v503", "H T503.cbz", "H", issue = "503"),
            ),
            "Standalone",
        ).single()
        assertEquals(
            listOf("owned:v500", "owned:v501", "missing:502:", "owned:v503"),
            keys(buildSeriesVolumeEntries(highGroup)),
        )

        // 8. Bogus 4-digit year (#1, #2, #2021 -> no bogus gaps)
        val yearGroup = groupComicsIntoSeries(
            listOf(
                vol("v1", "Y T01.cbz", "Y", issue = "1"),
                vol("v2", "Y T02.cbz", "Y", issue = "2"),
                vol("v2021", "Y 2021.cbz", "Y", issue = "2021"),
            ),
            "Standalone",
        ).single()
        assertTrue(buildSeriesVolumeEntries(yearGroup).none { it is ComicSeriesVolumeEntry.Missing })

        // 9. Standalone bucket -> no missing entries
        val standaloneGroup = ComicSeriesGroup(
            seriesName = "Standalone",
            isStandaloneBucket = true,
            items = listOf(
                vol("s2", "OneShot T02.cbz", "OneShot", issue = "2"),
                vol("s4", "Other T04.cbz", "Other", issue = "4"),
            ),
        )
        assertTrue(buildSeriesVolumeEntries(standaloneGroup).none { it is ComicSeriesVolumeEntry.Missing })

        // 10. Reading order missing hints merge cleanly and ignore other series
        val roMissing = listOf(
            ComicReadingOrderEntryDto("ro1", null, "Janice", "1", "Premiers pas"),
            ComicReadingOrderEntryDto("ro5", null, "Janice", "5", "Suite a paraitre"),
            ComicReadingOrderEntryDto("roOther", null, "OtherSeries", "1", "Should be ignored"),
        )
        assertEquals(
            listOf("missing:1:Premiers pas", "owned:v2", "owned:v3", "owned:v4", "missing:5:Suite a paraitre", "owned:hs"),
            keys(buildSeriesVolumeEntries(leadingGroup, readingOrderMissingEntries = roMissing)),
        )
    }
}
