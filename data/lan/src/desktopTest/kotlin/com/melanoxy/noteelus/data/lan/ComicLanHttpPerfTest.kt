package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ComicLanHttpPerfTest {

    private class PerfProvider : ComicLanServerProvider {
        val coverBytes = ByteArray(28 * 1024) { idx ->
            when (idx) {
                0 -> 0xFF.toByte()
                1 -> 0xD8.toByte()
                2 -> 0xFF.toByte()
                3 -> 0xE0.toByte()
                else -> (idx * 31 and 0xFF).toByte()
            }
        }

        override fun currentCatalog(): ComicLanCatalogPayload = ComicLanCatalogPayload(
            serverName = "Perf Host",
            serverId = "srv_perf",
            etag = "etag_perf",
            updatedAtMillis = 1234L,
            sources = listOf(ComicLanSourceDto(id = "src_1", displayName = "BD", itemCount = 200, updatedAtMillis = 1234L)),
            entries = (0 until 200).map { i ->
                ComicLanEntryDto(
                    key = "fp_${i.toString().padStart(24, '0')}",
                    sourceId = "src_1",
                    relativePath = "Serie/Tome_$i.cbz",
                    fileName = "Tome_$i.cbz",
                    formatName = "CBZ",
                    sizeBytes = 1024L,
                    lastModifiedMillis = 1234L,
                    pageCount = 48,
                )
            },
        )

        override suspend fun readCoverJpeg(comicKey: String, maxWidthPx: Int): ByteArray? =
            if (comicKey.startsWith("fp_")) coverBytes else null

        override suspend fun openComicInfo(comicKey: String): ComicLanOpenResponse? = null
        override suspend fun renderComicPageBytes(comicKey: String, pageIndex: Int, maxWidthPx: Int): Pair<String, ByteArray>? = null
        override suspend fun probeComicPageDimensions(comicKey: String, pageIndex: Int): Pair<Int, Int>? = null
        override fun closeIdleSessions() = Unit
    }

    @Test
    fun benchmarksBurstOf200ConcurrentCoverRequests() = runBlocking {
        val provider = PerfProvider()
        val server = ComicLanServer(hostAddress = { "127.0.0.1" })
        val client = ComicLanHttpClient()
        assertTrue(server.start(preferredPort = 0, accessCode = "482910", provider = provider))
        val port = server.state.value.port
        val endpoint = ComicLanEndpoint(host = "127.0.0.1", port = port, accessCode = "482910")

        try {
            // Warmup 10 sequential requests
            repeat(10) { i ->
                val bytes = client.fetchCoverJpeg(endpoint, "fp_${i.toString().padStart(24, '0')}", 320)
                assertNotNull(bytes)
            }

            // Burst of 200 cover requests (bounded to 16 in-flight within server max connections=24)
            val sem = Semaphore(16)
            val startNs = System.nanoTime()
            val results = coroutineScope {
                (0 until 200).map { i ->
                    async {
                        sem.withPermit {
                            val key = "fp_${i.toString().padStart(24, '0')}"
                            client.fetchCoverJpeg(endpoint, key, 320)
                        }
                    }
                }.awaitAll()
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
            for (r in results) {
                assertNotNull(r)
                assertEquals(provider.coverBytes.size, r.size)
            }
            println("[BENCH] lan_200_covers_ms=$elapsedMs")

            // Verify client.close() closes shared SelectorManager and subsequent requests recover cleanly
            client.close()
            val afterClose = client.fetchCoverJpeg(endpoint, "fp_${0.toString().padStart(24, '0')}", 320)
            assertNotNull(afterClose)
            assertEquals(provider.coverBytes.size, afterClose.size)
        } finally {
            client.close()
            server.stop()
        }
    }
}
