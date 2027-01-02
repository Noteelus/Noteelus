package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.common.IoDispatcher
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val MAX_PING_BYTES = 64 * 1024
private const val MAX_OPEN_BYTES = 2 * 1024 * 1024
private const val MAX_COVER_BYTES = 2 * 1024 * 1024
private const val MAX_PAGE_BYTES = 16 * 1024 * 1024
private const val MAX_CATALOG_BYTES = 32 * 1024 * 1024
private const val MAX_RESPONSE_HEADER_BYTES = 16 * 1024
private val HTTP_HEADER_END = "\r\n\r\n".encodeToByteArray()

/**
 * Minimal pure-KMP HTTP/1.1 client built directly on Ktor TCP sockets so Desktop, Android, and
 * iOS share the exact same LAN comic streaming stack with zero extra dependencies.
 */
class ComicLanHttpClient : ComicLanClient {
    override val isSupported: Boolean = true

    @OptIn(ExperimentalAtomicApi::class)
    private val sharedSelector = AtomicReference<SelectorManager?>(null)
    @OptIn(ExperimentalAtomicApi::class)
    private val closeGen = AtomicInt(0)
    private val selectorMutex = Mutex()

    @OptIn(ExperimentalAtomicApi::class)
    private suspend fun acquireSelector(): SelectorManager? {
        val current = sharedSelector.load()
        if (current != null && current.coroutineContext.isActive) {
            return current
        }
        return selectorMutex.withLock {
            var acquired: SelectorManager? = null
            var attempts = 0
            while (acquired == null && attempts < 4) {
                attempts++
                val existing = sharedSelector.load()
                if (existing != null && existing.coroutineContext.isActive) {
                    acquired = existing
                } else {
                    val genBefore = closeGen.load()
                    val created = SelectorManager(IoDispatcher)
                    if (closeGen.load() != genBefore) {
                        runCatching { created.close() }
                    } else {
                        val prev = sharedSelector.exchange(created)
                        if (prev != null && prev !== created) {
                            runCatching { prev.close() }
                        }
                        if (closeGen.load() != genBefore) {
                            val stale = sharedSelector.exchange(null)
                            runCatching { stale?.close() }
                            if (stale !== created) runCatching { created.close() }
                        } else {
                            acquired = created
                        }
                    }
                }
            }
            acquired
        }
    }

    @OptIn(ExperimentalAtomicApi::class)
    override fun close() {
        closeGen.incrementAndFetch()
        val prev = sharedSelector.exchange(null)
        runCatching { prev?.close() }
    }

