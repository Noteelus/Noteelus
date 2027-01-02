package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.entities.drive.DriveAccountRootEntity
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.decodeComicBookmarks
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ComicDriveSyncTest {

    private class SteppingClock(private var millis: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(millis).also { millis += 1_000L }
    }

    private val scopes = mutableListOf<CoroutineScope>()
    private val dbs = mutableListOf<com.melanoxy.noteelus.core.database.NoteeDatabase>()

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dbs.forEach { it.close() }
    }

    @Test
    fun syncsComicProgressBookmarksAndPdfOptInBetweenTwoDevicesViaDrive() = runBlocking {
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
        val syncA = ComicDriveSyncService(auth, client, dbA, repoA)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB)

        // Device A reads Elfes T01 to page 21 with two bookmarks, adds a PDF, reads a content-fingerprinted
        // external comic (`fp_`), and also has a legacy path-hashed entry (`ext_`).
        repoA.updateProgress("elfes01.cbz", currentPage = 21, pageCount = 56, isRead = false, bookmarks = listOf(4, 21), directionOverride = "LTR")
        repoA.setPdfInComicLibrary("corto.pdf", included = true)
        repoA.updateMetadataOverrides("corto.pdf", titleOverride = "Corto Maltese", seriesOverride = "Corto", issueNumberOverride = "1", readingDirectionOverride = "LTR")
        repoA.updateProgress("ext_0123456789abcdef01234567", currentPage = 9, pageCount = 32, isRead = false, bookmarks = listOf(9))
        repoA.updateProgress("fp_abcdef0123456789abcdef01", currentPage = 14, pageCount = 46, isRead = false, bookmarks = listOf(14))
        repoA.toggleFavorite("fp_abcdef0123456789abcdef01", isFavorite = true)
        repoA.updateMetadataOverrides(
            storedName = "fp_abcdef0123456789abcdef01",
            titleOverride = "Le Serment",
            seriesOverride = "Blacksad",
            issueNumberOverride = "1",
            readingDirectionOverride = "LTR",
            writerOverride = "Juan Díaz Canales",
            summaryOverride = "Une enquête à New York.",
            updateExtendedMetadata = true,
        )

        val outA = syncA.syncAllAccounts()
        assertEquals(1, outA.syncedAccounts)

        // Device B syncs -> receives managed + fingerprinted `fp_` entries, NEVER legacy path-hashed `ext_`
        val outB = syncB.syncAllAccounts()
        assertEquals(1, outB.syncedAccounts)
        assertTrue(outB.localChanged)
        assertEquals(null, dbB.comicReadingStateDao().getByStoredName("ext_0123456789abcdef01234567"))

        val fpOnB = dbB.comicReadingStateDao().getByStoredName("fp_abcdef0123456789abcdef01")!!
        assertEquals(14, fpOnB.currentPage)
        assertTrue(fpOnB.isFavorite)
        assertEquals("Juan Díaz Canales", fpOnB.writerOverride)
        assertEquals("Une enquête à New York.", fpOnB.summaryOverride)

        val elfesOnB = dbB.comicReadingStateDao().getByStoredName("elfes01.cbz")!!
        assertEquals(21, elfesOnB.currentPage)
        assertEquals(56, elfesOnB.pageCount)
        assertEquals(listOf(4, 21), decodeComicBookmarks(elfesOnB.bookmarksJson))

        val cortoOnB = dbB.comicReadingStateDao().getByStoredName("corto.pdf")!!
        assertTrue(cortoOnB.isComicPdf)
        assertEquals("Corto Maltese", cortoOnB.titleOverride)
        assertEquals("Corto", cortoOnB.seriesOverride)

        // Device B continues reading to page 40 (newer clock) -> syncs back to Device A
        repoB.updateProgress("elfes01.cbz", currentPage = 40, pageCount = 56, isRead = false, bookmarks = listOf(4, 21, 40))
        syncB.syncAllAccounts()
        val backOnA = syncA.syncAllAccounts()
        assertTrue(backOnA.localChanged)
        assertEquals(40, dbA.comicReadingStateDao().getByStoredName("elfes01.cbz")!!.currentPage)
    }

    @Test
    fun syncsPerDeviceComicReadingActivityViaDriveWithoutDoubleCounting() = runBlocking {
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

        val repoA = ComicStateRepository(
            dao = dbA.comicReadingStateDao(),
            scope = scopeA,
            clock = SteppingClock(1_798_880_000_000L),
            activityDao = dbA.comicReadingActivityDao(),
            localDeviceId = "mac",
        )
        val repoB = ComicStateRepository(
            dao = dbB.comicReadingStateDao(),
            scope = scopeB,
            clock = SteppingClock(1_798_880_005_000L),
            activityDao = dbB.comicReadingActivityDao(),
            localDeviceId = "ipad",
        )
        val syncA = ComicDriveSyncService(auth, client, dbA, repoA)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB)

        repoA.updateProgress("s1.cbz", currentPage = 6, pageCount = 48, isRead = false, bookmarks = emptyList())
        repoB.updateProgress("s2.cbz", currentPage = 9, pageCount = 48, isRead = true, bookmarks = emptyList())

        syncA.syncReadingStateOnly()
        syncB.syncReadingStateOnly()
        syncA.syncReadingStateOnly()

        val onA = dbA.comicReadingActivityDao().getAll().associateBy { it.deviceId }
        val onB = dbB.comicReadingActivityDao().getAll().associateBy { it.deviceId }
        assertEquals(6, onA["mac"]?.pagesRead)
        assertEquals(9, onA["ipad"]?.pagesRead)
        assertEquals(1, onA["ipad"]?.volumesFinished)
        assertEquals(onA.keys, onB.keys)
        assertEquals(6, onB["mac"]?.pagesRead)
        assertEquals(9, onB["ipad"]?.pagesRead)
    }

    @Test
    fun exportsImportsAndMigratesComicBackupJson() = runBlocking {
        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        repoA.updateProgress("ext_oldkey123456789012", currentPage = 7, pageCount = 44, isRead = false, bookmarks = listOf(7))
        repoA.toggleFavorite("ext_oldkey123456789012", isFavorite = true)
        assertTrue(repoA.migrateKey("ext_oldkey123456789012", "fp_newkey123456789012"))
        assertEquals(null, dbA.comicReadingStateDao().getByStoredName("ext_oldkey123456789012"))
        assertEquals(7, dbA.comicReadingStateDao().getByStoredName("fp_newkey123456789012")!!.currentPage)

        val backupJson = repoA.exportBackupJson()
        assertEquals(null, repoB.importBackupJson("{not valid json"))
        assertEquals(1, repoB.importBackupJson(backupJson))
        val restored = dbB.comicReadingStateDao().getByStoredName("fp_newkey123456789012")!!
        assertEquals(7, restored.currentPage)
        assertTrue(restored.isFavorite)
        assertEquals(0, repoB.importBackupJson(backupJson))
    }

    @Test
    fun syncsExternalComicCatalogBetweenDevicesAndSkipsUnchangedSteadyState() = runBlocking {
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

        class FakeCatalogBridge(
            var localSources: List<CloudComicSourceCatalogDto> = emptyList(),
        ) : ComicCatalogSyncBridge {
            var appliedSources: List<CloudComicSourceCatalogDto> = emptyList()
            var syncedHash: String? = null
            var applyCalls = 0
            override suspend fun exportLocalCatalogSources(): List<CloudComicSourceCatalogDto> = localSources
            override suspend fun currentSyncedCatalogHash(): String? = syncedHash
            override suspend fun applyMergedCloudCatalog(
                sources: List<CloudComicSourceCatalogDto>,
                mergedHash: String,
            ): Boolean {
                applyCalls++
                val changed = sources != appliedSources
                appliedSources = sources
                syncedHash = mergedHash
                return changed
            }
        }

        val entries = (1..25).map { idx ->
            CloudComicEntryDto(
                key = "fp_${idx.toString().padStart(24, '0')}",
                relativePath = "ALIENS/Bonus/Tome_${idx.toString().padStart(2, '0')}.cbz",
                fileName = "Tome_${idx.toString().padStart(2, '0')}.cbz",
                formatName = "CBZ",
                sizeBytes = 10_000L * idx,
                lastModifiedMillis = 1_000L * idx,
                pageCount = 48,
                metadata = CloudComicMetadataDto(series = "Aliens", number = idx.toString(), writer = "Dark Horse"),
            )
        }
        val bridgeA = FakeCatalogBridge(
            localSources = listOf(
                CloudComicSourceCatalogDto(
                    sourceId = "src_mac_bd",
                    displayName = "BD",
                    updatedAtMillis = 50_000L,
                    entries = entries,
                ),
            ),
        )
        val bridgeB = FakeCatalogBridge()

        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, catalogBridge = bridgeA)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, catalogBridge = bridgeB)

        // Mac pushes compressed catalog (`DEFLATE1:` wire format)
        syncA.syncAllAccounts()
        val remoteFiles = client.listComicCatalogFiles(rootFolderId)
        assertEquals(1, remoteFiles.size)
        val wire = client.download(remoteFiles.first().id)
        assertTrue(wire.startsWith("DEFLATE1:"), "expected compressed DEFLATE1 wire payload")

        // Steady-state on Mac skips re-applying/re-uploading when remote hash matches
        val applyBeforeSteady = bridgeA.applyCalls
        syncA.syncAllAccounts()
        assertEquals(applyBeforeSteady, bridgeA.applyCalls)

        // Empty iPad pulls full catalog cleanly
        val outB = syncB.syncAllAccounts()
        assertTrue(outB.localChanged)
        assertEquals(1, bridgeB.appliedSources.size)
        assertEquals(25, bridgeB.appliedSources.first().entries.size)
        assertEquals("Aliens", bridgeB.appliedSources.first().entries.first().metadata?.series)

        // Steady-state on iPad skips re-downloading
        val applyBeforeBSteady = bridgeB.applyCalls
        val outBSteady = syncB.syncAllAccounts()
        assertEquals(false, outBSteady.localChanged)
        assertEquals(applyBeforeBSteady, bridgeB.applyCalls)

        // Mac removes folder -> tombstone propagates to iPad
        bridgeA.syncedHash = null
        bridgeA.localSources = listOf(
            CloudComicSourceCatalogDto(
                sourceId = "src_mac_bd",
                displayName = "",
                updatedAtMillis = 90_000L,
                deletedAtMillis = 90_000L,
                entries = emptyList(),
            ),
        )
        syncA.syncAllAccounts()
        val outBRemoved = syncB.syncAllAccounts()
        assertTrue(outBRemoved.localChanged)
        assertEquals(90_000L, bridgeB.appliedSources.first().deletedAtMillis)
        assertTrue(bridgeB.appliedSources.first().entries.isEmpty())
    }

    @Test
    fun syncsFullMetadataAndIsReadAndCoalescesScheduledSyncs() = runBlocking {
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
        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, scope = scopeA, debounceMillis = 80L)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB)

        val key = "fp_111122223333444455556666"
        repoA.updateProgress(key, currentPage = 47, pageCount = 48, isRead = true, bookmarks = listOf(12, 47))
        repoA.updateMetadataOverrides(
            storedName = key,
            titleOverride = "Somewhere Within the Snow",
            seriesOverride = "Blacksad",
            issueNumberOverride = "1",
            readingDirectionOverride = "LTR",
            writerOverride = "Juan Díaz Canales",
            pencillerOverride = "Juanjo Guarnido",
            publisherOverride = "Dargaud",
            yearOverride = 2000,
            genreOverride = "Noir, Detective",
            summaryOverride = "A noir investigation in 1950s New York.",
            updateExtendedMetadata = true,
        )

        // Burst of scheduled syncs should coalesce and upload once after the debounce window
        syncA.scheduleSync()
        syncA.scheduleSync()
        syncA.scheduleSync()
        delay(350L)

        val remoteFiles = client.listComicStateFiles(rootFolderId)
        assertEquals(1, remoteFiles.size)

        val outB = syncB.syncAllAccounts()
        assertTrue(outB.localChanged)
        val synced = dbB.comicReadingStateDao().getByStoredName(key)!!
        assertTrue(synced.isRead)
        assertEquals(47, synced.currentPage)
        assertEquals(listOf(12, 47), decodeComicBookmarks(synced.bookmarksJson))
        assertEquals("Juan Díaz Canales", synced.writerOverride)
        assertEquals("Juanjo Guarnido", synced.pencillerOverride)
        assertEquals("Dargaud", synced.publisherOverride)
        assertEquals(2000, synced.yearOverride)
        assertEquals("Noir, Detective", synced.genreOverride)
        assertEquals("A noir investigation in 1950s New York.", synced.summaryOverride)
    }

    @Test
    fun syncsContinueReadingExclusionsAndRestoresViaLww() = runBlocking {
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

        class FakeIgnoreBridge(
            var entries: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto> = emptyList(),
        ) : ComicContinueIgnoreSyncBridge {
            override suspend fun exportLocalContinueIgnored() = entries.sortedBy { it.key }
            override suspend fun applyMergedContinueIgnored(
                merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto>,
            ): Boolean {
                val sorted = merged.sortedBy { it.key }
                if (sorted == entries) return false
                entries = sorted
                return true
            }
        }

        val bridgeA = FakeIgnoreBridge(
            listOf(
                com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto(
                    key = "series:src_mac|bd/compilation",
                    ignored = true,
                    updatedAt = 100L,
                ),
            ),
        )
        val bridgeB = FakeIgnoreBridge()

        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, continueIgnoreBridge = bridgeA)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, continueIgnoreBridge = bridgeB)

        // Mac hides a series -> iPad receives it via Drive
        syncA.syncAllAccounts()
        val outB = syncB.syncAllAccounts()
        assertTrue(outB.localChanged)
        assertEquals(1, bridgeB.entries.size)
        assertEquals("series:src_mac|bd/compilation", bridgeB.entries.single().key)
        assertTrue(bridgeB.entries.single().ignored)

        // iPad restores (unhides) it with newer timestamp -> Mac receives tombstone
        bridgeB.entries = listOf(
            com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto(
                key = "series:src_mac|bd/compilation",
                ignored = false,
                updatedAt = 200L,
            ),
        )
        syncB.syncAllAccounts()
        val outA = syncA.syncAllAccounts()
        assertTrue(outA.localChanged)
        assertEquals(false, bridgeA.entries.single().ignored)
    }

    @Test
    fun syncsReadingOrdersAndTombstonesViaDrive() = runBlocking {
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

        class FakeReadingOrderBridge(
            var orders: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto> = emptyList(),
        ) : ComicReadingOrderSyncBridge {
            override suspend fun exportLocalReadingOrders() = orders.sortedBy { it.id }
            override suspend fun applyMergedReadingOrders(
                merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto>,
            ): Boolean {
                val sorted = merged.sortedBy { it.id }
                if (sorted == orders) return false
                orders = sorted
                return true
            }
        }

        val bridgeA = FakeReadingOrderBridge(
            listOf(
                com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto(
                    id = "ro_arran",
                    title = "Terres d'Arran",
                    entries = listOf(
                        com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto(
                            uid = "e1",
                            comicKey = "elfes_1",
                            seriesName = "Elfes",
                            tomeNumber = "1",
                            title = "Le Crystal",
                            releaseDateIso = "2013-02-20",
                        ),
                    ),
                    updatedAt = 100L,
                ),
            ),
        )
        val bridgeB = FakeReadingOrderBridge()

        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, readingOrderBridge = bridgeA)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, readingOrderBridge = bridgeB)

        syncA.syncAllAccounts()
        val outB = syncB.syncAllAccounts()
        assertTrue(outB.localChanged)
        assertEquals(1, bridgeB.orders.size)
        assertEquals("Terres d'Arran", bridgeB.orders.single().title)
        assertEquals(1, bridgeB.orders.single().entries.size)

        // Device B deletes reading order with newer tombstone -> Device A receives deletion
        bridgeB.orders = listOf(
            bridgeB.orders.single().copy(entries = emptyList(), updatedAt = 250L, deletedAt = 250L),
        )
        syncB.syncAllAccounts()
        val outA = syncA.syncAllAccounts()
        assertTrue(outA.localChanged)
        assertEquals(250L, bridgeA.orders.single().deletedAt)
        assertTrue(bridgeA.orders.single().entries.isEmpty())
    }

    @Test
    fun codecRoundTripsAndRejectsUnsafeKeys() {
        val good1 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4)
        val good2 = ByteArray(128) { it.toByte() }
        val encoded = encodeComicCoverPack(
            listOf(
                "fp_0123456789abcdef" to good1,
                "../evil" to byteArrayOf(9, 9),
                "a/b" to byteArrayOf(8, 8),
                "fp_fedcba9876543210" to good2,
            ),
        )
        val decoded = decodeComicCoverPack(encoded)
        assertEquals(setOf("fp_0123456789abcdef", "fp_fedcba9876543210"), decoded.keys)
        assertTrue(good1.contentEquals(decoded["fp_0123456789abcdef"]))
        assertTrue(good2.contentEquals(decoded["fp_fedcba9876543210"]))

        // Corrupted magic returns empty map safely
        assertTrue(decodeComicCoverPack(byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7)).isEmpty())
        // Truncated buffer returns empty map safely
        assertTrue(decodeComicCoverPack(encoded.copyOf(encoded.size - 5)).isEmpty())
    }

    @Test
    fun syncsShardedCoverPacksIncrementallyBetweenTwoDevicesWithoutRedownloading() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("covers@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "covers@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "covers@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        class FakeCoverBridge(
            val local: LinkedHashMap<String, ByteArray> = linkedMapOf(),
            val uploadOrder: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf()),
        ) : ComicCoverSyncBridge {
            private val saveBatchCallsCounter = java.util.concurrent.atomic.AtomicInteger(0)
            private val savedCountCounter = java.util.concurrent.atomic.AtomicInteger(0)
            val saveBatchCalls: Int get() = saveBatchCallsCounter.get()
            val savedCount: Int get() = savedCountCounter.get()

            override suspend fun listLocalCoverKeysPrioritized(): List<String> =
                synchronized(local) { local.keys.toList() }

            override suspend fun readCoverBytesForCloudPack(comicKey: String): ByteArray? {
                uploadOrder += comicKey
                return synchronized(local) { local[comicKey] }
            }

            override suspend fun existingLocalCoverKeys(): Set<String> =
                synchronized(local) { local.keys.toSet() }

            override suspend fun saveCloudCoversBatch(covers: Map<String, ByteArray>): Int {
                saveBatchCallsCounter.incrementAndGet()
                val added = synchronized(local) {
                    var count = 0
                    for ((k, v) in covers) {
                        if (k !in local) {
                            local[k] = v
                            count++
                        }
                    }
                    count
                }
                savedCountCounter.addAndGet(added)
                return added
            }
        }

        val c1 = ByteArray(70) { 1 }
        val c2 = ByteArray(70) { 2 }
        val c3 = ByteArray(70) { 3 }
        val c4 = ByteArray(70) { 4 }
        val c5 = ByteArray(70) { 5 }

        val bridgeA = FakeCoverBridge(
            linkedMapOf(
                "fp_cover1" to c1,
                "fp_cover2" to c2,
                "fp_cover3" to c3,
                "fp_cover4" to c4,
            ),
        )
        val bridgeB = FakeCoverBridge()

        val syncA = ComicDriveSyncService(
            auth, client, dbA, repoA,
            coverBridge = bridgeA,
            maxPackBytes = 150,
            enableCoverSync = true,
        )
        val syncB = ComicDriveSyncService(
            auth, client, dbB, repoB,
            coverBridge = bridgeB,
            maxPackBytes = 150,
            enableCoverSync = true,
        )

        // Device A uploads 4 covers -> sharded across >= 2 immutable packs
        syncA.syncCoversNow()
        val packsAfterFirst = fakeDrive.files.values.filter {
            it.appProperties[com.melanoxy.noteelus.core.drive.DRIVE_KIND] == com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK
        }
        assertTrue(packsAfterFirst.size >= 2, "Expected >=2 sharded packs, got ${packsAfterFirst.size}")
        val manifestsAfterFirst = fakeDrive.files.values.filter {
            it.appProperties[com.melanoxy.noteelus.core.drive.DRIVE_KIND] == com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_MANIFEST
        }
        assertEquals(1, manifestsAfterFirst.size)

        // Device B pulls all 4 covers
        assertTrue(syncB.syncCoversNow())
        assertEquals(setOf("fp_cover1", "fp_cover2", "fp_cover3", "fp_cover4"), bridgeB.local.keys)
        assertTrue(c1.contentEquals(bridgeB.local["fp_cover1"]))
        assertTrue(c4.contentEquals(bridgeB.local["fp_cover4"]))
        val saveCallsAfterInitial = bridgeB.saveBatchCalls

        // Steady state: second sync on Device B does ZERO downloads / saves
        assertEquals(false, syncB.syncCoversNow())
        assertEquals(saveCallsAfterInitial, bridgeB.saveBatchCalls)

        // Device A adds 1 new cover -> appends ONLY 1 new pack; existing packs stay untouched
        bridgeA.local["fp_cover5"] = c5
        bridgeA.uploadOrder.clear()
        syncA.syncCoversNow()
        assertEquals(listOf("fp_cover5"), bridgeA.uploadOrder)
        val packsAfterSecond = fakeDrive.files.values.filter {
            it.appProperties[com.melanoxy.noteelus.core.drive.DRIVE_KIND] == com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK
        }
        assertEquals(packsAfterFirst.size + 1, packsAfterSecond.size)

        // Device B downloads ONLY the new cover and keeps existing covers intact
        val sentinel = byteArrayOf(42, 42)
        bridgeB.local["fp_cover1"] = sentinel
        assertTrue(syncB.syncCoversNow())
        assertEquals(saveCallsAfterInitial + 1, bridgeB.saveBatchCalls)
        assertTrue(c5.contentEquals(bridgeB.local["fp_cover5"]))
        assertTrue(sentinel.contentEquals(bridgeB.local["fp_cover1"]), "Existing cover must not be overwritten")
    }

    @Test
    fun filtersDeadCoverDownloadsCompactsMixedPacksAndMergesDuplicateManifests() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("gc@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "gc@example.com", rootFolderId = rootFolderId))
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "gc@example.com", rootFolderId = rootFolderId))

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(10_000L))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(20_000L))

        class CatalogAwareCoverBridge(
            val local: LinkedHashMap<String, ByteArray> = linkedMapOf(),
            var liveKeys: Set<String> = emptySet(),
        ) : ComicCoverSyncBridge {
            override suspend fun listLocalCoverKeysPrioritized(): List<String> =
                synchronized(local) { local.keys.filter { it in liveKeys } }

            override suspend fun readCoverBytesForCloudPack(comicKey: String): ByteArray? =
                synchronized(local) { local[comicKey] }

            override suspend fun existingLocalCoverKeys(): Set<String> =
                synchronized(local) { local.keys.toSet() }

            override suspend fun saveCloudCoversBatch(covers: Map<String, ByteArray>): Int {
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

            override suspend fun knownLiveCatalogCoverKeys(): Set<String> = liveKeys
        }

        val coversFolder = client.findOrCreateComicCoversFolder(rootFolderId)
        val deadBytes = ByteArray(80) { 9 }
        val live1Bytes = ByteArray(80) { 1 }
        val live2Bytes = ByteArray(80) { 2 }
        val live3Bytes = ByteArray(80) { 3 }

        // Pack 1: 100% dead (dead1, dead2)
        val deadPackBytes = encodeComicCoverPack(listOf("fp_dead1" to deadBytes, "fp_dead2" to deadBytes))
        val deadPackFile = client.uploadFile(
            name = "pack-dead0001.nccp",
            parentId = coversFolder.id,
            appProperties = mapOf(
                com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK,
                com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_PACK_ID to "dead0001",
            ),
            bytes = deadPackBytes,
            mimeType = com.melanoxy.noteelus.core.drive.SEALED_MIME_TYPE,
        )
        // Pack 2: 75% dead mixed (dead3, dead4, dead5, live1)
        val mixedPackBytes = encodeComicCoverPack(
            listOf(
                "fp_dead3" to deadBytes,
                "fp_dead4" to deadBytes,
                "fp_dead5" to deadBytes,
                "fp_live1" to live1Bytes,
            ),
        )
        val mixedPackFile = client.uploadFile(
            name = "pack-mixed001.nccp",
            parentId = coversFolder.id,
            appProperties = mapOf(
                com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK,
                com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_PACK_ID to "mixed001",
            ),
            bytes = mixedPackBytes,
            mimeType = com.melanoxy.noteelus.core.drive.SEALED_MIME_TYPE,
        )
        // Pack 3: 100% live clean (live2, live3)
        val cleanPackBytes = encodeComicCoverPack(listOf("fp_live2" to live2Bytes, "fp_live3" to live3Bytes))
        val cleanPackFile = client.uploadFile(
            name = "pack-clean001.nccp",
            parentId = coversFolder.id,
            appProperties = mapOf(
                com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_PACK,
                com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_PACK_ID to "clean001",
            ),
            bytes = cleanPackBytes,
            mimeType = com.melanoxy.noteelus.core.drive.SEALED_MIME_TYPE,
        )

        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val manifest1Payload = json.encodeToString(
            ComicCoverManifestPayload.serializer(),
            ComicCoverManifestPayload(
                packs = listOf(
                    ComicCoverPackRefDto("dead0001", deadPackFile.id, deadPackBytes.size.toLong(), listOf("fp_dead1", "fp_dead2")),
                    ComicCoverPackRefDto("mixed001", mixedPackFile.id, mixedPackBytes.size.toLong(), listOf("fp_dead3", "fp_dead4", "fp_dead5", "fp_live1")),
                ),
            ),
        )
        val manifest2Payload = json.encodeToString(
            ComicCoverManifestPayload.serializer(),
            ComicCoverManifestPayload(
                packs = listOf(
                    ComicCoverPackRefDto("clean001", cleanPackFile.id, cleanPackBytes.size.toLong(), listOf("fp_live2", "fp_live3")),
                ),
            ),
        )
        val manifest1 = client.createFile(
            name = com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_MANIFEST_NAME,
            parentId = coversFolder.id,
            appProperties = mapOf(
                com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_MANIFEST,
            ),
            content = com.melanoxy.noteelus.core.platform.encodeDeflateWire(manifest1Payload),
            mimeType = "application/json",
        )
        val manifest2 = client.createFile(
            name = com.melanoxy.noteelus.core.drive.DRIVE_COMIC_COVER_MANIFEST_NAME,
            parentId = coversFolder.id,
            appProperties = mapOf(
                com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_MANIFEST,
            ),
            content = com.melanoxy.noteelus.core.platform.encodeDeflateWire(manifest2Payload),
            mimeType = "application/json",
        )

        val liveSet = setOf("fp_live1", "fp_live2", "fp_live3")
        // 1. Device B (no local covers yet) downloads ONLY live keys, never dead keys.
        val bridgeB = CatalogAwareCoverBridge(liveKeys = liveSet)
        val syncB = ComicDriveSyncService(auth, client, dbB, repoB, coverBridge = bridgeB, maxPackBytes = 10_000, enableCoverSync = true)
        assertTrue(syncB.syncCoversNow())
        assertEquals(liveSet, bridgeB.local.keys)

        // 2. Device A (has all live covers) merges duplicate manifests, drops dead pack,
        //    compacts 75%-dead mixed pack into a fresh clean pack, and trashes old dead/mixed/dup files.
        val bridgeA = CatalogAwareCoverBridge(
            local = linkedMapOf("fp_live1" to live1Bytes, "fp_live2" to live2Bytes, "fp_live3" to live3Bytes),
            liveKeys = liveSet,
        )
        val syncA = ComicDriveSyncService(auth, client, dbA, repoA, coverBridge = bridgeA, maxPackBytes = 10_000, enableCoverSync = true)
        syncA.syncCoversNow()

        val activeManifests = fakeDrive.files.values.filter {
            it.appProperties[com.melanoxy.noteelus.core.drive.DRIVE_KIND] == com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMIC_COVER_MANIFEST &&
                !fakeDrive.isTrashed(it)
        }
        assertEquals(1, activeManifests.size)
        assertTrue(fakeDrive.isTrashed(fakeDrive.files[manifest2.id]!!) || fakeDrive.isTrashed(fakeDrive.files[manifest1.id]!!))
        assertTrue(fakeDrive.isTrashed(fakeDrive.files[deadPackFile.id]!!), "100% dead pack must be trashed")
        assertTrue(fakeDrive.isTrashed(fakeDrive.files[mixedPackFile.id]!!), "75% dead mixed pack must be compacted and trashed")
        assertTrue(!fakeDrive.isTrashed(fakeDrive.files[cleanPackFile.id]!!), "100% live clean pack must stay untouched")

        val decodedManifestJson = com.melanoxy.noteelus.core.platform.decodeDeflateWire(activeManifests.single().content)!!
        val finalManifest = json.decodeFromString<ComicCoverManifestPayload>(decodedManifestJson)
        val allManifestKeys = finalManifest.packs.flatMapTo(HashSet()) { it.keys }
        assertEquals(liveSet, allManifestKeys)
        assertEquals(2, finalManifest.packs.size) // clean001 + new compacted pack containing fp_live1

        // 3. A fresh device C still receives all 3 live covers and zero dead covers.
        val dbC = inMemoryNoteeDatabase().also { dbs += it }
        dbC.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "gc@example.com", rootFolderId = rootFolderId))
        val scopeC = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val repoC = ComicStateRepository(dbC.comicReadingStateDao(), scopeC, clock = SteppingClock(30_000L))
        val bridgeC = CatalogAwareCoverBridge(liveKeys = liveSet)
        val syncC = ComicDriveSyncService(auth, client, dbC, repoC, coverBridge = bridgeC, maxPackBytes = 10_000, enableCoverSync = true)
        assertTrue(syncC.syncCoversNow())
        assertEquals(liveSet, bridgeC.local.keys)
        assertTrue(live1Bytes.contentEquals(bridgeC.local["fp_live1"]))
    }

    @Test
    fun incrementalProgressSyncSkipsCatalogCoversAndCloudFiles() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("prog@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val db = inMemoryNoteeDatabase().also { dbs += it }
        db.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "prog@example.com", rootFolderId = rootFolderId))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }

        var fullCallbacks = 0
        var progressCallbacks = 0
        var catalogCalls = 0
        var coverCalls = 0
        var cloudCalls = 0

        lateinit var sync: ComicDriveSyncService
        val repo = ComicStateRepository(
            dao = db.comicReadingStateDao(),
            scope = scope,
            clock = SteppingClock(1_000L),
            onPlainStateChanged = { fullCallbacks++ },
            onPlainProgressChanged = {
                progressCallbacks++
                sync.scheduleStateOnlySync(delayMillis = 500L)
            },
        )
        val catalogBridge = object : ComicCatalogSyncBridge {
            override suspend fun exportLocalCatalogSources(): List<CloudComicSourceCatalogDto> {
                catalogCalls++
                return emptyList()
            }
            override suspend fun currentSyncedCatalogHash(): String? = null
            override suspend fun applyMergedCloudCatalog(
                mergedSources: List<CloudComicSourceCatalogDto>,
                mergedHash: String,
            ): Boolean = false
        }
        val coverBridge = object : ComicCoverSyncBridge {
            override suspend fun existingLocalCoverKeys(): Set<String> {
                coverCalls++
                return emptySet()
            }
            override suspend fun listLocalCoverKeysPrioritized(): List<String> = emptyList()
            override suspend fun readCoverBytesForCloudPack(comicKey: String): ByteArray? = null
            override suspend fun saveCloudCoversBatch(covers: Map<String, ByteArray>): Int = 0
        }
        val cloudBridge = object : ComicCloudBackingBridge {
            override suspend fun exportLocalCloudRequests(): List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto> =
                emptyList()
            override suspend fun applyMergedCloudRequests(
                merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto>,
            ): Boolean = false
            override suspend fun clearCompletedCloudRequests(completedAtByKey: Map<String, Long>): Boolean = false
            override suspend fun ignoredOngoingComicKeys(): Set<String> {
                cloudCalls++
                return emptySet()
            }
            override fun isAutoBackOngoingReadingEnabled(): Boolean {
                cloudCalls++
                return false
            }
            override fun currentAvailableCloudFiles(): Map<String, ComicCloudFileRef> = emptyMap()
            override fun updateAvailableCloudFiles(files: Map<String, ComicCloudFileRef>) = Unit
            override fun updateTransferState(comicKey: String, state: ComicCloudTransferState?) = Unit
            override suspend fun openLocalFileForUpload(comicKey: String): LocalComicUploadSource? = null
            override suspend fun deleteLocalTempCopy(comicKey: String, ext: String) = Unit
        }
        sync = ComicDriveSyncService(
            auth = auth,
            drive = client,
            database = db,
            repository = repo,
            catalogBridge = catalogBridge,
            coverBridge = coverBridge,
            cloudBackingBridge = cloudBridge,
            scope = scope,
            progressDebounceMillis = 500L,
            enableCoverSync = true,
            enableCloudBackingSync = true,
        )

        // First open (prev == null) uses full callback
        repo.updateProgress("fp_1", currentPage = 0, pageCount = 20, isRead = false, bookmarks = emptyList())
        assertEquals(1, fullCallbacks)
        assertEquals(0, progressCallbacks)

        // Incremental page turn uses progress-only callback -> schedules state-only sync
        repo.updateProgress("fp_1", currentPage = 1, pageCount = 20, isRead = false, bookmarks = emptyList())
        assertEquals(1, fullCallbacks)
        assertEquals(1, progressCallbacks)

        // Flushing runs syncReadingStateOnly() -> syncs comics-state.json WITHOUT catalog, covers, or cloud files
        sync.flushPendingProgressSync()
        kotlinx.coroutines.delay(250L)
        assertEquals(0, catalogCalls, "Progress-only sync must skip catalogBridge")
        assertEquals(0, coverCalls, "Progress-only sync must skip coverBridge")
        assertEquals(0, cloudCalls, "Progress-only sync must skip cloudBackingBridge")

        val stateFiles = fakeDrive.files.values.filter {
            it.appProperties[com.melanoxy.noteelus.core.drive.DRIVE_KIND] == com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS
        }
        assertEquals(1, stateFiles.size, "comics-state.json must have been uploaded")

        // Transitioning isRead to true uses full callback again
        repo.updateProgress("fp_1", currentPage = 19, pageCount = 20, isRead = true, bookmarks = emptyList())
        assertEquals(2, fullCallbacks)
        assertEquals(1, progressCallbacks)
    }

    @Test
    fun syncsHiddenRulesViaComicsStateJsonWithLwwMerge() = runBlocking {
        val fakeDrive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("reader@example.com"))
        val client = DriveClient(driveHttpClient(fakeDrive.engine()), auth)
        val rootFolderId = client.createFolder(name = "Noteelus", parentId = null, appProperties = emptyMap()).id

        val scopeA = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val dbA = inMemoryNoteeDatabase().also { dbs += it }
        dbA.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "reader@example.com", rootFolderId = rootFolderId))
        val repoA = ComicStateRepository(dbA.comicReadingStateDao(), scopeA, clock = SteppingClock(1_000L))
        var rulesA = listOf(
            com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto(
                key = "folder|bd/prive",
                label = "Prive",
                hidden = true,
                updatedAt = 2_000L,
            ),
        )
        val bridgeA = object : ComicHiddenSyncBridge {
            override suspend fun exportLocalHiddenRules() = rulesA
            override suspend fun applyMergedHiddenRules(merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto>): Boolean {
                if (merged == rulesA) return false
                rulesA = merged
                return true
            }
        }
        val syncA = ComicDriveSyncService(auth = auth, drive = client, database = dbA, repository = repoA, hiddenBridge = bridgeA)

        val scopeB = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val dbB = inMemoryNoteeDatabase().also { dbs += it }
        dbB.driveDao().setAccountRoot(DriveAccountRootEntity(accountKey = "reader@example.com", rootFolderId = rootFolderId))
        val repoB = ComicStateRepository(dbB.comicReadingStateDao(), scopeB, clock = SteppingClock(1_000L))
        var rulesB = listOf(
            com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto(
                key = "series|secret",
                label = "Secret",
                hidden = true,
                updatedAt = 3_000L,
            ),
        )
        val bridgeB = object : ComicHiddenSyncBridge {
            override suspend fun exportLocalHiddenRules() = rulesB
            override suspend fun applyMergedHiddenRules(merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto>): Boolean {
                if (merged == rulesB) return false
                rulesB = merged
                return true
            }
        }
        val syncB = ComicDriveSyncService(auth = auth, drive = client, database = dbB, repository = repoB, hiddenBridge = bridgeB)

        syncA.syncAllAccounts()
        syncB.syncAllAccounts()
        assertEquals(setOf("folder|bd/prive", "series|secret"), rulesB.filter { it.hidden }.map { it.key }.toSet())

        // Device B unhides folder|bd/prive with newer timestamp; Device A receives it on next sync
        rulesB = rulesB.map {
            if (it.key == "folder|bd/prive") it.copy(hidden = false, updatedAt = 5_000L) else it
        }
        syncB.syncAllAccounts()
        syncA.syncAllAccounts()
        assertEquals(setOf("series|secret"), rulesA.filter { it.hidden }.map { it.key }.toSet())
        assertEquals(false, rulesA.first { it.key == "folder|bd/prive" }.hidden)
    }
}
