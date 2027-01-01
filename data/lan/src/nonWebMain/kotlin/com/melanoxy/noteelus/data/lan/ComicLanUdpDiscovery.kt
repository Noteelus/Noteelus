package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.common.IoDispatcher
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.BoundDatagramSocket
import io.ktor.network.sockets.Datagram
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.aSocket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.io.write
import kotlin.concurrent.Volatile
import kotlin.time.Clock

private const val COMIC_LAN_BEACON_INTERVAL_MS = 5_000L
private const val COMIC_LAN_PEER_EXPIRY_MS = 18_000L
private const val COMIC_LAN_MAX_BEACON_BYTES = 2_048

/**
 * Pure Ktor `nonWebMain` UDP discovery for LAN Comic Libraries (shared by Desktop, Android, and
 * iOS/iPadOS with zero extra dependencies). Broadcasts lightweight [ComicLanBeacon] JSON packets
 * when hosting and discovers nearby libraries automatically when browsing Sources.
 */
class ComicLanUdpDiscovery(
    private val discoveryPort: Int = COMIC_LAN_DISCOVERY_PORT,
    private val localIpProvider: () -> String? = ::localNetworkAddress,
    private val extraTargetHosts: List<String> = emptyList(),
    private val clock: Clock = Clock.System,
) : ComicLanDiscovery {

    override val isSupported: Boolean = true

    private val serversState = MutableStateFlow<List<DiscoveredComicLanServer>>(emptyList())
    override val discoveredServers: StateFlow<List<DiscoveredComicLanServer>> = serversState.asStateFlow()

    private val peersMutex = Mutex()
    private val peersById = LinkedHashMap<String, DiscoveredComicLanServer>()

    @Volatile
    private var listenScope: CoroutineScope? = null
    @Volatile
    private var listenSocket: BoundDatagramSocket? = null
    @Volatile
    private var listenSelector: SelectorManager? = null

    @Volatile
    private var advertiseScope: CoroutineScope? = null
    @Volatile
    private var advertiseSocket: BoundDatagramSocket? = null
    @Volatile
    private var advertiseSelector: SelectorManager? = null
    @Volatile
    private var advertiseJob: Job? = null

    @Volatile
    private var activeBeaconProvider: (() -> ComicLanBeacon?)? = null

    override fun startListening(selfServerId: () -> String) {
        if (listenScope != null) return
        val scope = CoroutineScope(SupervisorJob() + IoDispatcher)
        listenScope = scope
        scope.launch {
            val selector = SelectorManager(IoDispatcher)
            listenSelector = selector
            val socket = runCatching {
                aSocket(selector).udp().bind(InetSocketAddress("0.0.0.0", discoveryPort)) {
                    reuseAddress = true
                    broadcast = true
                }
            }.getOrNull()
            if (socket == null) {
                selector.close()
                listenSelector = null
                if (listenScope === scope) listenScope = null
                scope.cancel()
                return@launch
            }
            listenSocket = socket
            try {
                while (isActive) {
                    val datagram = withTimeoutOrNull(6_000L) {
                        runCatching { socket.receive() }.getOrNull()
                    }
                    if (datagram != null) {
                        handleIncomingDatagram(datagram, selfServerId())
                    }
                    pruneExpiredPeers()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort UDP listener
            } finally {
                runCatching { socket.close() }
                runCatching { selector.close() }
                if (listenSocket === socket) listenSocket = null
                if (listenSelector === selector) listenSelector = null
            }
        }
    }

    override fun stopListening() {
        val scopeToCancel = listenScope
        val socketToClose = listenSocket
        val selectorToClose = listenSelector
        listenScope = null
        listenSocket = null
        listenSelector = null
        runCatching { socketToClose?.close() }
        runCatching { selectorToClose?.close() }
        scopeToCancel?.cancel()
    }

    override fun startAdvertising(beaconProvider: () -> ComicLanBeacon?) {
        activeBeaconProvider = beaconProvider
        if (advertiseScope != null) {
            notifyBeaconChanged()
            return
        }
        val scope = CoroutineScope(SupervisorJob() + IoDispatcher)
        advertiseScope = scope
        advertiseJob = scope.launch {
            val selector = SelectorManager(IoDispatcher)
            advertiseSelector = selector
            val socket = runCatching {
                aSocket(selector).udp().bind(InetSocketAddress("0.0.0.0", 0)) {
                    broadcast = true
                }
            }.getOrNull()
            if (socket == null) {
                selector.close()
                advertiseSelector = null
                if (advertiseScope === scope) advertiseScope = null
                scope.cancel()
                return@launch
            }
            advertiseSocket = socket
            try {
                while (isActive) {
                    sendBeaconOnce(socket)
                    delay(COMIC_LAN_BEACON_INTERVAL_MS)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort UDP broadcaster
            } finally {
                runCatching { socket.close() }
                runCatching { selector.close() }
                if (advertiseSocket === socket) advertiseSocket = null
                if (advertiseSelector === selector) advertiseSelector = null
            }
        }
    }

    override fun notifyBeaconChanged() {
        val scope = advertiseScope ?: return
        val socket = advertiseSocket ?: return
        scope.launch {
            sendBeaconOnce(socket)
        }
    }

    override fun stopAdvertising() {
        activeBeaconProvider = null
        val scopeToCancel = advertiseScope
        val socketToClose = advertiseSocket
        val selectorToClose = advertiseSelector
        advertiseScope = null
        advertiseSocket = null
        advertiseSelector = null
        advertiseJob = null
        runCatching { socketToClose?.close() }
        runCatching { selectorToClose?.close() }
        scopeToCancel?.cancel()
    }

    private suspend fun sendBeaconOnce(socket: BoundDatagramSocket) {
        val beacon = activeBeaconProvider?.invoke() ?: return
        if (beacon.serverId.isBlank() || beacon.port !in 1..65535) return
        val bytes = runCatching {
            comicLanJson.encodeToString(ComicLanBeacon.serializer(), beacon).encodeToByteArray()
        }.getOrNull() ?: return
        if (bytes.size > COMIC_LAN_MAX_BEACON_BYTES) return

        val targets = buildSet {
            add("255.255.255.255")
            localIpProvider()?.let(::subnetBroadcastOf)?.let(::add)
            for (extra in extraTargetHosts) {
                if (extra.isNotBlank()) add(extra.trim())
            }
        }
        for (targetHost in targets) {
            runCatching {
                val packet = Buffer().apply { write(bytes, 0, bytes.size) }
                socket.send(Datagram(packet, InetSocketAddress(targetHost, discoveryPort)))
            }
        }
    }

    private suspend fun handleIncomingDatagram(datagram: Datagram, selfId: String) {
        val bytes = runCatching { datagram.packet.readByteArray() }.getOrNull() ?: return
        if (bytes.isEmpty() || bytes.size > COMIC_LAN_MAX_BEACON_BYTES) return
        val beacon = runCatching {
            comicLanJson.decodeFromString(ComicLanBeacon.serializer(), bytes.decodeToString())
        }.getOrNull() ?: return
        if (beacon.type != COMIC_LAN_BEACON_TYPE) return
        if (beacon.serverId.isBlank() || beacon.serverId == selfId) return
        if (beacon.port !in 1..65535) return

        val senderHost = (datagram.address as? InetSocketAddress)?.hostname
            ?.substringBefore('%')
            ?.trim()
            ?.takeIf {
                it.isNotEmpty() &&
                    it != "0.0.0.0" &&
                    it != "127.0.0.1" &&
                    it != "::1" &&
                    !it.equals("localhost", ignoreCase = true)
            }
        val resolvedHost = senderHost ?: beacon.host.trim().takeIf { it.isNotEmpty() } ?: return
        val now = clock.now().toEpochMilliseconds()
        val entry = DiscoveredComicLanServer(
            serverId = beacon.serverId,
            serverName = beacon.serverName.ifBlank { resolvedHost },
            host = resolvedHost,
            port = beacon.port,
            itemCount = beacon.itemCount.coerceAtLeast(0),
            sourceCount = beacon.sourceCount.coerceAtLeast(0),
            lastSeenAtMillis = now,
            catalogEtag = beacon.catalogEtag,
        )
        peersMutex.withLock {
            peersById[entry.serverId] = entry
            publishPeersLocked()
        }
    }

    private suspend fun pruneExpiredPeers() {
        val cutoff = clock.now().toEpochMilliseconds() - COMIC_LAN_PEER_EXPIRY_MS
        peersMutex.withLock {
            val expired = peersById.entries.filter { it.value.lastSeenAtMillis < cutoff }.map { it.key }
            if (expired.isNotEmpty()) {
                expired.forEach { peersById.remove(it) }
                publishPeersLocked()
            }
        }
    }

    private fun publishPeersLocked() {
        serversState.value = peersById.values.sortedWith(
            compareBy<DiscoveredComicLanServer> { it.serverName.lowercase() }.thenBy { it.host },
        )
    }

    private fun subnetBroadcastOf(ipv4: String): String? {
        val parts = ipv4.trim().split('.')
        if (parts.size != 4) return null
        val nums = parts.map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }
        if (nums[0] == 127) return null
        return "${nums[0]}.${nums[1]}.${nums[2]}.255"
    }
}
