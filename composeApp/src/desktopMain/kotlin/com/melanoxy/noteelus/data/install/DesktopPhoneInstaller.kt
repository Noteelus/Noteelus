package com.melanoxy.noteelus.data.install

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

private const val APK_RESOURCE = "/install/Noteelus.apk"
private const val TEN_MINUTES = 10 * 60 * 1000L

// Serves the Android .apk the desktop app carries, to the local network, while a guide is open.
// The server answers GET at one random path and nothing else; it stops when the guide closes, or
// after ten minutes. The parameters are what a test changes: the file, the address given to the
// phone and the time limit
class DesktopPhoneInstaller(
    private val apk: () -> ByteArray? = ::bundledApk,
    private val hostAddress: () -> String? = ::localNetworkAddress,
    private val lifetimeMillis: Long = TEN_MINUTES,
) : PhoneInstaller {

    override fun open(): PhoneInstallSession {
        val bytes = apk() ?: return ClosedSession(PhoneInstallOffer.NoApk)
        val host = hostAddress() ?: return ClosedSession(PhoneInstallOffer.NoNetwork)
        return try {
            ServingSession(bytes, host, lifetimeMillis)
        } catch (failure: java.io.IOException) {
            // No port to listen on is no network as far as the guide can help
            ClosedSession(PhoneInstallOffer.NoNetwork)
        }
    }
}

private class ClosedSession(override val offer: PhoneInstallOffer) : PhoneInstallSession {
    override val isOpen: StateFlow<Boolean> = MutableStateFlow(false)
    override fun close() = Unit
}

private class ServingSession(apk: ByteArray, host: String, lifetimeMillis: Long) : PhoneInstallSession {
    private val path = "/" + ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val server = HttpServer.create(InetSocketAddress(0), 0)
    private val timer: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "phone-install-timer").apply { isDaemon = true }
    }
    private val open = MutableStateFlow(true)

    override val isOpen: StateFlow<Boolean> = open
    override val offer = PhoneInstallOffer.Serving("http://$host:${server.address.port}$path")

    init {
        server.createContext("/") { exchange -> answer(exchange, apk) }
        server.executor = Executors.newCachedThreadPool { task -> Thread(task, "phone-install").apply { isDaemon = true } }
        server.start()
        timer.schedule({ close() }, lifetimeMillis, TimeUnit.MILLISECONDS)
    }

    private fun answer(exchange: HttpExchange, apk: ByteArray) = exchange.use {
        when {
            exchange.requestMethod != "GET" -> exchange.sendResponseHeaders(405, -1)
            exchange.requestURI.rawPath != path -> exchange.sendResponseHeaders(404, -1)
            else -> {
                exchange.responseHeaders.add("Content-Type", "application/vnd.android.package-archive")
                exchange.responseHeaders.add("Content-Disposition", "attachment; filename=\"Noteelus.apk\"")
                exchange.sendResponseHeaders(200, apk.size.toLong())
                exchange.responseBody.write(apk)
            }
        }
    }

    @Synchronized
    override fun close() {
        if (!open.value) return
        open.value = false
        server.stop(0)
        timer.shutdownNow()
    }
}

private fun bundledApk(): ByteArray? =
    DesktopPhoneInstaller::class.java.getResourceAsStream(APK_RESOURCE)?.use { it.readBytes() }

// The address of this computer on the local network: the first private IPv4 address of an interface
// that is up, with the Wi-Fi or the cable (en0, eth0, wlan0...) before virtual ones, or null
internal fun localNetworkAddress(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual && !it.isPointToPoint }
        .sortedBy { if (it.name.startsWith("en") || it.name.startsWith("eth") || it.name.startsWith("wlan") || it.name.startsWith("wl")) 0 else 1 }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .firstOrNull { it.isSiteLocalAddress }
        ?.hostAddress
}.getOrNull()
