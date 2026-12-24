package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.common.DeviceSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlin.uuid.Uuid

private const val LAN_DEVICE_ID_KEY = "lan.device.id"
private const val PEER_EXPIRY_MILLIS = 7_500L
private const val BEACON_INTERVAL_MILLIS = 2_000L
private const val BROADCAST_CACHE_TTL_NANOS = 30_000_000_000L

class DesktopLanTransport(
    settings: DeviceSettings,
    private val scope: CoroutineScope,
    private val enableUdpDiscovery: Boolean = true,
) : LanTransport {

    override val isSupported: Boolean = true

    override val localDeviceId: String = settings.string(LAN_DEVICE_ID_KEY)?.takeIf { it.isNotBlank() }
        ?: Uuid.random().toString().also { settings.setString(LAN_DEVICE_ID_KEY, it) }

    override val localDeviceName: String = runCatching {
        InetAddress.getLocalHost().hostName
            .substringBefore('.')
            .trim()
            .takeIf { it.isNotBlank() && it != "localhost" }
    }.getOrNull() ?: "Desktop"

    @Volatile
    override var tcpPort: Int = 0
        private set

    private val peersState = MutableStateFlow<List<LanPeer>>(emptyList())
    override val discoveredPeers: StateFlow<List<LanPeer>> = peersState.asStateFlow()

    private val incomingConnFlow = MutableSharedFlow<LanConnection>(extraBufferCapacity = 32)
    override val incomingConnections: SharedFlow<LanConnection> = incomingConnFlow.asSharedFlow()

    private val peersByDeviceId = ConcurrentHashMap<String, LanPeer>()

    @Volatile
    private var roomsProvider: () -> List<LanRoomAnnouncement> = { emptyList() }

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var beaconSocket: DatagramSocket? = null

    private val jobs = mutableListOf<Job>()
    private var started = false

    @Volatile
    private var cachedBroadcastAddresses: List<InetAddress> = emptyList()
    @Volatile
    private var broadcastCacheUpdatedNanos: Long = 0L

    override fun start(roomsProvider: () -> List<LanRoomAnnouncement>) {
        if (started) return
        started = true
        this.roomsProvider = roomsProvider

        val server = runCatching { ServerSocket(0) }.getOrNull()
        if (server != null) {
            serverSocket = server
            tcpPort = server.localPort
            jobs += scope.launch(Dispatchers.IO) {
                while (isActive && !server.isClosed) {
                    val client = runCatching { server.accept() }.getOrNull() ?: break
                    val conn = SocketLanConnection(client)
                    if (!incomingConnFlow.tryEmit(conn)) {
                        runCatching { client.close() }
                    }
                }
            }
        }

        if (enableUdpDiscovery) {
            jobs += scope.launch(Dispatchers.IO) { runUdpListenerLoop() }
            jobs += scope.launch(Dispatchers.IO) { runUdpBeaconLoop() }
            jobs += scope.launch(Dispatchers.Default) {
                while (isActive) {
                    delay(2_000L)
                    pruneExpiredPeers()
                }
            }
        }
    }

    override fun stop() {
        started = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { beaconSocket?.close() }
        beaconSocket = null
        jobs.forEach { it.cancel() }
        jobs.clear()
        tcpPort = 0
    }

    override fun notifyRoomsChanged() {
        if (!started || !enableUdpDiscovery) return
        scope.launch(Dispatchers.IO) { sendBeaconOnce() }
    }

    override suspend fun connect(host: String, port: Int): LanConnection? = withContext(Dispatchers.IO) {
        if (port !in 1..65535 || host.isBlank()) return@withContext null
        runCatching {
            val socket = Socket()
            socket.connect(InetSocketAddress(host, port), 3_000)
            SocketLanConnection(socket)
        }.getOrNull()
    }

    private suspend fun runUdpListenerLoop() {
        val group = runCatching { InetAddress.getByName(LAN_MULTICAST_GROUP) }.getOrNull()
        var socket: DatagramSocket? = null
        try {
            val mcast = runCatching {
                MulticastSocket(null).apply {
                    reuseAddress = true
                    soTimeout = 1_500
                    bind(InetSocketAddress(LAN_DISCOVERY_PORT))
                    if (group != null) {
                        val interfaces = activeLanInterfaces()
                        if (interfaces.isEmpty()) {
                            runCatching {
                                @Suppress("DEPRECATION")
                                joinGroup(group)
                            }
                        } else {
                            interfaces.forEach { iface ->
                                runCatching { joinGroup(InetSocketAddress(group, LAN_DISCOVERY_PORT), iface) }
                            }
                        }
                    }
                }
            }.getOrNull()
            socket = mcast ?: DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1_500
                bind(InetSocketAddress(LAN_DISCOVERY_PORT))
            }
            val buf = ByteArray(16_384)
            while (coroutineScopeIsActive()) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val payload = packet.data.copyOfRange(packet.offset, packet.offset + packet.length)
                val beacon = decodeLanBeacon(payload) ?: continue
                if (beacon.deviceId == localDeviceId) continue
                if (beacon.tcpPort !in 1..65535) continue
                val remoteHost = packet.address?.hostAddress?.takeIf { it.isNotBlank() } ?: continue
                val now = Clock.System.now().toEpochMilliseconds()
                val peer = LanPeer(
                    deviceId = beacon.deviceId,
                    deviceName = beacon.deviceName.ifBlank { remoteHost },
                    host = remoteHost,
                    port = beacon.tcpPort,
                    activeRooms = beacon.rooms,
                    lastSeenMillis = now,
                )
                if (peersByDeviceId.containsKey(peer.deviceId) || peersByDeviceId.size < 128) {
                    peersByDeviceId[peer.deviceId] = peer
                    publishPeers()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Best-effort UDP listener: discovery stays optional if firewall blocks UDP.
        } finally {
            runCatching { socket?.close() }
        }
    }

    private suspend fun runUdpBeaconLoop() {
        val sock = runCatching {
            DatagramSocket().apply { broadcast = true }
        }.getOrNull() ?: return
        beaconSocket = sock
        try {
            while (coroutineScopeIsActive()) {
                sendBeaconOnce(sock)
                delay(BEACON_INTERVAL_MILLIS)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            runCatching { sock.close() }
        }
    }

    private fun sendBeaconOnce(existingSocket: DatagramSocket? = null) {
        val port = tcpPort
        if (port !in 1..65535) return
        val sock = existingSocket ?: beaconSocket ?: return
        val beacon = LanBeacon(
            v = LAN_PROTOCOL_VERSION,
            deviceId = localDeviceId,
            deviceName = localDeviceName,
            tcpPort = port,
            rooms = roomsProvider(),
        )
        val payload = encodeLanBeacon(beacon)
        runCatching {
            val group = InetAddress.getByName(LAN_MULTICAST_GROUP)
            sock.send(DatagramPacket(payload, payload.size, group, LAN_DISCOVERY_PORT))
        }
        for (bcast in activeBroadcastAddresses()) {
            runCatching {
                sock.send(DatagramPacket(payload, payload.size, bcast, LAN_DISCOVERY_PORT))
            }.onFailure {
                broadcastCacheUpdatedNanos = 0L
            }
        }
    }

    private fun pruneExpiredPeers() {
        val cutoff = Clock.System.now().toEpochMilliseconds() - PEER_EXPIRY_MILLIS
        var changed = false
        val iterator = peersByDeviceId.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value.lastSeenMillis < cutoff) {
                iterator.remove()
                changed = true
            }
        }
        if (changed) publishPeers()
    }

    private fun publishPeers() {
        peersState.value = peersByDeviceId.values.sortedBy { it.deviceName.lowercase() }
    }

    private fun coroutineScopeIsActive(): Boolean = started && !Thread.currentThread().isInterrupted

    private fun activeLanInterfaces(): List<NetworkInterface> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { iface ->
            iface.isUp && !iface.isLoopback && iface.supportsMulticast()
        }
    }.getOrDefault(emptyList())

    private fun activeBroadcastAddresses(): List<InetAddress> {
        val now = System.nanoTime()
        val cached = cachedBroadcastAddresses
        if (cached.isNotEmpty() && now - broadcastCacheUpdatedNanos < BROADCAST_CACHE_TTL_NANOS) {
            return cached
        }
        return runCatching {
            val addrs = linkedSetOf<InetAddress>()
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .forEach { iface ->
                    iface.interfaceAddresses.forEach { ifAddr ->
                        val bcast = ifAddr.broadcast
                        if (bcast != null && ifAddr.address is Inet4Address) {
                            addrs += bcast
                        }
                    }
                }
            addrs += InetAddress.getByName("255.255.255.255")
            addrs.toList()
        }.getOrDefault(emptyList()).also {
            cachedBroadcastAddresses = it
            broadcastCacheUpdatedNanos = now
        }
    }
}

