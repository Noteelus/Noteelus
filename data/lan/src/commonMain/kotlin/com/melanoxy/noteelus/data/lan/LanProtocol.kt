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
// What one transfer may put into a note: its files go to the sync and the backups from there. A
// transfer to the disk has no limit but the room left
const val LAN_MAX_DIRECT_TOTAL_BYTES = 500L * 1024 * 1024
const val LAN_MAX_DIRECT_FILE_COUNT = 50

@Serializable
enum class LanDirectKind {
    FILE,
    NOTE,
}

@Serializable
data class LanDirectFileMeta(
    val fileId: String,
    val displayName: String,
    val storedName: String? = null,
    val sizeBytes: Long,
)

fun List<LanDirectFileMeta>.fitInANote(): Boolean =
    all { it.sizeBytes <= LAN_MAX_ATTACHMENT_BYTES } && sumOf { it.sizeBytes } <= LAN_MAX_DIRECT_TOTAL_BYTES

@Serializable
data class LanRoomAnnouncement(
    val roomUuid: String,
    val roomName: String,
    val accentColor: String? = null,
    val hostDeviceId: String,
    val requiresPassword: Boolean = false,
    val roomMetaUpdatedAtMillis: Long = 0L,
    val passwordUpdatedAtMillis: Long = 0L,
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
    val requiresPassword: Boolean = false,
    val roomMetaUpdatedAtMillis: Long = 0L,
)

@Serializable
data class LanRoomAuthRequired(
    val roomUuid: String,
    val roomName: String,
    val peerDeviceId: String,
    val peerDeviceName: String,
    val peerHost: String,
    val peerPort: Int,
    val saltBase64: String,
    val iterations: Int,
)

