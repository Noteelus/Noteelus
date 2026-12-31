package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.core.platform.ComicExternalFileEntry
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalScanResult
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ComicLibraryScalePerfTest {

    @Serializable
    private data class TestSourcesPayload(
        val schemaVersion: Int = 1,
        val sources: List<ComicExternalSource>,
    )

    @Serializable
    private data class TestIndexPayload(
        val schemaVersion: Int = 1,
        val entries: List<ComicExternalIndexEntry>,
    )

    private val testJson = Json { encodeDefaults = true }

    private fun buildSynthetic16851Dataset(): Triple<List<ComicLibraryItem>, List<ComicExternalIndexEntry>, Map<String, ComicReadingStateEntity>> {
        val totalItems = 16_851
        val seriesCount = 1_165
        val folderCount = 1_114

        val items = ArrayList<ComicLibraryItem>(totalItems)
        val extEntries = ArrayList<ComicExternalIndexEntry>(totalItems)
        val states = HashMap<String, ComicReadingStateEntity>(totalItems)

        val srcId = "src_perf_00000001"
        for (i in 0 until totalItems) {
            val seriesIdx = i % seriesCount
            val folderIdx = i % folderCount
            val topGroup = "Univers_${(folderIdx / 30).toString().padStart(2, '0')}"
            val subFolder = "Collection_${folderIdx.toString().padStart(4, '0')}"
            val seriesName = "Serie_$seriesIdx"
            val issueNum = (i / seriesCount) + 1
            val relPath = "$topGroup/$subFolder/$seriesName/T${issueNum.toString().padStart(2, '0')} - Tome $issueNum.cbz"
            val fileName = "T${issueNum.toString().padStart(2, '0')} - Tome $issueNum.cbz"
            val key = "fp_${i.toString().padStart(24, '0')}"
            val isRead = (i % 5 == 0)
            val isReading = (i % 17 == 1)
            val pageCount = 46 + (i % 20)
            val currentPage = when {
                isRead -> pageCount - 1
                isReading -> 12
                else -> 0
            }
            val lastReadAt = if (isRead || isReading) 1_700_000_000_000L + i else 0L

            items += ComicLibraryItem(
                storedName = key,
                path = "/Volumes/BD/$relPath",
                fileName = fileName,
                displayCaption = null,
                format = ComicFormat.CBZ,
                sizeBytes = 25_000_000L + (i % 1000) * 1024L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "BD",
                noteTitleForGrouping = null,
                coverPosterPath = "/tmp/covers/$key.jpg",
                progress = ComicCardProgress(
                    currentPage = currentPage,
                    pageCount = pageCount,
                    isRead = isRead,
                    isFavorite = (i % 23 == 0),
                    seriesOverride = seriesName,
                    issueNumberOverride = issueNum.toString(),
                    writerOverride = if (i % 3 == 0) "Auteur_${seriesIdx % 80}" else null,
                    yearOverride = 2000 + (i % 25),
                ),
                lastReadAt = lastReadAt,
                updatedAtMillis = 1_700_000_000_000L + i,
                isExternal = true,
                externalSourceId = srcId,
                externalRelativePath = relPath,
            )

            extEntries += ComicExternalIndexEntry(
                key = key,
                sourceId = srcId,
                relativePath = relPath,
                uriOrPath = "/Volumes/BD/$relPath",
                fileName = fileName,
                formatName = "CBZ",
                sizeBytes = 25_000_000L + (i % 1000) * 1024L,
                lastModifiedMillis = 1_700_000_000_000L + i,
                pageCount = pageCount,
                metadata = ComicExternalMetadataDto(
                    title = "Tome $issueNum",
                    series = seriesName,
                    number = issueNum.toString(),
                    writer = "Auteur_${seriesIdx % 80}",
                    year = 2000 + (i % 25),
                ),
            )

            if (isRead || isReading || i % 3 == 0) {
                states[key] = ComicReadingStateEntity(
                    storedName = key,
                    currentPage = currentPage,
                    pageCount = pageCount,
                    isRead = isRead,
                    lastReadAt = lastReadAt,
                    seriesOverride = seriesName,
                    issueNumberOverride = issueNum.toString(),
                    writerOverride = if (i % 3 == 0) "Auteur_${seriesIdx % 80}" else null,
                )
            }
        }
        return Triple(items, extEntries, states)
    }

    @Test
    fun benchmarks16851LibraryGroupingFoldersSearchSortReadingOrdersAndSignature() {
        val (items, extEntries, states) = buildSynthetic16851Dataset()
        assertEquals(16_851, items.size)

        // 1. groupComicsIntoSeries
        val grpStart = System.nanoTime()
        val groups = groupComicsIntoSeries(items, standaloneLabel = "Albums seuls")
        val grpMs = (System.nanoTime() - grpStart) / 1_000_000.0
        assertEquals(1_165, groups.size)
        println("[BENCH] scale_group_series_ms=$grpMs (groups=${groups.size})")

        // 2. buildComicFolderView (root + subfolder)
        val rootStart = System.nanoTime()
        val rootEntries = buildComicFolderView(items, currentPath = emptyList(), sort = ComicLibrarySort.TITLE_AZ)
        val rootMs = (System.nanoTime() - rootStart) / 1_000_000.0
        assertTrue(rootEntries.isNotEmpty())
        println("[BENCH] scale_folder_view_root_ms=$rootMs (entries=${rootEntries.size})")

        val subStart = System.nanoTime()
        val subEntries = buildComicFolderView(items, currentPath = listOf("Univers_00"), sort = ComicLibrarySort.TITLE_AZ)
        val subMs = (System.nanoTime() - subStart) / 1_000_000.0
        assertTrue(subEntries.isNotEmpty())
        println("[BENCH] scale_folder_view_sub_ms=$subMs (entries=${subEntries.size})")

        // 3. itemsInsideComicFolder
        val folderItemsStart = System.nanoTime()
        val folderItems = itemsInsideComicFolder(items, listOf("Univers_00", "Collection_0000"))
        val folderItemsMs = (System.nanoTime() - folderItemsStart) / 1_000_000.0
        assertTrue(folderItems.isNotEmpty())
        println("[BENCH] scale_items_in_folder_ms=$folderItemsMs (count=${folderItems.size})")

        // 4. searchComicLibrary
        val searchStart = System.nanoTime()
        val searchRes = searchComicLibrary(items, ComicLibraryFilter.ALL, "Serie_42")
        val searchMs = (System.nanoTime() - searchStart) / 1_000_000.0
        assertTrue(searchRes.items.isNotEmpty())
        println("[BENCH] scale_search_ms=$searchMs (hits=${searchRes.items.size})")

        // 5. ComicEntryNaturalComparator sort over 16,851 paths
        val relPaths = items.map { it.externalRelativePath.orEmpty() }
        val sortStart = System.nanoTime()
        val sortedPaths = relPaths.sortedWith(ComicEntryNaturalComparator)
        val sortMs = (System.nanoTime() - sortStart) / 1_000_000.0
        assertEquals(16_851, sortedPaths.size)
        println("[BENCH] scale_sort_16851_ms=$sortMs")

        // 6. findFolderReadingOrders with 10 reading orders over 16,851 items
        val orders = (0 until 10).map { oIdx ->
            val orderEntries = (0 until 50).map { eIdx ->
                val target = folderItems[eIdx % folderItems.size]
                ComicReadingOrderEntryDto(
                    uid = "ro_${oIdx}_$eIdx",
                    comicKey = if (eIdx % 2 == 0) target.storedName else null,
                    seriesName = target.effectiveSeries.orEmpty(),
                    tomeNumber = target.effectiveIssueNumber.orEmpty(),
                    title = target.effectiveTitle,
                    releaseDateIso = "2020-01-01",
                    manualOrder = eIdx,
                )
            }
            ComicReadingOrderDto(
                id = "ro_$oIdx",
                title = "Order $oIdx",
                entries = orderEntries,
            )
        }
        val roStart = System.nanoTime()
        val folderOrders = findFolderReadingOrders(orders, folderItems, items)
        val roMs = (System.nanoTime() - roStart) / 1_000_000.0
        assertEquals(10, folderOrders.size)
        println("[BENCH] scale_folder_reading_orders_ms=$roMs")

        // 7. computeComicLibraryContentSignature on 16,851 items
        val sigStart = System.nanoTime()
        val sig = computeComicLibraryContentSignature(
            externalEntries = extEntries,
            libraryFiles = emptyList(),
            externalCoverCount = 16_851,
            comicStates = states,
            includeInteriorPages = false,
        )
        val sigMs = (System.nanoTime() - sigStart) / 1_000_000.0
        assertTrue(sig.isNotBlank())
        println("[BENCH] scale_content_signature_ms=$sigMs")
    }

    @Test
    fun benchmarksExternalStore16851LookupsAndLanCatalogExport() = runBlocking {
        val (_, extEntries, _) = buildSynthetic16851Dataset()
        val tempHome = Files.createTempDirectory("noteelus-scale-store-perf")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val source = ComicExternalSource(
                id = "src_perf_00000001",
                displayName = "BD",
                path = "/Volumes/BD",
                itemCount = extEntries.size,
                isAccessible = true,
            )
            storage.saveFileNamed(
                COMIC_EXTERNAL_SOURCES_FILE,
                testJson.encodeToString(TestSourcesPayload(sources = listOf(source))).encodeToByteArray(),
            )
            storage.saveFileNamed(
                COMIC_EXTERNAL_INDEX_FILE,
                testJson.encodeToString(TestIndexPayload(entries = extEntries)).encodeToByteArray(),
            )

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(entry: ComicExternalFileEntry, source: ComicExternalSource, opener: ComicBookOpener): ComicBookSession? = null
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store.loadCached()
            assertEquals(16_851, store.entries.value.size)

            // 500 findAccessibleLocalEntry lookups over 16,851 entries
            val lookupStart = System.nanoTime()
            for (i in 0 until 500) {
                val idx = (i * 33) % 16_851
                val key = "fp_${idx.toString().padStart(24, '0')}"
                val found = store.findAccessibleLocalEntry(key)
                assertNotNull(found)
            }
            val lookupMs = (System.nanoTime() - lookupStart) / 1_000_000.0
            println("[BENCH] scale_store_find_500_ms=$lookupMs")

            // 5 exportAccessibleLanCatalog calls over 16,851 entries
            val exportStart = System.nanoTime()
            repeat(5) {
                val payload = store.exportAccessibleLanCatalog("MacPerf", "srv_perf")
                assertEquals(16_851, payload.entries.size)
            }
            val exportMs = (System.nanoTime() - exportStart) / 1_000_000.0
            println("[BENCH] scale_store_export_lan_5_ms=$exportMs")
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun patchSnapshotCoverPathsPreservesUntouchedReferencesAndCoverCacheEnforcesLruAndMinWidth() {
        val (items, extEntries, _) = buildSynthetic16851Dataset()
        val extMap = extEntries.associateBy { it.uniqueKey }
        val baseSnapshot = LibraryWorkspaceSnapshot(items = items, externalEntryByUniqueKey = extMap)

        // Warm lazy cache on an untouched item
        val untouchedIdx = 100
        val warmTitle = baseSnapshot.items[untouchedIdx].effectiveTitle
        val warmSearch = baseSnapshot.items[untouchedIdx].searchNormalizedText
        assertTrue(warmTitle.isNotEmpty() && warmSearch.isNotEmpty())

        val updatedCovers = HashMap<String, String>(items.size * 2)
        for (item in items) {
            updatedCovers[item.storedName] = item.coverPosterPath.orEmpty()
        }
        updatedCovers[items[0].storedName] = "/tmp/covers/new_0.jpg"
        updatedCovers[items[5000].storedName] = "/tmp/covers/new_5000.jpg"
        updatedCovers[items[16_850].storedName] = "/tmp/covers/new_16850.jpg"

        val patchStart = System.nanoTime()
        val patched = patchSnapshotCoverPaths(baseSnapshot, updatedCovers)
        val patchMs = (System.nanoTime() - patchStart) / 1_000_000.0
        println("[BENCH] scale_patch_covers_16851_ms=$patchMs")

        assertEquals("/tmp/covers/new_0.jpg", patched.items[0].coverPosterPath)
        assertEquals("/tmp/covers/new_5000.jpg", patched.items[5000].coverPosterPath)
        assertEquals("/tmp/covers/new_16850.jpg", patched.items[16_850].coverPosterPath)
        // All untouched items preserve exact object reference
        for (i in items.indices) {
            if (i != 0 && i != 5000 && i != 16_850) {
                assertSame(baseSnapshot.items[i], patched.items[i], "Untouched item $i must keep reference identity")
            }
        }

        // ComicCoverMemoryCache: min-width reuse, upgrade, sourcePath invalidation, and byte budget eviction
        fun dummyImg(w: Int, h: Int): ComicPageImage {
            val raw = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            return requireNotNull(decodeComicImageBitmap(raw))
        }
        val img180 = dummyImg(100, 100) // 40,000 bytes
        val img360 = dummyImg(100, 100) // 40,000 bytes
        val img2 = dummyImg(100, 100)
        val img3 = dummyImg(100, 100)
        val cache = ComicCoverMemoryCache(maxCoverBytes = 80_000L, maxWashBytes = 4_000L)

        cache.putCover("k1", img180, requestedWidthPx = 180, sourcePath = null)
        assertSame(img180, cache.getIfSufficient("k1", 120, null), "180 must satisfy 120")
        assertSame(img180, cache.getIfSufficient("k1", 180, null), "180 must satisfy 180")
        assertNull(cache.getIfSufficient("k1", 360, null), "180 must not satisfy 360")
        assertNull(cache.getIfSufficient("k1", 180, "/other/path.jpg"), "sourcePath mismatch must miss")

        cache.putCover("k1", img360, requestedWidthPx = 360, sourcePath = "/cached/k1.jpg")
        assertSame(img360, cache.getIfSufficient("k1", 360, "/cached/k1.jpg"))
        assertSame(img360, cache.getIfSufficient("k1", 180, "/cached/k1.jpg"))

        // Budget is 80,000 bytes (2 entries of 40,000 bytes each): adding k2 and k3 evicts k1
        cache.putCover("k2", img2, requestedWidthPx = 180, sourcePath = null)
        cache.putCover("k3", img3, requestedWidthPx = 180, sourcePath = null)
        assertEquals(2, cache.stats().coverCount)
        assertNull(cache.getIfSufficient("k1", 180, "/cached/k1.jpg"), "Eldest entry k1 should be evicted")
        assertNotNull(cache.getIfSufficient("k2", 180, null))
        assertNotNull(cache.getIfSufficient("k3", 180, null))
    }
}
