package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicLanServerClientTest {

    private class FakeProvider : ComicLanServerProvider {
        val coverBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
        val pageBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 5, 6, 7, 8, 9, 10)
        var sessionsClosed = 0

        override fun currentCatalog(): ComicLanCatalogPayload = ComicLanCatalogPayload(
            serverName = "Mac de Test",
            serverId = "srv_1",
            etag = "etag_v1",
            updatedAtMillis = 1234L,
            sources = listOf(ComicLanSourceDto(id = "src_1", displayName = "BD", itemCount = 1, updatedAtMillis = 1234L)),
            entries = listOf(
                ComicLanEntryDto(
                    key = "fp_0123456789abcdef01234567",
                    sourceId = "src_1",
                    relativePath = "Blacksad/T01.cbz",
                    fileName = "T01.cbz",
                    formatName = "CBZ",
                    sizeBytes = 1024L,
                    lastModifiedMillis = 1234L,
                    pageCount = 48,
                ),
            ),
        )

        override suspend fun readCoverJpeg(comicKey: String, maxWidthPx: Int): ByteArray? =
            if (comicKey == "fp_0123456789abcdef01234567") coverBytes else null

        override suspend fun openComicInfo(comicKey: String): ComicLanOpenResponse? =
            if (comicKey == "fp_0123456789abcdef01234567") {
                ComicLanOpenResponse(
                    formatName = "CBZ",
                    pageCount = 2,
                    pages = listOf(
                        ComicLanPageDto(index = 0, entryName = "01.jpg", pageType = "FRONT_COVER"),
                        ComicLanPageDto(index = 1, entryName = "02.jpg", pageType = "STORY"),
                    ),
                )
            } else null

        override suspend fun renderComicPageBytes(
            comicKey: String,
            pageIndex: Int,
            maxWidthPx: Int,
        ): Pair<String, ByteArray>? =
            if (comicKey == "fp_0123456789abcdef01234567" && pageIndex in 0..1) "image/jpeg" to pageBytes else null

        override suspend fun probeComicPageDimensions(comicKey: String, pageIndex: Int): Pair<Int, Int>? =
            if (comicKey == "fp_0123456789abcdef01234567" && pageIndex == 0) 1200 to 1800 else null

        override fun closeIdleSessions() {
            sessionsClosed++
        }
    }

    @Test
    fun roundTripPingCatalogCoverOpenPageDimsAndAuth() = runTest {
        val provider = FakeProvider()
        val server = ComicLanServer(hostAddress = { "127.0.0.1" })
        val client = ComicLanHttpClient()
        val started = server.start(preferredPort = 0, accessCode = "482910", provider = provider)
        assertTrue(started)
        val port = server.state.value.port
        val okEndpoint = ComicLanEndpoint(host = "127.0.0.1", port = port, accessCode = "482910")
        val badEndpoint = okEndpoint.copy(accessCode = "000000")

        try {
            // Wrong code rejected with 401
            assertIs<ComicLanPingResult.WrongCode>(client.ping(badEndpoint))
            assertIs<ComicLanCatalogResult.WrongCode>(client.fetchCatalog(badEndpoint))

            // Valid ping
            val ping = assertIs<ComicLanPingResult.Ok>(client.ping(okEndpoint))
            assertEquals("Mac de Test", ping.info.serverName)
            assertEquals(1, ping.info.itemCount)

            // Catalog + ETag 304
            val cat = assertIs<ComicLanCatalogResult.Updated>(client.fetchCatalog(okEndpoint))
            assertEquals("etag_v1", cat.payload.etag)
            assertEquals(1, cat.payload.entries.size)
            assertIs<ComicLanCatalogResult.NotModified>(client.fetchCatalog(okEndpoint, ifNoneMatch = "etag_v1"))

            // Cover JPEG + invalid/missing key
            val cover = client.fetchCoverJpeg(okEndpoint, "fp_0123456789abcdef01234567", 320)
            assertNotNull(cover)
            assertContentEquals(provider.coverBytes, cover)
            assertNull(client.fetchCoverJpeg(okEndpoint, "fp_nonexistent", 320))
            assertNull(client.fetchCoverJpeg(okEndpoint, "../secret", 320))

            // Open + page bytes + dims
            val opened = client.openComic(okEndpoint, "fp_0123456789abcdef01234567")
            assertNotNull(opened)
            assertEquals(2, opened.pageCount)
            val page = client.fetchPageBytes(okEndpoint, "fp_0123456789abcdef01234567", 0, 1400)
            assertNotNull(page)
            assertContentEquals(provider.pageBytes, page)
            assertEquals(1200 to 1800, client.probePageDimensions(okEndpoint, "fp_0123456789abcdef01234567", 0))
        } finally {
            server.stop()
        }

        assertTrue(provider.sessionsClosed >= 1)
        assertIs<ComicLanPingResult.Unreachable>(client.ping(okEndpoint))
    }

    @Test
    fun parsesHostPortFormats() {
        assertEquals("192.168.1.42" to 41980, parseComicLanHostPort("192.168.1.42"))
        assertEquals("192.168.1.42" to 12345, parseComicLanHostPort("http://192.168.1.42:12345/"))
        assertEquals("mac.local" to 41980, parseComicLanHostPort("mac.local:41980"))
        assertEquals("::1" to 41980, parseComicLanHostPort("[::1]:41980"))
        assertNull(parseComicLanHostPort(""))
        assertNull(parseComicLanHostPort("192.168.1.42:99999"))
    }
}
