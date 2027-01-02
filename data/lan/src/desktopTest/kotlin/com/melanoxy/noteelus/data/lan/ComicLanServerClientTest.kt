package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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

        val queryEmbedBytes = byteArrayOf(10, 20, 30, 40)
        var lastEmbedQuery: String? = null

        override suspend fun currentSemanticVectors(): ComicLanSemanticPayload = ComicLanSemanticPayload(
            etag = "sem_v1",
            entries = listOf(
                ComicLanSemanticEntryDto(
                    itemKey = "comic|series|Talion|TEXT",
                    ownerKind = "COMIC_SERIES",
                    ownerUuid = "series|Talion",
                    modality = "TEXT",
                    modelId = "gemma",
                    modelVersion = "v1",
                    dims = 4,
                    contentHash = "hash1",
                    vectorB64 = "AQIDBA==",
                    snippet = "Sci-fi",
                    updatedAt = 999L,
                ),
            ),
        )

        override suspend fun embedSemanticQuery(query: String): Pair<String, ByteArray>? {
            lastEmbedQuery = query
            return "v1" to queryEmbedBytes
        }

        val patchBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

        override suspend fun listComicTranslations(comicKey: String): List<String> =
            if (comicKey == "fp_0123456789abcdef01234567") listOf("fr") else emptyList()

        override suspend fun readTranslationManifestJson(comicKey: String, lang: String): ByteArray? =
            if (comicKey == "fp_0123456789abcdef01234567" && lang == "fr") """{"targetLang":"fr"}""".encodeToByteArray() else null

        override suspend fun readTranslationPageJson(comicKey: String, lang: String, pageIndex: Int): ByteArray? =
            if (comicKey == "fp_0123456789abcdef01234567" && lang == "fr" && pageIndex == 0) """{"pageIndex":0}""".encodeToByteArray() else null

        override suspend fun readTranslationPatchPng(comicKey: String, lang: String, patchName: String): ByteArray? =
            if (comicKey == "fp_0123456789abcdef01234567" && lang == "fr" && patchName == "p0000_r01.png") patchBytes else null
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

            // Semantic vectors + ETag 304
            val sem = assertIs<ComicLanSemanticResult.Updated>(client.fetchSemanticVectors(okEndpoint))
            assertEquals("sem_v1", sem.payload.etag)
            assertEquals(1, sem.payload.entries.size)
            assertEquals("series|Talion", sem.payload.entries.single().ownerUuid)
            assertIs<ComicLanSemanticResult.NotModified>(client.fetchSemanticVectors(okEndpoint, ifNoneMatch = "sem_v1"))
            assertIs<ComicLanSemanticResult.WrongCode>(client.fetchSemanticVectors(badEndpoint))

            // Live query embedding with percent-encoded French query
            val embedded = client.embedSemanticQuery(okEndpoint, "héros médiéval & magie")
            assertNotNull(embedded)
            assertEquals("v1", embedded.first)
            assertContentEquals(provider.queryEmbedBytes, embedded.second)
            assertEquals("héros médiéval & magie", provider.lastEmbedQuery)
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

    @Test
    fun udpDiscoveryFindsAdvertisingPeerOnLoopback() = runBlocking {
        val port = 42981
        val listener = ComicLanUdpDiscovery(discoveryPort = port, localIpProvider = { "127.0.0.1" })
        val advertiser = ComicLanUdpDiscovery(
            discoveryPort = port,
            localIpProvider = { "127.0.0.1" },
            extraTargetHosts = listOf("127.0.0.1"),
        )
        try {
            listener.startListening(selfServerId = { "ipad_self" })
            kotlinx.coroutines.delay(150L)
            advertiser.startAdvertising {
                ComicLanBeacon(
                    serverId = "mac_host",
                    serverName = "Mac Studio",
                    host = "192.168.1.50",
                    port = 41980,
                    itemCount = 420,
                    sourceCount = 1,
                    catalogEtag = "etag_420",
                )
            }
            var found: List<DiscoveredComicLanServer> = emptyList()
            repeat(20) {
                found = listener.discoveredServers.value
                if (found.isNotEmpty()) return@repeat
                kotlinx.coroutines.delay(100L)
            }
            assertEquals(1, found.size)
            assertEquals("mac_host", found.single().serverId)
            assertEquals("Mac Studio", found.single().serverName)
            assertEquals("192.168.1.50", found.single().host)
            assertEquals(41980, found.single().port)
            assertEquals(420, found.single().itemCount)
            assertEquals("etag_420", found.single().catalogEtag)
        } finally {
            advertiser.stopAdvertising()
            listener.stopListening()
        }
    }

    @Test
    fun refreshHostAddressUpdatesRunningServerHostState() = runBlocking {
        var ip = "192.168.1.10"
        val server = ComicLanServer(hostAddress = { ip })
        try {
            assertTrue(server.start(preferredPort = 0, accessCode = "123456", provider = FakeProvider()))
            assertEquals("192.168.1.10", server.state.value.host)

            ip = "192.168.1.77"
            server.refreshHostAddress()
            assertEquals("192.168.1.77", server.state.value.host)

            server.stop()
            ip = "10.0.0.5"
            server.refreshHostAddress()
            assertNull(server.state.value.host)
        } finally {
            server.stop()
        }
    }

    @Test
    fun cleanStopDoesNotRecordAcceptFailed() = runBlocking {
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        val server = ComicLanServer(hostAddress = { "127.0.0.1" })
        try {
            repeat(5) {
                assertTrue(server.start(preferredPort = 0, accessCode = "1234", provider = FakeProvider()))
                delay(25)
                server.stop()
                delay(25)
                assertTrue(!server.state.value.isRunning)
            }
            val crashLog = storage.crashLog.joinToString("\n")
            assertTrue(
                !crashLog.contains("accept_failed"),
                "Clean stop must not log accept_failed, got:\n$crashLog",
            )
        } finally {
            server.stop()
            AppDiagnostics.reset()
        }
    }

    @Test
    fun translationRoutesServeValidDataAndRejectTraversal() = runTest {
        val provider = FakeProvider()
        val server = ComicLanServer(hostAddress = { "127.0.0.1" })
        val client = ComicLanHttpClient()
        assertTrue(server.start(preferredPort = 0, accessCode = "654321", provider = provider))
        val endpoint = ComicLanEndpoint(host = "127.0.0.1", port = server.state.value.port, accessCode = "654321")
        val key = "fp_0123456789abcdef01234567"
        try {
            assertEquals(listOf("fr"), client.fetchComicTranslations(endpoint, key))
            assertEquals("""{"targetLang":"fr"}""", client.fetchTranslationManifestJson(endpoint, key, "fr")?.decodeToString())
            assertEquals("""{"pageIndex":0}""", client.fetchTranslationPageJson(endpoint, key, "fr", 0)?.decodeToString())
            assertContentEquals(provider.patchBytes, client.fetchTranslationPatchPng(endpoint, key, "fr", "p0000_r01.png"))

            // Invalid/traversal args rejected cleanly
            assertNull(client.fetchTranslationManifestJson(endpoint, key, "../etc"))
            assertNull(client.fetchTranslationPageJson(endpoint, key, "FR", 0))
            assertNull(client.fetchTranslationPatchPng(endpoint, key, "fr", "../secret.png"))
            assertNull(client.fetchTranslationPatchPng(endpoint, key, "fr", "p0000.jpg"))
        } finally {
            server.stop()
        }
    }
}
