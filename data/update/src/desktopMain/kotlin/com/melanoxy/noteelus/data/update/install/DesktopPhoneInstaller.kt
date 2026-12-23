package com.melanoxy.noteelus.data.install

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

// Not ".apk": ProGuard would open it as an archive and write it again unsigned (composeApp's
// phoneApkResource). The phone still gets it as Noteelus.apk
private const val APK_RESOURCE = "/install/Noteelus.apk.bin"
private const val TEN_MINUTES = 10 * 60 * 1000L

// Serves the Android .apk the desktop app carries, to the local network, while a guide is open.
// The server listens on the address given to the phone alone and answers GET at one random
// path and nothing else; it stops when the guide closes, or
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
    // On the one address the code names, never on every address of the machine: another network
    // it is also on, as a VPN's or a second Wi-Fi's, cannot reach the file
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName(host), 0), 0)
    private val timer: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "phone-install-timer").apply { isDaemon = true }
    }
    private val httpExecutor = Executors.newFixedThreadPool(4) { task -> Thread(task, "phone-install").apply { isDaemon = true } }
    private val open = MutableStateFlow(true)

    override val isOpen: StateFlow<Boolean> = open
    override val offer = PhoneInstallOffer.Serving("http://$host:${server.address.port}$path")

    init {
        server.createContext("/") { exchange -> answer(exchange, apk) }
        server.executor = httpExecutor
        server.start()
        timer.schedule({ close() }, lifetimeMillis, TimeUnit.MILLISECONDS)
    }

    private fun answer(exchange: HttpExchange, apk: ByteArray) = exchange.use {
        val rawPath = exchange.requestURI.rawPath.orEmpty()
        val matchesPath = java.security.MessageDigest.isEqual(rawPath.toByteArray(Charsets.UTF_8), path.toByteArray(Charsets.UTF_8))
        when {
            exchange.requestMethod != "GET" -> exchange.sendResponseHeaders(405, -1)
            !matchesPath -> exchange.sendResponseHeaders(404, -1)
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
        httpExecutor.shutdownNow()
        timer.shutdownNow()
    }
}

private fun openBundledApkStream(): InputStream? {
    val resourcesDir = System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }
    if (resourcesDir != null) {
        val externalFile = File(resourcesDir, APK_RESOURCE.removePrefix("/"))
        if (externalFile.isFile) return externalFile.inputStream()
    }
    return DesktopPhoneInstaller::class.java.getResourceAsStream(APK_RESOURCE)
}

internal fun bundledApk(): ByteArray? =
    openBundledApkStream()?.use { it.readBytes() }

// For the self-test: the size of the .apk this build carries, null when it carries none, and that it
// is still the signed one: a zip, with the block of its signature, which a phone checks before it
// installs anything
internal fun bundledApkSize(): Long? =
    openBundledApkStream()?.use { stream ->
        val bytes = stream.readBytes()
        check(isSignedApk(bytes)) { "the .apk carried lost its signature: a phone would refuse it" }
        bytes.size.toLong()
    }

private val APK_SIGNING_BLOCK_MAGIC = "APK Sig Block 42".encodeToByteArray()

// A zip with an APK Signing Block, as Android's build signs it; a zip written again by another
// tool has lost it
internal fun isSignedApk(bytes: ByteArray): Boolean {
    if (bytes.size < 4 || bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte()) return false
    val magic = APK_SIGNING_BLOCK_MAGIC
    // The block sits just before the zip's central directory, near the end: searched from there
    outer@ for (start in bytes.size - magic.size downTo 0) {
        for (i in magic.indices) if (bytes[start + i] != magic[i]) continue@outer
        return true
    }
    return false
}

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