private class SocketLanConnection(
    private val socket: Socket,
) : LanConnection {

    init {
        runCatching { socket.tcpNoDelay = true }
        runCatching { socket.keepAlive = true }
        runCatching { socket.soTimeout = 30_000 }
    }

    override val remoteHost: String = socket.inetAddress?.hostAddress.orEmpty()
    private val sendMutex = Mutex()
    private val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

    override val incoming: Flow<ByteArray> = flow {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        try {
            while (true) {
                val length = try {
                    input.readInt()
                } catch (_: EOFException) {
                    break
                }
                if (length <= 0 || length > LAN_MAX_FRAME_BYTES) break
                val buffer = ByteArray(minOf(length, 65_536))
                val out = java.io.ByteArrayOutputStream(minOf(length, 65_536))
                var remaining = length
                while (remaining > 0) {
                    val toRead = minOf(remaining, buffer.size)
                    input.readFully(buffer, 0, toRead)
                    out.write(buffer, 0, toRead)
                    remaining -= toRead
                }
                emit(out.toByteArray())
            }
        } catch (_: Exception) {
            // Socket closed or EOF
        } finally {
            close()
        }
    }

    override suspend fun send(frame: ByteArray) {
        if (frame.size > LAN_MAX_FRAME_BYTES) return
        withContext(Dispatchers.IO) {
            sendMutex.withLock {
                if (socket.isClosed) {
                    throw java.io.IOException("LAN socket closed")
                }
                try {
                    output.writeInt(frame.size)
                    output.write(frame)
                    output.flush()
                } catch (e: Exception) {
                    close()
                    throw e
                }
            }
        }
    }

    // Takes effect at the next frame waited for
    override fun allowSilence(millis: Int) {
        runCatching { socket.soTimeout = millis }
    }

    override fun close() {
        runCatching { socket.close() }
    }
}
