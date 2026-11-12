package com.melanoxy.noteelus.selftest

import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.TrustManagerFactory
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

    override fun close() = serverSocket.close()

    private companion object {
        const val ALIAS = "selftest"
        val PASSWORD = "noteelus".toCharArray()
    }
}
