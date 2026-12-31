package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.drive.DriveAccountRootEntity
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_CLOUD_FILE
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.DefaultComicBookOpener
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicCloudRequestDtos
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ComicCloudBackingSyncTest {

    private class SteppingClock(private var millis: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(millis).also { millis += 1_000L }
    }

    private class FakeCloudBackingBridge(
        private val localFiles: Map<String, Pair<String, ByteArray>> = emptyMap(),
        var autoBackEnabled: Boolean = true,
        val storage: InMemoryFileStorageManager = InMemoryFileStorageManager(),
    ) : ComicCloudBackingBridge {
        var requests: MutableMap<String, ComicCloudRequestDto> = LinkedHashMap()
        var ignoredOngoing: Set<String> = emptySet()
        var available: Map<String, ComicCloudFileRef> = emptyMap()
        val transferLog = mutableListOf<Pair<String, ComicCloudTransferState?>>()
        val deletedTempCopies = mutableListOf<Pair<String, String>>()

        fun setRequest(comicKey: String, requested: Boolean, updatedAt: Long) {
            requests[comicKey] = ComicCloudRequestDto(comicKey, requested, updatedAt)
        }

        override suspend fun exportLocalCloudRequests(): List<ComicCloudRequestDto> =
            requests.values.sortedBy { it.comicKey }

        override suspend fun applyMergedCloudRequests(merged: List<ComicCloudRequestDto>): Boolean {
            val next = LinkedHashMap<String, ComicCloudRequestDto>()
            for (dto in merged.sortedBy { it.comicKey }) next[dto.comicKey] = dto
            if (next == requests) return false
            requests = next
            return true
        }

        override suspend fun clearCompletedCloudRequests(completedAtByKey: Map<String, Long>): Boolean {
            var changed = false
            for ((k, ts) in completedAtByKey) {
                val cur = requests[k] ?: continue
                if (cur.requested && ts >= cur.updatedAt) {
                    requests[k] = ComicCloudRequestDto(k, requested = false, updatedAt = ts)
                    changed = true
                }
            }
            return changed
        }

        override fun isAutoBackOngoingReadingEnabled(): Boolean = autoBackEnabled

        override suspend fun ignoredOngoingComicKeys(): Set<String> = ignoredOngoing

        override suspend fun openLocalFileForUpload(comicKey: String): LocalComicUploadSource? {
            val (fileName, bytes) = localFiles[comicKey] ?: return null
            val ext = fileName.substringAfterLast('.', "cbz").lowercase()
            return LocalComicUploadSource(
                comicKey = comicKey,
                fileName = fileName,
                ext = ext,
                sizeBytes = bytes.size.toLong(),
                randomAccess = ByteArrayRandomAccessSource(bytes),
            )
        }

        override fun updateAvailableCloudFiles(files: Map<String, ComicCloudFileRef>) {
            available = LinkedHashMap(files)
        }

        override fun currentAvailableCloudFiles(): Map<String, ComicCloudFileRef> = available

        override fun updateTransferState(comicKey: String, state: ComicCloudTransferState?) {
            transferLog += comicKey to state
        }

        override suspend fun deleteLocalTempCopy(comicKey: String, ext: String) {
            deletedTempCopies += comicKey to ext
            storage.deleteTempFile(comicCloudTempFileName(comicKey, ext))
        }
    }

    private val scopes = mutableListOf<CoroutineScope>()
    private val dbs = mutableListOf<NoteeDatabase>()

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dbs.forEach { it.close() }
    }

    @Test
    fun mergeCloudRequestsUsesLwwFiltersLegacyKeysAndFavorsRequestedOnTie() {
        val fp1 = "fp_111111111111111111111111"
        val fp2 = "fp_222222222222222222222222"
        val fp3 = "fp_333333333333333333333333"
        val merged = mergeComicCloudRequestDtos(
            local = listOf(
                ComicCloudRequestDto("ext_legacy", requested = true, updatedAt = 999L),
                ComicCloudRequestDto("", requested = true, updatedAt = 999L),
                ComicCloudRequestDto(fp1, requested = true, updatedAt = 100L),
                ComicCloudRequestDto(fp2, requested = false, updatedAt = 200L),
                ComicCloudRequestDto(fp3, requested = true, updatedAt = 300L),
            ),
            remote = listOf(
                ComicCloudRequestDto(fp1, requested = false, updatedAt = 250L), // newer remote wins
                ComicCloudRequestDto(fp2, requested = true, updatedAt = 200L),  // tie favors requested=true
                ComicCloudRequestDto(fp3, requested = false, updatedAt = 150L), // older remote ignored
            ),
        )
        assertEquals(
            listOf(
                ComicCloudRequestDto(fp1, requested = false, updatedAt = 250L),
                ComicCloudRequestDto(fp2, requested = true, updatedAt = 200L),
                ComicCloudRequestDto(fp3, requested = true, updatedAt = 300L),
            ),
            merged,
        )
    }

    @Test
    fun computeWantedPlanHandlesOngoingManualCompletedAndReRequested() {
        val fpOngoing = "fp_000000000000000000000001"
        val fpUnreadManual = "fp_000000000000000000000002"
        val fpCompleted = "fp_000000000000000000000003"
        val fpReRequested = "fp_000000000000000000000004"

        val plan = computeWantedCloudComicKeys(
            states = listOf(
                ComicReadingStateDto(fpOngoing, currentPage = 5, pageCount = 40, isRead = false, updatedAt = 100L),
                ComicReadingStateDto(fpCompleted, currentPage = 40, pageCount = 40, isRead = true, updatedAt = 500L),
                ComicReadingStateDto(fpReRequested, currentPage = 40, pageCount = 40, isRead = true, updatedAt = 500L),
                ComicReadingStateDto("ext_legacy", currentPage = 3, pageCount = 10, isRead = false, updatedAt = 100L),
            ),
            requests = listOf(
                ComicCloudRequestDto(fpUnreadManual, requested = true, updatedAt = 200L),
                ComicCloudRequestDto(fpCompleted, requested = true, updatedAt = 400L),
                ComicCloudRequestDto(fpReRequested, requested = true, updatedAt = 600L),
            ),
        )

        assertEquals(setOf(fpOngoing), plan.ongoingReading)
        assertEquals(setOf(fpUnreadManual, fpReRequested), plan.manualRequested)
        assertEquals(setOf(fpOngoing, fpUnreadManual, fpReRequested), plan.keepOnDrive)
        assertEquals(mapOf(fpCompleted to 500L), plan.completedRequestsToClear)

        // Ignored ongoing comic is excluded from auto-backing, while an explicit manual request still wins.
        val planWithIgnored = computeWantedCloudComicKeys(
            states = listOf(
                ComicReadingStateDto(fpOngoing, currentPage = 5, pageCount = 40, isRead = false, updatedAt = 100L),
                ComicReadingStateDto(fpUnreadManual, currentPage = 2, pageCount = 40, isRead = false, updatedAt = 100L),
            ),
            requests = listOf(
                ComicCloudRequestDto(fpUnreadManual, requested = true, updatedAt = 200L),
            ),
            ignoredOngoingKeys = setOf(fpOngoing, fpUnreadManual),
        )
        assertTrue(planWithIgnored.ongoingReading.isEmpty())
        assertEquals(setOf(fpUnreadManual), planWithIgnored.manualRequested)
        assertEquals(setOf(fpUnreadManual), planWithIgnored.keepOnDrive)
    }

    @Test
    fun ignoringOngoingComicRemovesItsCloudCopyWhenNotManuallyRequested() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("reader@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "reader@example.com", rootFolderId = rootFolderId))
        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))

        val comicKey = "fp_555555555555555555555555"
        val bridgeA = FakeCloudBackingBridge(localFiles = mapOf(comicKey to ("Series_T01.cbz" to makeSampleCbz())))
        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, cloudBackingBridge = bridgeA, enableCloudBackingSync = true)

        repoA.updateProgress(comicKey, currentPage = 3, pageCount = 10, isRead = false, bookmarks = emptyList())
        syncA.syncAllAccounts()
        assertTrue(syncA.syncCloudFilesNow())
        assertTrue(comicKey in bridgeA.available)

        // Now user ignores the series in Continue Reading -> cloud copy is deleted automatically.
        bridgeA.ignoredOngoing = setOf(comicKey)
        assertTrue(syncA.syncCloudFilesNow())
        assertTrue(bridgeA.available.isEmpty())
        assertEquals(0, fakeDrive.files.values.count { it.appProperties["noteelus"] == DRIVE_KIND_COMIC_CLOUD_FILE })
    }

    @Test
    fun ongoingReadingUploadsStreamsOnOtherDeviceAndPermanentlyDeletesWhenFinished() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("reader@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "reader@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "reader@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }

        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        val comicKey = "fp_abcdef0123456789abcdef01"
        val cbzBytes = makeSampleCbz()
        val bridgeA = FakeCloudBackingBridge(localFiles = mapOf(comicKey to ("Blacksad_T01.cbz" to cbzBytes)))
        val bridgeB = FakeCloudBackingBridge(localFiles = emptyMap(), autoBackEnabled = false)

        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, cloudBackingBridge = bridgeA, enableCloudBackingSync = true)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, cloudBackingBridge = bridgeB, enableCloudBackingSync = true)

        // Device A starts reading comicKey -> uploads to ComicCloud folder
        repoA.updateProgress(comicKey, currentPage = 4, pageCount = 2, isRead = false, bookmarks = emptyList())
        syncA.syncAllAccounts()
        assertTrue(syncA.syncCloudFilesNow())
        assertTrue(comicKey in bridgeA.available)
        assertEquals(1, fakeDrive.files.values.count { it.appProperties["noteelus"] == DRIVE_KIND_COMIC_CLOUD_FILE })

        // Device B (no local disk AND autoBackEnabled = false) syncs -> discovers file and does NOT delete it!
        syncB.syncAllAccounts()
        syncB.syncCloudFilesNow()
        assertTrue(comicKey in bridgeB.available)
        assertEquals(1, fakeDrive.files.values.count { it.appProperties["noteelus"] == DRIVE_KIND_COMIC_CLOUD_FILE })

        // Device B opens comic directly from Drive HTTP Range without temp download
        val session = syncB.openCloudComicSession(
            comicKey = comicKey,
            fileName = "Blacksad_T01.cbz",
            format = ComicFormat.CBZ,
            comicOpener = DefaultComicBookOpener(),
            storage = bridgeB.storage,
        )
        assertNotNull(session)
        session.use { s ->
            assertEquals(2, s.pageCount)
            assertNotNull(s.renderPage(0, maxWidthPx = 80))
        }
        assertFalse(bridgeB.storage.tempFileExists(comicCloudTempFileName(comicKey, "cbz")))

        // Device B finishes reading -> syncs -> file is PERMANENTLY deleted (not even in Drive Trash!)
        repoB.markRead(comicKey, isRead = true, pageCount = 2)
        syncB.syncAllAccounts()
        assertTrue(syncB.syncCloudFilesNow())
        assertTrue(bridgeB.available.isEmpty())
        assertEquals(0, fakeDrive.files.values.count { it.appProperties["noteelus"] == DRIVE_KIND_COMIC_CLOUD_FILE })
        assertTrue(bridgeB.deletedTempCopies.any { it.first == comicKey })
    }

    @Test
    fun offlineRequisitionIsFulfilledByDiskDeviceAndClearedOnRead() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("reader@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "reader@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "reader@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }

        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(30_000L))

        val key2 = "fp_222222222222222222222222"
        val cbzBytes = makeSampleCbz()
        val bridgeA = FakeCloudBackingBridge(localFiles = mapOf(key2 to ("Djinn_T07.cbz" to cbzBytes)))
        val bridgeB = FakeCloudBackingBridge(localFiles = emptyMap())

        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, cloudBackingBridge = bridgeA, enableCloudBackingSync = true)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, cloudBackingBridge = bridgeB, enableCloudBackingSync = true)

        // Device B (offline, no disk) requisitions unread volume key2
        bridgeB.setRequest(key2, requested = true, updatedAt = 25_000L)
        syncB.syncAllAccounts()

        // Device A (disk attached) syncs -> receives request and uploads key2
        syncA.syncAllAccounts()
        assertTrue(bridgeA.requests[key2]?.requested == true)
        assertTrue(syncA.syncCloudFilesNow())
        assertTrue(key2 in bridgeA.available)

        // Device B sees key2 available on Drive
        syncB.syncCloudFilesNow()
        assertTrue(key2 in bridgeB.available)

        // Device B marks key2 read -> sync clears request and deletes cloud file permanently
        repoB.markRead(key2, isRead = true, pageCount = 2)
        syncB.syncAllAccounts()
        assertTrue(syncB.syncCloudFilesNow())
        assertEquals(false, bridgeB.requests[key2]?.requested)
        assertTrue(bridgeB.available.isEmpty())
        assertEquals(0, fakeDrive.files.values.count { it.appProperties["noteelus"] == DRIVE_KIND_COMIC_CLOUD_FILE })
    }

    private fun makeSampleCbz(): ByteArray {
        val img = BufferedImage(120, 180, BufferedImage.TYPE_INT_RGB)
        val png = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry("01.png"))
            zos.write(png)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("02.png"))
            zos.write(png)
            zos.closeEntry()
        }
        return out.toByteArray()
    }
}
