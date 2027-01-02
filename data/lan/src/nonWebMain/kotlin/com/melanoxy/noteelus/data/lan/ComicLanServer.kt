package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.ServerSocket
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

private const val COMIC_LAN_MAX_CONNECTIONS = 24
private const val COMIC_LAN_MAX_REQUEST_BYTES = 16 * 1024
private const val COMIC_LAN_RATE_MAX_FAILURES = 20
private const val COMIC_LAN_RATE_LOCKOUT_MS = 30_000L
private val COMIC_LAN_REQUEST_TIMEOUT = 15.seconds
private val COMIC_LAN_WRITE_TIMEOUT = 60.seconds
private val HEADER_END_BYTES = "\r\n\r\n".encodeToByteArray()

/**
 * Lightweight local-network HTTP/1.1 server distributing the device's accessible comic library
 * (catalog, covers, archive metadata, rendered/raw pages, and page dimensions) using Ktor TCP
 * sockets. Shares the same implementation across macOS/Windows/Linux, Android, and iOS.
 */
class ComicLanServer(
    private val hostAddress: () -> String? = ::localNetworkAddress,
) : ComicLanHost {
    override val isSupported: Boolean = true

    private val mutableState = MutableStateFlow(ComicLanServerState())
    override val state: StateFlow<ComicLanServerState> = mutableState.asStateFlow()

    private val lifecycleMutex = Mutex()
    private val rateMutex = Mutex()
    private val failuresByIp = HashMap<String, IpFailureBucket>()

    private data class IpFailureBucket(var count: Int = 0, var lockedUntilMillis: Long = 0L)

    @Volatile
    private var activeCode: String = ""

    private var activeSelector: SelectorManager? = null
    @Volatile
    private var activeServer: ServerSocket? = null
    @Volatile
    private var activeScope: CoroutineScope? = null
    private var activeProvider: ComicLanServerProvider? = null

    override suspend fun start(
        preferredPort: Int,
        accessCode: String,
        provider: ComicLanServerProvider,
    ): Boolean = lifecycleMutex.withLock {
        withContext(IoDispatcher) {
            stopLocked()
            val selector = SelectorManager(IoDispatcher)
            val bound = runCatching {
                aSocket(selector).tcp().bind("0.0.0.0", preferredPort)
            }.getOrElse {
                runCatching { aSocket(selector).tcp().bind("0.0.0.0", 0) }.getOrNull()
            }
            if (bound == null) {
                selector.close()
                mutableState.value = ComicLanServerState(
                    isRunning = false,
                    accessCode = accessCode,
                    error = "bind_failed",
                )
                return@withContext false
            }

            val actualPort = (bound.localAddress as? InetSocketAddress)?.port ?: preferredPort
            val host = hostAddress() ?: "127.0.0.1"
            val scope = CoroutineScope(SupervisorJob() + IoDispatcher)
            val catalog = runCatching { provider.currentCatalog() }.getOrNull()

            activeSelector = selector
            activeServer = bound
            activeScope = scope
            activeProvider = provider
            activeCode = accessCode
            rateMutex.withLock { failuresByIp.clear() }

            mutableState.value = ComicLanServerState(
                isRunning = true,
                host = host,
                port = actualPort,
                accessCode = accessCode,
                itemCount = catalog?.entries?.size ?: 0,
                sourceCount = catalog?.sources?.size ?: 0,
                lastClientAtMillis = 0L,
                error = null,
            )

            scope.launch {
                acceptLoop(bound, provider)
            }
            true
        }
    }

    override fun updateAccessCode(accessCode: String) {
        activeCode = accessCode
        mutableState.update { it.copy(accessCode = accessCode) }
    }

    override fun notifyCatalogUpdated(itemCount: Int, sourceCount: Int) {
        mutableState.update { st ->
            if (!st.isRunning) st else st.copy(itemCount = itemCount, sourceCount = sourceCount)
        }
    }

    override fun refreshHostAddress() {
        if (!mutableState.value.isRunning) return
        val liveHost = hostAddress() ?: "127.0.0.1"
        mutableState.update { st ->
            if (!st.isRunning || st.host == liveHost) st else st.copy(host = liveHost)
        }
    }

    override fun stop() {
        stopLocked()
    }

    private fun stopLocked() {
        val server = activeServer
        val scope = activeScope
        val selector = activeSelector
        val provider = activeProvider
        activeServer = null
        activeScope = null
        activeSelector = null
        activeProvider = null

        mutableState.update {
            ComicLanServerState(
                isRunning = false,
                host = null,
                port = it.port,
                accessCode = it.accessCode,
                itemCount = 0,
                sourceCount = 0,
                lastClientAtMillis = 0L,
                error = null,
            )
        }
        runCatching { scope?.cancel() }
        runCatching { server?.close() }
        runCatching { provider?.closeIdleSessions() }
        runCatching { selector?.close() }
    }

    private suspend fun acceptLoop(
        server: ServerSocket,
        provider: ComicLanServerProvider,
    ) {
        val semaphore = Semaphore(COMIC_LAN_MAX_CONNECTIONS)
        try {
            while (true) {
                semaphore.acquire()
                val socket = try {
                    server.accept()
                } catch (failure: Throwable) {
                    semaphore.release()
                    throw failure
                }
                val scope = activeScope
                if (scope == null) {
                    socket.close()
                    semaphore.release()
                    return
                }
                scope.launch {
                    try {
                        handleConnection(socket, provider)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        // Drop single malformed/disconnected client cleanly
                    } finally {
                        runCatching { socket.close() }
                        semaphore.release()
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            if (mutableState.value.isRunning && activeServer === server) {
                AppDiagnostics.recordError(
                    tag = "comic-lan",
                    event = "accept_failed",
                    details = failure.message.orEmpty(),
                    throwable = failure,
                )
                stopLocked()
            }
        }
    }

    private suspend fun handleConnection(
        socket: Socket,
        provider: ComicLanServerProvider,
    ) {
        val request = withTimeoutOrNull(COMIC_LAN_REQUEST_TIMEOUT) {
            readComicLanRequest(socket.openReadChannel())
        } ?: return
        val output = socket.openWriteChannel()
        val remoteIp = extractRemoteIp(socket)
        try {
            dispatchRequest(request, remoteIp, provider, output)
            withTimeout(COMIC_LAN_WRITE_TIMEOUT) {
                output.flushAndClose()
            }
        } finally {
            runCatching { socket.close() }
        }
    }

    private suspend fun dispatchRequest(
        request: ComicLanRequest,
        remoteIp: String,
        provider: ComicLanServerProvider,
        output: ByteWriteChannel,
    ) {
        if (request.method != "GET" && request.method != "HEAD") {
            output.writeResponse("405 Method Not Allowed", "text/plain", ByteArray(0), isHead = true, extra = listOf("Allow" to "GET, HEAD"))
            return
        }
        val isHead = request.method == "HEAD"

        val now = Clock.System.now().toEpochMilliseconds()
        if (isRateLimited(remoteIp, now)) {
            output.writeResponse("429 Too Many Requests", "text/plain; charset=utf-8", "Rate limited".encodeToByteArray(), isHead)
            return
        }

        val providedCode = request.headers["x-noteelus-code"].orEmpty()
        val expectedCode = activeCode
        if (expectedCode.isEmpty() || !constantTimeEquals(providedCode, expectedCode)) {
            recordFailure(remoteIp, now)
            output.writeResponse("401 Unauthorized", "text/plain; charset=utf-8", "Unauthorized".encodeToByteArray(), isHead)
            return
        }
        clearFailures(remoteIp)
        mutableState.update { st ->
            if (!st.isRunning) st else st.copy(lastClientAtMillis = now)
        }

        val path = request.path
        val parts = path.trim('/').split('/').filter { it.isNotEmpty() }

        when {
            parts == listOf("v1", "ping") -> {
                val catalog = provider.currentCatalog()
                val body = comicLanJson.encodeToString(
                    ComicLanPingResponse.serializer(),
                    ComicLanPingResponse(
                        serverName = catalog.serverName,
                        serverId = catalog.serverId,
                        itemCount = catalog.entries.size,
                        sourceCount = catalog.sources.size,
                    ),
                ).encodeToByteArray()
                output.writeResponse("200 OK", "application/json; charset=utf-8", body, isHead)
            }

            parts == listOf("v1", "catalog") -> {
                val catalog = provider.currentCatalog()
                val clientTag = request.headers["if-none-match"]?.trim('"')
                if (catalog.etag.isNotEmpty() && clientTag == catalog.etag) {
                    output.writeResponse(
                        "304 Not Modified",
                        "application/json; charset=utf-8",
                        ByteArray(0),
                        isHead = true,
                        extra = listOf("ETag" to "\"${catalog.etag}\""),
                    )
                } else {
                    val body = comicLanJson.encodeToString(
                        ComicLanCatalogPayload.serializer(),
                        catalog,
                    ).encodeToByteArray()
                    output.writeResponse(
                        "200 OK",
                        "application/json; charset=utf-8",
                        body,
                        isHead,
                        extra = if (catalog.etag.isNotEmpty()) listOf("ETag" to "\"${catalog.etag}\"") else emptyList(),
                    )
                }
            }

            parts.size == 3 && parts[0] == "v1" && parts[1] == "cover" -> {
                val key = parts[2]
                if (!isValidComicLanKey(key)) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val width = request.query["w"]?.toIntOrNull()?.coerceIn(64, 1200) ?: 320
                val bytes = provider.readCoverJpeg(key, width)
                if (bytes == null || bytes.isEmpty()) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    output.writeResponse("200 OK", "image/jpeg", bytes, isHead)
                }
            }

            parts.size == 4 && parts[0] == "v1" && parts[1] == "comic" && parts[3] == "open" -> {
                val key = parts[2]
                if (!isValidComicLanKey(key)) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val info = provider.openComicInfo(key)
                if (info == null) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    val body = comicLanJson.encodeToString(ComicLanOpenResponse.serializer(), info).encodeToByteArray()
                    output.writeResponse("200 OK", "application/json; charset=utf-8", body, isHead)
                }
            }

            parts.size == 5 && parts[0] == "v1" && parts[1] == "comic" && parts[3] == "page" -> {
                val key = parts[2]
                val index = parts[4].toIntOrNull()
                if (!isValidComicLanKey(key) || index == null || index < 0) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val rawWidth = request.query["w"]?.toIntOrNull() ?: 0
                val width = if (rawWidth <= 0) 0 else rawWidth.coerceIn(64, 2400)
                val rendered = provider.renderComicPageBytes(key, index, width)
                if (rendered == null || rendered.second.isEmpty()) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    output.writeResponse("200 OK", rendered.first, rendered.second, isHead)
                }
            }

            parts.size == 5 && parts[0] == "v1" && parts[1] == "comic" && parts[3] == "dims" -> {
                val key = parts[2]
                val index = parts[4].toIntOrNull()
                if (!isValidComicLanKey(key) || index == null || index < 0) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val dims = provider.probeComicPageDimensions(key, index)
                if (dims == null) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    val body = comicLanJson.encodeToString(
                        ComicLanDimsResponse.serializer(),
                        ComicLanDimsResponse(dims.first, dims.second),
                    ).encodeToByteArray()
                    output.writeResponse("200 OK", "application/json; charset=utf-8", body, isHead)
                }
            }

            parts.size == 4 && parts[0] == "v1" && parts[1] == "comic" && parts[3] == "translations" -> {
                val key = parts[2]
                if (!isValidComicLanKey(key)) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val langs = provider.listComicTranslations(key)
                val body = comicLanJson.encodeToString(
                    kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()),
                    langs,
                ).encodeToByteArray()
                output.writeResponse("200 OK", "application/json; charset=utf-8", body, isHead)
            }

            parts.size == 6 && parts[0] == "v1" && parts[1] == "comic" && parts[3] == "translation" && parts[5] == "manifest" -> {
                val key = parts[2]
                val lang = parts[4]
                if (!isValidComicLanKey(key) || !isValidComicLanLang(lang)) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val bytes = provider.readTranslationManifestJson(key, lang)
                if (bytes == null || bytes.isEmpty()) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    output.writeResponse("200 OK", "application/json; charset=utf-8", bytes, isHead)
                }
            }

            parts.size == 7 && parts[0] == "v1" && parts[1] == "comic" && parts[3] == "translation" && parts[5] == "page" -> {
                val key = parts[2]
                val lang = parts[4]
                val pageIdx = parts[6].toIntOrNull()
                if (!isValidComicLanKey(key) || !isValidComicLanLang(lang) || pageIdx == null || pageIdx < 0) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val bytes = provider.readTranslationPageJson(key, lang, pageIdx)
                if (bytes == null || bytes.isEmpty()) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    output.writeResponse("200 OK", "application/json; charset=utf-8", bytes, isHead)
                }
            }

            parts.size == 7 && parts[0] == "v1" && parts[1] == "comic" && parts[3] == "translation" && parts[5] == "patch" -> {
                val key = parts[2]
                val lang = parts[4]
                val patchName = parts[6]
                if (!isValidComicLanKey(key) || !isValidComicLanLang(lang) || !isValidComicLanPatchName(patchName)) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val bytes = provider.readTranslationPatchPng(key, lang, patchName)
                if (bytes == null || bytes.isEmpty()) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    output.writeResponse("200 OK", "image/png", bytes, isHead)
                }
            }

            parts == listOf("v1", "semantic") -> {
                val payload = provider.currentSemanticVectors()
                val clientTag = request.headers["if-none-match"]?.trim('"')
                if (payload.etag.isNotEmpty() && clientTag == payload.etag) {
                    output.writeResponse(
                        "304 Not Modified",
                        "application/json; charset=utf-8",
                        ByteArray(0),
                        isHead = true,
                        extra = listOf("ETag" to "\"${payload.etag}\""),
                    )
                } else {
                    val body = comicLanJson.encodeToString(
                        ComicLanSemanticPayload.serializer(),
                        payload,
                    ).encodeToByteArray()
                    output.writeResponse(
                        "200 OK",
                        "application/json; charset=utf-8",
                        body,
                        isHead,
                        extra = if (payload.etag.isNotEmpty()) listOf("ETag" to "\"${payload.etag}\"") else emptyList(),
                    )
                }
            }

            parts == listOf("v1", "semantic", "embed") -> {
                val rawQuery = request.query["q"].orEmpty()
                val query = percentDecodeUtf8(rawQuery).trim()
                if (query.length < 2) {
                    output.writeResponse("400 Bad Request", "text/plain", ByteArray(0), isHead = true)
                    return
                }
                val embedded = provider.embedSemanticQuery(query)
                if (embedded == null) {
                    output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
                } else {
                    @OptIn(ExperimentalEncodingApi::class)
                    val body = comicLanJson.encodeToString(
                        ComicLanEmbedResponse.serializer(),
                        ComicLanEmbedResponse(
                            modelVersion = embedded.first,
                            vectorB64 = Base64.encode(embedded.second),
                        ),
                    ).encodeToByteArray()
                    output.writeResponse("200 OK", "application/json; charset=utf-8", body, isHead)
                }
            }

            else -> {
                output.writeResponse("404 Not Found", "text/plain", ByteArray(0), isHead = true)
            }
        }
    }

    private suspend fun isRateLimited(ip: String, now: Long): Boolean = rateMutex.withLock {
        val bucket = failuresByIp[ip] ?: return@withLock false
        if (bucket.lockedUntilMillis > now) return@withLock true
        if (bucket.lockedUntilMillis in 1..now) {
            bucket.count = 0
            bucket.lockedUntilMillis = 0L
        }
        false
    }

    private suspend fun recordFailure(ip: String, now: Long) = rateMutex.withLock {
        if (failuresByIp.size > 512) failuresByIp.clear()
        val bucket = failuresByIp.getOrPut(ip) { IpFailureBucket() }
        bucket.count++
        if (bucket.count >= COMIC_LAN_RATE_MAX_FAILURES) {
            bucket.lockedUntilMillis = now + COMIC_LAN_RATE_LOCKOUT_MS
        }
    }

    private suspend fun clearFailures(ip: String) = rateMutex.withLock {
        failuresByIp.remove(ip)
    }

    private fun extractRemoteIp(socket: Socket): String {
        val raw = runCatching { socket.remoteAddress.toString() }.getOrDefault("unknown")
        return raw.substringBeforeLast(':').trim('/', '[', ']').ifBlank { raw }
    }
}

