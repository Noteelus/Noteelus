package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.common.mimeTypeOf
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val STREAM_COPY_BUFFER_BYTES = 256 * 1024

/**
 * Loopback-only HTTP/1.1 Range server exposing a single [RandomAccessByteSource] under a random
 * 128-bit per-session token path for JavaFX `Media` progressive streaming.
 */
internal class LocalVideoStreamServer(
    name: String,
    private val source: RandomAccessByteSource,
) : Closeable {

    private val closed = AtomicBoolean(false)
    val isClosed: Boolean get() = closed.get()
    private val safeName = sanitizeStreamFileName(name)
    private val token = randomHexToken()
    private val expectedPath = "/$token/$safeName"
    private val contentType = mimeTypeOf(safeName)
    private val executor = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "noteelus-video-stream").apply { isDaemon = true }
    }
    private val server: HttpServer = HttpServer.create(
        InetSocketAddress(InetAddress.getLoopbackAddress(), 0),
        0,
    ).apply {
        executor = this@LocalVideoStreamServer.executor
        createContext("/", ::handle)
        start()
    }

    val url: String = "http://127.0.0.1:${server.address.port}$expectedPath"

    private fun handle(exchange: HttpExchange) {
        try {
            val reqPath = exchange.requestURI.path.orEmpty()
            val pathOk = java.security.MessageDigest.isEqual(reqPath.toByteArray(Charsets.UTF_8), expectedPath.toByteArray(Charsets.UTF_8))
            if (closed.get() || !pathOk) {
                exchange.sendResponseHeaders(404, -1)
                return
            }
            val method = exchange.requestMethod.uppercase()
            if (method != "GET" && method != "HEAD") {
                exchange.sendResponseHeaders(405, -1)
                return
            }

            val totalSize = source.size
            val headers = exchange.responseHeaders
            headers.set("Content-Type", contentType)
            headers.set("Accept-Ranges", "bytes")
            headers.set("Cache-Control", "no-store")

            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            if (rangeHeader == null) {
                if (method == "HEAD" || totalSize <= 0L) {
                    headers.set("Content-Length", totalSize.toString())
                    exchange.sendResponseHeaders(200, -1)
                } else {
                    exchange.sendResponseHeaders(200, totalSize)
                    streamRange(exchange, 0L, totalSize - 1L)
                }
                return
            }

            val range = parseSingleByteRange(rangeHeader, totalSize)
            if (range == null) {
                headers.set("Content-Range", "bytes */$totalSize")
                exchange.sendResponseHeaders(416, -1)
                return
            }

            val (start, endInclusive) = range
            val length = endInclusive - start + 1L
            headers.set("Content-Range", "bytes $start-$endInclusive/$totalSize")
            if (method == "HEAD") {
                headers.set("Content-Length", length.toString())
                exchange.sendResponseHeaders(206, -1)
            } else {
                exchange.sendResponseHeaders(206, length)
                streamRange(exchange, start, endInclusive)
            }
        } catch (_: IOException) {
            // Client disconnected or stream was cancelled on close
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            if (!closed.get()) {
                AppDiagnostics.recordError(
                    tag = "stream-http",
                    event = "range_handler_error",
                    details = "ext=${AppDiagnostics.safeExtensionOf(safeName)} size=${runCatching { source.size }.getOrNull()}",
                    throwable = e,
                )
            }
        } catch (e: Exception) {
            if (closed.get()) return
            AppDiagnostics.recordError(
                tag = "stream-http",
                event = "range_handler_error",
                details = "ext=${AppDiagnostics.safeExtensionOf(safeName)} size=${runCatching { source.size }.getOrNull()}",
                throwable = e,
            )
            runCatching { exchange.sendResponseHeaders(500, -1) }
        } finally {
            runCatching { exchange.close() }
        }
    }

    private fun streamRange(exchange: HttpExchange, start: Long, endInclusive: Long) {
        val out = exchange.responseBody
        val buffer = ByteArray(STREAM_COPY_BUFFER_BYTES)
        var pos = start
        while (pos <= endInclusive && !closed.get()) {
            val want = minOf(buffer.size.toLong(), endInclusive - pos + 1L).toInt()
            val read = source.readAt(pos, buffer, 0, want)
            if (read <= 0) break
            out.write(buffer, 0, read)
            pos += read
        }
        out.flush()
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // Close the source before stopping the server so any blocked Drive Range fetch aborts at once
        runCatching { source.close() }
        runCatching { server.stop(0) }
        runCatching { executor.shutdownNow() }
    }
}

internal fun parseSingleByteRange(header: String, totalSize: Long): Pair<Long, Long>? {
    if (totalSize <= 0L) return null
    val trimmed = header.trim()
    if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
    val spec = trimmed.substring(6).substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startPart = spec.substring(0, dash).trim()
    val endPart = spec.substring(dash + 1).trim()
    if (startPart.isEmpty()) {
        val suffix = endPart.toLongOrNull() ?: return null
        if (suffix <= 0L) return null
        val start = (totalSize - suffix).coerceAtLeast(0L)
        return start to (totalSize - 1L)
    }
    val start = startPart.toLongOrNull() ?: return null
    if (start < 0L || start >= totalSize) return null
    val end = if (endPart.isEmpty()) {
        totalSize - 1L
    } else {
        val parsed = endPart.toLongOrNull() ?: return null
        if (parsed < start) return null
        parsed.coerceAtMost(totalSize - 1L)
    }
    return start to end
}

private fun sanitizeStreamFileName(name: String): String {
    val leaf = name.substringAfterLast('/').substringAfterLast('\\')
    val clean = buildString(leaf.length) {
        for (ch in leaf) {
            append(if (ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_') ch else '_')
        }
    }
    return clean.takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "video.mp4"
}

private fun randomHexToken(): String {
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
}
