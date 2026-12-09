package com.melanoxy.noteelus.data.drive

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.toByteArray
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PublicDriveDownloaderTest {

    @Test
    fun downloadsPublicTextWithoutAuthorizationHeader() = runTest {
        var sawAuthHeader = false
        val engine = MockEngine { req ->
            if (req.headers[HttpHeaders.Authorization] != null) sawAuthHeader = true
            assertEquals("drive.google.com", req.url.host)
            assertEquals("/uc", req.url.encodedPath)
            respond("Bonjour public", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/plain; charset=utf-8"))
        }
        val downloader = PublicDriveDownloader(HttpClient(engine) { followRedirects = false })
        val res = downloader.downloadText("publicFileId12345")
        assertEquals(PublicDownloadOutcome.Ok("Bonjour public"), res)
        assertFalse(sawAuthHeader)
    }

    @Test
    fun followsGoogleHostRedirectsAndRejectsExternalHosts() = runTest {
        val allowedEngine = MockEngine { req ->
            when (req.url.host) {
                "drive.google.com" -> respond(
                    "",
                    HttpStatusCode.Found,
                    headersOf(HttpHeaders.Location, "https://drive.usercontent.google.com/download?id=abc123456789&export=download"),
                )
                "drive.usercontent.google.com" -> respond(
                    "Contenu redirigé",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "text/plain"),
                )
                else -> respond("forbidden", HttpStatusCode.Forbidden)
            }
        }
        val downloader = PublicDriveDownloader(HttpClient(allowedEngine) { followRedirects = false })
        assertEquals(PublicDownloadOutcome.Ok("Contenu redirigé"), downloader.downloadText("abc123456789"))

        val evilEngine = MockEngine {
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.example.com/steal"))
        }
        val evilDownloader = PublicDriveDownloader(HttpClient(evilEngine) { followRedirects = false })
        assertTrue(evilDownloader.downloadText("abc123456789") is PublicDownloadOutcome.Failed)
    }

    @Test
    fun handlesVirusScanConfirmHtmlViaFakeDrive() = runTest {
        val fakeDrive = FakeDrive()
        val payload = ByteArray(128) { it.toByte() }
        val file = fakeDrive.addRawFile("att.bin", payload)
        fakeDrive.grantAnyoneReader(file.id)
        fakeDrive.simulateVirusScanPageForBytes = true

        val downloader = PublicDriveDownloader(driveHttpClient(fakeDrive.engine()))
        var downloaded = ByteArray(0)
        val outcome = downloader.downloadTo(file.id) { ch -> downloaded = ch.toByteArray() }
        assertTrue(outcome is PublicDownloadOutcome.Ok)
        assertContentEquals(payload, downloaded)
    }

    @Test
    fun returnsNotFoundOrPrivateForPrivateOrMissingFile() = runTest {
        val fakeDrive = FakeDrive()
        val privateFile = fakeDrive.addRawFile("secret.txt", "secret".encodeToByteArray())
        val downloader = PublicDriveDownloader(driveHttpClient(fakeDrive.engine()))

        assertEquals(PublicDownloadOutcome.NotFoundOrPrivate, downloader.downloadText(privateFile.id))
        assertEquals(PublicDownloadOutcome.NotFoundOrPrivate, downloader.downloadText("missingFile123456"))
    }

    @Test
    fun returnsFailedForRateLimitUnexpectedHtmlAndTooManyRedirectsWhile404AndLoginReturnNotFoundOrPrivate() = runTest {
        val e401 = MockEngine { respond("unauth", HttpStatusCode.Unauthorized) }
        assertTrue(PublicDriveDownloader(HttpClient(e401)).downloadText("f1") is PublicDownloadOutcome.Failed)

        val e403 = MockEngine { respond("rate limit", HttpStatusCode.Forbidden) }
        assertTrue(PublicDriveDownloader(HttpClient(e403)).downloadText("f1") is PublicDownloadOutcome.Failed)

        val e404 = MockEngine { respond("missing", HttpStatusCode.NotFound) }
        assertEquals(PublicDownloadOutcome.NotFoundOrPrivate, PublicDriveDownloader(HttpClient(e404)).downloadText("f1"))

        val captiveHtml = MockEngine {
            respond("<html><body>Captive portal</body></html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
        }
        assertTrue(PublicDriveDownloader(HttpClient(captiveHtml)).downloadText("f1") is PublicDownloadOutcome.Failed)

        val loginHtml = MockEngine {
            respond(
                "<html><body><form action=\"https://accounts.google.com/ServiceLogin\"></form></body></html>",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "text/html"),
            )
        }
        assertEquals(PublicDownloadOutcome.NotFoundOrPrivate, PublicDriveDownloader(HttpClient(loginHtml)).downloadText("f1"))

        val loopEngine = MockEngine {
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://drive.google.com/uc?id=f1&loop=1"))
        }
        assertTrue(PublicDriveDownloader(HttpClient(loopEngine) { followRedirects = false }).downloadText("f1") is PublicDownloadOutcome.Failed)
    }
}
