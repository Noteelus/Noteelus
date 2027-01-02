package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.data.drive.CloudComicEntryDto
import com.melanoxy.noteelus.data.drive.CloudComicMetadataDto
import com.melanoxy.noteelus.data.drive.CloudComicSourceCatalogDto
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
import com.melanoxy.noteelus.core.platform.ComicBookInfo
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicExternalFileEntry
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalScanResult
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.externalComicKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ComicExternalLibraryStoreTest {

    @Test
    fun persistsSourcesIndexAndCoversIncrementallyAndPrunesOnRemove() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-store-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val samplePng = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(32, 48, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            val sampleCover = com.melanoxy.noteelus.core.platform.decodeComicImageBitmap(samplePng, 64)!!

            val source = ComicExternalSource(
                id = "src_deadbeef01234567",
                displayName = "Mes BD",
                path = "/fake/comics",
            )
            var currentEntries = listOf(
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Elfes/T01.cbz",
                    uriOrPath = "/fake/comics/Elfes/T01.cbz",
                    fileName = "T01.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 10_000L,
                    lastModifiedMillis = 1_000L,
                ),
            )
            var infoCalls = 0
            var coverCalls = 0
            var released = false

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(currentEntries, isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo {
                    infoCalls++
                    return ComicBookInfo(
                        format = entry.format,
                        pageCount = 48,
                        firstPageAspectRatio = 0.7f,
                        metadata = ComicBookMetadata(title = "Tome 1", series = "Elfes", number = "1"),
                    )
                }
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage {
                    coverCalls++
                    return sampleCover
                }
                override suspend fun releaseFolder(source: ComicExternalSource) {
                    released = true
                }
            }

            // First add + scan indexes metadata and caches cover thumbnail on disk
            val store1 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(store1.addFolder())
            assertEquals(1, store1.sources.value.size)
            assertEquals(1, store1.entries.value.size)
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)

            val expectedKey = externalComicKey(source.id, "Elfes/T01.cbz")
            val cachedPath = store1.coverPaths.value[expectedKey]
            assertNotNull(cachedPath)
            assertTrue(storage.comicCoverExists(expectedKey))

            // Fresh store instance reloads sources, index, and cached cover immediately with zero I/O
            val store2 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store2.loadCached()
            assertEquals(1, store2.sources.value.size)
            assertEquals(1, store2.entries.value.size)
            assertEquals(48, store2.entries.value.single().pageCount)
            assertEquals("Elfes", store2.entries.value.single().metadata?.series)
            assertEquals(cachedPath, store2.coverPaths.value[expectedKey])

            // Incremental rescan of unchanged file skips infoOf AND renderCover
            store2.rescanAll()
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)

            // Removing the source folder releases OS grant and prunes orphaned thumbnail
            store2.removeFolder(source.id)
            assertTrue(released)
            assertTrue(store2.sources.value.isEmpty())
            assertTrue(store2.entries.value.isEmpty())
            assertFalse(storage.comicCoverExists(expectedKey))
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun migratesLegacyExtKeyToFingerprintAndRetainsOfflineEntries() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-migrate-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val samplePng = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(32, 48, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            val sampleCover = com.melanoxy.noteelus.core.platform.decodeComicImageBitmap(samplePng, 64)!!

            val source = ComicExternalSource(
                id = "src_deadbeef01234567",
                displayName = "SD Card",
                path = "/fake/sd",
            )
            val fileEntry = ComicExternalFileEntry(
                sourceId = source.id,
                relativePath = "Blacksad/T01.cbz",
                uriOrPath = "/fake/sd/Blacksad/T01.cbz",
                fileName = "T01.cbz",
                format = ComicFormat.CBZ,
                sizeBytes = 25_000L,
                lastModifiedMillis = 2_000L,
            )
            val fpKey = "fp_112233445566778899aabbcc"
            var fingerprintToReturn: String? = null
            var accessible = true
            val migrations = mutableListOf<Pair<String, String>>()

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    if (accessible) ComicExternalScanResult(listOf(fileEntry), isAccessible = true)
                    else ComicExternalScanResult(emptyList(), isAccessible = false)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String? = fingerprintToReturn
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(entry.format, 52, 0.7f, ComicBookMetadata(title = "Tome 1", series = "Blacksad"))
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage = sampleCover
            }

            val store = ComicExternalLibraryStore(
                storage = storage,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                onMigrateComicKey = { oldKey, newKey -> migrations += oldKey to newKey },
            )
            // Initial scan under legacy `ext_` key (simulating pre-upgrade index)
            assertNotNull(store.addFolder())
            val legacyKey = fileEntry.key
            assertEquals(legacyKey, store.entries.value.single().key)
            assertTrue(storage.comicCoverExists(legacyKey))

            // Fingerprint becomes available -> migrates key + copies cover + calls onMigrateComicKey
            fingerprintToReturn = fpKey
            store.rescanAll()
            assertEquals(fpKey, store.entries.value.single().key)
            assertEquals(listOf(legacyKey to fpKey), migrations)
            assertTrue(storage.comicCoverExists(fpKey))
            assertFalse(storage.comicCoverExists(legacyKey))

            // SD card removed -> marks source inaccessible, keeps entry AND cached cover intact!
            accessible = false
            store.rescanAll()
            assertFalse(store.sources.value.single().isAccessible)
            assertEquals(1, store.entries.value.size)
            assertEquals(fpKey, store.entries.value.single().key)
            assertTrue(storage.comicCoverExists(fpKey))
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun loadsLegacySourcesJsonContainingIncludePdfsField() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-legacy-json-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val legacyJson = """
                {
                  "schemaVersion": 1,
                  "sources": [
                    {
                      "id": "src_0123456789abcdef",
                      "displayName": "BD",
                      "path": "/Volumes/BD/BD",
                      "includePdfs": false,
                      "itemCount": 12,
                      "isAccessible": true
                    }
                  ]
                }
            """.trimIndent()
            storage.saveFileNamed(COMIC_EXTERNAL_SOURCES_FILE, legacyJson.encodeToByteArray())

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store.loadCached()
            assertEquals(1, store.sources.value.size)
            assertEquals("BD", store.sources.value.single().displayName)
            assertEquals("/Volumes/BD/BD", store.sources.value.single().path)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun incrementalRescanReportsOnlyWorkItemsSkipsUnchangedAndReusesMovedFingerprints() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-inc-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val samplePng = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(32, 48, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            val sampleCover = com.melanoxy.noteelus.core.platform.decodeComicImageBitmap(samplePng, 64)!!

            val source = ComicExternalSource(
                id = "src_deadbeef01234567",
                displayName = "BD",
                path = "/fake/bd",
            )
            var currentEntries = listOf(
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "SerieA/T01.cbz",
                    uriOrPath = "/fake/bd/SerieA/T01.cbz",
                    fileName = "T01.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 10_000L,
                    lastModifiedMillis = 1_000L,
                ),
            )
            val fpMap = mutableMapOf(
                "T01.cbz" to "fp_aaaaaaaaaaaaaaaaaaaaaaaa",
                "T02.cbz" to "fp_bbbbbbbbbbbbbbbbbbbbbbbb",
            )
            var infoCalls = 0
            var coverCalls = 0
            var fingerprintCalls = 0

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(currentEntries, isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String? {
                    fingerprintCalls++
                    return fpMap[entry.fileName]
                }
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo {
                    infoCalls++
                    return ComicBookInfo(entry.format, 44, 0.7f, ComicBookMetadata(title = entry.fileName, series = "Serie"))
                }
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage {
                    coverCalls++
                    return sampleCover
                }
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            val initialProgress = mutableListOf<Pair<Int, Int>?>()
            val initialJob = launch(UnconfinedTestDispatcher(testScheduler)) {
                store.indexingProgress.toList(initialProgress)
            }
            assertNotNull(store.addFolder())
            initialJob.cancel()
            assertTrue(
                initialProgress.contains(0 to 0),
                "Expected indeterminate (0 to 0) scanning state during addFolder(), got $initialProgress",
            )
            assertEquals(null, store.indexingProgress.value)
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)
            assertEquals(1, fingerprintCalls)

            // Unchanged rescan emits NO indexing progress and does zero fingerprint/info/cover work.
            val unchangedProgress = mutableListOf<Pair<Int, Int>?>()
            val unchangedJob = launch(UnconfinedTestDispatcher(testScheduler)) {
                store.indexingProgress.toList(unchangedProgress)
            }
            store.rescanAll()
            unchangedJob.cancel()
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)
            assertEquals(1, fingerprintCalls)
            assertTrue(unchangedProgress.all { it == null }, "Expected no progress bar for unchanged rescan, got $unchangedProgress")

            // Adding 1 new comic reports progress only for that 1 work item.
            currentEntries = currentEntries + ComicExternalFileEntry(
                sourceId = source.id,
                relativePath = "SerieA/T02.cbz",
                uriOrPath = "/fake/bd/SerieA/T02.cbz",
                fileName = "T02.cbz",
                format = ComicFormat.CBZ,
                sizeBytes = 12_000L,
                lastModifiedMillis = 2_000L,
            )
            val addProgress = mutableListOf<Pair<Int, Int>?>()
            val addJob = launch(UnconfinedTestDispatcher(testScheduler)) {
                store.indexingProgress.toList(addProgress)
            }
            store.rescanAll()
            addJob.cancel()
            assertEquals(2, infoCalls)
            assertEquals(2, coverCalls)
            assertEquals(listOf(0 to 1, 1 to 1), addProgress.filterNotNull())

            // Moving/renaming T01.cbz into another subfolder keeps fp_ and skips infoOf and renderCover.
            currentEntries = listOf(
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Deplace/T01.cbz",
                    uriOrPath = "/fake/bd/Deplace/T01.cbz",
                    fileName = "T01.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 10_000L,
                    lastModifiedMillis = 1_000L,
                ),
                currentEntries[1],
            )
            store.rescanAll()
            assertEquals(2, infoCalls)
            assertEquals(2, coverCalls)
            val moved = store.entries.value.first { it.key == "fp_aaaaaaaaaaaaaaaaaaaaaaaa" }
            assertEquals("Deplace/T01.cbz", moved.relativePath)
            assertEquals("Deplace", moved.parentFolderName)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun failedInfoAndCoverAreNotRetriedUntilFileChangesAndPrunePreservesInternalCovers() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-fail-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val internalCoverKey = "internal-uuid.cbz"
            storage.saveComicCover(internalCoverKey, byteArrayOf(1, 2, 3))

            val source = ComicExternalSource(
                id = "src_deadbeef01234567",
                displayName = "BD",
                path = "/fake/bd",
            )
            var currentMtime = 1_000L
            var infoCalls = 0
            var coverCalls = 0

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(
                        listOf(
                            ComicExternalFileEntry(
                                sourceId = source.id,
                                relativePath = "Broken.pdf",
                                uriOrPath = "/fake/bd/Broken.pdf",
                                fileName = "Broken.pdf",
                                format = ComicFormat.PDF,
                                sizeBytes = 5_000L,
                                lastModifiedMillis = currentMtime,
                            ),
                        ),
                        isAccessible = true,
                    )
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String =
                    "fp_cccccccccccccccccccccccc"
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo? {
                    infoCalls++
                    return null
                }
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage? {
                    coverCalls++
                    return null
                }
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(store.addFolder())
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)
            assertTrue(store.entries.value.single().infoFailed)
            assertTrue(store.entries.value.single().coverFailed)
            assertTrue(storage.comicCoverExists(internalCoverKey))

            // Subsequent rescan does NOT retry failed file while size & mtime are unchanged.
            store.rescanAll()
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)
            assertTrue(storage.comicCoverExists(internalCoverKey))

            // Modifying the file's mtime triggers a retry.
            currentMtime = 2_000L
            store.rescanAll()
            assertEquals(2, infoCalls)
            assertEquals(2, coverCalls)
            assertTrue(storage.comicCoverExists(internalCoverKey))
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun indexEntryOpensSessionOnceForInfoAndCoverAndRemoveCancelsInFlightScan() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-single-open-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val samplePng = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(32, 48, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            val sampleCover = com.melanoxy.noteelus.core.platform.decodeComicImageBitmap(samplePng, 64)!!

            val source = ComicExternalSource(
                id = "src_singleopen012345",
                displayName = "BD",
                path = "/fake/bd",
            )
            val entries = List(6) { i ->
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "S/T0${i + 1}.cbz",
                    uriOrPath = "/fake/bd/S/T0${i + 1}.cbz",
                    fileName = "T0${i + 1}.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 10_000L + i,
                    lastModifiedMillis = 1_000L,
                )
            }
            val sessionOpens = java.util.concurrent.atomic.AtomicInteger(0)
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(entries, isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String =
                    "fp_0000000000000000000000${entry.fileName.filter { it.isDigit() }}"
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession {
                    sessionOpens.incrementAndGet()
                    return object : ComicBookSession {
                        override val format: ComicFormat = ComicFormat.CBZ
                        override val pageCount: Int = 20
                        override val metadata = ComicBookMetadata(title = entry.fileName, series = "S")
                        override val pages = List(20) { p ->
                            com.melanoxy.noteelus.core.platform.ComicPageEntry(
                                index = p,
                                entryName = "p$p.png",
                                pageType = if (p == 0) com.melanoxy.noteelus.core.platform.ComicPageType.FRONT_COVER else com.melanoxy.noteelus.core.platform.ComicPageType.STORY,
                            )
                        }
                        override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
                        override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage = sampleCover
                        override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int> = 32 to 48
                        override fun close() = Unit
                    }
                }
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(store.addFolder())
            assertEquals(6, store.entries.value.size)
            assertEquals(6, sessionOpens.get(), "Expected single session open per file for info + cover")

            // Removing source clears entries & sources cleanly
            store.removeFolder(source.id)
            assertTrue(store.sources.value.isEmpty())
            assertTrue(store.entries.value.isEmpty())
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun portableCacheTransfersBetweenDevicesHandlesUpgradeReadOnlyAndAutoLoadsBeforeRescan() = runTest {
        val deviceAHome = Files.createTempDirectory("noteelus-ext-device-a")
        val deviceBHome = Files.createTempDirectory("noteelus-ext-device-b")
        val driveRoot = Files.createTempDirectory("noteelus-ext-shared-drive")
        val prevOverride = appDataDirectoryOverride
        try {
            val samplePng = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(32, 48, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            val sampleCover = com.melanoxy.noteelus.core.platform.decodeComicImageBitmap(samplePng, 64)!!

            // Shared in-memory portable cache backing the external drive
            var portableIndexBytes: ByteArray? = null
            val portableCovers = mutableMapOf<String, ByteArray>()
            var readOnlyDrive = false

            val source = ComicExternalSource(
                id = "src_shared0123456789",
                displayName = "DD Externe",
                path = driveRoot.toString(),
            )
            val keyA = "fp_1234567890abcdef12345678"
            var mtimeOffsetMs = 0L
            var infoCalls = 0
            var coverCalls = 0
            var fpCalls = 0
            var sessionCalls = 0

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(
                        listOf(
                            ComicExternalFileEntry(
                                sourceId = source.id,
                                relativePath = "Astérix/T01.cbz",
                                uriOrPath = "$driveRoot/Astérix/T01.cbz",
                                fileName = "T01.cbz",
                                format = ComicFormat.CBZ,
                                sizeBytes = 42_000L,
                                lastModifiedMillis = 10_000L + mtimeOffsetMs,
                            ),
                        ),
                        isAccessible = true,
                    )
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String {
                    fpCalls++
                    return keyA
                }
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? {
                    sessionCalls++
                    return null
                }
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo {
                    infoCalls++
                    return ComicBookInfo(entry.format, 48, 0.7f, ComicBookMetadata(title = "Astérix le Gaulois", series = "Astérix"))
                }
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage {
                    coverCalls++
                    return sampleCover
                }
                override suspend fun readPortableIndexBytes(source: ComicExternalSource): ByteArray? = portableIndexBytes
                override suspend fun writePortableIndexBytes(source: ComicExternalSource, bytes: ByteArray): Boolean {
                    if (readOnlyDrive) return false
                    portableIndexBytes = bytes
                    return true
                }
                override suspend fun streamPortableCovers(
                    source: ComicExternalSource,
                    shouldDecode: (key: String) -> Boolean,
                    onCover: suspend (key: String, jpegBytes: ByteArray) -> Unit,
                ): Int {
                    var imported = 0
                    for ((k, bytes) in portableCovers) {
                        if (shouldDecode(k)) {
                            onCover(k, bytes)
                            imported++
                        }
                    }
                    return imported
                }
                override suspend fun writePortableCovers(
                    source: ComicExternalSource,
                    keys: List<String>,
                    readCoverBytes: suspend (key: String) -> ByteArray?,
                ): Boolean {
                    if (readOnlyDrive) return false
                    portableCovers.clear()
                    for (k in keys) {
                        val b = readCoverBytes(k) ?: continue
                        portableCovers[k] = b
                    }
                    return true
                }
            }

            // Device A (already indexed locally, no portable cache on drive yet — e.g. upgraded Mac)
            appDataDirectoryOverride = deviceAHome.toFile()
            val storageA = FileStorageManagerImpl()
            val storeA = ComicExternalLibraryStore(storageA, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(storeA.addFolder())
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)
            assertEquals(1, fpCalls)
            assertNotNull(portableIndexBytes)
            assertTrue(keyA in portableCovers)

            // Simulate upgrading an already-indexed Mac: clear portable cache, call rescanAll() on fresh store
            // WITHOUT calling loadCached() first -> must auto-load local cache & export portable cache with 0 re-indexing!
            portableIndexBytes = null
            portableCovers.clear()
            val storeAReloaded = ComicExternalLibraryStore(storageA, fakeAccess, UnsupportedComicBookOpener)
            storeAReloaded.rescanAll()
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)
            assertEquals(1, fpCalls)
            assertNotNull(portableIndexBytes)
            assertTrue(keyA in portableCovers)

            // Device B (fresh iPad dataDir) connects the drive with +1000ms exFAT timestamp drift:
            // imports metadata + cover from portable cache with ZERO infoOf/renderCover/computeFingerprint/openComicSession calls!
            appDataDirectoryOverride = deviceBHome.toFile()
            mtimeOffsetMs = 1_000L
            readOnlyDrive = true // also confirms read-only drive does not fail the scan
            val sessionsBeforeB = sessionCalls
            val storageB = FileStorageManagerImpl()
            val storeB = ComicExternalLibraryStore(storageB, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(storeB.addFolder())
            assertEquals(1, infoCalls)
            assertEquals(1, coverCalls)
            assertEquals(1, fpCalls)
            assertEquals(sessionsBeforeB, sessionCalls)
            assertEquals(1, storeB.entries.value.size)
            assertEquals(keyA, storeB.entries.value.single().key)
            assertEquals(48, storeB.entries.value.single().pageCount)
            assertTrue(storageB.comicCoverExists(keyA))
        } finally {
            appDataDirectoryOverride = prevOverride
            deviceAHome.toFile().deleteRecursively()
            deviceBHome.toFile().deleteRecursively()
            driveRoot.toFile().deleteRecursively()
        }
    }

    @Test
    fun ensureLoadedAndRefreshHonorsAutoRefreshWithoutTimeCooldown() = runTest {
        val tempDir = Files.createTempDirectory("noteelus-comic-refresh-mode-test")
        try {
            appDataDirectoryOverride = tempDir.toFile()
            val storage = FileStorageManagerImpl()
            val source = ComicExternalSource(
                id = "src_refresh_mode",
                displayName = "BD",
                path = "/fake/bd",
                bookmarkBase64 = null,
                addedAtMillis = 100L,
            )
            var scanCalls = 0
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override fun formatDisplayPath(source: ComicExternalSource): String = source.path
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun releaseFolder(source: ComicExternalSource) = Unit
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult {
                    scanCalls++
                    return ComicExternalScanResult(
                        entries = listOf(
                            ComicExternalFileEntry(
                                sourceId = source.id,
                                relativePath = "Series/T01.cbz",
                                uriOrPath = "/fake/bd/Series/T01.cbz",
                                fileName = "T01.cbz",
                                format = ComicFormat.CBZ,
                                sizeBytes = 100L,
                                lastModifiedMillis = 1000L,
                            ),
                        ),
                        isAccessible = true,
                        resolvedDisplayName = source.displayName,
                    )
                }
                override suspend fun openRandomAccess(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                ): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                ): String = "fp_111111111111111111111111"
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(
                    format = entry.format,
                    pageCount = 12,
                    firstPageAspectRatio = 0.7f,
                    metadata = null,
                )
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage? = null
            }

            // First store seeds disk cache.
            val store1 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store1.addFolder()
            assertEquals(1, scanCalls)

            // Fresh store with autoRefresh = false loads cache without scanning.
            val store2 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store2.ensureLoadedAndRefresh(autoRefresh = false)
            assertEquals(1, scanCalls)
            assertEquals(1, store2.entries.value.size)

            // Consecutive calls with autoRefresh = true scan immediately (no time cooldown).
            store2.ensureLoadedAndRefresh(autoRefresh = true)
            assertEquals(2, scanCalls)
            store2.ensureLoadedAndRefresh(autoRefresh = true)
            assertEquals(3, scanCalls)
        } finally {
            appDataDirectoryOverride = null
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun exposesCloudCatalogOfflineAndHandsOverWithoutDuplicatesWhenLocalFolderMatches() = runTest {
        val tempDir = Files.createTempDirectory("comic-cloud-catalog-test")
        try {
            appDataDirectoryOverride = tempDir.toFile()
            val storage = FileStorageManagerImpl()
            var scanCalls = 0
            var catalogChangedCount = 0
            val localSource = ComicExternalSource(
                id = "src_ipad_local",
                displayName = "BD iPad",
                path = "/ipad/bd",
                bookmarkBase64 = null,
                addedAtMillis = 200L,
            )
            val sharedFp = "fp_aaaaaaaaaaaaaaaaaaaaaaaa"
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override fun formatDisplayPath(source: ComicExternalSource): String = source.path
                override suspend fun pickFolder(): ComicExternalSource = localSource
                override suspend fun releaseFolder(source: ComicExternalSource) = Unit
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult {
                    scanCalls++
                    return ComicExternalScanResult(
                        entries = listOf(
                            ComicExternalFileEntry(
                                sourceId = source.id,
                                relativePath = "Series/T01.cbz",
                                uriOrPath = "/ipad/bd/Series/T01.cbz",
                                fileName = "T01.cbz",
                                format = ComicFormat.CBZ,
                                sizeBytes = 500L,
                                lastModifiedMillis = 2000L,
                            ),
                        ),
                        isAccessible = true,
                        resolvedDisplayName = source.displayName,
                    )
                }
                override suspend fun openRandomAccess(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                ): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                ): String = sharedFp
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(
                    format = entry.format,
                    pageCount = 42,
                    firstPageAspectRatio = 0.7f,
                    metadata = null,
                )
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage? = null
            }

            val store = ComicExternalLibraryStore(
                storage = storage,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                onCatalogChanged = { catalogChangedCount++ },
            )
            val cloudSource = CloudComicSourceCatalogDto(
                sourceId = "src_mac_cloud",
                displayName = "BD Mac",
                updatedAtMillis = 100L,
                entries = listOf(
                    CloudComicEntryDto(
                        key = sharedFp,
                        relativePath = "Series/T01.cbz",
                        fileName = "T01.cbz",
                        formatName = "CBZ",
                        sizeBytes = 500L,
                        lastModifiedMillis = 2000L,
                        pageCount = 42,
                        metadata = CloudComicMetadataDto(series = "My Series", number = "1"),
                    ),
                ),
            )
            assertTrue(store.applyMergedCloudCatalog(listOf(cloudSource), "hash-1"))
            assertEquals("hash-1", store.currentSyncedCatalogHash())
            assertEquals(1, store.sources.value.size)
            assertTrue(store.sources.value.first().isCloudSynced)
            assertEquals(1, store.entries.value.size)
            assertEquals("", store.entries.value.first().uriOrPath)

            // Rescan skips cloud-only sources and cover caching returns null cleanly
            store.rescanAll()
            assertEquals(0, scanCalls)
            assertEquals(null, store.getOrCacheCoverPath(store.entries.value.first()))

            // Connecting the real local drive hands over seamlessly with zero duplicates
            store.addFolder()
            assertEquals(1, scanCalls)
            assertEquals(1, store.sources.value.size)
            assertEquals(false, store.sources.value.first().isCloudSynced)
            assertEquals(1, store.entries.value.size)
            assertEquals(null, store.currentSyncedCatalogHash())
            assertTrue(catalogChangedCount >= 1)

            // Export reuses the canonical cloud sourceId so Drive never duplicates the same drive
            val exported = store.exportLocalCatalogSources()
            assertEquals(1, exported.size)
            assertEquals("src_mac_cloud", exported.first().sourceId)

            // Removing the local folder records tombstones for both local and canonical cloud IDs
            store.removeFolder(localSource.id)
            assertTrue(store.sources.value.isEmpty())
            assertTrue(store.entries.value.isEmpty())
            val tombstoneIds = store.exportLocalCatalogSources()
                .filter { it.deletedAtMillis != null }
                .map { it.sourceId }
                .toSet()
            assertTrue(localSource.id in tombstoneIds)
            assertTrue("src_mac_cloud" in tombstoneIds)
        } finally {
            appDataDirectoryOverride = null
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun loadCachedAppliesProbeAccessibleImmediatelyBeforePublishingSources() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-probe-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val offlineJson = """
                {
                  "schemaVersion": 1,
                  "sources": [
                    {
                      "id": "src_probe_now_online",
                      "displayName": "DD Reconnecte",
                      "path": "/Volumes/BD/BD",
                      "itemCount": 1,
                      "isAccessible": false
                    },
                    {
                      "id": "src_probe_now_offline",
                      "displayName": "SD Retiree",
                      "path": "/Volumes/SD",
                      "itemCount": 1,
                      "isAccessible": true
                    }
                  ]
                }
            """.trimIndent()
            storage.saveFileNamed(COMIC_EXTERNAL_SOURCES_FILE, offlineJson.encodeToByteArray())

            var scanCalls = 0
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean =
                    source.id == "src_probe_now_online"
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult {
                    scanCalls++
                    return ComicExternalScanResult(emptyList(), isAccessible = true)
                }
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store.loadCached()

            assertEquals(0, scanCalls)
            val byId = store.sources.value.associateBy { it.id }
            assertEquals(true, byId["src_probe_now_online"]?.isAccessible)
            assertEquals(false, byId["src_probe_now_offline"]?.isAccessible)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun lanRemoteCatalogSupersedesInaccessibleLocalSourceButNotAccessibleLocalSource() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-lan-prec-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val sharedFp = "fp_0123456789abcdef01234567"
            val staleLocalOnlyFp = "fp_aaaaaaaaaaaaaaaaaaaaaaaa"
            val newLanOnlyFp = "fp_bbbbbbbbbbbbbbbbbbbbbbbb"

            val localSourceJson = """
                {
                  "schemaVersion": 1,
                  "sources": [
                    {
                      "id": "src_ipad_usb",
                      "displayName": "BD",
                      "path": "/private/var/mobile/Library/LiveFiles/BD",
                      "addedAtMillis": 100,
                      "lastScannedAtMillis": 200,
                      "itemCount": 2,
                      "isAccessible": false
                    }
                  ]
                }
            """.trimIndent()
            val localIndexJson = """
                {
                  "schemaVersion": 1,
                  "entries": [
                    {"key":"$sharedFp","sourceId":"src_ipad_usb","relativePath":"Old/T01.cbz","uriOrPath":"/old/1","fileName":"T01.cbz","formatName":"CBZ","pageCount":48},
                    {"key":"$staleLocalOnlyFp","sourceId":"src_ipad_usb","relativePath":"Deleted/T02.cbz","uriOrPath":"/old/2","fileName":"T02.cbz","formatName":"CBZ","pageCount":48}
                  ]
                }
            """.trimIndent()
            storage.saveFileNamed(COMIC_EXTERNAL_SOURCES_FILE, localSourceJson.encodeToByteArray())
            storage.saveFileNamed(COMIC_EXTERNAL_INDEX_FILE, localIndexJson.encodeToByteArray())

            var probeAccessible = false
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean = probeAccessible
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = probeAccessible)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store.loadCached()
            assertEquals(setOf(sharedFp, staleLocalOnlyFp), store.entries.value.map { it.key }.toSet())

            val remoteCatalog = ComicLanCatalogPayload(
                serverName = "Mac",
                serverId = "mac_srv",
                etag = "etag1",
                updatedAtMillis = 500L,
                sources = listOf(ComicLanSourceDto(id = "src_mac_bd", displayName = "BD Mac", itemCount = 2, updatedAtMillis = 500L)),
                entries = listOf(
                    ComicLanEntryDto(key = sharedFp, sourceId = "src_mac_bd", relativePath = "New/T01.cbz", fileName = "T01.cbz", formatName = "CBZ", pageCount = 48),
                    ComicLanEntryDto(key = newLanOnlyFp, sourceId = "src_mac_bd", relativePath = "Added/T03.cbz", fileName = "T03.cbz", formatName = "CBZ", pageCount = 52),
                ),
            )
            store.setLanRemoteCatalog(remoteCatalog)

            assertEquals(1, store.sources.value.size)
            assertTrue(store.sources.value.single().isLanRemote)
            assertTrue(store.sources.value.single().isAccessible)
            assertEquals(setOf(sharedFp, newLanOnlyFp), store.entries.value.map { it.key }.toSet())
            assertEquals("New/T01.cbz", store.entries.value.first { it.key == sharedFp }.relativePath)
            assertEquals(setOf(sharedFp, newLanOnlyFp), store.lanAvailableKeys.value)

            // When the local drive IS accessible, accessible local beats LAN.
            probeAccessible = true
            store.loadCached(force = true)
            assertEquals(1, store.sources.value.size)
            assertFalse(store.sources.value.single().isLanRemote)
            assertEquals(setOf(sharedFp, staleLocalOnlyFp), store.entries.value.map { it.key }.toSet())
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun newerCloudCatalogSupersedesInaccessibleLocalSourceWhileOlderDoesNot() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-cloud-prec-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val sharedFp = "fp_0123456789abcdef01234567"
            val staleLocalOnlyFp = "fp_cccccccccccccccccccccccc"
            val newerCloudFp = "fp_dddddddddddddddddddddddd"

            storage.saveFileNamed(
                COMIC_EXTERNAL_SOURCES_FILE,
                """{"schemaVersion":1,"sources":[{"id":"src_usb","displayName":"BD","path":"/usb/BD","addedAtMillis":100,"lastScannedAtMillis":500,"itemCount":2,"isAccessible":false}]}""".encodeToByteArray(),
            )
            storage.saveFileNamed(
                COMIC_EXTERNAL_INDEX_FILE,
                """{"schemaVersion":1,"entries":[{"key":"$sharedFp","sourceId":"src_usb","relativePath":"A/1.cbz","uriOrPath":"/usb/1","fileName":"1.cbz","formatName":"CBZ"},{"key":"$staleLocalOnlyFp","sourceId":"src_usb","relativePath":"B/2.cbz","uriOrPath":"/usb/2","fileName":"2.cbz","formatName":"CBZ"}]}""".encodeToByteArray(),
            )

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean = false
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = false)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store.loadCached()

            // Older cloud source does NOT replace local cache.
            store.applyMergedCloudCatalog(
                listOf(
                    CloudComicSourceCatalogDto(
                        sourceId = "src_cloud",
                        displayName = "BD Cloud",
                        updatedAtMillis = 400L,
                        entries = listOf(CloudComicEntryDto(key = sharedFp, relativePath = "OldCloud/1.cbz", fileName = "1.cbz", formatName = "CBZ")),
                    ),
                ),
                mergedHash = "h1",
            )
            assertEquals("src_usb", store.sources.value.single().id)
            assertEquals(setOf(sharedFp, staleLocalOnlyFp), store.entries.value.map { it.key }.toSet())

            // Strictly newer cloud source supersedes older inaccessible local cache.
            store.applyMergedCloudCatalog(
                listOf(
                    CloudComicSourceCatalogDto(
                        sourceId = "src_cloud",
                        displayName = "BD Cloud",
                        updatedAtMillis = 900L,
                        entries = listOf(
                            CloudComicEntryDto(key = sharedFp, relativePath = "NewCloud/1.cbz", fileName = "1.cbz", formatName = "CBZ"),
                            CloudComicEntryDto(key = newerCloudFp, relativePath = "NewCloud/3.cbz", fileName = "3.cbz", formatName = "CBZ"),
                        ),
                    ),
                ),
                mergedHash = "h2",
            )
            assertEquals("src_cloud", store.sources.value.single().id)
            assertTrue(store.sources.value.single().isCloudSynced)
            assertEquals(setOf(sharedFp, newerCloudFp), store.entries.value.map { it.key }.toSet())
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun exportAccessibleLanCatalogEtagChangesWhenRelativePathMoves() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-etag-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val fp = "fp_0123456789abcdef01234567"
            storage.saveFileNamed(
                COMIC_EXTERNAL_SOURCES_FILE,
                """{"schemaVersion":1,"sources":[{"id":"src_mac","displayName":"BD","path":"/mac/BD","addedAtMillis":100,"lastScannedAtMillis":200,"itemCount":1,"isAccessible":true}]}""".encodeToByteArray(),
            )
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean = true
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }

            storage.saveFileNamed(
                COMIC_EXTERNAL_INDEX_FILE,
                """{"schemaVersion":1,"entries":[{"key":"$fp","sourceId":"src_mac","relativePath":"LEDROIT/Requiem/T01.cbz","uriOrPath":"/mac/1","fileName":"T01.cbz","formatName":"CBZ","lastModifiedMillis":1000,"pageCount":50}]}""".encodeToByteArray(),
            )
            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store.loadCached()
            val etagBefore = store.exportAccessibleLanCatalog("Mac", "mac_1").etag

            storage.saveFileNamed(
                COMIC_EXTERNAL_INDEX_FILE,
                """{"schemaVersion":1,"entries":[{"key":"$fp","sourceId":"src_mac","relativePath":"Requiem Chevalier Vampire/T01.cbz","uriOrPath":"/mac/1","fileName":"T01.cbz","formatName":"CBZ","lastModifiedMillis":1000,"pageCount":50}]}""".encodeToByteArray(),
            )
            store.loadCached(force = true)
            val etagAfter = store.exportAccessibleLanCatalog("Mac", "mac_1").etag

            assertTrue(etagBefore != etagAfter, "ETag must change when relativePath changes (before=$etagBefore, after=$etagAfter)")
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun lanFetchAndDecodeCoverCachesAndRegistersPathWithoutRefetch() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-lan-cover-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val key = "fp_0123456789abcdef01234567"
            val sampleJpeg = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(32, 48, BufferedImage.TYPE_INT_RGB), "jpg", it)
            }.toByteArray()
            var coverFetchCalls = 0
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean = false
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = false)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }
            val fakeClient = object : ComicLanClient {
                override val isSupported: Boolean = true
                override suspend fun ping(endpoint: ComicLanEndpoint): ComicLanPingResult =
                    ComicLanPingResult.Ok(ComicLanPingResponse(serverName = "Mac", serverId = "mac_1", itemCount = 1, sourceCount = 1))
                override suspend fun fetchCatalog(endpoint: ComicLanEndpoint, ifNoneMatch: String?): ComicLanCatalogResult =
                    ComicLanCatalogResult.Updated(
                        ComicLanCatalogPayload(
                            serverName = "Mac",
                            serverId = "mac_1",
                            etag = "e1",
                            sources = listOf(ComicLanSourceDto(id = "src_mac", displayName = "BD", itemCount = 1, updatedAtMillis = 100)),
                            entries = listOf(
                                ComicLanEntryDto(
                                    key = key,
                                    sourceId = "src_mac",
                                    relativePath = "Elfes/T01.cbz",
                                    fileName = "T01.cbz",
                                    formatName = "CBZ",
                                    sizeBytes = 100,
                                    lastModifiedMillis = 100,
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
            val manager = ComicLanLibraryManager(
                store = store,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                storage = storage,
                host = UnavailableComicLanHost,
                client = fakeClient,
                preferences = null,
                scope = backgroundScope,
            )

            assertTrue(manager.connect("127.0.0.1:44444", "123456"))

            val decodedFirst = manager.fetchAndDecodeCover(key, 320)
            assertNotNull(decodedFirst)
            assertEquals(1, coverFetchCalls)
            assertTrue(storage.comicCoverExists(key))
            assertEquals(storage.comicCoverPathOf(key), store.coverPaths.value[key])

            val decodedSecond = manager.fetchAndDecodeCover(key, 320)
            assertNotNull(decodedSecond)
            assertEquals(1, coverFetchCalls, "Second call should serve from local disk cache without hitting LAN")
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun reAddingExistingFolderUpdatesAndPersistsBookmarkAndPath() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-readd-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            var pickResult = ComicExternalSource(
                id = "src_ios_folder_01",
                displayName = "BD iPad",
                path = "/private/var/mobile/old-container/Comics",
                bookmarkBase64 = "old_bookmark_b64",
                isAccessible = false,
            )
            val entry = ComicExternalFileEntry(
                sourceId = pickResult.id,
                relativePath = "Saga/T01.cbz",
                uriOrPath = "${pickResult.path}/Saga/T01.cbz",
                fileName = "T01.cbz",
                format = ComicFormat.CBZ,
                sizeBytes = 5000L,
                lastModifiedMillis = 1000L,
            )
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = pickResult
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(listOf(entry.copy(uriOrPath = "${source.path}/Saga/T01.cbz")), isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(entry.format, pageCount = 24, firstPageAspectRatio = 0.7f, metadata = null)
            }

            val store1 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(store1.addFolder())
            assertEquals("old_bookmark_b64", store1.sources.value.single().bookmarkBase64)

            pickResult = pickResult.copy(
                displayName = "BD iPad Renamed",
                path = "/private/var/mobile/new-container/Comics/",
                bookmarkBase64 = "new_bookmark_b64",
                isAccessible = true,
            )
            val reAdded = store1.addFolder()
            assertNotNull(reAdded)
            assertEquals(1, store1.sources.value.size)
            assertEquals("new_bookmark_b64", store1.sources.value.single().bookmarkBase64)
            assertEquals("BD iPad Renamed", store1.sources.value.single().displayName)
            assertTrue(store1.sources.value.single().isAccessible)

            val store2 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store2.loadCached()
            assertEquals(1, store2.sources.value.size)
            assertEquals("new_bookmark_b64", store2.sources.value.single().bookmarkBase64)
            assertEquals("/private/var/mobile/new-container/Comics/", store2.sources.value.single().path)
            assertEquals("BD iPad Renamed", store2.sources.value.single().displayName)
            assertTrue(store2.sources.value.single().isAccessible)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun rescanPersistsRefreshedBookmarkAndUpdatedEntryUriEvenWhenFilesUnchanged() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-refresh-bm-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val source = ComicExternalSource(
                id = "src_ios_stale_bm",
                displayName = "BD",
                path = "/container-v1/Comics",
                bookmarkBase64 = "stale_bm",
            )
            var currentRoot = "/container-v1/Comics"
            var refreshedBm: String? = null
            var refreshedPath: String? = null
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String =
                    "fp_0123456789abcdef012345"
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(
                        entries = listOf(
                            ComicExternalFileEntry(
                                sourceId = source.id,
                                relativePath = "Series/T01.cbz",
                                uriOrPath = "$currentRoot/Series/T01.cbz",
                                fileName = "T01.cbz",
                                format = ComicFormat.CBZ,
                                sizeBytes = 4096L,
                                lastModifiedMillis = 2000L,
                            ),
                        ),
                        isAccessible = true,
                        refreshedBookmarkBase64 = refreshedBm,
                        refreshedPath = refreshedPath,
                    )
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(entry.format, pageCount = 32, firstPageAspectRatio = 0.7f, metadata = null)
            }

            val store1 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(store1.addFolder())
            assertEquals("stale_bm", store1.sources.value.single().bookmarkBase64)
            assertEquals("/container-v1/Comics/Series/T01.cbz", store1.entries.value.single().uriOrPath)

            // Same file size/mtime, only bookmark & container path refreshed.
            currentRoot = "/container-v2/Comics"
            refreshedBm = "fresh_bm"
            refreshedPath = "/container-v2/Comics"
            store1.rescanSource(source.id)

            val store2 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store2.loadCached()
            assertEquals("fresh_bm", store2.sources.value.single().bookmarkBase64)
            assertEquals("/container-v2/Comics", store2.sources.value.single().path)
            assertEquals("/container-v2/Comics/Series/T01.cbz", store2.entries.value.single().uriOrPath)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun inaccessibleScanPreservesCachedEntriesAndBookmark() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-inaccessible-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val source = ComicExternalSource(
                id = "src_ios_keep_cache",
                displayName = "BD Offline",
                path = "/container/Comics",
                bookmarkBase64 = "valid_bm",
            )
            var accessible = true
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    if (accessible) {
                        ComicExternalScanResult(
                            entries = listOf(
                                ComicExternalFileEntry(
                                    sourceId = source.id,
                                    relativePath = "Book/T01.cbz",
                                    uriOrPath = "/container/Comics/Book/T01.cbz",
                                    fileName = "T01.cbz",
                                    format = ComicFormat.CBZ,
                                    sizeBytes = 1024L,
                                    lastModifiedMillis = 500L,
                                ),
                            ),
                            isAccessible = true,
                        )
                    } else {
                        ComicExternalScanResult(emptyList(), isAccessible = false)
                    }
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(entry.format, pageCount = 12, firstPageAspectRatio = 0.7f, metadata = null)
            }

            val store1 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            assertNotNull(store1.addFolder())
            assertEquals(1, store1.entries.value.size)

            accessible = false
            store1.rescanSource(source.id)

            val store2 = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            store2.loadCached()
            assertEquals(1, store2.sources.value.size)
            assertFalse(store2.sources.value.single().isAccessible)
            assertEquals("valid_bm", store2.sources.value.single().bookmarkBase64)
            assertEquals(1, store2.entries.value.size)
            assertEquals("Book/T01.cbz", store2.entries.value.single().relativePath)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun concurrentAddFolderDoesNotOpenPickerTwice() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-concurrent-pick-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val pickerStarted = CompletableDeferred<Unit>()
            val releasePicker = CompletableDeferred<ComicExternalSource?>()
            var pickCalls = 0
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? {
                    pickCalls++
                    pickerStarted.complete(Unit)
                    return releasePicker.await()
                }
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            val first = async { store.addFolder() }
            pickerStarted.await()
            val second = store.addFolder()
            assertEquals(null, second)
            assertEquals(1, pickCalls)
            releasePicker.complete(null)
            assertEquals(null, first.await())
            assertEquals(1, pickCalls)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun probeLocalSourcesAccessibilityDetectsUnplugAndReplugWithoutRedundantNotifications() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-probe-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val source = ComicExternalSource(
                id = "src_probe_01",
                displayName = "SSD BD",
                path = "/Volumes/SSD/BD",
                isAccessible = true,
            )
            var diskPlugged = true
            var localChangedCalls = 0
            val fpKey = "fp_0123456789abcdef01234567"
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean = diskPlugged
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String = fpKey
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(
                        entries = if (diskPlugged) {
                            listOf(
                                ComicExternalFileEntry(
                                    sourceId = source.id,
                                    relativePath = "Saga/T01.cbz",
                                    uriOrPath = "/Volumes/SSD/BD/Saga/T01.cbz",
                                    fileName = "T01.cbz",
                                    format = ComicFormat.CBZ,
                                    sizeBytes = 2048L,
                                    lastModifiedMillis = 1000L,
                                ),
                            )
                        } else {
                            emptyList()
                        },
                        isAccessible = diskPlugged,
                    )
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(entry.format, pageCount = 40, firstPageAspectRatio = 0.7f, metadata = null)
            }

            val store = ComicExternalLibraryStore(
                storage = storage,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                onLocalSourcesChanged = { localChangedCalls++ },
            )
            assertNotNull(store.addFolder())
            assertTrue(store.sources.value.single().isAccessible)
            assertNotNull(store.findAccessibleLocalEntry(fpKey))
            val callsAfterAdd = localChangedCalls

            // Unchanged probe: no transition, no notification
            assertFalse(store.probeLocalSourcesAccessibility())
            assertEquals(callsAfterAdd, localChangedCalls)

            // Unplug disk: transitions to offline, clears accessible lookup, fires notification
            diskPlugged = false
            assertTrue(store.probeLocalSourcesAccessibility())
            assertFalse(store.sources.value.single().isAccessible)
            assertEquals(null, store.findAccessibleLocalEntry(fpKey))
            assertEquals(callsAfterAdd + 1, localChangedCalls)

            // Second probe while still unplugged: no redundant notification
            assertFalse(store.probeLocalSourcesAccessibility())
            assertEquals(callsAfterAdd + 1, localChangedCalls)

            // Replug disk: transitions back to accessible, restores lookup, fires notification
            diskPlugged = true
            assertTrue(store.probeLocalSourcesAccessibility())
            assertTrue(store.sources.value.single().isAccessible)
            assertNotNull(store.findAccessibleLocalEntry(fpKey))
            assertEquals(callsAfterAdd + 2, localChangedCalls)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun lanHostUpdatesStateEvictsSessionsAndRebuildsEtagOnDiskUnplugAndReplug() = runBlocking {
        val tempHome = Files.createTempDirectory("noteelus-lan-host-dyn-test")
        val prevOverride = appDataDirectoryOverride
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val source = ComicExternalSource(
                id = "src_host_dyn",
                displayName = "SSD Mac",
                path = "/Volumes/SSD/Comics",
                isAccessible = true,
            )
            var diskPlugged = true
            var sessionClosedCount = 0
            val fpKey = "fp_abcdef0123456789abcdef01"
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean = diskPlugged
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String = fpKey
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(
                        entries = if (diskPlugged) {
                            listOf(
                                ComicExternalFileEntry(
                                    sourceId = source.id,
                                    relativePath = "Blacksad/T01.cbz",
                                    uriOrPath = "/Volumes/SSD/Comics/Blacksad/T01.cbz",
                                    fileName = "T01.cbz",
                                    format = ComicFormat.CBZ,
                                    sizeBytes = 4096L,
                                    lastModifiedMillis = 1500L,
                                ),
                            )
                        } else {
                            emptyList()
                        },
                        isAccessible = diskPlugged,
                    )
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession = object : ComicBookSession {
                    override val format: ComicFormat = ComicFormat.CBZ
                    override val pageCount: Int = 2
                    override val pages: List<com.melanoxy.noteelus.core.platform.ComicPageEntry> = listOf(
                        com.melanoxy.noteelus.core.platform.ComicPageEntry(0, "p1.jpg"),
                        com.melanoxy.noteelus.core.platform.ComicPageEntry(1, "p2.jpg"),
                    )
                    override val metadata: com.melanoxy.noteelus.core.platform.ComicBookMetadata? = null
                    override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null
                    override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): com.melanoxy.noteelus.core.platform.ComicPageImage? = null
                    override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int> = 1000 to 1400
                    override fun close() {
                        sessionClosedCount++
                    }
                }
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(entry.format, pageCount = 2, firstPageAspectRatio = 0.7f, metadata = null)
            }

            val hostState = MutableStateFlow(com.melanoxy.noteelus.data.lan.ComicLanServerState())
            var refreshHostCalls = 0
            val fakeHost = object : com.melanoxy.noteelus.data.lan.ComicLanHost {
                override val isSupported: Boolean = true
                override val state: StateFlow<com.melanoxy.noteelus.data.lan.ComicLanServerState> = hostState
                override suspend fun start(
                    preferredPort: Int,
                    accessCode: String,
                    provider: com.melanoxy.noteelus.data.lan.ComicLanServerProvider,
                ): Boolean {
                    val cat = provider.currentCatalog()
                    hostState.value = com.melanoxy.noteelus.data.lan.ComicLanServerState(
                        isRunning = true,
                        host = "192.168.1.50",
                        port = preferredPort,
                        accessCode = accessCode,
                        itemCount = cat.entries.size,
                        sourceCount = cat.sources.size,
                    )
                    return true
                }
                override fun updateAccessCode(accessCode: String) = Unit
                override fun notifyCatalogUpdated(itemCount: Int, sourceCount: Int) {
                    hostState.value = hostState.value.copy(itemCount = itemCount, sourceCount = sourceCount)
                }
                override fun refreshHostAddress() {
                    refreshHostCalls++
                }
                override fun stop() {
                    hostState.value = hostState.value.copy(isRunning = false)
                }
            }

            lateinit var manager: ComicLanLibraryManager
            val store = ComicExternalLibraryStore(
                storage = storage,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                onLocalSourcesChanged = { manager.notifyLocalCatalogChanged() },
            )
            manager = ComicLanLibraryManager(
                store = store,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                storage = storage,
                host = fakeHost,
                client = com.melanoxy.noteelus.data.lan.UnavailableComicLanClient,
                preferences = null,
                scope = scope,
            )

            assertNotNull(store.addFolder())
            assertTrue(manager.setServerEnabled(true))
            assertEquals(1, manager.serverState.value.itemCount)
            val initialEtag = manager.currentCatalog().etag
            assertTrue(initialEtag != "empty")

            // Open a cached server session while disk is plugged in
            assertNotNull(manager.openComicInfo(fpKey))

            // Unplug disk -> probe updates catalog, host state drops to 0, stale session evicted
            diskPlugged = false
            assertTrue(store.probeLocalSourcesAccessibility())
            assertEquals(0, manager.serverState.value.itemCount)
            assertEquals("empty", manager.currentCatalog().etag)
            repeat(30) {
                if (sessionClosedCount >= 1) return@repeat
                delay(20L)
            }
            assertEquals(1, sessionClosedCount, "Stale open session must be closed when disk unplugs")
            assertEquals(null, manager.openComicInfo(fpKey))

            // Replug disk -> host state and catalog etag recover immediately
            diskPlugged = true
            assertTrue(store.probeLocalSourcesAccessibility())
            assertEquals(1, manager.serverState.value.itemCount)
            assertEquals(initialEtag, manager.currentCatalog().etag)

            // Resume triggers refreshHostAddress
            val beforeResume = refreshHostCalls
            manager.refreshOrReconnectOnResume()
            assertTrue(refreshHostCalls > beforeResume)
        } finally {
            scope.cancel()
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun lanClientReactsToLiveBeaconsPeerLossAndRespectsManualDisconnect() = runBlocking {
        val tempHome = Files.createTempDirectory("noteelus-lan-client-dyn-test")
        val prevOverride = appDataDirectoryOverride
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val fpKey = "fp_11223344556677889900aabb"
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = false)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }

            val peersFlow = MutableStateFlow<List<com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer>>(emptyList())
            val fakeDiscovery = object : com.melanoxy.noteelus.data.lan.ComicLanDiscovery {
                override val isSupported: Boolean = true
                override val discoveredServers: StateFlow<List<com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer>> = peersFlow
                override fun startListening(selfServerId: () -> String) = Unit
                override fun stopListening() = Unit
                override fun startAdvertising(beaconProvider: () -> com.melanoxy.noteelus.data.lan.ComicLanBeacon?) = Unit
                override fun stopAdvertising() = Unit
                override fun notifyBeaconChanged() = Unit
            }

            var serverReachable = true
            var serverCatalog = ComicLanCatalogPayload(
                serverName = "Mac Studio",
                serverId = "mac_srv_1",
                etag = "etag_full",
                sources = listOf(ComicLanSourceDto(id = "src_mac", displayName = "BD", itemCount = 1, updatedAtMillis = 100L)),
                entries = listOf(
                    ComicLanEntryDto(
                        key = fpKey,
                        sourceId = "src_mac",
                        relativePath = "Thorgal/T01.cbz",
                        fileName = "T01.cbz",
                        formatName = "CBZ",
                        sizeBytes = 500L,
                        lastModifiedMillis = 100L,
                        pageCount = 48,
                    ),
                ),
            )
            val fakeClient = object : com.melanoxy.noteelus.data.lan.ComicLanClient {
                override val isSupported: Boolean = true
                override suspend fun ping(endpoint: ComicLanEndpoint): com.melanoxy.noteelus.data.lan.ComicLanPingResult =
                    if (serverReachable) {
                        com.melanoxy.noteelus.data.lan.ComicLanPingResult.Ok(
                            com.melanoxy.noteelus.data.lan.ComicLanPingResponse(
                                serverName = serverCatalog.serverName,
                                serverId = serverCatalog.serverId,
                                itemCount = serverCatalog.entries.size,
                                sourceCount = serverCatalog.sources.size,
                            ),
                        )
                    } else {
                        com.melanoxy.noteelus.data.lan.ComicLanPingResult.Unreachable
                    }
                override suspend fun fetchCatalog(endpoint: ComicLanEndpoint, ifNoneMatch: String?): ComicLanCatalogResult =
                    when {
                        !serverReachable -> ComicLanCatalogResult.Unreachable
                        ifNoneMatch != null && ifNoneMatch == serverCatalog.etag -> ComicLanCatalogResult.NotModified
                        else -> ComicLanCatalogResult.Updated(serverCatalog)
                    }
                override suspend fun fetchCoverJpeg(endpoint: ComicLanEndpoint, comicKey: String, maxWidthPx: Int): ByteArray? = null
                override suspend fun openComic(endpoint: ComicLanEndpoint, comicKey: String): ComicLanOpenResponse? = null
                override suspend fun fetchPageBytes(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int, maxWidthPx: Int): ByteArray? = null
                override suspend fun probePageDimensions(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int): Pair<Int, Int>? = null
            }

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            val manager = ComicLanLibraryManager(
                store = store,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                storage = storage,
                host = UnavailableComicLanHost,
                client = fakeClient,
                discovery = fakeDiscovery,
                preferences = null,
                scope = scope,
            )

            assertTrue(manager.connect("192.168.1.50:41980", "123456"))
            assertTrue(fpKey in store.lanAvailableKeys.value)

            // 1. Peer beacon with full catalog registers peer as seen
            peersFlow.value = listOf(
                com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer(
                    serverId = "mac_srv_1",
                    serverName = "Mac Studio",
                    host = "192.168.1.50",
                    port = 41980,
                    itemCount = 1,
                    sourceCount = 1,
                    lastSeenAtMillis = 1000L,
                    catalogEtag = "etag_full",
                ),
            )
            delay(50L)

            // 2. Host unplugs disk -> beacon announces empty catalog -> client immediately clears lanAvailableKeys
            serverCatalog = serverCatalog.copy(etag = "empty", sources = emptyList(), entries = emptyList())
            peersFlow.value = listOf(
                com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer(
                    serverId = "mac_srv_1",
                    serverName = "Mac Studio",
                    host = "192.168.1.50",
                    port = 41980,
                    itemCount = 0,
                    sourceCount = 0,
                    lastSeenAtMillis = 2000L,
                    catalogEtag = "empty",
                ),
            )
            repeat(30) {
                if (store.lanAvailableKeys.value.isEmpty()) return@repeat
                delay(25L)
            }
            assertTrue(store.lanAvailableKeys.value.isEmpty(), "LAN keys must clear when host beacon reports empty catalog")

            // 3. Host replugs disk -> beacon announces new etag/count -> client immediately restores items
            serverCatalog = serverCatalog.copy(
                etag = "etag_replugged",
                sources = listOf(ComicLanSourceDto(id = "src_mac", displayName = "BD", itemCount = 1, updatedAtMillis = 300L)),
                entries = listOf(
                    ComicLanEntryDto(
                        key = fpKey,
                        sourceId = "src_mac",
                        relativePath = "Thorgal/T01.cbz",
                        fileName = "T01.cbz",
                        formatName = "CBZ",
                        sizeBytes = 500L,
                        lastModifiedMillis = 100L,
                        pageCount = 48,
                    ),
                ),
            )
            peersFlow.value = listOf(
                com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer(
                    serverId = "mac_srv_1",
                    serverName = "Mac Studio",
                    host = "192.168.1.50",
                    port = 41980,
                    itemCount = 1,
                    sourceCount = 1,
                    lastSeenAtMillis = 3000L,
                    catalogEtag = "etag_replugged",
                ),
            )
            repeat(30) {
                if (fpKey in store.lanAvailableKeys.value) return@repeat
                delay(25L)
            }
            assertTrue(fpKey in store.lanAvailableKeys.value, "LAN keys must restore when host beacon announces replugged disk")

            // 4. Peer disappears and stops answering -> client drops to Error(UNREACHABLE) and clears LAN items
            serverReachable = false
            peersFlow.value = emptyList()
            repeat(30) {
                if (manager.clientState.value is ComicLanClientState.Error) return@repeat
                delay(25L)
            }
            val err = manager.clientState.value as? ComicLanClientState.Error
            assertNotNull(err)
            assertEquals(ComicLanConnectError.UNREACHABLE, err.reason)
            assertTrue(store.lanAvailableKeys.value.isEmpty())

            // 5. Reconnect then manual disconnect(forget = false) -> subsequent beacons must NOT auto-reconnect
            serverReachable = true
            assertTrue(manager.reconnectSaved())
            assertTrue(manager.clientState.value is ComicLanClientState.Connected)
            manager.disconnect(forget = false)
            assertEquals(ComicLanClientState.Disconnected, manager.clientState.value)
            peersFlow.value = listOf(
                com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer(
                    serverId = "mac_srv_1",
                    serverName = "Mac Studio",
                    host = "192.168.1.50",
                    port = 41980,
                    itemCount = 1,
                    sourceCount = 1,
                    lastSeenAtMillis = 5000L,
                    catalogEtag = "etag_replugged",
                ),
            )
            delay(150L)
            assertEquals(
                ComicLanClientState.Disconnected,
                manager.clientState.value,
                "Manual disconnect must suppress auto-reconnect from discovery beacons",
            )
        } finally {
            scope.cancel()
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun lanManagerPausesAndResumesUdpDiscoveryWhileReaderActive() = runBlocking {
        val tempHome = Files.createTempDirectory("noteelus-comic-lan-reader-pause")
        val prevOverride = appDataDirectoryOverride
        appDataDirectoryOverride = tempHome.toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val storage = FileStorageManagerImpl()
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = false)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
            }
            var startListeningCalls = 0
            var stopListeningCalls = 0
            var isListening = false
            val fakeDiscovery = object : com.melanoxy.noteelus.data.lan.ComicLanDiscovery {
                override val isSupported: Boolean = true
                override val discoveredServers: StateFlow<List<com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer>> =
                    MutableStateFlow(emptyList())
                override fun startListening(selfServerId: () -> String) {
                    isListening = true
                    startListeningCalls++
                }
                override fun stopListening() {
                    isListening = false
                    stopListeningCalls++
                }
                override fun startAdvertising(beaconProvider: () -> com.melanoxy.noteelus.data.lan.ComicLanBeacon?) = Unit
                override fun stopAdvertising() = Unit
                override fun notifyBeaconChanged() = Unit
            }
            val fakeClient = object : com.melanoxy.noteelus.data.lan.ComicLanClient {
                override val isSupported: Boolean = true
                override suspend fun ping(endpoint: ComicLanEndpoint): com.melanoxy.noteelus.data.lan.ComicLanPingResult =
                    com.melanoxy.noteelus.data.lan.ComicLanPingResult.Ok(
                        com.melanoxy.noteelus.data.lan.ComicLanPingResponse("Mac", "mac_1", 1, 1),
                    )
                override suspend fun fetchCatalog(endpoint: ComicLanEndpoint, ifNoneMatch: String?): ComicLanCatalogResult =
                    ComicLanCatalogResult.Updated(
                        ComicLanCatalogPayload(serverName = "Mac", serverId = "mac_1", etag = "e1"),
                    )
                override suspend fun fetchCoverJpeg(endpoint: ComicLanEndpoint, comicKey: String, maxWidthPx: Int): ByteArray? = null
                override suspend fun openComic(endpoint: ComicLanEndpoint, comicKey: String): ComicLanOpenResponse? = null
                override suspend fun fetchPageBytes(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int, maxWidthPx: Int): ByteArray? = null
                override suspend fun probePageDimensions(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int): Pair<Int, Int>? = null
            }
            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)
            val manager = ComicLanLibraryManager(
                store = store,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                storage = storage,
                host = UnavailableComicLanHost,
                client = fakeClient,
                discovery = fakeDiscovery,
                preferences = null,
                scope = scope,
                enableClientWatchdog = true,
                clientWatchdogIntervalMillis = 1_000L,
            )

            assertTrue(manager.connect("192.168.1.50:41980", "123456"))
            assertTrue(isListening, "Discovery listening should be active when connected outside the reader")
            assertEquals(1, startListeningCalls)

            manager.setReaderActive(true)
            delay(150L)
            assertTrue(!isListening, "Discovery listening must pause while reader is active")
            assertEquals(1, stopListeningCalls)

            manager.setReaderActive(false)
            delay(150L)
            assertTrue(isListening, "Discovery listening must resume when leaving the reader")
            assertEquals(2, startListeningCalls)
        } finally {
            scope.cancel()
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun tracksAddedAtMillisAcrossInitialScanIncrementalMoveMigrationAndSync() = runTest {
        val tempHome = Files.createTempDirectory("noteelus-ext-added-at-test")
        val tempPortableHome = Files.createTempDirectory("noteelus-ext-added-at-portable-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val samplePng = ByteArrayOutputStream().also {
                ImageIO.write(BufferedImage(32, 48, BufferedImage.TYPE_INT_RGB), "png", it)
            }.toByteArray()
            val sampleCover = com.melanoxy.noteelus.core.platform.decodeComicImageBitmap(samplePng, 64)!!

            var nowMs = 1_700_000_000_000L
            val fakeClock = object : kotlin.time.Clock {
                override fun now(): kotlin.time.Instant = kotlin.time.Instant.fromEpochMilliseconds(nowMs)
            }
            val source = ComicExternalSource(
                id = "src_added_at_test",
                displayName = "BD",
                path = "/fake/bd",
            )
            val fpOld = "fp_111111111111111111111111"
            val fpNew = "fp_222222222222222222222222"
            val fpFsAdded = "fp_333333333333333333333333"
            val fpFallback = "fp_444444444444444444444444"

            val fpByName = mapOf(
                "Old.cbz" to fpOld,
                "OldMoved.cbz" to fpOld,
                "NewWithOldMtime.cbz" to fpNew,
                "NewWithFsAdded.cbz" to fpFsAdded,
                "Fallback.cbz" to fpFallback,
            )
            var currentEntries = listOf(
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Alpha/Old.cbz",
                    uriOrPath = "/fake/bd/Alpha/Old.cbz",
                    fileName = "Old.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 100L,
                    lastModifiedMillis = 1_500_000_000_000L,
                    addedAtMillis = 1_600_000_000_000L,
                ),
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Alpha/Fallback.cbz",
                    uriOrPath = "/fake/bd/Alpha/Fallback.cbz",
                    fileName = "Fallback.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 100L,
                    lastModifiedMillis = 1_550_000_000_000L,
                    addedAtMillis = 0L,
                ),
            )
            var portableIndexBytes: ByteArray? = null
            val portableCovers = mutableMapOf<String, ByteArray>()
            var infoCalls = 0
            var coverCalls = 0
            var fpCalls = 0

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(currentEntries, isAccessible = true)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String {
                    fpCalls++
                    return fpByName.getValue(entry.fileName)
                }
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo {
                    infoCalls++
                    return ComicBookInfo(entry.format, 40, 0.7f, ComicBookMetadata(title = entry.fileName.substringBeforeLast('.')))
                }
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage {
                    coverCalls++
                    return sampleCover
                }
                override suspend fun readPortableIndexBytes(source: ComicExternalSource): ByteArray? = portableIndexBytes
                override suspend fun writePortableIndexBytes(source: ComicExternalSource, bytes: ByteArray): Boolean {
                    portableIndexBytes = bytes
                    return true
                }
                override suspend fun streamPortableCovers(
                    source: ComicExternalSource,
                    shouldDecode: (key: String) -> Boolean,
                    onCover: suspend (key: String, jpegBytes: ByteArray) -> Unit,
                ): Int {
                    var imported = 0
                    for ((k, bytes) in portableCovers) {
                        if (shouldDecode(k)) {
                            onCover(k, bytes)
                            imported++
                        }
                    }
                    return imported
                }
                override suspend fun writePortableCovers(
                    source: ComicExternalSource,
                    keys: List<String>,
                    readCoverBytes: suspend (key: String) -> ByteArray?,
                ): Boolean {
                    portableCovers.clear()
                    for (k in keys) {
                        val b = readCoverBytes(k) ?: continue
                        portableCovers[k] = b
                    }
                    return true
                }
            }

            // 1. Initial scan uses fileEntry.addedAtMillis (or falls back to lastModifiedMillis), NOT nowMs
            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener, clock = fakeClock)
            assertNotNull(store.addFolder())
            val byKey1 = store.entries.value.associateBy { it.key }
            assertEquals(1_600_000_000_000L, byKey1.getValue(fpOld).addedAtMillis)
            assertEquals(1_550_000_000_000L, byKey1.getValue(fpFallback).addedAtMillis)

            // 2. Incremental rescan discovering newly added comics:
            //    - Old mtime + old addedAtMillis -> stamped with nowMs
            //    - Old mtime + fs addedAtMillis in (lastScannedAt, nowMs] -> keeps fs addedAtMillis
            //    - Moving/renaming an existing comic (same fp_) preserves original addedAtMillis
            val fsNewAddedMs = 1_700_050_000_000L
            nowMs = 1_700_100_000_000L
            currentEntries = listOf(
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Beta/OldMoved.cbz",
                    uriOrPath = "/fake/bd/Beta/OldMoved.cbz",
                    fileName = "OldMoved.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 100L,
                    lastModifiedMillis = 1_500_000_000_000L,
                    addedAtMillis = 1_700_090_000_000L,
                ),
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Alpha/Fallback.cbz",
                    uriOrPath = "/fake/bd/Alpha/Fallback.cbz",
                    fileName = "Fallback.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 100L,
                    lastModifiedMillis = 1_550_000_000_000L,
                    addedAtMillis = 0L,
                ),
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Gamma/NewWithOldMtime.cbz",
                    uriOrPath = "/fake/bd/Gamma/NewWithOldMtime.cbz",
                    fileName = "NewWithOldMtime.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 100L,
                    lastModifiedMillis = 1_400_000_000_000L,
                    addedAtMillis = 1_400_000_000_000L,
                ),
                ComicExternalFileEntry(
                    sourceId = source.id,
                    relativePath = "Gamma/NewWithFsAdded.cbz",
                    uriOrPath = "/fake/bd/Gamma/NewWithFsAdded.cbz",
                    fileName = "NewWithFsAdded.cbz",
                    format = ComicFormat.CBZ,
                    sizeBytes = 100L,
                    lastModifiedMillis = 1_400_000_000_000L,
                    addedAtMillis = fsNewAddedMs,
                ),
            )
            store.rescanAll()
            val byKey2 = store.entries.value.associateBy { it.key }
            assertEquals(1_600_000_000_000L, byKey2.getValue(fpOld).addedAtMillis)
            assertEquals(nowMs, byKey2.getValue(fpNew).addedAtMillis)
            assertEquals(fsNewAddedMs, byKey2.getValue(fpFsAdded).addedAtMillis)
            assertEquals(1_550_000_000_000L, byKey2.getValue(fpFallback).addedAtMillis)

            // Sorting snapshot items by ComicLibrarySort.UPDATED orders by effectiveAddedAtMillis desc
            val snapshot = buildLibraryWorkspaceSnapshot(
                libraryFiles = emptyList(),
                externalEntries = store.entries.value,
                externalSourceById = store.sources.value.associateBy { it.id },
                externalCoverPaths = store.coverPaths.value,
                comicStates = emptyMap(),
                comicPosterPaths = emptyMap(),
                standaloneOriginLabel = "Standalone",
            )
            assertEquals(
                listOf("NewWithOldMtime.cbz", "NewWithFsAdded.cbz", "OldMoved.cbz", "Fallback.cbz"),
                sortComicItems(snapshot.items, ComicLibrarySort.UPDATED).map { it.fileName },
            )

            // 3. Round-trip addedAtMillis through LAN catalog and Cloud catalog exports
            val lanPayload = store.exportAccessibleLanCatalog("Mac", "mac_1")
            assertEquals(nowMs, lanPayload.entries.first { it.key == fpNew }.addedAtMillis)
            assertEquals(fsNewAddedMs, lanPayload.entries.first { it.key == fpFsAdded }.addedAtMillis)

            val cloudSources = store.exportLocalCatalogSources()
            val cloudEntries = cloudSources.single().entries.associateBy { it.key }
            assertEquals(nowMs, cloudEntries.getValue(fpNew).addedAtMillis)
            assertEquals(fsNewAddedMs, cloudEntries.getValue(fpFsAdded).addedAtMillis)

            // 4. Round-trip addedAtMillis through portable cache on a fresh device
            assertNotNull(portableIndexBytes)
            appDataDirectoryOverride = tempPortableHome.toFile()
            val storageB = FileStorageManagerImpl()
            val storeB = ComicExternalLibraryStore(storageB, fakeAccess, UnsupportedComicBookOpener, clock = fakeClock)
            val infoBeforeB = infoCalls
            val coverBeforeB = coverCalls
            val fpBeforeB = fpCalls
            assertNotNull(storeB.addFolder())
            assertEquals(infoBeforeB, infoCalls)
            assertEquals(coverBeforeB, coverCalls)
            assertEquals(fpBeforeB, fpCalls)
            val byKeyB = storeB.entries.value.associateBy { it.key }
            assertEquals(nowMs, byKeyB.getValue(fpNew).addedAtMillis)
            assertEquals(fsNewAddedMs, byKeyB.getValue(fpFsAdded).addedAtMillis)
            assertEquals(1_600_000_000_000L, byKeyB.getValue(fpOld).addedAtMillis)

            // 5. Legacy index entry backfill (addedAtMillis == 0L) updates without re-indexing
            appDataDirectoryOverride = tempHome.toFile()
            val indexText = storage.readFile("${storage.getStoragePath()}/$COMIC_EXTERNAL_INDEX_FILE")!!.decodeToString()
            val legacyText = indexText.replace("\"addedAtMillis\":1600000000000", "\"addedAtMillis\":0")
            assertTrue(legacyText != indexText)
            storage.saveFileNamed(COMIC_EXTERNAL_INDEX_FILE, legacyText.encodeToByteArray())
            // Also clear portable index so backfill comes from fileEntry.addedAtMillis
            portableIndexBytes = null
            val migratedFsAddedMs = 1_650_000_000_000L
            currentEntries = currentEntries.map {
                if (it.fileName == "OldMoved.cbz") it.copy(addedAtMillis = migratedFsAddedMs) else it
            }
            val storeReloaded = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener, clock = fakeClock)
            val infoBeforeM = infoCalls
            val coverBeforeM = coverCalls
            val fpBeforeM = fpCalls
            storeReloaded.rescanAll()
            assertEquals(infoBeforeM, infoCalls)
            assertEquals(coverBeforeM, coverCalls)
            assertEquals(fpBeforeM, fpCalls)
            assertEquals(migratedFsAddedMs, storeReloaded.entries.value.first { it.key == fpOld }.addedAtMillis)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
            tempPortableHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun modifiedArchiveReExtractsCoverInsteadOfCopyingOldFingerprintCover() = runBlocking {
        val tempHome = Files.createTempDirectory("noteelus-comic-modified-cover-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val source = ComicExternalSource(id = "src_mod", displayName = "BD", path = "/fake/bd")
            val oldFp = "fp_000000000000000000000001"
            val newFp = "fp_000000000000000000000002"
            var currentFp = oldFp
            var currentSize = 100L
            var currentMtime = 1_000_000L
            var currentColor = java.awt.Color.GREEN
            var renderCoverCalls = 0
            val migrated = mutableListOf<Pair<String, String>>()

            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource = source
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(
                        entries = listOf(
                            ComicExternalFileEntry(
                                sourceId = source.id,
                                relativePath = "Rapaces - Intégrale.cbz",
                                uriOrPath = "/fake/bd/Rapaces - Intégrale.cbz",
                                fileName = "Rapaces - Intégrale.cbz",
                                format = ComicFormat.CBZ,
                                sizeBytes = currentSize,
                                lastModifiedMillis = currentMtime,
                            ),
                        ),
                        isAccessible = true,
                    )
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun computeFingerprint(entry: ComicExternalFileEntry, source: ComicExternalSource): String = currentFp
                override suspend fun openComicSession(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookSession? = null
                override suspend fun infoOf(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                ): ComicBookInfo = ComicBookInfo(entry.format, 247, 0.75f, null)
                override suspend fun renderCover(
                    entry: ComicExternalFileEntry,
                    source: ComicExternalSource,
                    opener: ComicBookOpener,
                    maxWidthPx: Int,
                ): ComicPageImage {
                    renderCoverCalls++
                    val img = BufferedImage(8, 12, BufferedImage.TYPE_INT_RGB)
                    val g = img.createGraphics()
                    g.color = currentColor
                    g.fillRect(0, 0, 8, 12)
                    g.dispose()
                    val png = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
                    return com.melanoxy.noteelus.core.platform.decodeComicImageBitmap(png, 64)!!
                }
            }

            val store = ComicExternalLibraryStore(
                storage = storage,
                access = fakeAccess,
                opener = UnsupportedComicBookOpener,
                onMigrateComicKey = { oldKey, newKey -> migrated += oldKey to newKey },
            )
            assertNotNull(store.addFolder())
            assertEquals(1, renderCoverCalls)
            assertEquals(oldFp, store.entries.value.single().key)
            val oldCoverBytes = storage.readComicCoverBytes(oldFp)
            assertNotNull(oldCoverBytes)

            // Modify the archive in place: new size, mtime, fingerprint, and cover image
            currentFp = newFp
            currentSize = 200L
            currentMtime = 2_000_000L
            currentColor = java.awt.Color.RED
            store.rescanAll()

            assertEquals(2, renderCoverCalls)
            assertEquals(newFp, store.entries.value.single().key)
            assertEquals(listOf(oldFp to newFp), migrated)
            val newCoverBytes = storage.readComicCoverBytes(newFp)
            assertNotNull(newCoverBytes)
            assertFalse(oldCoverBytes.contentEquals(newCoverBytes), "New cover must be re-extracted, not copied from old fingerprint")
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }
}
