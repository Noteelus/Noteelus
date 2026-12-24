package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.common.mimeTypeOf
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.parseSingleByteRange
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.ServerSocket
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.awaitClosed
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

private const val PIECE_BYTES = 64 * 1024
private const val MAX_CONNECTIONS = 16

// More than any browser sends, and little enough that nobody fills the memory with it
private const val MAX_REQUEST_BYTES = 16 * 1024
private val REQUEST_TIMEOUT = 15.seconds

// A reader that takes nothing for this long is gone, as a phone that left the Wi-Fi
private val STALLED_TIMEOUT = 60.seconds

// The small web server of a share, the same on the computer, Android and iOS, on Ktor's sockets.
// It listens on this device's address on the local network alone, answers
// GET and HEAD at one address that cannot be guessed, and nothing else. Plain http: a browser
// would refuse a certificate made here, so what is shared can be read by who listens to the network.
// The parameters are what a test changes
class LanWebShareServer(
    private val hostAddress: () -> String? = ::localNetworkAddress,
    private val lifetime: Duration = 10.minutes,
) : LanWebShare {
    override val isSupported: Boolean = true

    override suspend fun open(files: List<LanSharedFile>, texts: LanSharePageTexts): LanWebShareSession =
        withContext(IoDispatcher) {
            val host = hostAddress() ?: return@withContext ClosedLanWebShareSession
            val selector = SelectorManager(IoDispatcher)
            try {
                ServingLanWebShareSession(selector, aSocket(selector).tcp().bind(host, 0), host, files, texts, lifetime)
            } catch (cancelled: CancellationException) {
                selector.close()
                throw cancelled
            } catch (_: Throwable) {
                // No port to listen on is no network, as far as the owner can help
                selector.close()
                ClosedLanWebShareSession
            }
        }
}

