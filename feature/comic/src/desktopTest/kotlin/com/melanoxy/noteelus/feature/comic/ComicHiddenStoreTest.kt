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
}
