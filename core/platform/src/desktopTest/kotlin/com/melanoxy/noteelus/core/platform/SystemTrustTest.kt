package com.melanoxy.noteelus.data.services

import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedTrustManager
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.test.fail

class SystemTrustTest {

    // A root made up for these tests, and a certificate for noteelus.test it signed. Java's own
    // authorities know neither, as they know no antivirus's root
    private val madeUp = KeyStore.getInstance("PKCS12").apply {
        val stream = checkNotNull(SystemTrustTest::class.java.getResourceAsStream("/trust/made-up-chain.p12"))
        stream.use { load(it, PASSWORD) }
    }
    private val root = madeUp.getCertificate("root") as X509Certificate
    private val chain = madeUp.getCertificateChain("server").map { it as X509Certificate }.toTypedArray()

    // The made-up root alone, as Windows's store would give the antivirus's
    private val storeWithTheRoot = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null, null)
        setCertificateEntry("made-up", root)
    }

    private var server: SSLServerSocket? = null

    @AfterTest
    fun closeServer() {
        server?.close()
    }

    // ---- either manager ----

    @Test
    fun theFirstOneAcceptingIsEnough() {
        val first = FakeManager(accepts = true)
        val second = FakeManager(accepts = false)
        EitherTrustManager(first, second).checkServerTrusted(chain, "ECDHE_ECDSA")
        assertEquals(1, first.calls.size)
        assertTrue(second.calls.isEmpty())
    }

    @Test
    fun theSecondOneAcceptsWhatTheFirstRefuses() {
        val first = FakeManager(accepts = false)
        val second = FakeManager(accepts = true)
        EitherTrustManager(first, second).checkServerTrusted(chain, "ECDHE_ECDSA")
        assertEquals(1, first.calls.size)
        assertEquals(1, second.calls.size)
    }

    // Java's refusal is the one shown, as before; the second one's is kept beside it
    @Test
    fun bothRefusingGivesTheFirstOnesRefusal() {
        val first = FakeManager(accepts = false)
        val second = FakeManager(accepts = false)
        val refused = assertFailsWith<CertificateException> { EitherTrustManager(first, second).checkServerTrusted(chain, "ECDHE_ECDSA") }
        assertSame(first.refusal, refused)
        assertEquals(listOf<Throwable>(second.refusal), refused.suppressed.toList())
    }

    // The socket and the engine reach both managers as they are: that is how Java checks the host name
    @Test
    fun eachVariantReachesBothManagersWithItsSocketOrEngine() {
        val first = FakeManager(accepts = false)
        val second = FakeManager(accepts = true)
        val either = EitherTrustManager(first, second)
        val socket = Socket()
        val engine = SSLContext.getInstance("TLS").apply { init(null, null, null) }.createSSLEngine()
        either.checkServerTrusted(chain, "server", socket)
        either.checkServerTrusted(chain, "server", engine)
        either.checkServerTrusted(chain, "server")
        either.checkClientTrusted(chain, "client", socket)
        either.checkClientTrusted(chain, "client", engine)
        either.checkClientTrusted(chain, "client")
        val expected = listOf(
            Call("server", chain, "server", socket), Call("server", chain, "server", engine), Call("server", chain, "server", null),
            Call("client", chain, "client", socket), Call("client", chain, "client", engine), Call("client", chain, "client", null),
        )
        assertEquals(expected, first.calls)
        assertEquals(expected, second.calls)
    }

    @Test
    fun theAcceptedIssuersAreBothOnes() {
        val either = EitherTrustManager(FakeManager(true, listOf(root)), FakeManager(true, listOf(root, chain[0])))
        assertEquals(listOf(root, chain[0]), either.acceptedIssuers.toList())
    }

    // ---- Java's own managers ----

    @Test
    fun aChainOfAMadeUpRootIsRefusedByJavaAndTrustedOnceTheRootIsInTheSecondStore() {
        val javas = SystemTrust.trustManagerOf(null)
        assertFailsWith<CertificateException> { javas.checkServerTrusted(chain, "ECDHE_ECDSA") }
        EitherTrustManager(javas, SystemTrust.trustManagerOf(storeWithTheRoot)).checkServerTrusted(chain, "ECDHE_ECDSA")
    }

    // A real handshake on this machine: the made-up root is trusted through the second store, and
    // the host name is still checked as Java checks it
    @Test
    fun aHandshakeIsTrustedThroughTheSecondStoreAndTheHostNameIsStillChecked() {
        val port = startServer()
        val either = SystemTrust.eitherContext(SystemTrust.trustManagerOf(null), SystemTrust.trustManagerOf(storeWithTheRoot))
        handshake(either, port, "noteelus.test")
        // Java's own refusal is the one shown; the second store's, beside it, is the host name's
        val wrongName = assertFailsWith<SSLHandshakeException> { handshake(either, port, "other.test") }
        val secondsRefusal = checkNotNull(wrongName.cause).suppressed.joinToString { it.message.orEmpty() }
        assertContains(secondsRefusal, "other.test")
        val javasOnly = SystemTrust.eitherContext(SystemTrust.trustManagerOf(null), SystemTrust.trustManagerOf(null))
        val refused = assertFailsWith<SSLHandshakeException> { handshake(javasOnly, port, "noteelus.test") }
        assertContains(refused.message.orEmpty(), "PKIX")
    }

    // ---- what is installed ----

    @Test
    fun offWindowsNothingIsInstalled() {
        for (system in listOf("Mac OS X", "Linux")) {
            val outcome = SystemTrust.install(system, { fail("the store was read on $system") }, { fail("a context was installed on $system") })
            assertSame(SystemTrust.Outcome.JavasOwn, outcome)
        }
    }

    @Test
    fun onWindowsBothAreInstalledAsTheDefault() {
        var installed: SSLContext? = null
        val outcome = SystemTrust.install("Windows 11", { storeWithTheRoot }, { installed = it })
        assertIs<SystemTrust.Outcome.Both>(outcome)
        assertSame(outcome.context, installed)
        assertEquals(listOf(root), outcome.systemRoots)
        handshake(outcome.context, startServer(), "noteelus.test")
    }

    // A runtime without jdk.crypto.mscapi, its native library missing, or an empty store: Java's
    // own trust stays, and nothing is thrown
    @Test
    fun aStoreThatCannotBeReadLeavesJavasOwnTrust() {
        val empty = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        val failures = listOf<() -> KeyStore>(
            { throw KeyStoreException("Windows-ROOT not found") },
            { throw UnsatisfiedLinkError("no sunmscapi in java.library.path") },
            { empty },
        )
        for (store in failures) {
            val outcome = SystemTrust.install("Windows 11", store, { fail("a context was installed") })
            assertIs<SystemTrust.Outcome.Unread>(outcome)
        }
        val reason = (SystemTrust.install("Windows 10", failures[0], { }) as SystemTrust.Outcome.Unread).reason
        assertContains(reason, "Windows-ROOT not found")
    }

    // ---- helpers ----

    // A TLS server on 127.0.0.1 with the made-up chain, which only makes the handshake
    private fun startServer(): Int {
        val context = SSLContext.getInstance("TLS").apply {
            init(KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(madeUp, PASSWORD) }.keyManagers, null, null)
        }
        val socket = context.serverSocketFactory.createServerSocket(0, 8, InetAddress.getLoopbackAddress()) as SSLServerSocket
        server = socket
        thread(isDaemon = true) {
            while (true) {
                val client = try {
                    socket.accept()
                } catch (_: IOException) {
                    break // closed
                }
                thread(isDaemon = true) {
                    try {
                        client.use { (it as SSLSocket).startHandshake() }
                    } catch (_: IOException) {
                        // The client refused the chain
                    }
                }
            }
        }
        return socket.localPort
    }

    // To 127.0.0.1, under the given host name, with the host name check of HTTPS
    private fun handshake(context: SSLContext, port: Int, hostName: String) {
        Socket(InetAddress.getLoopbackAddress(), port).use { plain ->
            (context.socketFactory.createSocket(plain, hostName, port, true) as SSLSocket).use { tls ->
                tls.soTimeout = 10_000
                tls.sslParameters = tls.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                tls.startHandshake()
            }
        }
    }

    private data class Call(val side: String, val chain: Array<out X509Certificate>?, val authType: String?, val connection: Any?)

    private class FakeManager(private val accepts: Boolean, private val issuers: List<X509Certificate> = emptyList()) : X509ExtendedTrustManager() {
        val calls = mutableListOf<Call>()
        val refusal = CertificateException("refused")

        private fun answer(call: Call) {
            calls += call
            if (!accepts) throw refusal
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = answer(Call("server", chain, authType, null))
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) = answer(Call("server", chain, authType, socket))
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) = answer(Call("server", chain, authType, engine))
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = answer(Call("client", chain, authType, null))
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) = answer(Call("client", chain, authType, socket))
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) = answer(Call("client", chain, authType, engine))
        override fun getAcceptedIssuers(): Array<X509Certificate> = issuers.toTypedArray()
    }

    private companion object {
        val PASSWORD = "noteelus".toCharArray()
    }
}
