package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URI
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class LanWebShareServerTest {

    private val texts = LanSharePageTexts("fr", "2 fichiers pour vous", "Télécharger", "Gardez la fenêtre ouverte", "Entrez le code", "Continuer", "Code incorrect", "Code bloqué", { "$it octets" })

    private fun fileOf(name: String, bytes: ByteArray) = LanSharedFile(name, bytes.size.toLong()) { ByteArrayRandomAccessSource(bytes) }

    private fun share(vararg files: LanSharedFile, lifetime: Duration = 1.minutes, use: suspend (LanWebShareSession, String) -> Unit) = runBlocking {
        val session = LanWebShareServer({ "127.0.0.1" }, lifetime).open(files.toList(), texts)
        try {
            use(session, assertIs<LanWebShareOffer.Serving>(session.offer).url)
        } finally {
            session.close()
        }
    }

    private fun get(url: String, range: String? = null, method: String = "GET"): HttpURLConnection =
        (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 5_000
            readTimeout = 10_000
            range?.let { setRequestProperty("Range", it) }
        }

    private fun linksOf(url: String): List<String> {
        val page = get(url).inputStream.readBytes().decodeToString()
        val origin = url.substringBeforeLast('/')
        return Regex("href=\"([^\"]+)\"").findAll(page).map { origin + it.groupValues[1] }.toList()
    }

    @Test
    fun thePageGivesEachFileUnderItsOwnNameAndItsOwnBytes() = share(
        fileOf("Été & <b>plan</b>.pdf", Random(1).nextBytes(300_000)),
        fileOf("vide.txt", ByteArray(0)),
    ) { session, url ->
        val page = get(url)
        val html = page.inputStream.readBytes().decodeToString()
        assertEquals("text/html; charset=utf-8", page.contentType)
        assertTrue("Été &amp; &lt;b&gt;plan&lt;/b&gt;.pdf" in html)
        assertFalse("<b>plan</b>" in html)

        val links = linksOf(url)
        assertEquals(2, links.size)
        val first = get(links[0])
        assertContentEquals(Random(1).nextBytes(300_000), first.inputStream.readBytes())
        assertEquals("attachment; filename*=UTF-8''%C3%89t%C3%A9%20%26%20%3Cb%3Eplan%3C%2Fb%3E.pdf", first.getHeaderField("Content-Disposition"))
        assertEquals("nosniff", first.getHeaderField("X-Content-Type-Options"))
        assertEquals(0, get(links[1]).inputStream.readBytes().size)
        withTimeout(5.seconds) { session.state.first { it.finishedDownloads == 2 && it.runningDownloads == 0 } }
    }

    @Test
    fun aDownloadCutHalfwayGoesOnFromWhereItWas() {
        val bytes = Random(2).nextBytes(200_000)
        share(fileOf("film.mp4", bytes)) { _, url ->
            val link = linksOf(url).single()
            val rest = get(link, range = "bytes=150000-")
            assertEquals(206, rest.responseCode)
            assertEquals("bytes 150000-199999/200000", rest.getHeaderField("Content-Range"))
            assertContentEquals(bytes.copyOfRange(150_000, 200_000), rest.inputStream.readBytes())
            assertEquals(416, get(link, range = "bytes=200000-").responseCode)
        }
    }

    // 3 GB, more than an array can hold: read by pieces, never whole
    @Test
    fun aFileBiggerThanTheMemoryIsGivenByPieces() {
        val size = 3L * 1024 * 1024 * 1024
        var largestPiece = 0
        val source = object : RandomAccessByteSource {
            override val size = size
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                largestPiece = maxOf(largestPiece, length)
                buffer.fill((position / 65_536).toByte(), offset, offset + length)
                return length
            }
            override fun close() = Unit
        }
        share(LanSharedFile("gros.bin", size) { source }) { _, url ->
            val download = get(linksOf(url).single())
            assertEquals(size, download.contentLengthLong)
            val buffer = ByteArray(1 shl 20)
            var received = 0L
            download.inputStream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    received += read
                }
            }
            assertEquals(size, received)
            assertEquals(65_536, largestPiece)
        }
    }

    @Test
    fun anythingButTheLinkGetsNothing() = share(fileOf("secret.txt", "secret".encodeToByteArray())) { _, url ->
        val origin = url.substringBeforeLast('/')
        assertEquals(404, get("$origin/").responseCode)
        assertEquals(404, get("$origin/aaaaaaaaaaaa").responseCode)
        assertEquals(404, get("$url/1/secret.txt").responseCode)
        assertEquals(404, get("$url/0/autre.txt").responseCode)
        assertEquals(405, get(url, method = "DELETE").responseCode)
        // Not a request, and headers without an end: the connection closes and the server goes on
        val port = URI(url).port
        for (junk in listOf("bonjour\r\n\r\n", "GET / HTTP/1.1\r\nX: " + "a".repeat(40_000))) Socket("127.0.0.1", port).use { socket ->
            runCatching { socket.getOutputStream().write(junk.encodeToByteArray()) }
            assertTrue(runCatching { socket.getInputStream().read() }.getOrDefault(-1) < 0)
        }
        assertEquals(200, get(url).responseCode)
    }

    private fun enter(url: String, code: String): HttpURLConnection = get(url, method = "POST").apply {
        instanceFollowRedirects = false
        doOutput = true
        outputStream.use { it.write("code=$code".encodeToByteArray()) }
    }

    private fun HttpURLConnection.html() = (if (responseCode < 400) inputStream else errorStream).readBytes().decodeToString()

    @Test
    fun aProtectedShareShowsNothingBeforeItsCode() = share(fileOf("contrat.pdf", "secret".encodeToByteArray())) { session, url ->
        val unprotected = linksOf(url).single()
        session.askForCode(true)
        val code = assertNotNull(session.state.value.code)
        assertTrue(Regex("[0-9]{4}").matches(code), code)

        val asked = get(url).html()
        assertTrue("Entrez le code" in asked)
        assertFalse("contrat" in asked || "2 fichiers pour vous" in asked, asked)
        assertEquals(404, get(unprotected).responseCode)
        val wrong = enter(url, wrongCodes(code).first())
        assertEquals(403, wrong.responseCode)
        assertTrue("Code incorrect" in wrong.html())

        val right = enter(url, code)
        assertEquals(303, right.responseCode)
        val opened = url.substringBeforeLast('/') + right.getHeaderField("Location")
        val link = url.substringBeforeLast('/') + Regex("href=\"([^\"]+)\"").find(get(opened).html())!!.groupValues[1]
        assertEquals("secret", get(link).html())

        // Another code closes what this one opened, and the page asks again
        session.askForCode(true)
        assertEquals(404, get(link).responseCode)
        assertTrue("Entrez le code" in get(opened).html())
        session.askForCode(false)
        assertNull(session.state.value.code)
        assertEquals("secret", get(linksOf(url).single()).html())
    }

    // Four figures are ten thousand codes: all at once or one by one, five tries and no more
    @Test
    fun wrongCodesBlockTheCodeUntilANewOne() = share(fileOf("a.txt", "a".encodeToByteArray())) { session, url ->
        session.askForCode(true)
        val code = session.state.value.code!!
        val answers = coroutineScope {
            wrongCodes(code).take(12).toList().map { wrong -> async(Dispatchers.IO) { enter(url, wrong).responseCode } }.awaitAll()
        }
        assertTrue(answers.all { it == 403 })
        assertTrue(session.state.value.isCodeBlocked)
        val blocked = enter(url, code)
        assertEquals(403, blocked.responseCode)
        assertTrue("Code bloqué" in blocked.html())

        session.askForCode(true)
        assertFalse(session.state.value.isCodeBlocked)
        // Right codes are not tries
        repeat(LAN_SHARE_CODE_TRIES + 1) { assertEquals(303, enter(url, session.state.value.code!!).responseCode) }
        repeat(LAN_SHARE_CODE_TRIES - 1) { enter(url, wrongCodes(session.state.value.code!!).first()).responseCode }
        assertFalse(session.state.value.isCodeBlocked)
        assertEquals(303, enter(url, session.state.value.code!!).responseCode)
    }

    private fun wrongCodes(code: String) = (0..9_999).asSequence().map { it.toString().padStart(4, '0') }.filter { it != code }

    @Test
    fun aClosedShareAnswersNothingMore() = share(fileOf("a.txt", ByteArray(10))) { session, url ->
        assertEquals(200, get(url).responseCode)
        session.close()
        assertFalse(session.state.value.isOpen)
        assertNull(runCatching { get(url).responseCode }.getOrNull())
    }

    // The time is up in the middle of a download: it finishes, then the share closes
    @Test
    fun theTimeLimitWaitsForARunningDownload() {
        val bytes = ByteArray(40 * 65_536) { 7 }
        val slow = object : RandomAccessByteSource {
            override val size = bytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                Thread.sleep(20)
                bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + length)
                return length
            }
            override fun close() = Unit
        }
        share(LanSharedFile("lent.bin", bytes.size.toLong()) { slow }, lifetime = 400.milliseconds) { session, url ->
            assertEquals(bytes.size, get(linksOf(url).single()).inputStream.readBytes().size)
            withTimeout(5.seconds) { session.state.first { !it.isOpen } }
        }
    }

    @Test
    fun aFileThatCannotBeReadAnyMoreIsNotFoundAndADeviceWithoutNetworkSaysSo() {
        share(LanSharedFile("parti.txt", 10) { null }) { _, url ->
            assertEquals(404, get(linksOf(url).single()).responseCode)
        }
        runBlocking {
            val session = LanWebShareServer({ null }).open(listOf(fileOf("a", ByteArray(1))), texts)
            assertEquals(LanWebShareOffer.NoNetwork, session.offer)
            assertFalse(session.state.value.isOpen)
        }
    }

    @Test
    fun theAddressIsTheWifisAndNeverThePhoneNetworks() {
        fun best(vararg pairs: Pair<String, String>) = bestLocalAddress(pairs.map { NetworkAddress(it.first, it.second) })
        assertEquals("192.168.1.20", best("rmnet_data0" to "10.12.0.4", "wlan0" to "192.168.1.20"))
        assertEquals("192.168.1.8", best("bridge0" to "192.168.64.1", "en0" to "192.168.1.8"))
        assertEquals("172.20.10.1", best("pdp_ip0" to "10.0.0.9", "bridge100" to "172.20.10.1"))
        assertNull(best("rmnet_data0" to "10.12.0.4", "utun3" to "10.8.0.2", "en0" to "169.254.3.3"))
        assertNull(best("en0" to "81.2.3.4"))
    }
}
