package com.melanoxy.noteelus.data.drive

import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

// The calls themselves, against the fake Drive: tokens, pauses, pages, the network
class DriveClientTest {

    private val drive = FakeDrive()
    private val auth = FakeDriveAuth()
    private val pauses = mutableListOf<Long>()
    private val client = DriveClient(driveHttpClient(drive.engine()), auth) { pauses += it }

    private val rateLimit = 403 to """{"error":{"code":403,"errors":[{"reason":"userRateLimitExceeded"}]}}"""

    private suspend fun folder() = client.createFolder("Noteelus", null, mapOf(DRIVE_KIND to DRIVE_KIND_ROOT))

    @Test
    fun aFileIsCreatedReadUpdatedMovedTrashedAndDeleted() = runBlocking {
        val root = folder()
        val work = client.createFolder("Work", root.id, mapOf(DRIVE_KIND to DRIVE_KIND_FOLDER, DRIVE_UUID to "f1"))
        val home = client.createFolder("Home", root.id, mapOf(DRIVE_KIND to DRIVE_KIND_FOLDER, DRIVE_UUID to "f2"))
        val file = client.createFile("Plan.md", work.id, mapOf(DRIVE_KIND to DRIVE_KIND_NOTE, DRIVE_UUID to "n1"), "é\r\nà --x")
        assertEquals("é\r\nà --x", client.download(file.id))
        assertEquals(root.id, client.findRoot()?.id)

        val updated = client.update(file.id, content = "new")
        assertTrue(updated.revision != file.revision)
        assertEquals("new", client.download(file.id))
        assertEquals(updated.revision, client.rename(file.id, "Renamed.md").revision) // the content did not change
        assertEquals(listOf(home.id), client.move(file.id, work.id, home.id).parents)
        assertTrue(client.trash(file.id).trashed)
        assertEquals(listOf("Renamed.md"), client.listItems().filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }.map { it.name })

        client.delete(file.id)
        client.delete(file.id) // already gone, no error
        assertEquals(listOf("Work", "Home"), client.listItems().map { it.name })
    }

    @Test
    fun aListingFollowsEveryPage() = runBlocking {
        drive.maxPageSize = 2
        val root = folder()
        repeat(5) { client.createFolder("F$it", root.id, mapOf(DRIVE_KIND to DRIVE_KIND_FOLDER, DRIVE_UUID to "u$it")) }
        assertEquals((0 until 5).map { "F$it" }, client.listItems().map { it.name })
    }

    @Test
    fun aRateLimitIsTriedAgainAfterAGrowingPause() = runBlocking {
        drive.scripted += rateLimit
        drive.scripted += 429 to "{}"
        drive.scripted += 503 to "{}"
        folder()
        assertEquals(3, pauses.size)
        assertTrue(pauses[0] in 1000..1999 && pauses[1] in 2000..2999 && pauses[2] in 4000..4999, pauses.toString())
    }

    @Test
    fun aRateLimitPastEveryPauseIsAnError() = runBlocking {
        repeat(6) { drive.scripted += 429 to "{}" }
        val error = assertFailsWith<DriveException.Http> { folder() }
        assertTrue(error.isRateLimit)
        assertEquals(5, pauses.size)
    }

    @Test
    fun anotherRefusalIsNotTriedAgain() = runBlocking {
        drive.scripted += 403 to """{"error":{"code":403,"errors":[{"reason":"insufficientFilePermissions"}]}}"""
        val error = assertFailsWith<DriveException.Http> { folder() }
        assertEquals(403, error.status)
        assertEquals(false, error.isRateLimit)
        assertTrue(pauses.isEmpty())
    }

    @Test
    fun a401AsksForAFreshTokenOnce() = runBlocking {
        drive.validTokens.clear()
        drive.validTokens += "token-2"
        auth.freshToken = "token-2"
        folder()
        assertEquals(1, auth.refreshes)

        drive.validTokens.clear()
        assertFailsWith<DriveException.Unauthorized> { folder() }
        assertEquals(2, auth.refreshes)
    }

    @Test
    fun noTokenIsUnauthorizedWithNoCall() = runBlocking {
        auth.accountState.value = DriveAccount.SignedOut
        assertFailsWith<DriveException.Unauthorized> { folder() }
        assertTrue(drive.requests.isEmpty())
    }

    @Test
    fun noNetworkIsOffline() = runBlocking {
        drive.offline = true
        assertFailsWith<DriveException.Offline> { client.listItems() }
        Unit
    }

    // The token goes to Google alone: a redirect elsewhere is an answer, not followed
    @Test
    fun aRedirectIsNotFollowed() = runBlocking {
        val hosts = mutableListOf<String>()
        val engine = io.ktor.client.engine.mock.MockEngine { request ->
            hosts += request.url.host
            respond("", io.ktor.http.HttpStatusCode.Found, io.ktor.http.headersOf(io.ktor.http.HttpHeaders.Location, "https://elsewhere.example/steal"))
        }
        val redirected = DriveClient(driveHttpClient(engine), auth) { pauses += it }
        val error = assertFailsWith<DriveException.Http> { redirected.download("file-1") }
        assertEquals(302, error.status)
        assertEquals(listOf("www.googleapis.com"), hosts)
    }

    @Test
    fun storageQuotaReadsUsageAndLimitOrUnlimited() = runBlocking {
        drive.quotaUsageBytes = 4_200_000_000L
        drive.quotaLimitBytes = 15_000_000_000L
        assertEquals(4_200_000_000L to 15_000_000_000L, client.storageQuota())

        drive.quotaLimitBytes = null
        assertEquals(4_200_000_000L to null, client.storageQuota())
    }
}
