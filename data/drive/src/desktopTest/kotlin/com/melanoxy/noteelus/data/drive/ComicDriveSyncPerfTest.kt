package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.drive.DriveAccountRootEntity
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
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ComicDriveSyncPerfTest {

    private class SteppingClock(private var millis: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(millis).also { millis += 1_000L }
    }

    private val scopes = mutableListOf<CoroutineScope>()
    private val dbs = mutableListOf<NoteeDatabase>()

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dbs.forEach { it.close() }
    }

    private fun buildRealisticCoverJpeg(seed: Int): ByteArray {
        val w = 420
        val h = 600
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.paint = GradientPaint(0f, 0f, Color((seed * 19) % 255, 60, 140), w.toFloat(), h.toFloat(), Color(220, (seed * 31) % 255, 80))
            g.fillRect(0, 0, w, h)
            val rng = Random(seed.toLong() + 100L)
            for (y in 0 until h step 2) {
                for (x in 0 until w step 2) {
                    val v = rng.nextInt(256)
                    img.setRGB(x, y, (v shl 16) or ((v * 5 and 0xFF) shl 8) or (255 - v))
                }
            }
        } finally {
            g.dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    private class CountingCoverBridge(
        val local: LinkedHashMap<String, ByteArray> = linkedMapOf(),
    ) : ComicCoverSyncBridge {
        private val listPrioritizedCallsCounter = AtomicInteger(0)
        private val existingKeysCallsCounter = AtomicInteger(0)
        private val readCallsCounter = AtomicInteger(0)
        private val saveBatchCallsCounter = AtomicInteger(0)

        val listPrioritizedCalls: Int get() = listPrioritizedCallsCounter.get()
        val existingKeysCalls: Int get() = existingKeysCallsCounter.get()
        val readCalls: Int get() = readCallsCounter.get()
        val saveBatchCalls: Int get() = saveBatchCallsCounter.get()

        override suspend fun listLocalCoverKeysPrioritized(): List<String> {
            listPrioritizedCallsCounter.incrementAndGet()
            return synchronized(local) { local.keys.toList() }
        }

        override suspend fun readCoverBytesForCloudPack(comicKey: String): ByteArray? {
            readCallsCounter.incrementAndGet()
            return synchronized(local) { local[comicKey] }
        }

        override suspend fun existingLocalCoverKeys(): Set<String> {
            existingKeysCallsCounter.incrementAndGet()
            return synchronized(local) { local.keys.toSet() }
        }

        override suspend fun saveCloudCoversBatch(covers: Map<String, ByteArray>): Int {
            saveBatchCallsCounter.incrementAndGet()
            return synchronized(local) {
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
    }

    @Test
    fun benchmarks400RealisticCoverPackUploadAndDownload() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("perf@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "perf@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "perf@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        val baseJpeg = buildRealisticCoverJpeg(1)
        assertTrue(baseJpeg.size > 20_000, "Expected >20KB cover JPEG, got ${baseJpeg.size}")

        val coversA = LinkedHashMap<String, ByteArray>(400)
        for (i in 0 until 400) {
            val copy = baseJpeg.copyOf()
            copy[copy.lastIndex - 3] = (i and 0xFF).toByte()
            copy[copy.lastIndex - 4] = ((i ushr 8) and 0xFF).toByte()
            coversA["fp_${i.toString().padStart(24, '0')}"] = copy
        }

        val bridgeA = CountingCoverBridge(coversA)
        val bridgeB = CountingCoverBridge()

        val syncA = ComicDriveSyncService(
            auth, client, dbA, repoA,
            coverBridge = bridgeA,
            maxPackBytes = 1_000_000,
            enableCoverSync = true,
        )
        val syncB = ComicDriveSyncService(
            auth, client, dbB, repoB,
            coverBridge = bridgeB,
            maxPackBytes = 1_000_000,
            enableCoverSync = true,
        )

        val uploadStartNs = System.nanoTime()
        val uploadedLocalChanged = syncA.syncCoversNow()
        val uploadMs = (System.nanoTime() - uploadStartNs) / 1_000_000.0
        assertFalse(uploadedLocalChanged)
        assertEquals(400, bridgeA.readCalls)

        val downloadStartNs = System.nanoTime()
        val downloaded = syncB.syncCoversNow()
        val downloadMs = (System.nanoTime() - downloadStartNs) / 1_000_000.0
        assertTrue(downloaded)
        assertEquals(400, bridgeB.local.size)
        assertFalse(syncB.syncCoversNow())

        println("[BENCH] drive_sync_upload_ms=$uploadMs (cover_bytes=${baseJpeg.size})")
        println("[BENCH] drive_sync_download_ms=$downloadMs")
        println("[BENCH] drive_sync_existing_keys_calls_upload=${bridgeA.existingKeysCalls}")
        println("[BENCH] drive_sync_existing_keys_calls_download=${bridgeB.existingKeysCalls}")
    }

    @Test
    fun depth1PrefetchHandlesPackErrorGracefullyAndPropagatesCancellation() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("prefetch@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "prefetch@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "prefetch@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        val coversA = LinkedHashMap<String, ByteArray>()
        for (i in 0 until 6) {
            coversA["fp_pf_$i"] = ByteArray(80) { (i + 1).toByte() }
        }
        val bridgeA = CountingCoverBridge(coversA)
        val bridgeB = CountingCoverBridge()
        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, coverBridge = bridgeA, maxPackBytes = 180, enableCoverSync = true)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, coverBridge = bridgeB, maxPackBytes = 180, enableCoverSync = true)

        syncA.syncCoversNow()
        val packFiles = fakeDrive.files.values.filter {
            it.appProperties[com.melanoxy.noteelus.core.drive.DRIVE_KIND] == com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK
        }
        assertTrue(packFiles.size >= 3, "Expected >=3 packs, got ${packFiles.size}")

        // Remove middle pack to simulate transient 404/network error; valid packs must still save!
        val missingPack = packFiles[1]
        fakeDrive.files.remove(missingPack.id)
        assertTrue(syncB.syncCoversNow())
        assertTrue(bridgeB.local.size in 2..4, "Expected partial save from healthy packs, got ${bridgeB.local.size}")

        // Restore missing pack -> next sync recovers all 6 covers because hadError prevented clean signature caching
        fakeDrive.files[missingPack.id] = missingPack
        assertTrue(syncB.syncCoversNow())
        assertEquals(6, bridgeB.local.size)

        // CancellationException during pack prefetch download must propagate out of syncCoversNow()
        val bridgeC = CountingCoverBridge()
        val dbC = inMemoryNoteeDatabase().also { dbs += it }
        dbC.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "prefetch@example.com", rootFolderId = rootFolderId))
        val scopeC = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repoC = ComicStateRepository(dbC.comicReadingStateDao(), scopeC, clock = SteppingClock(30_000L))
        val syncC = ComicDriveSyncService(auth, client, dbC, repoC, coverBridge = bridgeC, maxPackBytes = 180, enableCoverSync = true)

        fakeDrive.beforeAnswer = { method, path ->
            if (method == "GET" && path.contains(missingPack.id)) {
                throw CancellationException("simulated-cancel")
            }
        }
        var caughtCancel = false
        try {
            syncC.syncCoversNow()
        } catch (_: CancellationException) {
            caughtCancel = true
        } finally {
            fakeDrive.beforeAnswer = null
        }
        assertTrue(caughtCancel, "Expected CancellationException to propagate out of syncCoversNow()")
    }
}