private data class ComicLanRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
)

private suspend fun readComicLanRequest(input: ByteReadChannel): ComicLanRequest? {
    val buffer = ByteArray(COMIC_LAN_MAX_REQUEST_BYTES)
    var length = 0
    var end = -1
    while (end < 0) {
        if (length == buffer.size) return null
        val read = input.readAvailable(buffer, length, buffer.size - length)
        if (read < 0) return null
        val from = (length - 3).coerceAtLeast(0)
        length += read
        end = findRequestHeaderEnd(buffer, from, length)
    }
    val lines = buffer.decodeToString(0, end).split("\r\n")
    val requestParts = lines.firstOrNull()?.split(' ') ?: return null
    if (requestParts.size < 3 || !requestParts[2].startsWith("HTTP/1.")) return null
    val method = requestParts[0].uppercase()
    val rawTarget = requestParts[1]
    val path = rawTarget.substringBefore('?')
    val queryString = rawTarget.substringAfter('?', "")
    val query = if (queryString.isEmpty()) {
        emptyMap()
    } else {
        buildMap {
            for (pair in queryString.split('&')) {
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    put(pair.substring(0, eq), pair.substring(eq + 1))
                }
            }
        }
    }
    val headers = buildMap {
        for (line in lines.drop(1)) {
            val colon = line.indexOf(':')
            if (colon > 0) {
                put(line.substring(0, colon).trim().lowercase(), line.substring(colon + 1).trim())
            }
        }
    }
    return ComicLanRequest(method = method, path = path, query = query, headers = headers)
}

