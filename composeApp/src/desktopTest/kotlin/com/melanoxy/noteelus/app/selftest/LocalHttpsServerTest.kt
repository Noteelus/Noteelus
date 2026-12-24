package com.melanoxy.noteelus.app.selftest

import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.InetAddress
import java.security.KeyStore
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

// On a PC whose antivirus scans HTTPS, the antivirus answers in the place of the self-test's own
// server, on the loopback address too, with a certificate of its own: a check that trusts the app's
// certificate alone can never pass there. Its line then says « not checked here » and is no
// failure. Where the app's own certificate is handed, a failure stays a failure
class LocalHttpsServerTest {

    // What answers in the server's place: a TLS server of this machine with another certificate
    private class Antivirus : AutoCloseable {
        private val keys = KeyStore.getInstance("PKCS12").apply {
            checkNotNull(LocalHttpsServerTest::class.java.getResourceAsStream("/trust/made-up-chain.p12")).use { load(it, PASSWORD) }
        }
        private val socket = SSLContext.getInstance("TLS").apply {
            init(KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, PASSWORD) }.keyManagers, null, null)
        }.serverSocketFactory.createServerSocket(0, 8, InetAddress.getLoopbackAddress()) as SSLServerSocket

        val port: Int get() = socket.localPort

        init {
            thread(isDaemon = true) {
                while (true) {
                    val client = try {
                        socket.accept() as SSLSocket
                    } catch (_: IOException) {
                        break
                    }
                    thread(isDaemon = true) {
                        try {
                            client.use { it.startHandshake() }
                        } catch (_: IOException) {
                            // The client refused the certificate, as the app does
                        }
                    }
                }
            }
        }

        override fun close() = socket.close()

        private companion object {
            val PASSWORD = "noteelus".toCharArray()
        }
    }

    // The app's own client of the check: it trusts the server's certificate and no other
    private fun greet(server: LocalHttpsServer, port: Int) {
        (server.clientContext.socketFactory.createSocket(InetAddress.getLoopbackAddress(), port) as SSLSocket).use { it.startHandshake() }
    }

    @Test
    fun aClientIsHandedTheServersOwnCertificateWhenNothingAnswersInItsPlace() {
        LocalHttpsServer("{}").use { server ->
            assertEquals(server.certificate, certificateHandedAt(server.port))
            assertFalse(server.isAnsweredInItsPlace())
            assertEquals(0, server.requests.get(), "looking at the certificate asks the server nothing")
        }
    }

    @Test
    fun anotherCertificateHandedIsSomethingAnsweringInTheServersPlace() {
        LocalHttpsServer("{}").use { server ->
            Antivirus().use { antivirus ->
                assertTrue(server.isAnsweredInItsPlace(antivirus.port))
                // What the check itself meets there: the app refuses the certificate
                assertFailsWith<SSLHandshakeException> { greet(server, antivirus.port) }
            }
        }
    }

    @Test
    fun aPortWhereNothingAnswersIsNotAnAntivirus() {
        LocalHttpsServer("{}").use { server ->
            val closed = Antivirus().let { it.close(); it.port }
            assertEquals(null, certificateHandedAt(closed))
            assertFalse(server.isAnsweredInItsPlace(closed))
        }
    }

    @Test
    fun aCheckThatFailsBehindAnAntivirusSaysNotCheckedHere() = runBlocking {
        LocalHttpsServer("{}").use { server ->
            Antivirus().use { antivirus ->
                val line = server.unlessAnsweredInItsPlace(antivirus.port) {
                    greet(server, antivirus.port)
                    "answered"
                }
                assertEquals(
                    "not checked here: something on this system answers HTTPS in the local server's place (an antivirus that scans it)",
                    line,
                )
            }
        }
    }

    @Test
    fun aCheckThatFailsWithTheAppsOwnCertificateStillFails() = runBlocking {
        LocalHttpsServer("{}").use { server ->
            val failure = IllegalStateException("timed out waiting until the value of the api shows in the note")
            val thrown = runCatching { server.unlessAnsweredInItsPlace { throw failure } }.exceptionOrNull()
            assertSame(failure, thrown, "the app's own certificate was handed: the failure is the app's")
        }
    }

    @Test
    fun aCheckThatPassesSaysWhatItFound() = runBlocking {
        LocalHttpsServer("{}").use { server ->
            assertEquals("answered", server.unlessAnsweredInItsPlace { greet(server, server.port); "answered" })
        }
    }
}
