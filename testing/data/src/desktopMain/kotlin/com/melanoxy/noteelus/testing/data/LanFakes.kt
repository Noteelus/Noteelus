package com.melanoxy.noteelus.testing.data

import com.melanoxy.noteelus.data.lan.LanConnection
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanRoomAnnouncement
import com.melanoxy.noteelus.data.lan.LanTransport
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlin.time.Clock
import kotlin.time.Instant

class FakeClock(var nowMillis: Long) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(nowMillis)
}

class InMemoryLanNetwork {
    private val transports = linkedMapOf<String, FakeLanTransport>()
    private val connections = mutableListOf<Pair<String, ChannelLanConnection>>()
    private val recordedFrames = mutableListOf<ByteArray>()

    @Synchronized
    fun clearRecordedFrames() {
        recordedFrames.clear()
    }

    @Synchronized
    fun recordedFramesSnapshot(): List<ByteArray> = recordedFrames.toList()

    @Synchronized
    fun recordFrame(frame: ByteArray) {
        recordedFrames += frame
    }

    // The devices these ids name are off the network: nobody sees or reaches them
    private var awayIds: Set<String> = emptySet()

    // Frames are taken by the sender's socket and never arrive, as when the Wi-Fi has just gone
    @Volatile
    var isLosingFrames = false

    @Synchronized
    fun setAway(vararg ids: String) {
        awayIds = ids.toSet()
        isLosingFrames = false
        val (cut, kept) = connections.partition { it.first in awayIds || it.second.peerId in awayIds }
        cut.forEach { (_, conn) -> conn.close() }
        connections.clear()
        connections += kept
        broadcastPeers()
    }

    @Synchronized
    fun register(transport: FakeLanTransport) {
        transports[transport.localDeviceId] = transport
        broadcastPeers()
    }

    @Synchronized
    fun broadcastPeers() {
        val now = System.currentTimeMillis()
        for ((id, target) in transports) {
            target.setPeers(
                transports.values
                    .filter { it.localDeviceId != id && it.isStarted && it.localDeviceId !in awayIds && id !in awayIds }
                    .map { peer ->
                        LanPeer(
                            deviceId = peer.localDeviceId,
                            deviceName = peer.localDeviceName,
                            host = peer.localDeviceId,
                            port = peer.tcpPort,
                            activeRooms = peer.currentRooms(),
                            lastSeenMillis = now,
                        )
                    }
            )
        }
    }

    @Synchronized
    fun dropAllConnections() {
        connections.forEach { (_, conn) -> conn.close() }
        connections.clear()
    }

    @Synchronized
    fun connect(host: String, port: Int, callerId: String = ""): Pair<LanConnection, LanConnection>? {
        val target = transports[host] ?: return null
        if (host in awayIds || callerId in awayIds) return null
        if (!target.isStarted || target.tcpPort != port) return null
        val aToB = Channel<ByteArray>(Channel.UNLIMITED)
        val bToA = Channel<ByteArray>(Channel.UNLIMITED)
        val clientSide = ChannelLanConnection("fake-$host", outbound = aToB, inbound = bToA, peerId = callerId, isLosing = ::isLosingFrames, onSend = ::recordFrame)
        val serverSide = ChannelLanConnection("fake-client", outbound = bToA, inbound = aToB, peerId = callerId, isLosing = ::isLosingFrames, onSend = ::recordFrame)
        connections += host to serverSide
        connections += host to clientSide
        target.acceptIncoming(serverSide)
        return clientSide to serverSide
    }

    private class ChannelLanConnection(
        override val remoteHost: String,
        private val outbound: Channel<ByteArray>,
        private val inbound: Channel<ByteArray>,
        val peerId: String,
        private val isLosing: () -> Boolean,
        private val onSend: (ByteArray) -> Unit = {},
    ) : LanConnection {
        override val incoming: Flow<ByteArray> = inbound.receiveAsFlow()
        override suspend fun send(frame: ByteArray) {
            // As a socket does, which writes in withContext
            currentCoroutineContext().ensureActive()
            onSend(frame)
            if (isLosing()) return
            outbound.send(frame)
        }

        override fun close() {
            outbound.close()
            inbound.close()
        }
    }
}

class FakeLanTransport(
    private val network: InMemoryLanNetwork,
    override val localDeviceId: String,
    override val localDeviceName: String,
    override val tcpPort: Int,
) : LanTransport {
    override val isSupported: Boolean = true
    var isStarted: Boolean = false
        private set

    private var roomsProvider: () -> List<LanRoomAnnouncement> = { emptyList() }
    private val peersState = MutableStateFlow<List<LanPeer>>(emptyList())
    override val discoveredPeers: StateFlow<List<LanPeer>> = peersState.asStateFlow()
    private val incomingFlow = MutableSharedFlow<LanConnection>(extraBufferCapacity = 32)
    override val incomingConnections: SharedFlow<LanConnection> = incomingFlow.asSharedFlow()

    override fun start(roomsProvider: () -> List<LanRoomAnnouncement>) {
        this.roomsProvider = roomsProvider
        isStarted = true
        network.register(this)
    }

    override fun stop() {
        isStarted = false
        network.broadcastPeers()
    }

    override fun notifyRoomsChanged() {
        network.broadcastPeers()
    }

    fun currentRooms(): List<LanRoomAnnouncement> = roomsProvider()
    fun setPeers(peers: List<LanPeer>) {
        peersState.value = peers
    }

    fun acceptIncoming(conn: LanConnection) {
        incomingFlow.tryEmit(conn)
    }

    override suspend fun connect(host: String, port: Int): LanConnection? {
        return network.connect(host, port, localDeviceId)?.first
    }
}