private fun findRequestHeaderEnd(buf: ByteArray, fromIndex: Int, length: Int): Int {
    val limit = length - 4
    var i = fromIndex
    while (i <= limit) {
        if (buf[i] == HEADER_END_BYTES[0] &&
            buf[i + 1] == HEADER_END_BYTES[1] &&
            buf[i + 2] == HEADER_END_BYTES[2] &&
            buf[i + 3] == HEADER_END_BYTES[3]
        ) {
            return i
        }
        i++
    }
    return -1
}

private suspend fun ByteWriteChannel.writeResponse(
    status: String,
    contentType: String,
    body: ByteArray,
    isHead: Boolean,
    extra: List<Pair<String, String>> = emptyList(),
) {
    val head = buildString(192) {
        append("HTTP/1.1 ").append(status).append("\r\n")
        append("Content-Type: ").append(contentType).append("\r\n")
        append("Content-Length: ").append(body.size).append("\r\n")
        append("Connection: close\r\n")
        append("Cache-Control: no-store\r\n")
        append("X-Content-Type-Options: nosniff\r\n")
        for ((k, v) in extra) {
            append(k).append(": ").append(v).append("\r\n")
        }
        append("\r\n")
    }
    writeFully(head.encodeToByteArray())
    if (!isHead && body.isNotEmpty()) {
        writeFully(body)
    }
    flush()
}

private fun percentDecodeUtf8(raw: String): String {
    if ('%' !in raw && '+' !in raw) return raw
    val out = ArrayList<Byte>(raw.length)
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        when {
            ch == '+' -> {
                out.add(' '.code.toByte())
                i++
            }
            ch == '%' && i + 2 < raw.length -> {
                val hi = raw[i + 1].digitToIntOrNull(16)
                val lo = raw[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    out.add(((hi shl 4) or lo).toByte())
                    i += 3
                } else {
                    for (b in ch.toString().encodeToByteArray()) out.add(b)
                    i++
                }
            }
            else -> {
                for (b in ch.toString().encodeToByteArray()) out.add(b)
                i++
            }
        }
    }
    return out.toByteArray().decodeToString()
}