private class ServingLanWebShareSession(
    private val selector: SelectorManager,
    private val server: ServerSocket,
    host: String,
    private val files: List<LanSharedFile>,
    private val texts: LanSharePageTexts,
    lifetime: Duration,
) : LanWebShareSession {
    private val pagePath = "/" + randomWord()
    private val scope = CoroutineScope(SupervisorJob() + IoDispatcher)
    private val connections = Semaphore(MAX_CONNECTIONS)
    private val mutableState = MutableStateFlow(LanWebShareState(isOpen = true))

    override val state: StateFlow<LanWebShareState> = mutableState.asStateFlow()
    override val offer = LanWebShareOffer.Serving("http://$host:${(server.localAddress as InetSocketAddress).port}$pagePath")

    init {
        scope.launch { acceptConnections() }
        scope.launch {
            delay(lifetime)
            // The time is up for who has not started: a big file being downloaded is let finish
            mutableState.first { it.runningDownloads == 0 }
            close()
        }
    }

    override fun close() {
        var wasOpen = false
        mutableState.update { state ->
            wasOpen = state.isOpen
            state.copy(isOpen = false, runningDownloads = 0)
        }
        if (!wasOpen) return
        server.close()
        scope.cancel()
        selector.close()
    }

    private suspend fun acceptConnections() {
        try {
            while (true) {
                connections.acquire()
                val socket = try {
                    server.accept()
                } catch (failure: Throwable) {
                    connections.release()
                    throw failure
                }
                scope.launch {
                    try {
                        answer(socket)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        // The browser left, or sent what is not a request: this connection only
                    } finally {
                        socket.close()
                        connections.release()
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            // The network went away, or the system took the port back (an iPhone app left)
            if (state.value.isOpen) AppDiagnostics.recordError(tag = "lan-share", event = "accept_failed", details = "", throwable = failure)
            close()
        }
    }

    // One request a connection: a page and a few files need no more
    private suspend fun answer(socket: Socket) {
        val request = withTimeoutOrNull(REQUEST_TIMEOUT) { readRequest(socket.openReadChannel()) } ?: return
        val output = socket.openWriteChannel()
        val isDownloaded = respond(request, output)
        withTimeout(STALLED_TIMEOUT) { output.flushAndClose() }
        socket.close()
        // Until the last bytes left: what is said to be downloaded is
        withTimeoutOrNull(STALLED_TIMEOUT) { socket.awaitClosed() } ?: return
        if (isDownloaded) mutableState.update { it.copy(finishedDownloads = it.finishedDownloads + 1) }
    }

    // True when a file was given to its last byte
    private suspend fun respond(request: WebRequest, output: ByteWriteChannel): Boolean {
        val isHead = request.method == "HEAD"
        if (!isHead && request.method != "GET") {
            output.writeHead("405 Method Not Allowed", listOf("Allow" to "GET, HEAD", "Content-Length" to "0"))
            return false
        }
        val path = request.path
        if (path.isSameWordAs(pagePath)) {
            val page = lanSharePage(files, texts, ::pathOf).encodeToByteArray()
            output.writeHead("200 OK", listOf("Content-Type" to "text/html; charset=utf-8", "Content-Length" to page.size.toString()))
            if (!isHead) output.writeFully(page)
            return false
        }
        val file = files.withIndex().firstOrNull { (index, _) -> path.isSameWordAs(pathOf(index)) }?.value
        val source = file?.open?.invoke()
        if (file == null || source == null) {
            output.writeHead("404 Not Found", listOf("Content-Length" to "0"))
            return false
        }
        return try {
            respondFile(file, source, request.range, isHead, output)
        } finally {
            runCatching { source.close() }
        }
    }

    private suspend fun respondFile(
        file: LanSharedFile,
        source: RandomAccessByteSource,
        rangeHeader: String?,
        isHead: Boolean,
        output: ByteWriteChannel,
    ): Boolean {
        val size = source.size
        // Always a download, whatever the file is: a web page among the files never runs in the browser
        val headers = mutableListOf(
            "Content-Type" to mimeTypeOf(file.displayName),
            "Content-Disposition" to "attachment; filename*=UTF-8''${file.displayName.percentEncoded()}",
            "Accept-Ranges" to "bytes",
        )
        var first = 0L
        var last = size - 1
        var status = "200 OK"
        if (rangeHeader != null) {
            val range = parseSingleByteRange(rangeHeader, size)
            if (range == null) {
                output.writeHead("416 Range Not Satisfiable", listOf("Content-Range" to "bytes */$size", "Content-Length" to "0"))
                return false
            }
            first = range.first
            last = range.second
            status = "206 Partial Content"
            headers += "Content-Range" to "bytes $first-$last/$size"
        }
        headers += "Content-Length" to (last - first + 1).toString()
        output.writeHead(status, headers)
        if (isHead) return false

        mutableState.update { it.copy(runningDownloads = it.runningDownloads + 1) }
        try {
            val piece = ByteArray(PIECE_BYTES)
            var position = first
            while (position <= last) {
                val wanted = minOf(piece.size.toLong(), last - position + 1).toInt()
                val read = source.readAt(position, piece, 0, wanted)
                // Shorter than announced: the connection ends early, and the browser says the download failed
                check(read > 0) { "the shared file ended early" }
                withTimeout(STALLED_TIMEOUT) {
                    output.writeFully(piece, 0, read)
                    output.flush()
                }
                position += read
            }
        } finally {
            mutableState.update { it.copy(runningDownloads = (it.runningDownloads - 1).coerceAtLeast(0)) }
        }
        return last == size - 1
    }

    private fun pathOf(index: Int): String = "$pagePath/$index/${files[index].displayName.percentEncoded()}"
}

// What the server reads of a request: a GET has nothing after its headers
internal class WebRequest(val method: String, val path: String, val range: String?)

// Null when it is not a request, or is longer than a browser's
internal suspend fun readRequest(input: ByteReadChannel): WebRequest? {
    val bytes = ByteArray(MAX_REQUEST_BYTES)
    var length = 0
    var end = -1
    while (end < 0) {
        if (length == bytes.size) return null
        val read = input.readAvailable(bytes, length, bytes.size - length)
        if (read < 0) return null
        // The four characters that end the headers may have come in two pieces
        val from = (length - 3).coerceAtLeast(0)
        length += read
        end = (from..length - 4).firstOrNull { at -> END_OF_HEADERS.indices.all { bytes[at + it] == END_OF_HEADERS[it] } } ?: -1
    }
    val lines = bytes.decodeToString(0, end).split("\r\n")
    val (method, target, version) = lines.first().split(' ').takeIf { it.size == 3 } ?: return null
    if (!version.startsWith("HTTP/1.")) return null
    val range = lines.drop(1).firstOrNull { it.substringBefore(':').equals("Range", ignoreCase = true) }
    return WebRequest(method, target.substringBefore('?'), range?.substringAfter(':')?.trim())
}

private val END_OF_HEADERS = "\r\n\r\n".encodeToByteArray()

private suspend fun ByteWriteChannel.writeHead(status: String, headers: List<Pair<String, String>>) {
    val head = buildString {
        append("HTTP/1.1 ").append(status).append("\r\n")
        for ((name, value) in headers + COMMON_HEADERS) append(name).append(": ").append(value).append("\r\n")
        append("\r\n")
    }
    writeFully(head.encodeToByteArray())
    flush()
}

private val COMMON_HEADERS = listOf(
    "Connection" to "close",
    "Cache-Control" to "no-store",
    "Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
    "Referrer-Policy" to "no-referrer",
    "X-Content-Type-Options" to "nosniff",
)

// Twelve letters and figures, 60 bits from the system's secure random numbers, without those a
// person mistakes for one another: the link can be typed by hand on a computer without a camera
private fun randomWord(): String {
    val random = Uuid.random().toByteArray()
    // Not the bytes 6 and 8, where the version of the identifier is
    return (random.take(6) + random.takeLast(6)).joinToString("") { WORD_LETTERS[it.toInt() and 31].toString() }
}

// Thirty-two, one for each value of five bits: thirty-one are left once i, l, o, 0 and 1 are out, so
// one comes twice
private const val WORD_LETTERS = "abcdefghjkmnpqrstuvwxyz23456789w"

// Takes as long whichever letter differs, so that the time of an answer tells nothing of the address
private fun String.isSameWordAs(other: String): Boolean {
    if (length != other.length) return false
    var difference = 0
    for (index in indices) difference = difference or (this[index].code xor other[index].code)
    return difference == 0
}

internal fun String.percentEncoded(): String = buildString {
    for (byte in this@percentEncoded.encodeToByteArray()) {
        val char = (byte.toInt() and 0xFF).toChar()
        if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "-._~") append(char)
        else append('%').append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
    }
}
