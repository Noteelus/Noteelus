package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicExternalFileEntry
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalScanResult
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.data.drive.ComicCloudFileRef
import com.melanoxy.noteelus.data.drive.ComicCloudTransferState
import com.melanoxy.noteelus.data.drive.comicCloudTempFileName
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ComicCloudBackingWorkspaceTest {

    private class FakeClock(private var ms: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(ms).also { ms += 100L }
    }

    @Test
    fun snapshotReflectsDriveBackedRequestedAndUploadingStates() {
        val offlineSource = ComicExternalSource(
            id = "src-disk",
            displayName = "USB Disk",
            path = "/Volumes/Comics",
            isAccessible = false,
            isCloudSynced = true,
        )
        val entries = listOf(
            ComicExternalIndexEntry(
                sourceId = offlineSource.id,
                key = "fp_111111111111111111111111",
                relativePath = "Blacksad/T01.cbz",
                uriOrPath = "",
                fileName = "T01.cbz",
                parentFolderName = "Blacksad",
                formatName = ComicFormat.CBZ.name,
                sizeBytes = 10_000L,
                lastModifiedMillis = 100L,
            ),
            ComicExternalIndexEntry(
                sourceId = offlineSource.id,
                key = "fp_222222222222222222222222",
                relativePath = "Blacksad/T02.cbz",
                uriOrPath = "",
                fileName = "T02.cbz",
                parentFolderName = "Blacksad",
                formatName = ComicFormat.CBZ.name,
                sizeBytes = 12_000L,
                lastModifiedMillis = 200L,
            ),
            ComicExternalIndexEntry(
                sourceId = offlineSource.id,
                key = "fp_333333333333333333333333",
                relativePath = "Blacksad/T03.cbz",
                uriOrPath = "",
                fileName = "T03.cbz",
                parentFolderName = "Blacksad",
                formatName = ComicFormat.CBZ.name,
                sizeBytes = 14_000L,
                lastModifiedMillis = 300L,
            ),
            ComicExternalIndexEntry(
                sourceId = offlineSource.id,
                key = "fp_444444444444444444444444",
                relativePath = "Blacksad/T04.cbz",
                uriOrPath = "",
                fileName = "T04.cbz",
                parentFolderName = "Blacksad",
                formatName = ComicFormat.CBZ.name,
                sizeBytes = 16_000L,
                lastModifiedMillis = 400L,
            ),
        )
        val states = mapOf(
            "fp_111111111111111111111111" to ComicReadingStateEntity(
                storedName = "fp_111111111111111111111111",
                currentPage = 10,
                pageCount = 50,
            ),
        )

        val snapshot = buildLibraryWorkspaceSnapshot(
            libraryFiles = emptyList(),
            externalEntries = entries,
            externalSourceById = mapOf(offlineSource.id to offlineSource),
            externalCoverPaths = emptyMap(),
            comicStates = states,
            comicPosterPaths = emptyMap(),
            standaloneOriginLabel = "Standalone",
            driveBackedKeys = setOf("fp_111111111111111111111111"),
            driveRequestedKeys = setOf("fp_222222222222222222222222"),
            driveTransferStates = mapOf(
                "fp_333333333333333333333333" to ComicCloudTransferState.Uploading(0.45f),
            ),
        )

        val byKey = snapshot.items.associateBy { it.storedName }

        val backed = byKey.getValue("fp_111111111111111111111111")
        assertFalse(backed.isOfflineUnavailable)
        assertEquals(ComicDriveBackingState.AVAILABLE, backed.driveBackingState)
        assertEquals(null, backed.driveUploadProgress)

        val requested = byKey.getValue("fp_222222222222222222222222")
        assertTrue(requested.isOfflineUnavailable)
        assertEquals(ComicDriveBackingState.REQUESTED, requested.driveBackingState)

        val uploading = byKey.getValue("fp_333333333333333333333333")
        assertTrue(uploading.isOfflineUnavailable)
        assertEquals(ComicDriveBackingState.UPLOADING, uploading.driveBackingState)
        assertEquals(0.45f, uploading.driveUploadProgress)

        val plainOffline = byKey.getValue("fp_444444444444444444444444")
        assertTrue(plainOffline.isOfflineUnavailable)
        assertEquals(ComicDriveBackingState.NONE, plainOffline.driveBackingState)
    }

    @Test
    fun storeTracksRequestsIgnoresLegacyKeysAndDeletesTempCopies() = runBlocking {
        val storage = InMemoryFileStorageManager()
        var changeCalls = 0
        val store = ComicCloudBackingStore(
            preferences = null,
            storage = storage,
            openLocalForUpload = { null },
            clock = FakeClock(5_000L),
            onChanged = { changeCalls++ },
        )

        // Legacy ext_ keys are ignored
        store.setRequested("ext_abcdef", true)
        assertTrue(store.requestedKeys.value.isEmpty())
        assertEquals(0, changeCalls)

        val key = "fp_aaaaaaaaaaaaaaaaaaaaaaaa"
        store.setRequested(key, true)
        assertEquals(setOf(key), store.requestedKeys.value)
        assertEquals(1, changeCalls)

        // Completed read clears request only if updatedAt >= request.updatedAt
        assertFalse(store.clearCompletedCloudRequests(mapOf(key to 1_000L)))
        assertEquals(setOf(key), store.requestedKeys.value)
        assertTrue(store.clearCompletedCloudRequests(mapOf(key to 9_999L)))
        assertTrue(store.requestedKeys.value.isEmpty())

        // Re-requesting works cleanly
        store.applyMergedCloudRequests(listOf(ComicCloudRequestDto(key, requested = true, updatedAt = 12_000L)))
        assertEquals(setOf(key), store.requestedKeys.value)
        store.clearRequestIfPresent(key)
        assertTrue(store.requestedKeys.value.isEmpty())

        // Temp file cleanup
        val tempName = comicCloudTempFileName(key, "cbr")
        storage.saveTempFile(tempName, byteArrayOf(1, 2, 3))
        assertTrue(storage.tempFileExists(tempName))
        store.deleteLocalTempCopy(key, "cbr")
        assertFalse(storage.tempFileExists(tempName))

        // Available file tracking
        store.updateAvailableCloudFiles(
            mapOf(key to ComicCloudFileRef(key, "file-1", "a@example.com", 123L, "cbr")),
        )
        assertEquals("file-1", store.currentAvailableCloudFiles()[key]?.fileId)
    }

    @Test
    fun cachedCoversUploadEvenWhenDiskUnpluggedAndIgnoredSeriesResolveAcrossSources() = runBlocking {
        val tempHome = Files.createTempDirectory("noteelus-cloud-cover-test")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val fpA = "fp_aaaaaaaaaaaaaaaaaaaaaaaa"
            val fpB = "fp_bbbbbbbbbbbbbbbbbbbbbbbb"
            val fpC = "fp_cccccccccccccccccccccccc"
            val unpluggedSource = ComicExternalSource(
                id = "src-unplugged",
                displayName = "USB Disk",
                path = "/Volumes/Comics",
                isAccessible = false,
                isCloudSynced = false,
            )
            val entries = listOf(
                ComicExternalIndexEntry(
                    key = fpA,
                    sourceId = unpluggedSource.id,
                    relativePath = "Nains/T01.cbz",
                    uriOrPath = "/Volumes/Comics/Nains/T01.cbz",
                    fileName = "T01.cbz",
                    formatName = "CBZ",
                    parentFolderName = "Nains",
                ),
                ComicExternalIndexEntry(
                    key = fpB,
                    sourceId = unpluggedSource.id,
                    relativePath = "Elfes/T01.cbz",
                    uriOrPath = "/Volumes/Comics/Elfes/T01.cbz",
                    fileName = "T01.cbz",
                    formatName = "CBZ",
                    parentFolderName = "Elfes",
                ),
                ComicExternalIndexEntry(
                    key = fpC,
                    sourceId = unpluggedSource.id,
                    relativePath = "Standalone.cbz",
                    uriOrPath = "/Volumes/Comics/Standalone.cbz",
                    fileName = "Standalone.cbz",
                    formatName = "CBZ",
                ),
            )
            val fakeAccess = object : ComicExternalFolderAccess {
                override val isSupported: Boolean = true
                override suspend fun pickFolder(): ComicExternalSource? = null
                override suspend fun probeAccessible(source: ComicExternalSource): Boolean = false
                override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
                    ComicExternalScanResult(emptyList(), isAccessible = false)
                override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
                override suspend fun openComicSession(entry: ComicExternalFileEntry, source: ComicExternalSource, opener: ComicBookOpener) = null
            }

            val json = kotlinx.serialization.json.Json { encodeDefaults = true }
            val sourcesJson = json.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                kotlinx.serialization.json.buildJsonObject {
                    put("sources", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(ComicExternalSource.serializer()), listOf(unpluggedSource)))
                },
            )
            val indexJson = json.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                kotlinx.serialization.json.buildJsonObject {
                    put("entries", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(ComicExternalIndexEntry.serializer()), entries))
                },
            )
            storage.saveFileNamed(COMIC_EXTERNAL_SOURCES_FILE, sourcesJson.encodeToByteArray())
            storage.saveFileNamed(COMIC_EXTERNAL_INDEX_FILE, indexJson.encodeToByteArray())
            storage.saveComicCover(fpA, byteArrayOf(1, 2, 3))
            storage.saveComicCover(fpB, byteArrayOf(4, 5, 6))

            val store = ComicExternalLibraryStore(storage, fakeAccess, UnsupportedComicBookOpener)

            // Cached local covers remain uploadable even while USB disk is unplugged!
            val prioritized = store.listLocalCoverKeysPrioritized(setOf(fpA, fpB))
            assertEquals(setOf(fpA, fpB), prioritized.toSet())

            // Cross-source series ignore and direct item ignore both resolve cleanly.
            val resolved = store.resolveIgnoredOngoingComicKeys(
                setOf("series:other-device-src|nains", "item:$fpC"),
            )
            assertEquals(setOf(fpA, fpC), resolved)
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }
}
