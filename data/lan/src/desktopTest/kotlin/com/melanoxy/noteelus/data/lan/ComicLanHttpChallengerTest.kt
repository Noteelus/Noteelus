package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicLanHttpChallengerTest {

    private class SimpleProvider : ComicLanServerProvider {
        val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 7, 8, 9)
        override fun currentCatalog(): ComicLanCatalogPayload = ComicLanCatalogPayload(
            serverName = "Test",
            serverId = "srv",
            etag = "e1",
            updatedAtMillis = 1L,
        )
        override suspend fun readCoverJpeg(comicKey: String, maxWidthPx: Int): ByteArray? = cover
        override suspend fun openComicInfo(comicKey: String): ComicLanOpenResponse? = null
        override suspend fun renderComicPageBytes(comicKey: String, pageIndex: Int, maxWidthPx: Int): Pair<String, ByteArray>? = null
        override suspend fun probeComicPageDimensions(comicKey: String, pageIndex: Int): Pair<Int, Int>? = null
        override fun closeIdleSessions() = Unit
    }

    private fun runRawServer(handler: (Socket) -> Unit): Pair<Int, Thread> {
        val serverSocket = ServerSocket(0)
        val thread = Thread {
            try {
                while (!serverSocket.isClosed) {
                    val client = try {
                        serverSocket.accept()
                    } catch (_: Throwable) {
                        break
                    }
                    Thread {
                        try {
                            client.use(handler)
                        } catch (_: Throwable) {
                        }
                    }.start()
                }
            } finally {
                runCatching { serverSocket.close() }
            }
        }
        thread.isDaemon = true
        thread.start()
        return serverSocket.localPort to thread
    }

    @Test
    fun malformedHttpResponsesReturnNullOrUnreachableSafelyAndSplitHeadersParseCleanly() = runBlocking {
        val client = ComicLanHttpClient()
        try {
            val cases: List<(Socket) -> Unit> = listOf(
                // 0: Immediate EOF
                { sock -> sock.getInputStream(); /* close immediately */ },
                // 1: Garbage status line
                { sock -> sock.getOutputStream().write("NOT_HTTP\r\n\r\n".toByteArray()) },
                // 2: Missing status code
                { sock -> sock.getOutputStream().write("HTTP/1.1\r\n\r\n".toByteArray()) },
                // 3: Non-numeric status code
                { sock -> sock.getOutputStream().write("HTTP/1.1 XYZ OK\r\n\r\n".toByteArray()) },
                // 4: Oversized headers (> 16 KB without \r\n\r\n)
                { sock ->
                    val out = sock.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nX-Pad: ".toByteArray())
                    out.write(ByteArray(20_000) { 'A'.code.toByte() })
                },
                // 5: Negative Content-Length
                { sock -> sock.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: -5\r\n\r\nhello".toByteArray()) },
                // 6: Content-Length exceeding MAX_COVER_BYTES (2 MB)
                { sock -> sock.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 99999999\r\n\r\n".toByteArray()) },
                // 7: Truncated body (declares 100 bytes, sends 5 then EOF)
                { sock -> sock.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\n12345".toByteArray()) },
            )

            for ((idx, responder) in cases.withIndex()) {
                val ss = ServerSocket(0)
                val t = Thread {
                    runCatching { ss.accept().use(responder) }
                    runCatching { ss.close() }
                }.apply { isDaemon = true; start() }
                val ep = ComicLanEndpoint("127.0.0.1", ss.localPort, "123456")
                val cover = client.fetchCoverJpeg(ep, "fp_0123456789abcdef", 320)
                assertNull(cover, "Malformed case #$idx should return null")
                t.join(2000)
            }

            // Valid response with headers split right across \r\n\r\n boundary
            val expectedBody = byteArrayOf(10, 20, 30, 40, 50)
            val ssSplit = ServerSocket(0)
            val tSplit = Thread {
                runCatching {
                    ssSplit.accept().use { sock ->
                        val inp = sock.getInputStream()
                        val reqBuf = ByteArray(1024)
                        var reqLen = 0
                        while (reqLen < reqBuf.size) {
                            val r = inp.read(reqBuf, reqLen, reqBuf.size - reqLen)
                            if (r <= 0) break
                            reqLen += r
                            if (String(reqBuf, 0, reqLen).contains("\r\n\r\n")) break
                        }
                        val out = sock.getOutputStream()
                        out.write("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r".toByteArray())
                        out.flush()
                        Thread.sleep(20)
                        out.write("\n".toByteArray())
                        out.write(expectedBody)
                        out.flush()
                    }
                }
                runCatching { ssSplit.close() }
            }.apply { isDaemon = true; start() }
            val got = client.fetchCoverJpeg(
                ComicLanEndpoint("127.0.0.1", ssSplit.localPort, "123456"),
                "fp_0123456789abcdef",
                320,
            )
            assertContentEquals(expectedBody, got)
            tSplit.join(2000)
        } finally {
            client.close()
        }
    }

    @Test
    fun concurrentCloseDuringHttpGetDoesNotHangCrashOrBreakRecovery() = runBlocking {
        val server = ComicLanServer(hostAddress = { "127.0.0.1" })
        val provider = SimpleProvider()
        assertTrue(server.start(preferredPort = 0, accessCode = "123456", provider = provider))
        val endpoint = ComicLanEndpoint("127.0.0.1", server.state.value.port, "123456")
        val client = ComicLanHttpClient()
        try {
            val stopClosing = AtomicBoolean(false)
            withTimeout(15_000) {
                coroutineScope {
                    val closer = launch(Dispatchers.Default) {
                        while (isActive && !stopClosing.get()) {
                            client.close()
                            yield()
                        }
                    }
                    try {
                        val workers = (0 until 8).map {
                            async(Dispatchers.Default) {
                                repeat(25) {
                                    // Must either succeed with exact bytes or return null cleanly (never hang or throw)
                                    val res = withTimeout(5_000) {
                                        client.fetchCoverJpeg(endpoint, "fp_0123456789abcdef", 320)
                                    }
                                    if (res != null) {
                                        assertContentEquals(provider.cover, res)
                                    }
                                }
                            }
                        }
                        workers.awaitAll()
                    } finally {
                        stopClosing.set(true)
                        closer.cancel()
                    }
                }
            }
            // After concurrent close storm stops, client recovers cleanly
            val recovered = client.fetchCoverJpeg(endpoint, "fp_0123456789abcdef", 320)
            assertContentEquals(provider.cover, recovered)
        } finally {
            client.close()
            server.stop()
        }
    }
}