    override suspend fun ping(endpoint: ComicLanEndpoint): ComicLanPingResult {
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/ping",
            timeout = 3.seconds,
            maxBodyBytes = MAX_PING_BYTES,
        ) ?: return ComicLanPingResult.Unreachable
        return when (res.statusCode) {
            200 -> runCatching {
                ComicLanPingResult.Ok(
                    comicLanJson.decodeFromString(ComicLanPingResponse.serializer(), res.body.decodeToString()),
                )
            }.getOrDefault(ComicLanPingResult.Unreachable)
            401 -> ComicLanPingResult.WrongCode
            429 -> ComicLanPingResult.RateLimited
            else -> ComicLanPingResult.Unreachable
        }
    }

    override suspend fun fetchCatalog(
        endpoint: ComicLanEndpoint,
        ifNoneMatch: String?,
    ): ComicLanCatalogResult {
        val extra = if (!ifNoneMatch.isNullOrBlank()) {
            listOf("If-None-Match" to "\"${ifNoneMatch.trim('"')}\"")
        } else emptyList()
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/catalog",
            timeout = 25.seconds,
            maxBodyBytes = MAX_CATALOG_BYTES,
            extraHeaders = extra,
        ) ?: return ComicLanCatalogResult.Unreachable
        return when (res.statusCode) {
            304 -> ComicLanCatalogResult.NotModified
            401 -> ComicLanCatalogResult.WrongCode
            200 -> runCatching {
                ComicLanCatalogResult.Updated(
                    comicLanJson.decodeFromString(ComicLanCatalogPayload.serializer(), res.body.decodeToString()),
                )
            }.getOrDefault(ComicLanCatalogResult.Unreachable)
            else -> ComicLanCatalogResult.Unreachable
        }
    }

    override suspend fun fetchCoverJpeg(
        endpoint: ComicLanEndpoint,
        comicKey: String,
        maxWidthPx: Int,
    ): ByteArray? {
        if (!isValidComicLanKey(comicKey)) return null
        val w = maxWidthPx.coerceIn(64, 1200)
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/cover/$comicKey?w=$w",
            timeout = 15.seconds,
            maxBodyBytes = MAX_COVER_BYTES,
        ) ?: return null
        return if (res.statusCode == 200 && res.body.isNotEmpty()) res.body else null
    }

    override suspend fun openComic(
        endpoint: ComicLanEndpoint,
        comicKey: String,
    ): ComicLanOpenResponse? {
        if (!isValidComicLanKey(comicKey)) return null
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/comic/$comicKey/open",
            timeout = 20.seconds,
            maxBodyBytes = MAX_OPEN_BYTES,
        ) ?: return null
        if (res.statusCode != 200) return null
        return runCatching {
            comicLanJson.decodeFromString(ComicLanOpenResponse.serializer(), res.body.decodeToString())
        }.getOrNull()
    }

    override suspend fun fetchPageBytes(
        endpoint: ComicLanEndpoint,
        comicKey: String,
        pageIndex: Int,
        maxWidthPx: Int,
    ): ByteArray? {
        if (!isValidComicLanKey(comicKey) || pageIndex < 0) return null
        val w = if (maxWidthPx <= 0) 0 else maxWidthPx.coerceIn(64, 2400)
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/comic/$comicKey/page/$pageIndex?w=$w",
            timeout = 20.seconds,
            maxBodyBytes = MAX_PAGE_BYTES,
        ) ?: return null
        return if (res.statusCode == 200 && res.body.isNotEmpty()) res.body else null
    }

    override suspend fun probePageDimensions(
        endpoint: ComicLanEndpoint,
        comicKey: String,
        pageIndex: Int,
    ): Pair<Int, Int>? {
        if (!isValidComicLanKey(comicKey) || pageIndex < 0) return null
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/comic/$comicKey/dims/$pageIndex",
            timeout = 15.seconds,
            maxBodyBytes = MAX_PING_BYTES,
        ) ?: return null
        if (res.statusCode != 200) return null
        return runCatching {
            val dto = comicLanJson.decodeFromString(ComicLanDimsResponse.serializer(), res.body.decodeToString())
            if (dto.width > 0 && dto.height > 0) dto.width to dto.height else null
        }.getOrNull()
    }

    override suspend fun fetchComicTranslations(endpoint: ComicLanEndpoint, comicKey: String): List<String> {
        if (!isValidComicLanKey(comicKey)) return emptyList()
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/comic/$comicKey/translations",
            timeout = 10.seconds,
            maxBodyBytes = MAX_PING_BYTES,
        ) ?: return emptyList()
        if (res.statusCode != 200) return emptyList()
        return runCatching {
            comicLanJson.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()),
                res.body.decodeToString(),
            ).filter(::isValidComicLanLang)
        }.getOrDefault(emptyList())
    }

    override suspend fun fetchTranslationManifestJson(
        endpoint: ComicLanEndpoint,
        comicKey: String,
        lang: String,
    ): ByteArray? {
        if (!isValidComicLanKey(comicKey) || !isValidComicLanLang(lang)) return null
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/comic/$comicKey/translation/$lang/manifest",
            timeout = 10.seconds,
            maxBodyBytes = MAX_CATALOG_BYTES,
        ) ?: return null
        return if (res.statusCode == 200 && res.body.isNotEmpty()) res.body else null
    }

    override suspend fun fetchTranslationPageJson(
        endpoint: ComicLanEndpoint,
        comicKey: String,
        lang: String,
        pageIndex: Int,
    ): ByteArray? {
        if (!isValidComicLanKey(comicKey) || !isValidComicLanLang(lang) || pageIndex < 0) return null
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/comic/$comicKey/translation/$lang/page/$pageIndex",
            timeout = 10.seconds,
            maxBodyBytes = MAX_CATALOG_BYTES,
        ) ?: return null
        return if (res.statusCode == 200 && res.body.isNotEmpty()) res.body else null
    }

    override suspend fun fetchTranslationPatchPng(
        endpoint: ComicLanEndpoint,
        comicKey: String,
        lang: String,
        patchName: String,
    ): ByteArray? {
        if (!isValidComicLanKey(comicKey) || !isValidComicLanLang(lang) || !isValidComicLanPatchName(patchName)) return null
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/comic/$comicKey/translation/$lang/patch/$patchName",
            timeout = 15.seconds,
            maxBodyBytes = MAX_PAGE_BYTES,
        ) ?: return null
        return if (res.statusCode == 200 && res.body.isNotEmpty()) res.body else null
    }

    override suspend fun fetchSemanticVectors(
        endpoint: ComicLanEndpoint,
        ifNoneMatch: String?,
    ): ComicLanSemanticResult {
        val extra = if (!ifNoneMatch.isNullOrBlank()) {
            listOf("If-None-Match" to "\"${ifNoneMatch.trim('"')}\"")
        } else emptyList()
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/semantic",
            timeout = 25.seconds,
            maxBodyBytes = MAX_CATALOG_BYTES,
            extraHeaders = extra,
        ) ?: return ComicLanSemanticResult.Unreachable
        return when (res.statusCode) {
            304 -> ComicLanSemanticResult.NotModified
            401 -> ComicLanSemanticResult.WrongCode
            200 -> runCatching {
                ComicLanSemanticResult.Updated(
                    comicLanJson.decodeFromString(ComicLanSemanticPayload.serializer(), res.body.decodeToString()),
                )
            }.getOrDefault(ComicLanSemanticResult.Unreachable)
            else -> ComicLanSemanticResult.Unreachable
        }
    }

    override suspend fun embedSemanticQuery(
        endpoint: ComicLanEndpoint,
        query: String,
    ): Pair<String, ByteArray>? {
        val trimmed = query.trim()
        if (trimmed.length < 2) return null
        val encoded = percentEncodeUtf8(trimmed)
        val res = httpGet(
            endpoint = endpoint,
            path = "/v1/semantic/embed?q=$encoded",
            timeout = 5.seconds,
            maxBodyBytes = MAX_PING_BYTES,
        ) ?: return null
        if (res.statusCode != 200) return null
        return runCatching {
            @OptIn(ExperimentalEncodingApi::class)
            val dto = comicLanJson.decodeFromString(ComicLanEmbedResponse.serializer(), res.body.decodeToString())
            dto.modelVersion to Base64.decode(dto.vectorB64)
        }.getOrNull()
    }

    private data class RawHttpResponse(
        val statusCode: Int,
        val headers: Map<String, String>,
        val body: ByteArray,
    )

    private suspend fun httpGet(
        endpoint: ComicLanEndpoint,
        path: String,
        timeout: Duration,
        maxBodyBytes: Int,
        extraHeaders: List<Pair<String, String>> = emptyList(),
    ): RawHttpResponse? = withContext(IoDispatcher) {
        val selector = acquireSelector() ?: return@withContext null
        val requestJob = Job(coroutineContext[Job])
        val closeHandle = selector.coroutineContext[Job]?.invokeOnCompletion {
            requestJob.cancel(CancellationException("ComicLanHttpClient closed"))
        }
        try {
            withContext(requestJob) {
                withTimeout(timeout) {
                    val socket = aSocket(selector).tcp().connect(endpoint.host, endpoint.port)
                    try {
                        val out = socket.openWriteChannel(autoFlush = false)
                        val hostHeader = if (':' in endpoint.host) "[${endpoint.host}]:${endpoint.port}" else "${endpoint.host}:${endpoint.port}"
                        val req = buildString(256) {
                            append("GET ").append(path).append(" HTTP/1.1\r\n")
                            append("Host: ").append(hostHeader).append("\r\n")
                            append(COMIC_LAN_HEADER_CODE).append(": ").append(endpoint.accessCode).append("\r\n")
                            for ((k, v) in extraHeaders) {
                                append(k).append(": ").append(v).append("\r\n")
                            }
                            append("Connection: close\r\n\r\n")
                        }
                        out.writeFully(req.encodeToByteArray())
                        out.flush()

                        val input = socket.openReadChannel()
                        val headBuf = ByteArray(MAX_RESPONSE_HEADER_BYTES)
                        var headLen = 0
                        var headerEnd = -1
                        while (headerEnd < 0) {
                            if (headLen >= headBuf.size) return@withTimeout null
                            val n = input.readAvailable(headBuf, headLen, headBuf.size - headLen)
                            if (n < 0) return@withTimeout null
                            val from = (headLen - 3).coerceAtLeast(0)
                            headLen += n
                            headerEnd = findHttpHeaderEnd(headBuf, from, headLen)
                        }

                        val headerLines = headBuf.decodeToString(0, headerEnd).split("\r\n")
                        val statusLine = headerLines.firstOrNull() ?: return@withTimeout null
                        val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: return@withTimeout null
                        val headers = buildMap {
                            for (line in headerLines.drop(1)) {
                                val colon = line.indexOf(':')
                                if (colon > 0) {
                                    put(line.substring(0, colon).trim().lowercase(), line.substring(colon + 1).trim())
                                }
                            }
                        }

                        val bodyStart = headerEnd + HTTP_HEADER_END.size
                        val alreadyReadBody = (headLen - bodyStart).coerceAtLeast(0)
                        val contentLength = headers["content-length"]?.toIntOrNull()
                        if (contentLength != null && (contentLength < 0 || contentLength > maxBodyBytes)) {
                            return@withTimeout null
                        }
                        if (statusCode == 304 || statusCode == 204 || contentLength == 0) {
                            return@withTimeout RawHttpResponse(statusCode, headers, ByteArray(0))
                        }

                        val bodyBytes = if (contentLength != null) {
                            val target = ByteArray(contentLength)
                            val copyLen = minOf(alreadyReadBody, contentLength)
                            if (copyLen > 0) {
                                headBuf.copyInto(target, 0, bodyStart, bodyStart + copyLen)
                            }
                            var pos = copyLen
                            while (pos < contentLength) {
                                val n = input.readAvailable(target, pos, contentLength - pos)
                                if (n < 0) return@withTimeout null
                                pos += n
                            }
                            target
                        } else {
                            val chunks = ArrayList<ByteArray>()
                            var total = 0
                            if (alreadyReadBody > 0) {
                                val first = headBuf.copyOfRange(bodyStart, headLen)
                                chunks += first
                                total += first.size
                            }
                            val tmp = ByteArray(32 * 1024)
                            while (true) {
                                val n = input.readAvailable(tmp, 0, tmp.size)
                                if (n < 0) break
                                if (total + n > maxBodyBytes) return@withTimeout null
                                chunks += tmp.copyOf(n)
                                total += n
                            }
                            val merged = ByteArray(total)
                            var offset = 0
                            for (c in chunks) {
                                c.copyInto(merged, offset)
                                offset += c.size
                            }
                            merged
                        }
                        RawHttpResponse(statusCode, headers, bodyBytes)
                    } finally {
                        runCatching { socket.close() }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            coroutineContext.ensureActive()
            null
        } catch (_: Throwable) {
            null
        } finally {
            closeHandle?.dispose()
            requestJob.cancel()
        }
    }
}

private fun findHttpHeaderEnd(buf: ByteArray, fromIndex: Int, length: Int): Int {
    val limit = length - 4
    var i = fromIndex
    while (i <= limit) {
        if (buf[i] == HTTP_HEADER_END[0] &&
            buf[i + 1] == HTTP_HEADER_END[1] &&
            buf[i + 2] == HTTP_HEADER_END[2] &&
            buf[i + 3] == HTTP_HEADER_END[3]
        ) {
            return i
        }
        i++
    }
    return -1
}

private fun percentEncodeUtf8(raw: String): String {
    val hex = "0123456789ABCDEF"
    val bytes = raw.encodeToByteArray()
    return buildString(bytes.size * 2) {
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            val isUnreserved = (v in 'A'.code..'Z'.code) ||
                (v in 'a'.code..'z'.code) ||
                (v in '0'.code..'9'.code) ||
                v == '-'.code || v == '_'.code || v == '.'.code || v == '~'.code
            if (isUnreserved) {
                append(v.toChar())
            } else {
                append('%')
                append(hex[v ushr 4])
                append(hex[v and 0x0F])
            }
        }
    }
}