sealed interface LanJoinResult {
    data class Joined(val spaceId: Long, val roomName: String) : LanJoinResult
    data object WrongPassword : LanJoinResult
    data object PeerUnreachable : LanJoinResult
    data object Failed : LanJoinResult
}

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
data class LanComicStateDto(
    val storedName: String,
    val currentPage: Int = 0,
    val pageCount: Int = 0,
    val isRead: Boolean = false,
    val lastReadAt: Long = 0L,
    val bookmarks: List<Int> = emptyList(),
    val isComicPdf: Boolean = false,
    val titleOverride: String? = null,
    val seriesOverride: String? = null,
    val issueNumberOverride: String? = null,
    val readingDirectionOverride: String? = null,
    val doublePageOffsetOverride: Int? = null,
    val isFavorite: Boolean = false,
    val summaryOverride: String? = null,
    val writerOverride: String? = null,
    val pencillerOverride: String? = null,
    val publisherOverride: String? = null,
    val yearOverride: Int? = null,
    val genreOverride: String? = null,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class LanComicActivityDto(
    val dateIso: String,
    val deviceId: String,
    val pagesRead: Int = 0,
    val volumesFinished: Int = 0,
    val updatedAt: Long = 0L,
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
        val clientNonce: String? = null,
        val requiresPassword: Boolean = false,
        val verifyOnly: Boolean = false,
        val roomMetaUpdatedAtMillis: Long = 0L,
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
        val requiresPassword: Boolean = false,
        val roomMetaUpdatedAtMillis: Long = 0L,
    ) : LanMessage

    @Serializable
    @SerialName("auth_challenge")
    data class AuthChallenge(
        val roomUuid: String,
        val serverNonce: String,
        val saltBase64: String,
        val iterations: Int,
        val passwordUpdatedAtMillis: Long = 0L,
    ) : LanMessage

    @Serializable
    @SerialName("auth_response")
    data class AuthResponse(
        val roomUuid: String,
        val proofBase64: String,
        val clientNonce: String,
    ) : LanMessage

    @Serializable
    @SerialName("auth_result")
    data class AuthResult(
        val roomUuid: String,
        val accepted: Boolean,
        val serverProofBase64: String? = null,
        val reason: String? = null,
        val roomName: String? = null,
        val accentColor: String? = null,
        val roomMetaUpdatedAtMillis: Long = 0L,
    ) : LanMessage

    @Serializable
    @SerialName("room_security")
    data class RoomSecurityUpdate(
        val roomUuid: String,
        val requiresPassword: Boolean,
        val updatedAtMillis: Long,
        val senderDeviceId: String,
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
        val roomMetaUpdatedAtMillis: Long = 0L,
        val comicStates: List<LanComicStateDto> = emptyList(),
        val comicActivity: List<LanComicActivityDto> = emptyList(),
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
        val roomMetaUpdatedAtMillis: Long = 0L,
        val comicStates: List<LanComicStateDto> = emptyList(),
        val comicActivity: List<LanComicActivityDto> = emptyList(),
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

    @Serializable
    @SerialName("semantic_query_req")
    data class SemanticQueryRequest(
        val requestId: String,
        val query: String,
    ) : LanMessage

    @Serializable
    @SerialName("semantic_query_res")
    data class SemanticQueryResponse(
        val requestId: String,
        val modelVersion: String? = null,
        val vectorB64: String? = null,
    ) : LanMessage

    @Serializable
    @SerialName("direct_offer")
    data class DirectOffer(
        val transferId: String,
        val senderDeviceId: String,
        val senderDeviceName: String,
        val kind: LanDirectKind,
        val noteTitle: String? = null,
        val files: List<LanDirectFileMeta> = emptyList(),
        val totalBytes: Long = 0L,
    ) : LanMessage

    @Serializable
    @SerialName("direct_response")
    data class DirectResponse(
        val transferId: String,
        val accepted: Boolean,
        val reason: String? = null,
    ) : LanMessage

    @Serializable
    @SerialName("direct_note_payload")
    data class DirectNotePayload(
        val transferId: String,
        val title: String,
        val content: String,
    ) : LanMessage

    @Serializable
    @SerialName("direct_file_chunk")
    data class DirectFileChunk(
        val transferId: String,
        val fileId: String,
        val chunkIndex: Int,
        val totalChunks: Int,
        val dataBase64: String,
    ) : LanMessage

    @Serializable
    @SerialName("direct_complete")
    data class DirectComplete(
        val transferId: String,
        val ok: Boolean,
        val error: String? = null,
    ) : LanMessage

    @Serializable
    @SerialName("direct_cancel")
    data class DirectCancel(
        val transferId: String,
        val reason: String? = null,
    ) : LanMessage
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

internal fun LanComicStateDto.toComicDto() =
    com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto(
        storedName = storedName,
        currentPage = currentPage,
        pageCount = pageCount,
        isRead = isRead,
        lastReadAt = lastReadAt,
        bookmarks = bookmarks,
        isComicPdf = isComicPdf,
        titleOverride = titleOverride,
        seriesOverride = seriesOverride,
        issueNumberOverride = issueNumberOverride,
        readingDirectionOverride = readingDirectionOverride,
        doublePageOffsetOverride = doublePageOffsetOverride,
        isFavorite = isFavorite,
        summaryOverride = summaryOverride,
        writerOverride = writerOverride,
        pencillerOverride = pencillerOverride,
        publisherOverride = publisherOverride,
        yearOverride = yearOverride,
        genreOverride = genreOverride,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

internal fun com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto.toLanComicDto() =
    LanComicStateDto(
        storedName = storedName,
        currentPage = currentPage,
        pageCount = pageCount,
        isRead = isRead,
        lastReadAt = lastReadAt,
        bookmarks = bookmarks,
        isComicPdf = isComicPdf,
        titleOverride = titleOverride,
        seriesOverride = seriesOverride,
        issueNumberOverride = issueNumberOverride,
        readingDirectionOverride = readingDirectionOverride,
        doublePageOffsetOverride = doublePageOffsetOverride,
        isFavorite = isFavorite,
        summaryOverride = summaryOverride,
        writerOverride = writerOverride,
        pencillerOverride = pencillerOverride,
        publisherOverride = publisherOverride,
        yearOverride = yearOverride,
        genreOverride = genreOverride,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

internal fun LanComicActivityDto.toComicActivityDto() =
    com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingActivityDto(
        dateIso = dateIso,
        deviceId = deviceId,
        pagesRead = pagesRead,
        volumesFinished = volumesFinished,
        updatedAt = updatedAt,
    )

internal fun com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingActivityDto.toLanComicActivityDto() =
    LanComicActivityDto(
        dateIso = dateIso,
        deviceId = deviceId,
        pagesRead = pagesRead,
        volumesFinished = volumesFinished,
        updatedAt = updatedAt,
    )
