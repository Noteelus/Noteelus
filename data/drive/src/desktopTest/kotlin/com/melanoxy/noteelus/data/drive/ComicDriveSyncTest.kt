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

        // Device A reads Elfes T01 to page 21 with two bookmarks, adds a PDF, and reads a local external comic
        repoA.updateProgress("elfes01.cbz", currentPage = 21, pageCount = 56, isRead = false, bookmarks = listOf(4, 21), directionOverride = "LTR")
        repoA.setPdfInComicLibrary("corto.pdf", included = true)
        repoA.updateMetadataOverrides("corto.pdf", titleOverride = "Corto Maltese", seriesOverride = "Corto", issueNumberOverride = "1", readingDirectionOverride = "LTR")
        repoA.updateProgress("ext_0123456789abcdef01234567", currentPage = 9, pageCount = 32, isRead = false, bookmarks = listOf(9))

        val outA = syncA.syncAllAccounts()
        assertEquals(1, outA.syncedAccounts)

        // Device B syncs -> receives managed progress/flags, but NEVER device-local external folder entries
        val outB = syncB.syncAllAccounts()
        assertEquals(1, outB.syncedAccounts)
        assertTrue(outB.localChanged)
        assertEquals(null, dbB.comicReadingStateDao().getByStoredName("ext_0123456789abcdef01234567"))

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
}
