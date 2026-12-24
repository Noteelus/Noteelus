package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.readRemaining
import io.ktor.utils.io.writeFully
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.runBlocking
import kotlinx.io.readByteArray

// The same server on Apple's sockets: a page, a file, and a browser that leaves in the middle of a
// download, which must not end the app (iOS ends one that writes on a closed connection unprepared)
class LanWebShareServerIosTest {

    @Test
    fun itGivesAPageAndAFileAndOutlivesAReaderThatLeaves() = runBlocking {
        val bytes = ByteArray(8_000_000) { (it % 251).toByte() }
        val files = listOf(LanSharedFile("photo.jpg", bytes.size.toLong()) { ByteArrayRandomAccessSource(bytes) })
        val session = LanWebShareServer({ "127.0.0.1" }).open(files, LanSharePageTexts("en", "A file for you", "Download", "Keep it open", "Enter the code", "Continue", "Wrong code", "Blocked", { "$it" }))
        val url = assertIs<LanWebShareOffer.Serving>(session.offer).url
        val port = url.substringAfterLast(':').substringBefore('/').toInt()
        val path = "/" + url.substringAfterLast('/')
        SelectorManager(Dispatchers.IO).use { selector ->
            suspend fun request(target: String, readsAll: Boolean = true): ByteArray =
                aSocket(selector).tcp().connect("127.0.0.1", port).use { socket ->
                    val output = socket.openWriteChannel(autoFlush = true)
                    output.writeFully("GET $target HTTP/1.1\r\nHost: x\r\n\r\n".encodeToByteArray())
                    val input = socket.openReadChannel()
                    if (readsAll) input.readRemaining().readByteArray() else ByteArray(1_000).also { input.readRemaining(1_000) }
                }

            assertTrue("photo.jpg" in request(path).decodeToString())
            repeat(3) { request("$path/0/photo.jpg", readsAll = false) }
            val answer = request("$path/0/photo.jpg")
            assertTrue(bytes.contentEquals(answer.copyOfRange(answer.size - bytes.size, answer.size)))
            assertTrue(request("/ailleurs").decodeToString().startsWith("HTTP/1.1 404"))
        }
        session.close()
        assertEquals(false, session.state.value.isOpen)
    }

    @Test
    fun theLookupOfTheAddressDoesNotFail() {
        val address = localNetworkAddress()
        assertTrue(address == null || address.split('.').size == 4)
    }
}
