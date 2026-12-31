package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.data.drive.ComicCloudFileRef
import com.melanoxy.noteelus.data.drive.ComicCloudTransferState
import com.melanoxy.noteelus.data.drive.comicCloudTempFileName
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import kotlinx.coroutines.runBlocking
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
}
