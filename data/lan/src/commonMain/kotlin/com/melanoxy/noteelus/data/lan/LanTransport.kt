package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Framed bidirectional connection to a LAN peer (one TCP socket in production, in-memory channel in tests).
 */
interface LanConnection {
    val remoteHost: String
    val incoming: Flow<ByteArray>
    suspend fun send(frame: ByteArray)

    // How long the other side may say nothing before it is taken for gone; 0 for as long as it
    // likes. A space's two sides ping each other, a direct transfer's do not
    fun allowSilence(millis: Int) {}
    fun close()
}

/**
 * Platform transport handling LAN peer discovery (UDP multicast/broadcast) and TCP socket connections.
 */
interface LanTransport {
    val isSupported: Boolean
    val localDeviceId: String
    val localDeviceName: String
    val tcpPort: Int
    val discoveredPeers: StateFlow<List<LanPeer>>
    val incomingConnections: SharedFlow<LanConnection>

    fun start(roomsProvider: () -> List<LanRoomAnnouncement>)
    fun stop()
    fun notifyRoomsChanged()
    suspend fun connect(host: String, port: Int): LanConnection?
}

object UnavailableLanTransport : LanTransport {
    override val isSupported: Boolean = false
    override val localDeviceId: String = "unavailable"
    override val localDeviceName: String = "Noteelus"
    override val tcpPort: Int = 0
    private val peers = MutableStateFlow<List<LanPeer>>(emptyList())
    override val discoveredPeers: StateFlow<List<LanPeer>> = peers.asStateFlow()
    private val connections = MutableSharedFlow<LanConnection>()
    override val incomingConnections: SharedFlow<LanConnection> = connections.asSharedFlow()

    override fun start(roomsProvider: () -> List<LanRoomAnnouncement>) {}
    override fun stop() {}
    override fun notifyRoomsChanged() {}
    override suspend fun connect(host: String, port: Int): LanConnection? = null
}
