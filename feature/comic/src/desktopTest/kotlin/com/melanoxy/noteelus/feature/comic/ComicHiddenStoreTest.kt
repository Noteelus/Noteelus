package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.UnsupportedComicExternalFolderAccess
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicHiddenRuleDtos
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ComicHiddenStoreTest {

    private class FakeClock(private var nowMs: Long = 1_000L) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs).also { nowMs += 100L }
    }

    private fun comicItem(
        storedName: String,
        title: String,
        series: String? = null,
        sourceId: String = "src-1",
        originLabel: String = "BD",
        relativePath: String = "$title.cbz",
        isExternal: Boolean = true,
    ) = ComicLibraryItem(
        storedName = storedName,
        path = "/Volumes/$originLabel/$relativePath",
        fileName = relativePath.substringAfterLast('/'),
        displayCaption = null,
        format = ComicFormat.CBZ,
        sizeBytes = 100L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = originLabel,
        noteTitleForGrouping = series,
        coverPosterPath = null,
        progress = ComicCardProgress(pageCount = 48),
        isExternal = isExternal,
        externalSourceId = if (isExternal) sourceId else null,
        externalRelativePath = if (isExternal) relativePath else null,
    )

    @Test
    fun strictInheritanceHidesSourceSubfoldersSeriesAndComics() {
        val a1 = comicItem("k1", "Elfes T01", series = "Elfes", originLabel = "Main", relativePath = "Fantasy/Elfes/Elfes T01.cbz")
        val a2 = comicItem("k2", "Elfes T02", series = "Elfes", originLabel = "Main", relativePath = "Fantasy/Elfes/Elfes T02.cbz")
        val b1 = comicItem("k3", "Adultes T01", series = "Adultes", originLabel = "Main", relativePath = "Prive/Sub/Adultes T01.cbz")
        val c1 = comicItem("k4", "Solo X", series = "Solo X", originLabel = "Main", relativePath = "Divers/Solo X.cbz")
        val d1 = comicItem("k5", "Extra", series = "Extra", sourceId = "src-2", originLabel = "SecretDisk", relativePath = "Any/Extra.cbz")
        val all = listOf(a1, a2, b1, c1, d1)

        val matcher = ComicHiddenMatcher(
            setOf(
                hiddenSourceKey("SecretDisk"),
                hiddenFolderKey("Main", listOf("Prive")),
                hiddenSeriesKey("Elfes"),
                hiddenComicKey("k4"),
            ),
        )

        assertTrue(matcher.isSourceHidden("SecretDisk"))
        assertFalse(matcher.isSourceHidden("Main"))
        assertTrue(matcher.isItemHidden(d1))
        assertTrue(matcher.isItemHidden(b1))
        assertTrue(matcher.isItemHidden(a1))
        assertTrue(matcher.isItemHidden(a2))
        assertTrue(matcher.isItemHidden(c1))

        val visible = comicItem("k6", "Thorgal T01", series = "Thorgal", originLabel = "Main", relativePath = "Fantasy/Thorgal T01.cbz")
        assertFalse(matcher.isItemHidden(visible))
        assertEquals(listOf(visible), all.plus(visible).filterNot { matcher.isItemHidden(it) })
    }

    @Test
    fun folderRuleMatchesConsistentlyBetweenSingleAndMultiSourceLayouts() {
        val a1 = comicItem("k1", "Book 1", originLabel = "Main", relativePath = "Adulte/Serie A/Book 1.cbz")
        val b1 = comicItem("k2", "Book 2", sourceId = "src-2", originLabel = "Second", relativePath = "Normal/Book 2.cbz")

        // Hidden while only 1 source is present: folderPath omits source displayName
        val singleSourceRule = resolveFolderHiddenRule(
            folderPath = listOf("Adulte"),
            folderItems = listOf(a1),
            allItems = listOf(a1),
        )!!
        assertEquals(hiddenFolderKey("Main", listOf("Adulte")), singleSourceRule.first)

        // Still matches once a 2nd source is attached and folderPath includes source displayName
        val multiSourceRule = resolveFolderHiddenRule(
            folderPath = listOf("Main", "Adulte"),
            folderItems = listOf(a1),
            allItems = listOf(a1, b1),
        )!!
        assertEquals(singleSourceRule.first, multiSourceRule.first)

        val matcher = ComicHiddenMatcher(setOf(singleSourceRule.first))
        assertTrue(matcher.isItemHidden(a1))
        assertFalse(matcher.isItemHidden(b1))
    }

    @Test
    fun lwwMergeAndStorePersistenceWorkWithUnhideTombstones() {
        val settings = InMemoryDeviceSettings()
        val prefs = ComicReaderPreferences(settings)
        val clock = FakeClock(5_000L)
        val store = ComicHiddenStore(prefs, clock = clock)

        store.hide(hiddenSeriesKey("Secret"), "Secret")
        assertTrue(store.matcher.value.activeKeys.contains(hiddenSeriesKey("Secret")))
        assertEquals(1, store.activeRules.value.size)

        // Reload from prefs keeps the rule
        val reloaded = ComicHiddenStore(prefs, clock = clock)
        assertTrue(reloaded.matcher.value.activeKeys.contains(hiddenSeriesKey("Secret")))

        val local = listOf(ComicHiddenRuleDto(key = "series|a", label = "A", hidden = true, updatedAt = 100L))
        val remote = listOf(
            ComicHiddenRuleDto(key = "series|a", label = "", hidden = false, updatedAt = 200L),
            ComicHiddenRuleDto(key = "series|b", label = "B", hidden = true, updatedAt = 150L),
            // Same-timestamp tie favors hidden = true
            ComicHiddenRuleDto(key = "series|c", label = "C", hidden = false, updatedAt = 300L),
        )
        val remoteTie = remote + ComicHiddenRuleDto(key = "series|c", label = "", hidden = true, updatedAt = 300L)
        val merged = mergeComicHiddenRuleDtos(local, remoteTie)
        assertEquals(false, merged.first { it.key == "series|a" }.hidden)
        assertEquals("A", merged.first { it.key == "series|a" }.label)
        assertEquals(true, merged.first { it.key == "series|b" }.hidden)
        assertEquals(true, merged.first { it.key == "series|c" }.hidden)
        assertEquals("C", merged.first { it.key == "series|c" }.label)
    }

    @Test
    fun readingOrdersFilterOutHiddenFoldersAndEntries() {
        val visible = comicItem("k1", "Elfes T01", series = "Elfes", originLabel = "Main", relativePath = "Arran/Elfes T01.cbz")
        val hidden = comicItem("k2", "Secret T01", series = "Secret", originLabel = "Main", relativePath = "Prive/Secret T01.cbz")
        val all = listOf(visible, hidden)
        val matcher = ComicHiddenMatcher(setOf(hiddenFolderKey("Main", listOf("Prive"))))

        val mixedOrder = ComicReadingOrderDto(
            id = "o1",
            title = "Mixed",
            entries = listOf(
                ComicReadingOrderEntryDto(uid = "e1", comicKey = "k1", seriesName = "Elfes", title = "Elfes T01"),
                ComicReadingOrderEntryDto(uid = "e2", comicKey = "k2", seriesName = "Secret", title = "Secret T01"),
            ),
        )
        val hiddenOnlyOrder = ComicReadingOrderDto(
            id = "o2",
            title = "Prive Order",
            entries = listOf(
                ComicReadingOrderEntryDto(uid = "e3", comicKey = "k2", seriesName = "Secret", title = "Secret T01"),
            ),
        )

        val filtered = matcher.filterReadingOrders(listOf(mixedOrder, hiddenOnlyOrder), all)
        assertEquals(1, filtered.size)
        assertEquals("o1", filtered.first().id)
        assertEquals(listOf("e1"), filtered.first().entries.map { it.uid })
    }

    @Test
    fun quickSearchExcludesHiddenItemsWhenLockedAndShowsWhenUnlocked() = runBlocking {
        val dir = Files.createTempDirectory("hidden-qs-test").toFile()
        try {
            val storage = FolderFileStorageManager(dir)
            val extStore = ComicExternalLibraryStore(
                storage = storage,
                access = UnsupportedComicExternalFolderAccess,
                opener = UnsupportedComicBookOpener,
            )
            val source = ComicExternalSource(id = "src-1", displayName = "BD", path = "/tmp/bd", isAccessible = true)
            val visEntry = ComicExternalIndexEntry(
                key = "k_vis",
                sourceId = "src-1",
                relativePath = "Fantasy/Thorgal T01.cbz",
                uriOrPath = "/tmp/bd/Fantasy/Thorgal T01.cbz",
                fileName = "Thorgal T01.cbz",
                formatName = "CBZ",
                parentFolderName = "Fantasy",
            )
            val hidEntry = ComicExternalIndexEntry(
                key = "k_hid",
                sourceId = "src-1",
                relativePath = "Adulte/Thorgal Parodie.cbz",
                uriOrPath = "/tmp/bd/Adulte/Thorgal Parodie.cbz",
                fileName = "Thorgal Parodie.cbz",
                formatName = "CBZ",
                parentFolderName = "Adulte",
            )
            storage.saveFileNamed(
                COMIC_EXTERNAL_SOURCES_FILE,
                """{"schemaVersion":1,"sources":[{"id":"src-1","displayName":"BD","path":"/tmp/bd","isAccessible":true}]}""".encodeToByteArray(),
            )
            storage.saveFileNamed(
                COMIC_EXTERNAL_INDEX_FILE,
                """{"schemaVersion":1,"entries":[
                    {"key":"k_vis","sourceId":"src-1","relativePath":"Fantasy/Thorgal T01.cbz","uriOrPath":"/tmp/bd/Fantasy/Thorgal T01.cbz","fileName":"Thorgal T01.cbz","formatName":"CBZ","parentFolderName":"Fantasy"},
                    {"key":"k_hid","sourceId":"src-1","relativePath":"Adulte/Thorgal Parodie.cbz","uriOrPath":"/tmp/bd/Adulte/Thorgal Parodie.cbz","fileName":"Thorgal Parodie.cbz","formatName":"CBZ","parentFolderName":"Adulte"}
                ]}""".encodeToByteArray(),
            )
            extStore.loadCached()

            val matcher = ComicHiddenMatcher(setOf(hiddenFolderKey(source.displayName, listOf("Adulte"))))
            val lockedHits = searchComicsForQuickPalette(extStore, emptyMap(), "thorgal", limit = 8, hiddenMatcher = matcher)
            assertEquals(listOf(visEntry.uniqueKey), lockedHits.map { it.uniqueKey })

            val unlockedHits = searchComicsForQuickPalette(extStore, emptyMap(), "thorgal", limit = 8, hiddenMatcher = null)
            assertEquals(setOf(visEntry.uniqueKey, hidEntry.uniqueKey), unlockedHits.map { it.uniqueKey }.toSet())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun nfdAndNfcFolderSegmentsProduceIdenticalKeysAndMatchInBatchEvaluator() {
        val nfdFolder = "Charmes de l'infirmie\u0300re (Les)"
        val nfcFolder = "Charmes de l'infirmi\u00e8re (Les)"
        val nfdKey = hiddenFolderKey("BD", listOf(nfdFolder))
        val nfcKey = hiddenFolderKey("BD", listOf(nfcFolder))
        assertEquals(nfcKey, nfdKey)
        assertEquals("folder|bd/charmes de l infirmiere les", nfcKey)

        val matcher = ComicHiddenMatcher(setOf(nfcKey))
        assertTrue(matcher.isFolderHidden("BD", "$nfdFolder/T01.cbz"))
        assertTrue(matcher.isFolderHidden("BD", "$nfcFolder/T01.cbz"))

        val batch = matcher.createBatchEvaluator()
        val nfdItem = comicItem("k_nfd", "T01", originLabel = "BD", relativePath = "$nfdFolder/T01.cbz")
        val nfcItem = comicItem("k_nfc", "T01", originLabel = "BD", relativePath = "$nfcFolder/T01.cbz")
        val otherItem = comicItem("k_other", "T01", originLabel = "BD", relativePath = "Thorgal/T01.cbz")
        assertTrue(batch.isItemHidden(nfdItem))
        assertTrue(batch.isItemHidden(nfcItem))
        assertFalse(batch.isItemHidden(otherItem))
    }

    @Test
    fun batchEvaluatorMatchesIsItemHiddenAcrossAllRuleKinds() {
        val srcItem = comicItem("k_src", "Book", sourceId = "src-2", originLabel = "SecretDisk", relativePath = "Any/Book.cbz")
        val folderItem = comicItem("k_fld", "Vol 1", originLabel = "BD", relativePath = "Prive/Vol 1.cbz")
        val nestedItem = comicItem("k_nst", "Vol 2", originLabel = "BD", relativePath = "Prive/Sub/Vol 2.cbz")
        val seriesItem = comicItem("k_ser", "Elfes T01", series = "Elfes", originLabel = "BD", relativePath = "Fantasy/Elfes T01.cbz")
        val comicRuleItem = comicItem("k_com", "Solo", originLabel = "BD", relativePath = "Solo.cbz")
        val visibleItem = comicItem("k_vis", "Thorgal T01", series = "Thorgal", originLabel = "BD", relativePath = "Fantasy/Thorgal T01.cbz")

        val matcher = ComicHiddenMatcher(
            setOf(
                hiddenSourceKey("SecretDisk"),
                hiddenFolderKey("BD", listOf("Prive")),
                hiddenSeriesKey("Elfes"),
                hiddenComicKey("k_com"),
            ),
        )
        val batch = matcher.createBatchEvaluator()
        for (item in listOf(srcItem, folderItem, nestedItem, seriesItem, comicRuleItem, visibleItem)) {
            assertEquals(matcher.isItemHidden(item), batch.isItemHidden(item), "Mismatch for ${item.storedName}")
        }
    }

    @Test
    fun snapshotPopulatesVisibleItemsAndPatchKeepsItInSync() {
        val src = ComicExternalSource(id = "src-1", displayName = "BD", path = "/tmp/bd", isAccessible = true)
        val visEntry = ComicExternalIndexEntry(
            key = "k_vis",
            sourceId = "src-1",
            relativePath = "Fantasy/Thorgal T01.cbz",
            uriOrPath = "/tmp/bd/Fantasy/Thorgal T01.cbz",
            fileName = "Thorgal T01.cbz",
            formatName = "CBZ",
            parentFolderName = "Fantasy",
        )
        val hidEntry = ComicExternalIndexEntry(
            key = "k_hid",
            sourceId = "src-1",
            relativePath = "Adulte/Secret.cbz",
            uriOrPath = "/tmp/bd/Adulte/Secret.cbz",
            fileName = "Secret.cbz",
            formatName = "CBZ",
            parentFolderName = "Adulte",
        )
        val srcMap = mapOf(src.id to src)

        val snapNoHidden = buildLibraryWorkspaceSnapshot(
            libraryFiles = emptyList(),
            externalEntries = listOf(visEntry, hidEntry),
            externalSourceById = srcMap,
            externalCoverPaths = emptyMap(),
            comicStates = emptyMap(),
            comicPosterPaths = emptyMap(),
            standaloneOriginLabel = "Autonome",
            hiddenMatcher = ComicHiddenMatcher.EMPTY,
        )
        assertTrue(snapNoHidden.visibleItems === snapNoHidden.items)
        assertEquals(2, snapNoHidden.visibleItems.size)

        val matcher = ComicHiddenMatcher(setOf(hiddenFolderKey("BD", listOf("Adulte"))))
        val snapWithHidden = buildLibraryWorkspaceSnapshot(
            libraryFiles = emptyList(),
            externalEntries = listOf(visEntry, hidEntry),
            externalSourceById = srcMap,
            externalCoverPaths = emptyMap(),
            comicStates = emptyMap(),
            comicPosterPaths = emptyMap(),
            standaloneOriginLabel = "Autonome",
            hiddenMatcher = matcher,
        )
        assertEquals(2, snapWithHidden.items.size)
        assertEquals(listOf("k_vis"), snapWithHidden.visibleItems.map { it.storedName })
        assertTrue(snapWithHidden.items.first { it.storedName == "k_hid" }.isHidden)

        val patched = patchSnapshotCoverPaths(snapWithHidden, mapOf("k_vis" to "/tmp/cover.jpg"))
        assertEquals(listOf("k_vis"), patched.visibleItems.map { it.storedName })
        assertEquals("/tmp/cover.jpg", patched.visibleItems.first().coverPosterPath)
        assertEquals("/tmp/cover.jpg", patched.items.first { it.storedName == "k_vis" }.coverPosterPath)
    }

    @Test
    fun patchSnapshotHiddenFlagsPreservesUntouchedReferencesAndUpdatesVisibleItems() {
        val src = ComicExternalSource(id = "src-1", displayName = "BD", path = "/tmp/bd", isAccessible = true)
        val visEntry = ComicExternalIndexEntry(
            key = "k_vis",
            sourceId = "src-1",
            relativePath = "Fantasy/Thorgal T01.cbz",
            uriOrPath = "/tmp/bd/Fantasy/Thorgal T01.cbz",
            fileName = "Thorgal T01.cbz",
            formatName = "CBZ",
            parentFolderName = "Fantasy",
        )
        val hidEntry = ComicExternalIndexEntry(
            key = "k_hid",
            sourceId = "src-1",
            relativePath = "Adulte/Secret.cbz",
            uriOrPath = "/tmp/bd/Adulte/Secret.cbz",
            fileName = "Secret.cbz",
            formatName = "CBZ",
            parentFolderName = "Adulte",
        )
        val initial = buildLibraryWorkspaceSnapshot(
            libraryFiles = emptyList(),
            externalEntries = listOf(visEntry, hidEntry),
            externalSourceById = mapOf(src.id to src),
            externalCoverPaths = emptyMap(),
            comicStates = emptyMap(),
            comicPosterPaths = emptyMap(),
            standaloneOriginLabel = "Autonome",
            hiddenMatcher = ComicHiddenMatcher.EMPTY,
        )
        val origVis = initial.items.first { it.storedName == "k_vis" }
        val origHid = initial.items.first { it.storedName == "k_hid" }

        // Hide Adulte -> untouched visible item keeps exact object identity
        val hiddenMatcher = ComicHiddenMatcher(setOf(hiddenFolderKey("BD", listOf("Adulte"))))
        val afterHide = patchSnapshotHiddenFlags(initial, hiddenMatcher)
        assertTrue(afterHide.items.first { it.storedName == "k_vis" } === origVis)
        assertFalse(afterHide.items.first { it.storedName == "k_hid" } === origHid)
        assertTrue(afterHide.items.first { it.storedName == "k_hid" }.isHidden)
        assertEquals(listOf("k_vis"), afterHide.visibleItems.map { it.storedName })

        // Re-patching with identical matcher returns exact same snapshot instance
        val idempotent = patchSnapshotHiddenFlags(afterHide, hiddenMatcher)
        assertTrue(idempotent === afterHide)

        // Unhide all -> visibleItems aliases items again and untouched vis item keeps reference
        val afterClear = patchSnapshotHiddenFlags(afterHide, ComicHiddenMatcher.EMPTY)
        assertTrue(afterClear.items.first { it.storedName == "k_vis" } === origVis)
        assertFalse(afterClear.items.first { it.storedName == "k_hid" }.isHidden)
        assertTrue(afterClear.visibleItems === afterClear.items)
        assertEquals(2, afterClear.visibleItems.size)
    }

    @Test
    fun filterReadingOrdersHandlesMissingEntriesAndScalesWith17kItemsAnd53Orders() {
        val visible = comicItem("k1", "Elfes T01", series = "Elfes", originLabel = "Main", relativePath = "Arran/Elfes T01.cbz")
        val hidden = comicItem("k2", "Secret T01", series = "Secret", originLabel = "Main", relativePath = "Prive/Secret T01.cbz")
        val matcher = ComicHiddenMatcher(setOf(hiddenFolderKey("Main", listOf("Prive"))))

        // Edge case: hidden owned entry + unresolved missing entry -> entire order must be hidden
        val hiddenPlusMissing = ComicReadingOrderDto(
            id = "o_hid_miss",
            title = "Prive with Missing",
            entries = listOf(
                ComicReadingOrderEntryDto(uid = "e1", comicKey = "k2", seriesName = "Secret", title = "Secret T01"),
                ComicReadingOrderEntryDto(uid = "e2", comicKey = null, seriesName = "GhostSeries", tomeNumber = "99", title = "Missing"),
            ),
        )
        // Edge case: only unresolved missing entries -> kept
        val onlyMissing = ComicReadingOrderDto(
            id = "o_only_miss",
            title = "Wishlist",
            entries = listOf(
                ComicReadingOrderEntryDto(uid = "e3", comicKey = null, seriesName = "GhostSeries", tomeNumber = "1", title = "Wishlist 1"),
            ),
        )
        // Edge case: mixed visible + hidden + missing -> keeps visible + missing
        val mixedWithMissing = ComicReadingOrderDto(
            id = "o_mixed",
            title = "Mixed",
            entries = listOf(
                ComicReadingOrderEntryDto(uid = "e4", comicKey = "k1", seriesName = "Elfes", title = "Elfes T01"),
                ComicReadingOrderEntryDto(uid = "e5", comicKey = "k2", seriesName = "Secret", title = "Secret T01"),
                ComicReadingOrderEntryDto(uid = "e6", comicKey = null, seriesName = "GhostSeries", tomeNumber = "2", title = "Missing 2"),
            ),
        )
        val filteredSmall = matcher.filterReadingOrders(
            listOf(hiddenPlusMissing, onlyMissing, mixedWithMissing),
            listOf(visible, hidden),
        )
        assertEquals(listOf("o_only_miss", "o_mixed"), filteredSmall.map { it.id })
        assertEquals(listOf("e4", "e6"), filteredSmall.first { it.id == "o_mixed" }.entries.map { it.uid })

        // Scale regression: 17,000 items, 153 hidden rules (98 folders + 55 comics), 53 reading orders / 1,572 entries (81 missing keys)
        val totalItems = 17_000
        val allItems = ArrayList<ComicLibraryItem>(totalItems)
        for (i in 0 until totalItems) {
            val folderIdx = i % 500
            val folder = "Folder_${folderIdx.toString().padStart(3, '0')}"
            allItems += comicItem(
                storedName = "fp_${i.toString().padStart(16, '0')}",
                title = "Serie_$folderIdx T${(i / 500) + 1}",
                series = "Serie_$folderIdx",
                originLabel = "BD",
                relativePath = "$folder/T${(i / 500) + 1}.cbz",
            )
        }
        val hiddenRuleKeys = buildSet {
            for (f in 0 until 98) add(hiddenFolderKey("BD", listOf("Folder_${f.toString().padStart(3, '0')}")))
            for (c in 0 until 55) add(hiddenComicKey("fp_${(5_000 + c).toString().padStart(16, '0')}"))
        }
        val scaleMatcher = ComicHiddenMatcher(hiddenRuleKeys)
        val orders = (0 until 53).map { oIdx ->
            val count = if (oIdx < 35) 30 else 29 // 1,572 entries total
            val entries = (0 until count).map { eIdx ->
                val isNullKey = (oIdx * 30 + eIdx) % 19 == 0 // ~83 null-key entries
                val targetIdx = if (oIdx < 5) (eIdx % 98) else (100 + ((oIdx * 31 + eIdx) % 400))
                ComicReadingOrderEntryDto(
                    uid = "ro_${oIdx}_$eIdx",
                    comicKey = if (isNullKey) null else allItems[targetIdx].storedName,
                    seriesName = if (isNullKey && eIdx % 2 == 0) "UnmatchedSeries_$oIdx" else "Serie_$targetIdx",
                    tomeNumber = "${(eIdx % 5) + 1}",
                    title = "Title $oIdx $eIdx",
                )
            }
            ComicReadingOrderDto(id = "order_$oIdx", title = "Order $oIdx", entries = entries)
        }

        val startNs = System.nanoTime()
        val filteredScale = scaleMatcher.filterReadingOrders(orders, allItems)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("[BENCH] hidden_filter_reading_orders_17k_53orders_ms=$elapsedMs (kept=${filteredScale.size})")
        assertEquals(48, filteredScale.size)
        assertTrue(elapsedMs < 1_500.0, "filterReadingOrders took too long: ${elapsedMs}ms")
    }

    @Test
    fun asyncPersistScopeCoalescesAndPersistsLatestHiddenRules() = runBlocking {
        val settings = InMemoryDeviceSettings()
        val prefs = ComicReaderPreferences(settings)
        val clock = FakeClock(10_000L)
        val persistScope = CoroutineScope(SupervisorJob())
        try {
            val store = ComicHiddenStore(prefs, clock = clock, persistScope = persistScope)
            store.hide(hiddenSeriesKey("Alpha"), "Alpha")
            store.hide(hiddenSeriesKey("Beta"), "Beta")
            store.unhide(hiddenSeriesKey("Alpha"))
            repeat(50) {
                val probe = ComicHiddenStore(prefs, clock = clock)
                if (!probe.matcher.value.isDirectlyHidden(hiddenSeriesKey("Alpha")) &&
                    probe.matcher.value.isDirectlyHidden(hiddenSeriesKey("Beta"))
                ) {
                    return@repeat
                }
                delay(20L)
            }
            val reloaded = ComicHiddenStore(prefs, clock = clock)
            assertFalse(reloaded.matcher.value.isDirectlyHidden(hiddenSeriesKey("Alpha")))
            assertTrue(reloaded.matcher.value.isDirectlyHidden(hiddenSeriesKey("Beta")))
        } finally {
            persistScope.cancel()
        }
    }

    @Test
    fun nfdCombiningDiacriticsMatchHiddenSeriesAndSearch() {
        val nfcSeries = "Été Indien"
        val nfdSeries = "E\u0301te\u0301 Indien"
        val nfdItem = comicItem(
            storedName = "k_nfd_series",
            title = "E\u0301te\u0301 Indien T01",
            series = nfdSeries,
            originLabel = "BD",
            relativePath = "E\u0301te\u0301/T01.cbz",
        )
        val matcher = ComicHiddenMatcher(setOf(hiddenSeriesKey(nfcSeries)))
        assertTrue(matcher.isItemHidden(nfdItem), "NFC hidden series rule must match NFD item.normalizedSeries")
        assertTrue(matcher.createBatchEvaluator().isItemHidden(nfdItem))
        assertEquals("ete indien", nfdItem.normalizedSeries)
        val searchHits = searchComicLibrary(listOf(nfdItem), ComicLibraryFilter.ALL, "ete").items
        assertEquals(listOf("k_nfd_series"), searchHits.map { it.storedName })
    }

    @Test
    fun resolveFolderHiddenRuleMatchesWithPrecomputedMultiSourceFlag() {
        val s1a = comicItem("a1", "Book 1", originLabel = "USB", relativePath = "Manga/OnePiece/T01.cbz")
            .copy(externalSourceId = "src-1")
        val s2a = comicItem("b1", "Book 2", originLabel = "NAS", relativePath = "Manga/Naruto/T01.cbz")
            .copy(externalSourceId = "src-2")
        val singleAll = listOf(s1a)
        val multiAll = listOf(s1a, s2a)

        assertEquals(
            resolveFolderHiddenRule(listOf("Manga"), listOf(s1a), singleAll),
            resolveFolderHiddenRule(listOf("Manga"), listOf(s1a), singleAll, hasMultipleSources = false),
        )
        assertEquals(
            resolveFolderHiddenRule(listOf("USB", "Manga"), listOf(s1a), multiAll),
            resolveFolderHiddenRule(listOf("USB", "Manga"), listOf(s1a), multiAll, hasMultipleSources = true),
        )
        assertEquals(
            hiddenSourceKey("USB") to "USB",
            resolveFolderHiddenRule(listOf("USB"), listOf(s1a), multiAll, hasMultipleSources = true),
        )
    }

    @Test
    fun buildComicFolderViewPrecomputedNodeStatsMatchLazyEvaluation() {
        val items = listOf(
            comicItem("c1", "A1", series = "Alpha", originLabel = "BD", relativePath = "Mega/Alpha/T01.cbz")
                .copy(coverPosterPath = null, isHidden = true, isOfflineUnavailable = true, lastReadAt = 50L, updatedAtMillis = 100L),
            comicItem("c2", "A2", series = "Alpha", originLabel = "BD", relativePath = "Mega/Alpha/T02.cbz")
                .copy(
                    coverPosterPath = "/cov/2.jpg",
                    isHidden = true,
                    isOfflineUnavailable = true,
                    lastReadAt = 250L,
                    updatedAtMillis = 500L,
                    progress = ComicCardProgress(currentPage = 49, pageCount = 50, isRead = true, isFavorite = true),
                ),
            comicItem("c3", "B1", series = "Beta", originLabel = "BD", relativePath = "Mega/Beta/T01.cbz")
                .copy(coverPosterPath = "/cov/3.jpg", isHidden = true, isOfflineUnavailable = true, lastReadAt = 100L, updatedAtMillis = 300L),
            comicItem("c4", "B2", series = "Beta", originLabel = "BD", relativePath = "Mega/Beta/T02.cbz")
                .copy(coverPosterPath = null, isHidden = true, isOfflineUnavailable = true, lastReadAt = 0L, updatedAtMillis = 200L),
        )
        val entries = buildComicFolderView(items, emptyList(), ComicLibrarySort.RECENT)
        val precomputedNode = (entries.single() as ComicBrowseEntry.Subfolder).node
        val lazyNode = ComicFolderNode(
            path = precomputedNode.path,
            name = precomputedNode.name,
            directSubfolderCount = precomputedNode.directSubfolderCount,
            items = precomputedNode.items,
        )
        assertEquals(lazyNode, precomputedNode)
        assertEquals(lazyNode.leadItems.map { it.storedName }, precomputedNode.leadItems.map { it.storedName })
        assertEquals(lazyNode.readCount, precomputedNode.readCount)
        assertEquals(lazyNode.isFavorite, precomputedNode.isFavorite)
        assertEquals(lazyNode.isHidden, precomputedNode.isHidden)
        assertEquals(lazyNode.isOfflineUnavailable, precomputedNode.isOfflineUnavailable)
        assertEquals(lazyNode.lastReadAt, precomputedNode.lastReadAt)
        assertEquals(lazyNode.latestUpdatedAtMillis, precomputedNode.latestUpdatedAtMillis)
        assertEquals(lazyNode.progressFraction, precomputedNode.progressFraction)
    }

    @Test
    fun hasItemInsideComicFolderMatchesItemsInsideComicFolder() {
        val a = comicItem("k1", "Book 1", originLabel = "BD", relativePath = "Univers/Sub/Book 1.cbz")
        val b = comicItem("k2", "Book 2", originLabel = "BD", relativePath = "Other/Book 2.cbz")
        val items = listOf(a, b)
        assertTrue(hasItemInsideComicFolder(items, listOf("Univers")))
        assertTrue(hasItemInsideComicFolder(items, listOf("univers", "sub")))
        assertFalse(hasItemInsideComicFolder(items, listOf("Missing")))
        assertFalse(hasItemInsideComicFolder(items, emptyList()))
    }
}
