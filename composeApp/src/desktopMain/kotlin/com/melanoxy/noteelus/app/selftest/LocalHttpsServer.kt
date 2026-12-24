package com.melanoxy.noteelus.app.selftest

import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

// The api of the self-test, on this machine only: a server on 127.0.0.1 that answers one JSON to a
// GET. The app asks apis over HTTPS only, so it speaks HTTPS, with an elliptic-curve certificate
// for 127.0.0.1 made once for the self-test and kept in its resources; its key is no secret, it
// only ever serves this answer to this process. It is a TLS socket of java.base and not the JDK's
// HttpsServer, which looks up the name of each client's address: from the Mac app that lookup of
// 127.0.0.1 took longer than the app waits for an answer
internal class LocalHttpsServer(private val json: String) : AutoCloseable {

    private val keyStore = KeyStore.getInstance("PKCS12").apply {
        val stream = checkNotNull(LocalHttpsServer::class.java.getResourceAsStream("/selftest/localhost.p12")) { "selftest/localhost.p12 is not in the app" }
        stream.use { load(it, PASSWORD) }
    }

    // What this server hands a client that greets it
    val certificate: X509Certificate = keyStore.getCertificate(ALIAS) as X509Certificate

    // This certificate alone, in a store of its own
    val trusted: KeyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null, null)
        setCertificateEntry("selftest", keyStore.getCertificate(ALIAS))
    }

    // A client that trusts this certificate, and no other
    val clientContext: SSLContext = SSLContext.getInstance("TLS").apply {
        init(null, TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trusted) }.trustManagers, null)
    }

    val requests = AtomicInteger()

    private val serverSocket = SSLContext.getInstance("TLS").apply {
        init(KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keyStore, PASSWORD) }.keyManagers, null, null)
    }.serverSocketFactory.createServerSocket(0, 8, InetAddress.getLoopbackAddress()) as SSLServerSocket

    val port: Int get() = serverSocket.localPort

    init {
        thread(name = "self-test api", isDaemon = true) {
            while (true) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: IOException) {
                    break // closed
                }
                thread(name = "self-test api answer", isDaemon = true) { answer(socket) }
            }
        }
    }

    // HTTP/1.1 as little as it takes: the request line and its headers up to the blank line, then
    // the answer, and the connection closes
    private fun answer(socket: Socket) {
        try {
            socket.use {
                socket.soTimeout = 10_000
                val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val requestLine = input.readLine() ?: return
                while (input.readLine()?.isNotEmpty() == true) Unit
                if (!requestLine.startsWith("GET ")) return
                requests.incrementAndGet()
                val body = json.encodeToByteArray()
                val head = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                socket.getOutputStream().apply {
                    write(head.encodeToByteArray())
                    write(body)
                    flush()
                }
            }
        } catch (_: IOException) {
            // A client gone midway: the check sees no answer and says so
        }
    }

    // Whether a client of this machine that greets `port`, this server's own unless a test names
    // another, is handed another certificate than this server's: an antivirus that scans HTTPS
    // answers in the server's place, on the loopback address too, and signs with its own root.
    // No client that trusts this certificate alone can then pass, whatever the app does. False
    // when no greeting ends at all: that is a failure of its own
    fun isAnsweredInItsPlace(port: Int = this.port): Boolean = certificateHandedAt(port)?.let { it != certificate } ?: false

    override fun close() = serverSocket.close()

    private companion object {
        const val ALIAS = "selftest"
        val PASSWORD = "noteelus".toCharArray()
    }
}

// The certificate a client is handed at this port of the loopback address, whoever signed it, or
// null when the greeting does not end. The client only looks: it trusts nothing, sends no request
// and reads no answer
internal fun certificateHandedAt(port: Int): X509Certificate? {
    var handed: X509Certificate? = null
    val looking = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            handed = chain?.firstOrNull()
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    return try {
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(looking), SecureRandom()) }
        (context.socketFactory.createSocket(InetAddress.getLoopbackAddress(), port) as SSLSocket).use { socket ->
            socket.soTimeout = 5_000
            socket.startHandshake()
        }
        handed
    } catch (_: IOException) {
        handed
    }
}
