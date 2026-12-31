package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.drive.DriveAccountRootEntity
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ComicDriveSyncChallengerTest {

    private class SteppingClock(private var millis: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(millis).also { millis += 1_000L }
    }

    private class FakeCoverBridge(
        val local: LinkedHashMap<String, ByteArray> = linkedMapOf(),
    ) : ComicCoverSyncBridge {
        var listPrioritizedCalls = 0
        var existingKeysCalls = 0

        override suspend fun listLocalCoverKeysPrioritized(): List<String> {
            listPrioritizedCalls++
            return synchronized(local) { local.keys.toList() }
        }

        override suspend fun readCoverBytesForCloudPack(comicKey: String): ByteArray? =
            synchronized(local) { local[comicKey] }

        override suspend fun existingLocalCoverKeys(): Set<String> {
            existingKeysCalls++
            return synchronized(local) { local.keys.toSet() }
        }

        override suspend fun saveCloudCoversBatch(covers: Map<String, ByteArray>): Int =
            synchronized(local) {
                var added = 0
                for ((k, v) in covers) {
                    if (k !in local) {
                        local[k] = v
                        added++
                    }
                }
                added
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
    fun swappingLocalCoverKeyWithSameCountIsNotSkippedByCleanSignatureFastPath() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("swap@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "swap@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "swap@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        val bridgeA = FakeCoverBridge(
            linkedMapOf(
                "fp_k1" to ByteArray(70) { 1 },
                "fp_k2" to ByteArray(70) { 2 },
            ),
        )
        val bridgeB = FakeCoverBridge()

        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, coverBridge = bridgeA, maxPackBytes = 1024, enableCoverSync = true)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, coverBridge = bridgeB, maxPackBytes = 1024, enableCoverSync = true)

        syncA.syncCoversNow()
        assertTrue(syncB.syncCoversNow())
        assertEquals(setOf("fp_k1", "fp_k2"), bridgeB.local.keys)

        // Replace fp_k2 with fp_k3 so localUploadKeys.size and existingLocalKeys.size remain identical (2 and 2)
        bridgeA.local.remove("fp_k2")
        bridgeA.local["fp_k3"] = ByteArray(70) { 3 }

        syncA.syncCoversNow()
        assertTrue(syncB.syncCoversNow(), "Expected new cover fp_k3 to be uploaded and synced to Device B")
        assertTrue("fp_k3" in bridgeB.local, "Device B should have received fp_k3")
    }

    @Test
    fun corruptPackDownloadPreventsCleanSignatureCachingSoSubsequentRepairRecovers() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("corrupt@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "corrupt@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "corrupt@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        val bridgeA = FakeCoverBridge(
            linkedMapOf(
                "fp_c1" to ByteArray(70) { 1 },
                "fp_c2" to ByteArray(70) { 2 },
                "fp_c3" to ByteArray(70) { 3 },
                "fp_c4" to ByteArray(70) { 4 },
            ),
        )
        val bridgeB = FakeCoverBridge()

        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, coverBridge = bridgeA, maxPackBytes = 150, enableCoverSync = true)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, coverBridge = bridgeB, maxPackBytes = 150, enableCoverSync = true)

        syncA.syncCoversNow()
        val packFiles = fakeDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_COMIC_COVER_PACK }
        assertTrue(packFiles.size >= 2)

        // Corrupt pack[1] bytes on Drive temporarily (HTTP 200 but invalid NCCP payload)
        val targetPack = packFiles[1]
        val originalBytes = targetPack.bytes!!
        targetPack.bytes = byteArrayOf(0, 1, 2, 3)

        assertTrue(syncB.syncCoversNow())
        assertTrue(bridgeB.local.size < 4, "Corrupt pack must not yield all 4 covers")

        // Restore valid bytes on Drive -> next sync MUST NOT skip via clean signature cache!
        targetPack.bytes = originalBytes
        assertTrue(syncB.syncCoversNow(), "Expected Device B to recover repaired pack on subsequent sync")
        assertEquals(4, bridgeB.local.size)
    }

    @Test
    fun emptyAndUnchangedManifestsAndPrefetchCancellationBehaveSafely() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("empty@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val db = inMemoryNoteeDatabase().also { dbs += it }
        db.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "empty@example.com", rootFolderId = rootFolderId))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repo = ComicStateRepository(db.comicReadingStateDao(), scope, clock = SteppingClock(10_000L))

        val bridge = FakeCoverBridge()
        val sync = ComicDriveSyncService(auth, client, db, repo, coverBridge = bridge, maxPackBytes = 150, enableCoverSync = true)

        // Empty local & no folder -> no-op
        assertFalse(sync.syncCoversNow())
        assertTrue(fakeDrive.files.values.none { it.appProperties[DRIVE_KIND] == DRIVE_KIND_COMIC_COVER_PACK })

        // Upload 6 covers -> 3+ packs
        val bridgeA = FakeCoverBridge(
            linkedMapOf(
                "fp_1" to ByteArray(80) { 1 },
                "fp_2" to ByteArray(80) { 2 },
                "fp_3" to ByteArray(80) { 3 },
                "fp_4" to ByteArray(80) { 4 },
                "fp_5" to ByteArray(80) { 5 },
                "fp_6" to ByteArray(80) { 6 },
            ),
        )
        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "empty@example.com", rootFolderId = rootFolderId))
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scope, clock = SteppingClock(20_000L))
        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, coverBridge = bridgeA, maxPackBytes = 150, enableCoverSync = true)
        syncA.syncCoversNow()

        // Cancel on pack[2] (prefetch or download) -> must propagate CancellationException
        val packFiles = fakeDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_COMIC_COVER_PACK }
        assertTrue(packFiles.size >= 3)
        val lastPack = packFiles.last()
        fakeDrive.beforeAnswer = { method, path ->
            if (method == "GET" && path.contains(lastPack.id)) {
                throw CancellationException("cancel-prefetch")
            }
        }
        var cancelled = false
        try {
            sync.syncCoversNow()
        } catch (_: CancellationException) {
            cancelled = true
        } finally {
            fakeDrive.beforeAnswer = null
        }
        assertTrue(cancelled, "Expected CancellationException during pack prefetch to propagate")
    }
}
