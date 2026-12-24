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
private const val MAX_FORM_BYTES = 256
private val REQUEST_TIMEOUT = 15.seconds

// A reader that takes nothing for this long is gone, as a phone that left the Wi-Fi
private val STALLED_TIMEOUT = 60.seconds

// The small web server of a share, the same on the computer, Android and iOS, on Ktor's sockets.
// It listens on this device's address on the local network alone, answers
// GET and HEAD at one address that cannot be guessed, the code of a protected share, and nothing
// else. Plain http: a browser would refuse a certificate made here, so what is shared can be read by
// who listens to the network, protected or not: the code stops who has the link, not who listens.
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
    private val gate = MutableStateFlow<CodeGate?>(null)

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

    override fun askForCode(isAsked: Boolean) {
        gate.value = if (isAsked) CodeGate(code = randomCode(), word = randomWord()) else null
        showGate()
    }

    private fun showGate() = mutableState.update { state ->
        val shown = gate.value
        state.copy(code = shown?.code, isCodeBlocked = shown?.isBlocked == true)
    }

    // The word that opens the files for the right code. Each try is counted before it is looked at,
    // so that many at once are not more than their number
    private fun wordFor(code: String): String? {
        while (true) {
            val current = gate.value ?: return null
            if (current.isBlocked) return null
            if (!gate.compareAndSet(current, current.copy(tries = current.tries + 1))) continue
            val isRight = code.isSameWordAs(current.code)
            if (isRight) gate.update { if (it?.word == current.word) it.copy(tries = it.tries - 1) else it }
            showGate()
            return current.word.takeIf { isRight }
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
        val path = request.path
        val asked = gate.value
        // A protected page is one step further, behind a word of its own. It is in the address and
        // not in a cookie, which the browser inside another app does not hand to what downloads
        val filesPath = if (asked == null) pagePath else "$pagePath/${asked.word}"
        val isLink = path.isSameWordAs(pagePath)
        if (request.method == "POST" && isLink) {
            val word = asked?.let { wordFor(request.figuresOf(CODE_FIELD)) }
            if (asked == null || word != null) {
                output.writeRedirect(listOfNotNull(pagePath, word).joinToString("/"))
            } else {
                output.writePage("403 Forbidden", codePage(hasTried = true), isHead = false)
            }
            return false
        }
        if (!isHead && request.method != "GET") {
            output.writeHead("405 Method Not Allowed", listOf("Allow" to "GET, HEAD", "Content-Length" to "0"))
            return false
        }
        if (path.isSameWordAs(filesPath)) {
            output.writePage("200 OK", lanSharePage(files, texts) { index -> pathOf(filesPath, index) }, isHead)
            return false
        }
        if (isLink) {
            output.writePage("200 OK", codePage(hasTried = false), isHead)
            return false
        }
        // The page as the code before opened it, loaded again: back to the link, which asks for this one
        val isOneStepFurther = path.length == pagePath.length + 1 + WORD_LENGTH && path.lastIndexOf('/') == pagePath.length
        if (isOneStepFurther && path.substringBeforeLast('/').isSameWordAs(pagePath)) {
            output.writeRedirect(pagePath)
            return false
        }
        val file = files.withIndex().firstOrNull { (index, _) -> path.isSameWordAs(pathOf(filesPath, index)) }?.value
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

    private fun codePage(hasTried: Boolean): String {
        val problem = when {
            gate.value?.isBlocked == true -> texts.blockedCode
            hasTried -> texts.wrongCode
            else -> null
        }
        return lanShareCodePage(texts, problem, action = pagePath, field = CODE_FIELD)
    }

    private fun pathOf(filesPath: String, index: Int): String = "$filesPath/$index/${files[index].displayName.percentEncoded()}"
}

private const val CODE_FIELD = "code"

private data class CodeGate(val code: String, val word: String, val tries: Int = 0) {
    val isBlocked: Boolean get() = tries >= LAN_SHARE_CODE_TRIES
}

// What the server reads of a request. body: the little form of the code, empty for anything else
internal class WebRequest(val method: String, val path: String, val range: String?, val body: String = "") {
    // Without the space a keyboard may add after them
    fun figuresOf(name: String): String =
        body.split('&').firstOrNull { it.substringBefore('=') == name }.orEmpty().substringAfter('=', "").filter { it in '0'..'9' }
}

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
    fun header(name: String) = lines.drop(1).firstOrNull { it.substringBefore(':').equals(name, ignoreCase = true) }?.substringAfter(':')?.trim()
    val bodyStart = end + END_OF_HEADERS.size
    val bodySize = if (method == "POST") header("Content-Length")?.toIntOrNull() ?: 0 else 0
    val bodyEnd = bodyStart + bodySize
    if (bodySize !in 0..MAX_FORM_BYTES || bodyEnd > bytes.size) return null
    while (length < bodyEnd) {
        val read = input.readAvailable(bytes, length, bodyEnd - length)
        if (read < 0) return null
        length += read
    }
    return WebRequest(method, target.substringBefore('?'), header("Range"), bytes.decodeToString(bodyStart, bodyEnd))
}

private val END_OF_HEADERS = "\r\n\r\n".encodeToByteArray()

private suspend fun ByteWriteChannel.writeRedirect(path: String) =
    writeHead("303 See Other", listOf("Location" to path, "Content-Length" to "0"))

private suspend fun ByteWriteChannel.writePage(status: String, html: String, isHead: Boolean) {
    val page = html.encodeToByteArray()
    writeHead(status, listOf("Content-Type" to "text/html; charset=utf-8", "Content-Length" to page.size.toString()))
    if (!isHead) writeFully(page)
}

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
    "Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
    "Referrer-Policy" to "no-referrer",
    "X-Content-Type-Options" to "nosniff",
)

// Twelve letters and figures, 60 bits from the system's secure random numbers, without those a
// person mistakes for one another: the link can be typed by hand on a computer without a camera
private fun randomWord(): String {
    val random = Uuid.random().toByteArray()
    // Not the bytes 6 and 8, where the version of the identifier is
    return (random.take(WORD_LENGTH / 2) + random.takeLast(WORD_LENGTH / 2)).joinToString("") { WORD_LETTERS[it.toInt() and 31].toString() }
}

private const val WORD_LENGTH = 12

// As likely one as another: what is left above the last whole ten thousand is drawn again
private fun randomCode(): String {
    while (true) {
        val bytes = Uuid.random().toByteArray()
        val drawn = (bytes[0].toInt() and 0xFF shl 8) or (bytes[1].toInt() and 0xFF)
        if (drawn < 60_000) return (drawn % 10_000).toString().padStart(LAN_SHARE_CODE_LENGTH, '0')
    }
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
