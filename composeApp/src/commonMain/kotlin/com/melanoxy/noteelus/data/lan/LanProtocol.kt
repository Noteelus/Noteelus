package com.melanoxy.noteelus.data.lan

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val LAN_DISCOVERY_PORT = 41977
const val LAN_MULTICAST_GROUP = "239.255.77.77"
const val LAN_PROTOCOL_VERSION = 1
const val LAN_MAX_FRAME_BYTES = 16 * 1024 * 1024
const val LAN_ATTACHMENT_CHUNK_BYTES = 256 * 1024
const val LAN_MAX_ATTACHMENT_BYTES = 150 * 1024 * 1024

@Serializable
data class LanRoomAnnouncement(
    val roomUuid: String,
    val roomName: String,
    val accentColor: String? = null,
    val hostDeviceId: String,
)

@Serializable
data class LanBeacon(
    val v: Int = LAN_PROTOCOL_VERSION,
    val deviceId: String,
    val deviceName: String,
    val tcpPort: Int,
    val rooms: List<LanRoomAnnouncement> = emptyList(),
)

@Serializable
data class LanPeer(
    val deviceId: String,
    val deviceName: String,
    val host: String,
    val port: Int,
    val activeRooms: List<LanRoomAnnouncement> = emptyList(),
    val lastSeenMillis: Long = 0L,
)

@Serializable
data class LanRoomStatus(
    val roomUuid: String,
    val connectedPeerNames: List<String> = emptyList(),
) {
    val connectedCount: Int get() = connectedPeerNames.size
}

data class LanRemoteCursor(
    val deviceId: String,
    val deviceName: String,
    val roomUuid: String,
    val noteUuid: String,
    val selectionStart: Int,
    val selectionEnd: Int,
    val colorIndex: Int,
    val updatedAtMillis: Long,
)

fun lanPeerColorIndex(deviceId: String): Int =
    (deviceId.hashCode() and Int.MAX_VALUE) % 6

@Serializable
data class LanInvitePrompt(
    val roomUuid: String,
    val roomName: String,
    val accentColor: String? = null,
    val hostDeviceId: String,
    val hostDeviceName: String,
    val host: String,
    val port: Int,
)

@Serializable
data class LanContainerDto(
    val uuid: String,
    val name: String,
    val color: String,
    val position: Int,
    val updatedAtMillis: Long,
)

@Serializable
data class LanFolderDto(
    val uuid: String,
    val name: String,
    val containerUuid: String? = null,
    val position: Int,
    val updatedAtMillis: Long,
)

@Serializable
data class LanNoteDto(
    val uuid: String,
    val title: String,
    val content: String,
    val contentMd5: String,
    val folderUuid: String? = null,
    val containerUuid: String? = null,
    val position: Int,
    val updatedAtMillis: Long,
)

@Serializable
data class LanDeletedDto(
    val kind: String,
    val uuid: String,
    val deletedAtMillis: Long,
)

@Serializable
sealed interface LanMessage {
    @Serializable
    @SerialName("hello")
    data class Hello(
        val deviceId: String,
        val deviceName: String,
        val roomUuid: String,
        val roomName: String,
        val accentColor: String? = null,
        val tcpPort: Int = 0,
    ) : LanMessage

    @Serializable
    @SerialName("invite")
    data class Invite(
        val roomUuid: String,
        val roomName: String,
        val accentColor: String? = null,
        val hostDeviceId: String,
        val hostDeviceName: String,
        val hostTcpPort: Int,
    ) : LanMessage

    @Serializable
    @SerialName("snapshot_request")
    data class SnapshotRequest(
        val roomUuid: String,
    ) : LanMessage

    @Serializable
    @SerialName("snapshot")
    data class Snapshot(
        val roomUuid: String,
        val roomName: String,
        val accentColor: String? = null,
        val containers: List<LanContainerDto> = emptyList(),
        val folders: List<LanFolderDto> = emptyList(),
        val notes: List<LanNoteDto> = emptyList(),
        val deleted: List<LanDeletedDto> = emptyList(),
    ) : LanMessage

    @Serializable
    @SerialName("note_patch")
    data class NoteContentPatch(
        val roomUuid: String,
        val noteUuid: String,
        val title: String,
        val content: String,
        val baseContentMd5: String,
        val updatedAtMillis: Long,
        val senderDeviceId: String,
        val cursorStart: Int? = null,
        val cursorEnd: Int? = null,
        val senderDeviceName: String? = null,
    ) : LanMessage

    @Serializable
    @SerialName("cursor")
    data class NoteCursorUpdate(
        val roomUuid: String,
        val noteUuid: String? = null,
        val selectionStart: Int = 0,
        val selectionEnd: Int = 0,
        val contentMd5: String = "",
        val senderDeviceId: String,
        val senderDeviceName: String = "",
        val updatedAtMillis: Long = 0L,
    ) : LanMessage

    @Serializable
    @SerialName("structure_delta")
    data class SpaceStructureDelta(
        val roomUuid: String,
        val roomName: String,
        val accentColor: String? = null,
        val containers: List<LanContainerDto> = emptyList(),
        val folders: List<LanFolderDto> = emptyList(),
        val notes: List<LanNoteDto> = emptyList(),
        val deleted: List<LanDeletedDto> = emptyList(),
        val senderDeviceId: String,
    ) : LanMessage

    @Serializable
    @SerialName("att_request")
    data class AttachmentRequest(
        val roomUuid: String,
        val storedName: String,
    ) : LanMessage

    @Serializable
    @SerialName("att_chunk")
    data class AttachmentChunk(
        val roomUuid: String,
        val storedName: String,
        val chunkIndex: Int,
        val totalChunks: Int,
        val dataBase64: String,
    ) : LanMessage

    @Serializable
    @SerialName("att_unavailable")
    data class AttachmentUnavailable(
        val roomUuid: String,
        val storedName: String,
        val reason: String = "",
    ) : LanMessage

    @Serializable
    @SerialName("ping")
    data class Ping(val ts: Long) : LanMessage

    @Serializable
    @SerialName("pong")
    data class Pong(val ts: Long) : LanMessage
}

val lanJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
}

fun encodeLanMessage(message: LanMessage): ByteArray =
    lanJson.encodeToString(LanMessage.serializer(), message).encodeToByteArray()

fun decodeLanMessage(frame: ByteArray): LanMessage? = runCatching {
    lanJson.decodeFromString(LanMessage.serializer(), frame.decodeToString())
}.getOrNull()

fun encodeLanBeacon(beacon: LanBeacon): ByteArray =
    lanJson.encodeToString(LanBeacon.serializer(), beacon).encodeToByteArray()

fun decodeLanBeacon(bytes: ByteArray): LanBeacon? = runCatching {
    lanJson.decodeFromString(LanBeacon.serializer(), bytes.decodeToString())
}.getOrNull()
