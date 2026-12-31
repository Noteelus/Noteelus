package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.core.platform.ComicExternalFileEntry
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalScanResult
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.core.platform.ComicPageEntry
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.ComicPageType
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.data.lan.ComicLanCatalogPayload
import com.melanoxy.noteelus.data.lan.ComicLanCatalogResult
import com.melanoxy.noteelus.data.lan.ComicLanClient
import com.melanoxy.noteelus.data.lan.ComicLanEndpoint
import com.melanoxy.noteelus.data.lan.ComicLanEntryDto
import com.melanoxy.noteelus.data.lan.ComicLanOpenResponse
import com.melanoxy.noteelus.data.lan.ComicLanPingResponse
import com.melanoxy.noteelus.data.lan.ComicLanPingResult
import com.melanoxy.noteelus.data.lan.ComicLanSourceDto
import com.melanoxy.noteelus.data.lan.UnavailableComicLanHost
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ComicLibraryShard2ChallengerTest {

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun dummyImage(seed: Int, width: Int = 180, height: Int = 260): ComicPageImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.paint = GradientPaint(
                0f,
                0f,
                Color((30 + seed * 37) % 255, (70 + seed * 53) % 255, 180),
                width.toFloat(),
                height.toFloat(),
                Color(210, (50 + seed * 29) % 255, (90 + seed * 41) % 255),
            )
            g.fillRect(0, 0, width, height)
            g.color = Color.WHITE
            g.fillRect(width / 5, height / 5, width / 3, height / 4)
        } finally {
            g.dispose()
        }
        val raw = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        return requireNotNull(decodeComicImageBitmap(raw))
    }

    private fun dummyJpegBytes(seed: Int = 1, width: Int = 120, height: Int = 180): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color((40 + seed * 31) % 255, 110, 190)
            g.fillRect(0, 0, width, height)
        } finally {
            g.dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    private fun extItem(
        key: String,
        relPath: String,
        sourceId: String? = "src_1",
        originLabel: String = "BD",
        series: String? = null,
        issue: String? = null,
        isRead: Boolean = false,
        isFavorite: Boolean = false,
        coverPosterPath: String? = null,
        writer: String? = null,
        year: Int? = null,
        lastReadAt: Long = 0L,
        updatedAtMillis: Long = 1_700_000_000_000L,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = key,
        path = "/root/$relPath",
        fileName = relPath.substringAfterLast('/').substringAfterLast('\\').ifBlank { "$key.cbz" },
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 10_000L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = originLabel,
        noteTitleForGrouping = null,
        coverPosterPath = coverPosterPath,
        progress = ComicCardProgress(
            currentPage = if (isRead) 49 else 0,
            pageCount = 50,
            isRead = isRead,
            isFavorite = isFavorite,
            seriesOverride = series,
            issueNumberOverride = issue,
            writerOverride = writer,
            yearOverride = year,
        ),
        lastReadAt = lastReadAt,
        updatedAtMillis = updatedAtMillis,
        isExternal = true,
        externalSourceId = sourceId,
        externalRelativePath = relPath,
    )

    private fun internalItem(
        key: String,
        title: String,
        series: String? = null,
        issue: String? = null,
        isRead: Boolean = false,
    ): ComicLibraryItem = ComicLibraryItem(
        storedName = key,
        path = "/internal/$key.cbz",
        fileName = "$title.cbz",
        displayCaption = title,
        format = ComicFormat.CBZ,
        sizeBytes = 10_000L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "Notes",
        noteTitleForGrouping = series,
        coverPosterPath = null,
        progress = ComicCardProgress(
            currentPage = if (isRead) 49 else 0,
            pageCount = 50,
            isRead = isRead,
            seriesOverride = series,
            issueNumberOverride = issue,
            titleOverride = title,
        ),
        isExternal = false,
    )

    private fun assertNonBlankPng(pngBytes: ByteArray, label: String, minDistinct: Int = 6) {
        assertTrue(pngBytes.isNotEmpty(), "$label PNG must not be empty")
        val img = ImageIO.read(ByteArrayInputStream(pngBytes))
        assertTrue(img != null && img.width > 0 && img.height > 0, "$label image must decode")
        val distinctColors = HashSet<Int>()
        val stepX = (img.width / 32).coerceAtLeast(1)
        val stepY = (img.height / 32).coerceAtLeast(1)
        for (y in 0 until img.height step stepY) {
            for (x in 0 until img.width step stepX) {
                distinctColors += img.getRGB(x, y)
            }
        }
        assertTrue(distinctColors.size >= minDistinct, "$label rendered frame looks blank (distinctColors=${distinctColors.size})")
    }

    // -------------------------------------------------------------------------
    // Reference implementations (verbatim pre-optimization logic) for differential checks
    // -------------------------------------------------------------------------

    private fun refHasMultipleExternalSources(items: List<ComicLibraryItem>): Boolean =
        items.asSequence()
            .filter { it.isExternal }
            .mapNotNull { it.externalSourceId }
            .distinct()
            .take(2)
            .count() > 1

    private fun refExternalItemFolderSegments(
        item: ComicLibraryItem,
        includeOriginPrefix: Boolean,
    ): List<String> {
        val rawRel = item.externalRelativePath.orEmpty()
        val parts = rawRel.split('/', '\\').filter { it.isNotBlank() }
        val folderParts = if (parts.size > 1) parts.dropLast(1) else emptyList()
        return if (includeOriginPrefix && item.originLabel.isNotBlank()) {
            listOf(item.originLabel) + folderParts
        } else {
            folderParts
        }
    }

    private fun refItemsInsideComicFolder(
        items: List<ComicLibraryItem>,
        folderPath: List<String>,
    ): List<ComicLibraryItem> {
        if (folderPath.isEmpty()) return emptyList()
        val multiSource = refHasMultipleExternalSources(items)
        return items.filter { item ->
            if (!item.isExternal) return@filter false
            val segments = refExternalItemFolderSegments(item, multiSource)
            segments.size >= folderPath.size && folderPath.indices.all { idx ->
                segments[idx].equals(folderPath[idx], ignoreCase = true)
            }
        }
    }

    private fun refResolveSeriesParentFolderPath(
        group: ComicSeriesGroup,
        allItems: List<ComicLibraryItem>,
    ): List<String> {
        val multiSource = refHasMultipleExternalSources(allItems)
        val segmentLists = group.items
            .filter { it.isExternal }
            .map { refExternalItemFolderSegments(it, multiSource) }
            .filter { it.isNotEmpty() }
        if (segmentLists.isEmpty()) return emptyList()

        val first = segmentLists.first()
        var prefixLen = first.size
        for (i in 1 until segmentLists.size) {
            val other = segmentLists[i]
            var match = 0
            val limit = minOf(prefixLen, other.size)
            while (match < limit && first[match].equals(other[match], ignoreCase = true)) {
                match++
            }
            prefixLen = match
            if (prefixLen == 0) return emptyList()
        }
        val commonPath = first.take(prefixLen)
        val groupKeys = group.items.mapTo(HashSet()) { it.uniqueKey }
        fun startsWithCommonPath(segments: List<String>): Boolean {
            if (segments.size < commonPath.size) return false
            for (i in commonPath.indices) {
                if (!segments[i].equals(commonPath[i], ignoreCase = true)) return false
            }
            return true
        }
        return if (group.items.size == 1) {
            val hasSiblingInCommonPath = allItems.any { item ->
                item.isExternal &&
                    item.uniqueKey !in groupKeys &&
                    startsWithCommonPath(refExternalItemFolderSegments(item, multiSource))
            }
            if (hasSiblingInCommonPath) commonPath else commonPath.dropLast(1)
        } else {
            val hasSiblingSubfolderInCommonPath = allItems.any { item ->
                if (!item.isExternal || item.uniqueKey in groupKeys) return@any false
                val segs = refExternalItemFolderSegments(item, multiSource)
                segs.size > commonPath.size && startsWithCommonPath(segs)
            }
            if (hasSiblingSubfolderInCommonPath) commonPath else commonPath.dropLast(1)
        }
    }

    private val refIssueComparator: Comparator<ComicLibraryItem> = Comparator { a, b ->
        val na = a.effectiveIssueNumber?.toDoubleOrNull()?.takeIf { it.isFinite() }
        val nb = b.effectiveIssueNumber?.toDoubleOrNull()?.takeIf { it.isFinite() }
        when {
            na != null && nb != null && na != nb -> na.compareTo(nb)
            na != null && nb == null -> -1
            na == null && nb != null -> 1
            else -> ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
        }
    }

    private fun refBuildComicFolderView(
        items: List<ComicLibraryItem>,
        currentPath: List<String>,
        sort: ComicLibrarySort,
    ): List<ComicBrowseEntry> {
        if (items.isEmpty()) return emptyList()
        val hasMultipleExternalSources = refHasMultipleExternalSources(items)
        val internalSeriesCounts = HashMap<String, Pair<String, Int>>()
        for (item in items) {
            if (item.isExternal) continue
            val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val key = series.lowercase()
            val prev = internalSeriesCounts[key]
            internalSeriesCounts[key] = if (prev == null) series to 1 else prev.first to (prev.second + 1)
        }

        data class FolderBucket(
            val displayName: String,
            val subCounts: HashMap<String, Int> = HashMap(),
            val subHasDeeperSubfolder: HashSet<String> = HashSet(),
            val items: MutableList<ComicLibraryItem> = ArrayList(),
        )

        val directAlbums = ArrayList<ComicBrowseEntry.Album>()
        val childBuckets = LinkedHashMap<String, FolderBucket>()
        val depth = currentPath.size

        for (item in items) {
            val segments: List<String> = if (item.isExternal) {
                refExternalItemFolderSegments(item, hasMultipleExternalSources)
            } else {
                val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
                val info = series?.let { internalSeriesCounts[it.lowercase()] }
                if (info != null && info.second >= 2) listOf(info.first) else emptyList()
            }
            if (segments.size < depth) continue
            var prefixMatches = true
            for (i in 0 until depth) {
                if (!segments[i].equals(currentPath[i], ignoreCase = true)) {
                    prefixMatches = false
                    break
                }
            }
            if (!prefixMatches) continue

            if (segments.size == depth) {
                directAlbums += ComicBrowseEntry.Album(item)
            } else {
                val childName = segments[depth]
                val childKey = childName.lowercase()
                val bucket = childBuckets.getOrPut(childKey) { FolderBucket(displayName = childName) }
                bucket.items += item
                if (segments.size > depth + 1) {
                    val subKey = segments[depth + 1].lowercase()
                    bucket.subCounts[subKey] = (bucket.subCounts[subKey] ?: 0) + 1
                    if (segments.size > depth + 2) {
                        bucket.subHasDeeperSubfolder += subKey
                    }
                }
            }
        }

        val entries = ArrayList<ComicBrowseEntry>(childBuckets.size + directAlbums.size)
        for ((_, bucket) in childBuckets) {
            val sortedItems = bucket.items.sortedWith(refIssueComparator)
            val realSubfolderCount = bucket.subCounts.count { (subKey, count) ->
                subKey in bucket.subHasDeeperSubfolder || count >= 2
            }
            when {
                realSubfolderCount > 0 -> {
                    entries += ComicBrowseEntry.Subfolder(
                        ComicFolderNode(
                            path = currentPath + bucket.displayName,
                            name = bucket.displayName,
                            directSubfolderCount = bucket.subCounts.size,
                            items = sortedItems,
                        ),
                    )
                }
                sortedItems.size >= 2 -> {
                    entries += ComicBrowseEntry.Series(
                        group = ComicSeriesGroup(
                            seriesName = bucket.displayName,
                            isStandaloneBucket = false,
                            items = sortedItems,
                        ),
                        folderPath = currentPath + bucket.displayName,
                    )
                }
                sortedItems.size == 1 -> {
                    entries += ComicBrowseEntry.Album(sortedItems.first())
                }
            }
        }
        entries.addAll(directAlbums)

        if (entries.size <= 1) return entries
        val isSubfolderView = currentPath.isNotEmpty()
        fun entryTier(entry: ComicBrowseEntry): Int = when (entry) {
            is ComicBrowseEntry.Subfolder -> 0
            is ComicBrowseEntry.Series -> 1
            is ComicBrowseEntry.Album -> if (isSubfolderView) 2 else 1
        }
        fun compareFallback(a: ComicBrowseEntry, b: ComicBrowseEntry): Int {
            val cmpTier = entryTier(a).compareTo(entryTier(b))
            if (cmpTier != 0) return cmpTier
            if (isSubfolderView && a is ComicBrowseEntry.Album && b is ComicBrowseEntry.Album) {
                return refIssueComparator.compare(a.item, b.item)
            }
            return ComicEntryNaturalComparator.compare(a.sortTitle, b.sortTitle)
        }
        return entries.sortedWith { a, b ->
            when (sort) {
                ComicLibrarySort.RECENT -> {
                    val cmpRecent = b.lastReadAt.compareTo(a.lastReadAt)
                    if (cmpRecent != 0) cmpRecent
                    else {
                        val cmpFav = b.isFavorite.compareTo(a.isFavorite)
                        if (cmpFav != 0) cmpFav
                        else compareFallback(a, b)
                    }
                }
                ComicLibrarySort.UPDATED -> {
                    val cmpUpdated = b.latestUpdatedAtMillis.compareTo(a.latestUpdatedAtMillis)
                    if (cmpUpdated != 0) cmpUpdated
                    else compareFallback(a, b)
                }
                ComicLibrarySort.TITLE_AZ -> compareFallback(a, b)
                ComicLibrarySort.PROGRESS -> {
                    val cmpProg = b.progressFraction.compareTo(a.progressFraction)
                    if (cmpProg != 0) cmpProg
                    else compareFallback(a, b)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Probe 1: ComicLibraryModels differential checks & lazy coherence
    // -------------------------------------------------------------------------

    @Test
    fun differentialProbesMatchReferenceOnWindowsConsecutiveSlashesNestedAndMultiSourceCollisions() {
        val singleSourceWeirdPaths = listOf(
            extItem("k1", """///Univers\\  \\\Sous-Dossier//Elfes\\T01.cbz///  """, originLabel = "NAS", series = "Elfes", issue = "1", isRead = true, lastReadAt = 100L),
            extItem("k2", """Univers\Sous-Dossier\Elfes\T02.cbz""", originLabel = "NAS", series = "Elfes", issue = "2", isFavorite = true),
            extItem("k3", """Univers/Sous-Dossier/OneShot.cbz""", originLabel = "NAS", series = "OneShot"),
            extItem("k4", """////RootOnly.cbz\\\""", originLabel = "NAS"),
            extItem("k5", """   /  \\  """, originLabel = "NAS"),
            extItem("k6", "", originLabel = "NAS"),
            extItem("k7", """A//B//C//D//E//T01.cbz""", originLabel = "NAS", series = "Deep", issue = "1"),
            extItem("k8", """a/b/c/d/e/T02.cbz""", originLabel = "NAS", series = "Deep", issue = "2"),
            extItem("k9", """SingleSub/OnlyOne.cbz""", originLabel = "NAS"),
        )

        val multiSourceWeirdPaths = listOf(
            extItem("m1", """Marvel\\X-Men\\T01.cbz""", sourceId = "s1", originLabel = "USB", series = "X-Men", issue = "1"),
            extItem("m2", """Marvel/X-Men/T02.cbz""", sourceId = "s1", originLabel = "USB", series = "X-Men", issue = "2"),
            extItem("m3", """Marvel\\Spider-Man\\T01.cbz""", sourceId = "s2", originLabel = "NAS", series = "Spider-Man", issue = "1"),
            // Collision: source s3 has same originLabel "NAS" as s2!
            extItem("m4", """Marvel/Spider-Man/T02.cbz""", sourceId = "s3", originLabel = "NAS", series = "Spider-Man", issue = "2"),
            // Collision: source s4 has blank originLabel, with top folder named "NAS"
            extItem("m5", """NAS///Marvel//Thor//T01.cbz""", sourceId = "s4", originLabel = "", series = "Thor", issue = "1"),
            extItem("m6", """NAS\\Marvel\\Thor\\T02.cbz""", sourceId = "s4", originLabel = "   ", series = "Thor", issue = "2"),
            // Item with originLabel = "USB" and no subfolder in relativePath
            extItem("m7", """RootAlbum.cbz""", sourceId = "s1", originLabel = "USB"),
            // Item with blank originLabel and folder "USB"
            extItem("m8", """USB/OtherAlbum.cbz""", sourceId = "s4", originLabel = ""),
            // Null externalSourceId mixed in
            extItem("m9", """Loose/T01.cbz""", sourceId = null, originLabel = "USB"),
            // Internal items colliding with external folder name
            internalItem("int1", "X-Men 01", series = "X-Men", issue = "1"),
            internalItem("int2", "X-Men 02", series = "X-Men", issue = "2", isRead = true),
            internalItem("int3", "Standalone Note Comic", series = null),
        )

        val datasets = listOf(
            "singleSource" to singleSourceWeirdPaths,
            "multiSource" to multiSourceWeirdPaths,
        )

        val probePaths = listOf(
            emptyList(),
            listOf("univers"),
            listOf("Univers", "Sous-Dossier"),
            listOf("A", "B", "C", "D"),
            listOf("NAS"),
            listOf("nas", "marvel"),
            listOf("USB"),
            listOf("USB", "Marvel"),
            listOf("X-Men"),
            listOf("NonExistent"),
        )

        for ((label, dataset) in datasets) {
            for (path in probePaths) {
                val actualInside = itemsInsideComicFolder(dataset, path).map { it.uniqueKey }
                val expectedInside = refItemsInsideComicFolder(dataset, path).map { it.uniqueKey }
                assertEquals(expectedInside, actualInside, "itemsInsideComicFolder mismatch on $label path=$path")

                for (sort in ComicLibrarySort.entries) {
                    val actualView = buildComicFolderView(dataset, path, sort).map { it.uniqueKey }
                    val expectedView = refBuildComicFolderView(dataset, path, sort).map { it.uniqueKey }
                    assertEquals(expectedView, actualView, "buildComicFolderView mismatch on $label path=$path sort=$sort")
                }
            }

            val groups = groupComicsIntoSeries(dataset, "Standalone")
            for (g in groups) {
                val actualParent = resolveSeriesParentFolderPath(g, dataset)
                val expectedParent = refResolveSeriesParentFolderPath(g, dataset)
                assertEquals(expectedParent, actualParent, "resolveSeriesParentFolderPath mismatch on $label group=${g.uniqueKey}")
            }
        }
    }

    @Test
    fun patchSnapshotCoverPathsHandlesAddUpdateClearAndMaintainsLazyGroupAndFolderCoherence() {
        val i1 = extItem(
            key = "ext_1",
            relPath = "Saga/Sub/T01.cbz",
            series = "Saga",
            issue = "1",
            isRead = true,
            isFavorite = false,
            coverPosterPath = null,
            writer = "Writer A",
            year = 2020,
        )
        val i2 = extItem(
            key = "fp_2",
            relPath = "Saga/Sub/T02.cbz",
            series = "Saga",
            issue = "2",
            isRead = false,
            isFavorite = true,
            coverPosterPath = "/covers/old_2.jpg",
            writer = "Writer B",
            year = 2021,
        )
        val i3 = extItem(
            key = "fp_3",
            relPath = "Saga/Sub/T03.cbz",
            series = "Saga",
            issue = "3",
            isRead = false,
            isFavorite = false,
            coverPosterPath = "/covers/keep_3.jpg",
        )
        val snapshot0 = LibraryWorkspaceSnapshot(items = listOf(i1, i2, i3))

        // Warm lazy properties on i3 (untouched) and initial groups/nodes
        assertEquals("T03", i3.effectiveTitle)
        assertEquals("Saga", i3.effectiveSeries)
        val group0 = ComicSeriesGroup("Saga", isStandaloneBucket = false, items = snapshot0.items)
        val node0 = ComicFolderNode(listOf("Saga", "Sub"), "Sub", directSubfolderCount = 0, items = snapshot0.items)
        assertEquals(1, group0.readCount)
        assertTrue(group0.isFavorite)
        assertEquals("Writer A", group0.mergedMetadata?.writer)
        assertEquals(listOf("fp_2", "fp_3", "ext_1"), node0.leadItems.map { it.storedName })

        // Patch: ext_1 gets cover, fp_2 cover cleared (absent from map -> null), fp_3 unchanged
        val snapshot1 = patchSnapshotCoverPaths(
            snapshot0,
            mapOf(
                "ext_1" to "/covers/new_1.jpg",
                "fp_3" to "/covers/keep_3.jpg",
            ),
        )
        assertEquals("/covers/new_1.jpg", snapshot1.items[0].coverPosterPath)
        assertNull(snapshot1.items[1].coverPosterPath, "Cleared cover must become null")
        assertSame(i3, snapshot1.items[2], "Untouched item must keep object identity")

        val group1 = ComicSeriesGroup("Saga", isStandaloneBucket = false, items = snapshot1.items)
        val node1 = ComicFolderNode(listOf("Saga", "Sub"), "Sub", directSubfolderCount = 0, items = snapshot1.items)
        assertEquals(group0.readCount, group1.readCount)
        assertEquals(group0.isFavorite, group1.isFavorite)
        assertEquals(group0.mergedMetadata, group1.mergedMetadata)
        assertEquals(listOf("ext_1", "fp_3", "fp_2"), node1.leadItems.map { it.storedName })

        // ext_ -> fp_ key migration rebuilds snapshot cleanly with preserved cover path
        val migratedEntry = ComicExternalIndexEntry(
            key = "fp_1_migrated",
            sourceId = "src_1",
            relativePath = "Saga/Sub/T01.cbz",
            uriOrPath = "/root/Saga/Sub/T01.cbz",
            fileName = "T01.cbz",
            formatName = "CBZ",
            sizeBytes = 10_000L,
            lastModifiedMillis = 1L,
        )
        val snapshot2 = buildLibraryWorkspaceSnapshot(
            libraryFiles = emptyList(),
            externalEntries = listOf(migratedEntry),
            externalSourceById = mapOf("src_1" to ComicExternalSource("src_1", "BD", "/root")),
            externalCoverPaths = mapOf("fp_1_migrated" to "/covers/fp_1.jpg"),
            comicStates = emptyMap(),
            comicPosterPaths = emptyMap(),
            standaloneOriginLabel = "Standalone",
        )
        assertEquals("fp_1_migrated", snapshot2.items.single().storedName)
        assertEquals("/covers/fp_1.jpg", snapshot2.items.single().coverPosterPath)
    }

    // -------------------------------------------------------------------------
    // Probe 2: ComicCoverMemoryCache concurrency/cancellation + LAN sourcePath handoff
    // -------------------------------------------------------------------------

    @Test
    fun coverMemoryCacheSurvivesCallerCancellationWhilePeerAwaitsSameDeferred(): Unit = runBlocking {
        val cache = ComicCoverMemoryCache(maxCoverBytes = 1024L * 1024L, maxWashBytes = 512L * 1024L)
        val img = dummyImage(5, width = 100, height = 140)
        val loaderStarted = CompletableDeferred<Unit>()
        val allowLoaderFinish = CompletableDeferred<Unit>()
        var loadInvocations = 0

        val caller1 = launch {
            cache.getOrLoadCover("k_shared", requestedWidthPx = 180, sourcePath = null) {
                loadInvocations++
                loaderStarted.complete(Unit)
                allowLoaderFinish.await()
                img
            }
        }
        loaderStarted.await()

        val caller2 = async {
            cache.getOrLoadCover("k_shared", requestedWidthPx = 200, sourcePath = null) {
                loadInvocations++
                error("Second caller in same bucket must coalesce onto in-flight Deferred")
            }
        }
        // Let caller2 suspend on deferred.await()
        delay(20L)

        // Cancel caller1 while caller2 is awaiting the shared Deferred
        caller1.cancel()
        caller1.join()

        allowLoaderFinish.complete(Unit)
        val loadedByCaller2 = caller2.await()
        assertSame(img, loadedByCaller2)
        assertEquals(1, loadInvocations)
        assertSame(img, cache.getIfSufficient("k_shared", requestedWidthPx = 260, sourcePath = null))
    }

    @Test
    fun lanCoverLoadPreservesSavedSourcePathInMemoryCacheAcrossPatchSnapshot(): Unit = runBlocking {
        val tempHome = Files.createTempDirectory("noteelus-challenger-lan-cache")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val key = "fp_lan_handoff_0000000001"
            val sampleJpeg = dummyJpegBytes(seed = 7)
            var coverFetchCalls = 0

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(entry: ComicExternalFileEntry, source: ComicExternalSource, opener: ComicBookOpener): ComicBookSession? = null
            }
            val fakeClient = object : ComicLanClient {
                override val isSupported: Boolean = true
                override suspend fun ping(endpoint: ComicLanEndpoint): ComicLanPingResult =
                    ComicLanPingResult.Ok(ComicLanPingResponse("Mac", "mac_1", itemCount = 1, sourceCount = 1))
                override suspend fun fetchCatalog(endpoint: ComicLanEndpoint, ifNoneMatch: String?): ComicLanCatalogResult =
                    ComicLanCatalogResult.Updated(
                        ComicLanCatalogPayload(
                            serverName = "Mac",
                            serverId = "mac_1",
                            etag = "e1",
                            sources = listOf(ComicLanSourceDto("src_mac", "BD", 1, 100L)),
                            entries = listOf(
                                ComicLanEntryDto(
                                    key = key,
                                    sourceId = "src_mac",
                                    relativePath = "Elfes/T01.cbz",
                                    fileName = "T01.cbz",
                                    formatName = "CBZ",
                                    sizeBytes = 100L,
                                    lastModifiedMillis = 100L,
                                    pageCount = 50,
                                ),
                            ),
                        ),
                    )
                override suspend fun fetchCoverJpeg(endpoint: ComicLanEndpoint, comicKey: String, maxWidthPx: Int): ByteArray? {
                    coverFetchCalls++
                    return if (comicKey == key) sampleJpeg else null
                }
                override suspend fun openComic(endpoint: ComicLanEndpoint, comicKey: String): ComicLanOpenResponse? = null
                override suspend fun fetchPageBytes(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int, maxWidthPx: Int): ByteArray? = null
                override suspend fun probePageDimensions(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int): Pair<Int, Int>? = null
            }
            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            val scopeJob = kotlinx.coroutines.SupervisorJob()
            val managerScope = kotlinx.coroutines.CoroutineScope(scopeJob + kotlinx.coroutines.Dispatchers.Default)
            val manager = ComicLanLibraryManager(
                store = store,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                storage = storage,
                host = UnavailableComicLanHost,
                client = fakeClient,
                preferences = null,
                scope = managerScope,
            )
            try {
                assertTrue(manager.connect("127.0.0.1:44444", "123456"))

                // Simulate ComicCoverArtBox rendering the LAN item before coverPosterPath is patched
                val itemBeforePatch = extItem(key = key, relPath = "Elfes/T01.cbz", sourceId = "src_mac", coverPosterPath = null)
                TestScene(width = 300, height = 400, isDrawnByTheTestOnlyAtFirst = true) {
                    NoteeTheme(themeMode = ThemeMode.Light) {
                        CompositionLocalProvider(LocalComicCoverMemoryCache provides store.coverMemoryCache) {
                            ComicCoverArtBox(
                                item = itemBeforePatch,
                                loadCover = { it, w -> manager.fetchAndDecodeCover(it.storedName, w) },
                                widthPx = 220,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }.use { scene ->
                    repeat(30) {
                        Thread.sleep(20L)
                        scene.clockMillis += 16L
                        scene.renderFrame()
                        if (store.coverPaths.value[key] != null) return@repeat
                    }
                    // Give loadCoverDeduped a moment to return after fetchAndDecodeCover completes
                    repeat(4) {
                        Thread.sleep(15L)
                        scene.clockMillis += 16L
                        scene.renderFrame()
                    }
                }

                assertEquals(1, coverFetchCalls)
                val savedPath = store.coverPaths.value[key]
                assertNotNull(savedPath, "LAN fetch must register disk cover path")

                // After 400ms coalesced patchSnapshotCoverPaths, item.coverPosterPath becomes savedPath.
                // ComicCoverMemoryCache must STILL hit with (key, 220, savedPath) to avoid Coil double-decoding!
                assertNotNull(
                    store.coverMemoryCache.getIfSufficient(key, 220, savedPath),
                    "loadCoverDeduped must not overwrite saved sourcePath=$savedPath with null after LAN fetch",
                )
            } finally {
                manager.shutdown()
                scopeJob.cancel()
            }
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    // -------------------------------------------------------------------------
    // Probe 3: ComicReadingOrderLayout edge cases
    // -------------------------------------------------------------------------

    @Test
    fun readingOrderParsingAndFindFolderReadingOrdersEdgeCasesMatchOriginal() {
        // parseNumericTome
        assertEquals(1.0, parseNumericTome("T.01"))
        assertEquals(1.0, parseNumericTome("T01"))
        assertEquals(7.0, parseNumericTome("#007"))
        assertEquals(12.5, parseNumericTome("Tome 12,5"))
        assertNull(parseNumericTome(""))
        assertNull(parseNumericTome("   "))
        assertNull(parseNumericTome("HS"))
        assertNull(parseNumericTome("T. - "))

        // normalizeOrderDateKey
        assertEquals("2020-01-05", normalizeOrderDateKey("2020-1-5"))
        assertEquals("2020-01-05", normalizeOrderDateKey("05/01/2020"))
        assertEquals("2020-01-05", normalizeOrderDateKey("5.1.2020"))
        assertEquals("2020-03-00", normalizeOrderDateKey("2020/3"))
        assertEquals("2020-00-00", normalizeOrderDateKey("2020"))
        assertEquals("", normalizeOrderDateKey(""))
        assertEquals("", normalizeOrderDateKey("unknown"))

        // findFolderReadingOrders edge cases
        val f1 = extItem("f1", "Arran/Elfes/T01.cbz", series = "Elfes", issue = "1", isRead = true)
        val f2 = extItem("f2", "Arran/Nains/T01.cbz", series = "Nains", issue = "1", isRead = false)
        val outside = extItem("out1", "Autre/Berserk/T01.cbz", series = "Berserk", issue = "1")
        val all = listOf(f1, f2, outside)
        val arranItems = itemsInsideComicFolder(all, listOf("Arran"))

        // 1-entry order inside folder qualifies (ownedInFolder == 1 && ownedTotal == 1)
        val singleEntryOrder = ComicReadingOrderDto(
            id = "ro_single",
            title = "Single",
            entries = listOf(
                ComicReadingOrderEntryDto("u1", f1.storedName, "Elfes", "1", "T01"),
            ),
        )
        // 2-entry order split across folders (ownedInFolder == 1 && ownedTotal == 2) -> excluded
        val splitOrder = ComicReadingOrderDto(
            id = "ro_split",
            title = "Split",
            entries = listOf(
                ComicReadingOrderEntryDto("u1", f1.storedName, "Elfes", "1", "T01"),
                ComicReadingOrderEntryDto("u2", outside.storedName, "Berserk", "1", "T01"),
            ),
        )
        // 2-entry order with 1 in folder + 1 missing (ownedInFolder == 1 && ownedTotal == 1) -> qualifies
        val withMissingOrder = ComicReadingOrderDto(
            id = "ro_missing",
            title = "Alpha Missing",
            includeMissing = true,
            entries = listOf(
                ComicReadingOrderEntryDto("u1", f2.storedName, "Nains", "1", "T01"),
                ComicReadingOrderEntryDto("u2", null, "Orcs", "99", "Unowned"),
            ),
        )
        // Deleted order -> excluded
        val deletedOrder = ComicReadingOrderDto(
            id = "ro_deleted",
            title = "Deleted",
            deletedAt = 12345L,
            entries = listOf(
                ComicReadingOrderEntryDto("u1", f1.storedName, "Elfes", "1", "T01"),
                ComicReadingOrderEntryDto("u2", f2.storedName, "Nains", "1", "T01"),
            ),
        )

        assertTrue(findFolderReadingOrders(emptyList(), arranItems, all).isEmpty())
        assertTrue(findFolderReadingOrders(listOf(singleEntryOrder), emptyList(), all).isEmpty())

        val matched = findFolderReadingOrders(
            orders = listOf(singleEntryOrder, splitOrder, withMissingOrder, deletedOrder),
            folderItems = arranItems,
            allItems = all,
        )
        assertEquals(listOf("ro_missing", "ro_single"), matched.map { it.order.id })
    }

    // -------------------------------------------------------------------------
    // Probe 4: UI R2 parity probes (0/1-page mosaic, empty/1-entry reading order,
    // edge zoom, CondensedOverviewMatrix hit-testing, view-mode switch + SessionCache)
    // -------------------------------------------------------------------------

    @Test
    fun browseMosaicHandlesZeroPageAndOnePageSessionsCleanly() {
        val page0 = dummyImage(1, width = 300, height = 420)
        val zeroSession = object : ComicBookSession {
            override val format = ComicFormat.CBZ
            override val pageCount = 0
            override val pages = emptyList<ComicPageEntry>()
            override val metadata = ComicBookMetadata(title = "Empty", manga = ComicMangaMode.NO)
            override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
            override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? = null
            override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? = null
            override fun close() = Unit
        }
        val oneSession = object : ComicBookSession {
            override val format = ComicFormat.CBZ
            override val pageCount = 1
            override val pages = listOf(ComicPageEntry(0, "p1.jpg", ComicPageType.FRONT_COVER, false, 300, 420))
            override val metadata = ComicBookMetadata(title = "One Page", manga = ComicMangaMode.NO)
            override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
            override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? =
                if (pageIndex == 0) page0 else null
            override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int> = 300 to 420
            override fun close() = Unit
        }

        // 0-page session
        TestScene(width = 900, height = 400, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    ComicBrowseMosaicView(
                        item = internalItem("z0", "ZeroPage"),
                        isCompact = false,
                        openComicSession = { _, _ -> zeroSession },
                        onOpenComicAtPage = { _, _ -> },
                    )
                }
            }
        }.use { scene ->
            repeat(6) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "browse_0page")
        }

        // 1-page session + hover + click into Lightbox
        TestScene(width = 900, height = 500, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    ComicBrowseMosaicView(
                        item = internalItem("o1", "OnePage"),
                        isCompact = false,
                        openComicSession = { _, _ -> oneSession },
                        onOpenComicAtPage = { _, _ -> },
                    )
                }
            }
        }.use { scene ->
            repeat(8) { Thread.sleep(15L); scene.clockMillis += 16L; scene.renderFrame() }
            val tile = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button && node.boundsInRoot.height > 80f
            }
            assertNotNull(tile, "Expected single browse mosaic tile")
            scene.hoverAt(tile.center.x, tile.center.y)
            repeat(15) { scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "browse_1page_hover")
            scene.clickAt(tile.center.x, tile.center.y)
            repeat(6) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "browse_1page_lightbox")
        }
    }

    @Test
    fun readingOrderHandlesEmptyAndSingleEntryAndCondensedMatrixHitTestingAndEdgeZoom() {
        val covers = (0 until 4).map { dummyImage(it) }
        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
        val loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage? = { item, _ ->
            covers[(item.storedName.hashCode() and 0x7FFFFFFF) % covers.size]
        }

        // 1. Empty reading order (no saved orders)
        TestScene(width = 960, height = 640, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicReadingOrderView(
                        savedOrders = emptyList(),
                        selectedOrderId = null,
                        adHocSeries = null,
                        allSeriesGroups = emptyList(),
                        allLibraryItems = emptyList(),
                        isCompact = false,
                        loadCover = loadCover,
                        loadNoteTableCandidates = null,
                        onSelectOrder = {},
                        onSaveOrder = {},
                        onDeleteOrder = {},
                        onOpenComic = { _, _ -> },
                        onToggleOwnedRead = null,
                        onToggleMissingRead = { _, _, _ -> },
                        onBack = {},
                    )
                }
            }
        }.use { scene ->
            repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "reading_order_empty")
        }

        // 1b. Non-null reading order with 0 entries
        val emptyEntriesOrder = ComicReadingOrderDto(id = "ro_empty_entries", title = "Empty Entries", entries = emptyList())
        TestScene(width = 960, height = 640, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicReadingOrderView(
                        savedOrders = listOf(emptyEntriesOrder),
                        selectedOrderId = emptyEntriesOrder.id,
                        adHocSeries = null,
                        allSeriesGroups = emptyList(),
                        allLibraryItems = emptyList(),
                        isCompact = false,
                        loadCover = loadCover,
                        loadNoteTableCandidates = null,
                        onSelectOrder = {},
                        onSaveOrder = {},
                        onDeleteOrder = {},
                        onOpenComic = { _, _ -> },
                        onToggleOwnedRead = null,
                        onToggleMissingRead = { _, _, _ -> },
                        onBack = {},
                    )
                }
            }
        }.use { scene ->
            repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "reading_order_0entries", minDistinct = 2)
        }

        // 2. 1-entry reading order
        val singleItem = internalItem("single_ro_1", "Solo Tome 1", series = "Solo", issue = "1")
        val singleOrder = ComicReadingOrderDto(
            id = "ro_one",
            title = "Solo Order",
            entries = listOf(ComicReadingOrderEntryDto("u1", singleItem.storedName, "Solo", "1", "Solo Tome 1")),
        )
        TestScene(width = 960, height = 640, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicReadingOrderView(
                        savedOrders = listOf(singleOrder),
                        selectedOrderId = singleOrder.id,
                        adHocSeries = null,
                        allSeriesGroups = groupComicsIntoSeries(listOf(singleItem), "Standalone"),
                        allLibraryItems = listOf(singleItem),
                        isCompact = false,
                        loadCover = loadCover,
                        loadNoteTableCandidates = null,
                        onSelectOrder = {},
                        onSaveOrder = {},
                        onDeleteOrder = {},
                        onOpenComic = { _, _ -> },
                        onToggleOwnedRead = null,
                        onToggleMissingRead = { _, _, _ -> },
                        onBack = {},
                    )
                }
            }
        }.use { scene ->
            repeat(6) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "reading_order_1entry")
        }

        // 3. Multi-series reading order: edge zoom at scroll edges + CondensedOverviewMatrix hover/tap hit-testing
        val seriesNames = listOf("Elfes", "Nains", "Orcs", "Mages")
        val items = (0 until 60).map { i ->
            internalItem("ro_m_$i", "${seriesNames[i % 4]} T${i + 1}", series = seriesNames[i % 4], issue = "${i + 1}", isRead = i < 20)
        }
        val bigOrder = ComicReadingOrderDto(
            id = "ro_big",
            title = "Grande Saga",
            entries = items.mapIndexed { i, it ->
                ComicReadingOrderEntryDto(
                    uid = "e_$i",
                    comicKey = it.storedName,
                    seriesName = seriesNames[i % 4],
                    tomeNumber = "${i + 1}",
                    title = "Tome ${i + 1}",
                    releaseDateIso = "201${5 + (i / 12)}-${((i % 12) + 1).toString().padStart(2, '0')}-01",
                    markedRead = i < 20,
                    manualOrder = i,
                )
            },
        )
        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                val coverCache = remember { ComicCoverMemoryCache() }
                CompositionLocalProvider(
                    LocalNavigationEventDispatcherOwner provides backOwner,
                    LocalComicCoverMemoryCache provides coverCache,
                ) {
                    ComicReadingOrderView(
                        savedOrders = listOf(bigOrder),
                        selectedOrderId = bigOrder.id,
                        adHocSeries = null,
                        allSeriesGroups = groupComicsIntoSeries(items, "Standalone"),
                        allLibraryItems = items,
                        isCompact = false,
                        loadCover = loadCover,
                        loadNoteTableCandidates = null,
                        onSelectOrder = {},
                        onSaveOrder = {},
                        onDeleteOrder = {},
                        onOpenComic = { _, _ -> },
                        onToggleOwnedRead = null,
                        onToggleMissingRead = { _, _, _ -> },
                        onBack = {},
                    )
                }
            }
        }.use { scene ->
            repeat(8) { Thread.sleep(10L); scene.clockMillis += 16L; scene.renderFrame() }

            // Drag scrubber to far left edge (scroll = 0) and hover tile #1
            scene.drag(500f, 440f, 120f, 440f, steps = 10)
            repeat(6) { scene.clockMillis += 16L; scene.renderFrame() }
            val firstTile = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "1" } == true
            }
            if (firstTile != null) {
                scene.hoverAt(firstTile.center.x, firstTile.center.y)
                repeat(20) { scene.clockMillis += 16L; scene.renderFrame() }
                assertNonBlankPng(scene.pngAtTheClock(), "reading_order_left_edge_zoom")
            }

            // Drag scrubber to far right edge and hover last tile
            scene.drag(260f, 440f, 960f, 440f, steps = 10)
            repeat(6) { scene.clockMillis += 16L; scene.renderFrame() }
            val lastTile = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "60" } == true
            }
            if (lastTile != null) {
                scene.hoverAt(lastTile.center.x, lastTile.center.y)
                repeat(20) { scene.clockMillis += 16L; scene.renderFrame() }
                assertNonBlankPng(scene.pngAtTheClock(), "reading_order_right_edge_zoom")
            }

            // Switch to CondensedOverviewMatrix ("Vue 100 %") via second Tab pill
            val modeTabs = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Tab
            }.sortedBy { it.left }
            assertTrue(modeTabs.size >= 2, "Expected Covers & Overview mode tabs")
            scene.clickAt(modeTabs.last().center.x, modeTabs.last().center.y)
            repeat(6) { scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "reading_order_condensed_matrix")

            // Hover & tap inside the first condensed matrix row near the left side (should change focused index away from frontier #21)
            val beforeFocusText = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("/ 60") } == true
            }
            assertTrue(beforeFocusText.isNotEmpty())
            scene.hoverAt(360f, 195f)
            repeat(4) { scene.clockMillis += 16L; scene.renderFrame() }
            scene.clickAt(360f, 195f)
            repeat(8) { scene.clockMillis += 16L; scene.renderFrame() }
            val afterFocusNode = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("#") && it.text.endsWith("/ 60") } == true
            }
            assertNotNull(afterFocusNode)
            assertNonBlankPng(scene.pngAtTheClock(), "reading_order_condensed_tapped")
        }
    }

    @Test
    fun libraryScreenViewModeSwitchesWithSessionCacheAtAsyncThreshold() {
        val covers = (0 until 4).map { dummyImage(it) }
        val items = (0 until 420).map { i ->
            val seriesIdx = i % 30
            val folder = "Univers_${i % 5}"
            extItem(
                key = "fp_ui_$i",
                relPath = "$folder/Serie_$seriesIdx/T${(i / 30) + 1}.cbz",
                series = "Serie_$seriesIdx",
                issue = "${(i / 30) + 1}",
                isRead = i % 4 == 0,
            )
        }
        val sessionCache = ComicLibrarySessionCache()
        val backOwner = object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
        val fakeOrder = ComicReadingOrderDto(
            id = "ro_ui_1",
            title = "Univers 0 Order",
            entries = listOf(
                ComicReadingOrderEntryDto("u0", items[0].storedName, "Serie_0", "1", "T1"),
                ComicReadingOrderEntryDto("u5", items[5].storedName, "Serie_5", "1", "T1"),
            ),
        )

        TestScene(width = 1100, height = 760, isDrawnByTheTestOnlyAtFirst = true) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                var query by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
                    ComicLibraryScreen(
                        items = items,
                        isLoading = false,
                        sessionCache = sessionCache,
                        searchQuery = query,
                        onSearchQueryChange = { query = it },
                        loadCover = { item, _ -> covers[(item.storedName.hashCode() and 0x7FFFFFFF) % covers.size] },
                        onOpenComic = { _, _ -> },
                        readingOrders = listOf(fakeOrder),
                        onSaveReadingOrder = {},
                        onEditMetadata = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                    )
                }
            }
        }.use { scene ->
            // Initial SERIES mode (>300 items -> async derivation)
            repeat(10) { Thread.sleep(20L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryViewMode.SERIES, sessionCache.derivedViewMode)
            assertTrue(sessionCache.derivedState!!.browseEntries.isNotEmpty())
            assertTrue(sessionCache.derivedState!!.sortedItems.isEmpty())
            assertNonBlankPng(scene.pngAtTheClock(), "screen_series_root")

            // Switch to GRID mode ("All" / "Tous" segmented button in top bar)
            val allTab = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.equals("All", ignoreCase = true) || it.text.equals("Tous", ignoreCase = true) } == true
            }
            assertNotNull(allTab, "Expected All/Tous view-mode toggle button")
            scene.clickAt(allTab.center.x, allTab.center.y)
            repeat(10) { Thread.sleep(20L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryViewMode.GRID, sessionCache.derivedViewMode)
            assertEquals(420, sessionCache.derivedState!!.sortedItems.size)
            assertTrue(sessionCache.derivedState!!.browseEntries.isEmpty())
            assertNonBlankPng(scene.pngAtTheClock(), "screen_grid_mode")

            // Switch back to SERIES mode ("Folders" / "Dossiers") and drill into Univers_0
            val foldersTab = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.boundsInRoot.top < 70f &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("Folder", ignoreCase = true) || it.text.contains("Dossier", ignoreCase = true) } == true
            }
            assertNotNull(foldersTab, "Expected Folders/Dossiers view-mode toggle button")
            scene.clickAt(foldersTab.center.x, foldersTab.center.y)
            repeat(10) { Thread.sleep(20L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(ComicLibraryViewMode.SERIES, sessionCache.derivedViewMode)
            assertTrue(sessionCache.derivedState!!.browseEntries.isNotEmpty())
            assertTrue(sessionCache.derivedState!!.sortedItems.isEmpty())

            // Drill into Univers_0 folder -> triggers folderItems + folderReadingOrders + allSeriesGroups
            val folderTile = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Univers_0" } == true
            }
            assertNotNull(folderTile, "Expected Univers_0 folder tile")
            scene.clickAt(folderTile.center.x, folderTile.center.y)
            repeat(10) { Thread.sleep(20L); scene.clockMillis += 16L; scene.renderFrame() }
            assertEquals(listOf("Univers_0"), sessionCache.derivedFolderPath)
            assertTrue(sessionCache.derivedState!!.folderItems.isNotEmpty())
            assertTrue(sessionCache.derivedState!!.allSeriesGroups.isNotEmpty())
            assertNonBlankPng(scene.pngAtTheClock(), "screen_subfolder_univers_0")

            // Open Serie_0 detail view
            val seriesTile = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Serie_0" } == true
            }
            assertNotNull(seriesTile, "Expected Serie_0 series tile inside Univers_0")
            scene.clickAt(seriesTile.center.x, seriesTile.center.y)
            repeat(10) { Thread.sleep(20L); scene.clockMillis += 16L; scene.renderFrame() }
            assertNonBlankPng(scene.pngAtTheClock(), "screen_series_detail")
        }
    }
}
