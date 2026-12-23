package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.crypto.KEY_BYTES
import com.melanoxy.noteelus.core.crypto.NONCE_BYTES
import com.melanoxy.noteelus.core.crypto.TAG_BYTES
import com.melanoxy.noteelus.core.crypto.hkdfSha256
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.crypto.sameBytes
import com.melanoxy.noteelus.core.crypto.lock.pbkdf2HmacSha256
import com.melanoxy.noteelus.core.crypto.lock.secureRandomBytes
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.core.notee.NoteeKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

const val LAN_ROOM_KEYCHAIN_SERVICE = "noteelus-lan-rooms"
const val LAN_ROOM_PBKDF2_ITERATIONS = 100_000
private const val LAN_ROOM_KEY_BYTES = 32
private const val LAN_ROOM_SALT_BYTES = 16
private const val LAN_NONCE_BYTES = 16
private const val LAN_ENCRYPTED_FRAME_VERSION: Byte = 0x01
private const val LAN_ENCRYPTED_HEADER_BYTES = 9 // 1 byte version + 8 bytes big-endian sequence

/**
 * DI wrapper for the dedicated [NoteeKeyStore] storing LAN Space room credentials.
 */
class LanRoomKeyStore(val store: NoteeKeyStore)

@Serializable
data class LanRoomCredential(
    val roomUuid: String,
    val saltBase64: String,
    val iterations: Int,
    val keyBase64: String,
    val updatedAtMillis: Long = 0L,
) {
    fun keyBytes(): ByteArray = Base64.decode(keyBase64)
    fun saltBytes(): ByteArray = Base64.decode(saltBase64)
}

private fun roomCredentialKeyName(roomUuid: String): String =
    "lan-room-${roomUuid.lowercase()}"

internal fun loadLanRoomCredential(store: NoteeKeyStore, roomUuid: String): LanRoomCredential? {
    val raw = store.keyOf(roomCredentialKeyName(roomUuid))?.secret ?: return null
    return runCatching {
        lanJson.decodeFromString(LanRoomCredential.serializer(), raw)
    }.getOrNull()?.takeIf {
        it.roomUuid == roomUuid && it.iterations > 0 && it.keyBase64.isNotBlank() && it.saltBase64.isNotBlank()
    }
}

internal fun saveLanRoomCredential(store: NoteeKeyStore, credential: LanRoomCredential): Boolean {
    val encoded = lanJson.encodeToString(LanRoomCredential.serializer(), credential)
    return store.save(roomCredentialKeyName(credential.roomUuid), NoteeKey(host = "lan-room", secret = encoded))
}

internal fun deleteLanRoomCredential(store: NoteeKeyStore, roomUuid: String) {
    store.delete(roomCredentialKeyName(roomUuid))
}

internal fun deriveLanRoomCredential(
    roomUuid: String,
    password: String,
    salt: ByteArray = secureRandomBytes(LAN_ROOM_SALT_BYTES),
    iterations: Int = LAN_ROOM_PBKDF2_ITERATIONS,
    updatedAtMillis: Long = 0L,
): LanRoomCredential {
    val rawChars = password.toCharArray()
    val normalizedChars = platformCipherSuite()?.normalizer?.nfc(rawChars) ?: rawChars.copyOf()
    val normalizedPassword = try {
        normalizedChars.concatToString()
    } finally {
        rawChars.fill('\u0000')
        normalizedChars.fill('\u0000')
    }
    val domainSalt = salt + "noteelus-lan-room:$roomUuid".encodeToByteArray()
    val derived = pbkdf2HmacSha256(normalizedPassword, domainSalt, iterations, LAN_ROOM_KEY_BYTES)
    return try {
        LanRoomCredential(
            roomUuid = roomUuid,
            saltBase64 = Base64.encode(salt),
            iterations = iterations,
            keyBase64 = Base64.encode(derived),
            updatedAtMillis = updatedAtMillis,
        )
    } finally {
        derived.fill(0)
    }
}

internal fun generateLanNonceBase64(): String =
    Base64.encode(secureRandomBytes(LAN_NONCE_BYTES))

private fun computeLanAuthProofBytes(
    roomKey: ByteArray,
    role: String,
    roomUuid: String,
    deviceId: String,
    firstNonce: String,
    secondNonce: String,
): ByteArray? {
    val sha256 = platformCipherSuite()?.sha256 ?: return null
    val mac = sha256.hmac(roomKey)
    val payload = "noteelus-lan-auth-v1|$role|$roomUuid|$deviceId|$firstNonce|$secondNonce".encodeToByteArray()
    mac.update(payload)
    val out = ByteArray(32)
    mac.finish(out)
    return out
}

internal fun computeLanAuthProofBase64(
    roomKey: ByteArray,
    role: String,
    roomUuid: String,
    deviceId: String,
    firstNonce: String,
    secondNonce: String,
): String? = computeLanAuthProofBytes(roomKey, role, roomUuid, deviceId, firstNonce, secondNonce)
    ?.let { bytes ->
        try {
            Base64.encode(bytes)
        } finally {
            bytes.fill(0)
        }
    }

internal fun verifyLanAuthProof(
    roomKey: ByteArray,
    role: String,
    roomUuid: String,
    deviceId: String,
    firstNonce: String,
    secondNonce: String,
    candidateBase64: String?,
): Boolean {
    if (candidateBase64.isNullOrBlank()) return false
    val candidateBytes = runCatching { Base64.decode(candidateBase64) }.getOrNull() ?: return false
    val expectedBytes = computeLanAuthProofBytes(roomKey, role, roomUuid, deviceId, firstNonce, secondNonce)
        ?: return false
    return try {
        sameBytes(expectedBytes, candidateBytes)
    } finally {
        expectedBytes.fill(0)
    }
}

/**
 * Per-connection authenticated AES-256-GCM transport cipher for password-protected LAN rooms.
 */
internal class LanSessionCipher private constructor(
    private val sendKey: ByteArray,
    private val recvKey: ByteArray,
    private val roomUuid: String,
    private val isClient: Boolean,
) {
    private val suite = platformCipherSuite()!!
    private val sendMutex = Mutex()
    private var sendSeq: Long = 0L
    private var lastRecvSeq: Long = 0L

    private val sendPrefix = (if (isClient) "C2S\u0000" else "S2C\u0000").encodeToByteArray()
    private val recvPrefix = (if (isClient) "S2C\u0000" else "C2S\u0000").encodeToByteArray()
    private val aadPrefix = "noteelus-lan-frame-v1:$roomUuid".encodeToByteArray()

    suspend fun sendEncrypted(conn: LanConnection, plaintext: ByteArray) {
        sendMutex.withLock {
            sendSeq += 1L
            val seq = sendSeq
            val packet = ByteArray(LAN_ENCRYPTED_HEADER_BYTES + plaintext.size + TAG_BYTES)
            packet[0] = LAN_ENCRYPTED_FRAME_VERSION
            writeBigEndian8(packet, 1, seq)

            val nonce = ByteArray(NONCE_BYTES)
            sendPrefix.copyInto(nonce, destinationOffset = 0)
            writeBigEndian8(nonce, 4, seq)

            val aad = ByteArray(aadPrefix.size + LAN_ENCRYPTED_HEADER_BYTES)
            aadPrefix.copyInto(aad, destinationOffset = 0)
            packet.copyInto(aad, destinationOffset = aadPrefix.size, startIndex = 0, endIndex = LAN_ENCRYPTED_HEADER_BYTES)

            suite.aesGcm.seal(
                key = sendKey,
                nonce = nonce,
                associatedData = aad,
                input = plaintext,
                inputOffset = 0,
                inputLength = plaintext.size,
                output = packet,
                outputOffset = LAN_ENCRYPTED_HEADER_BYTES,
            )
            conn.send(packet)
        }
    }

    fun open(packet: ByteArray): ByteArray? {
        if (packet.size < LAN_ENCRYPTED_HEADER_BYTES + TAG_BYTES) return null
        if (packet[0] != LAN_ENCRYPTED_FRAME_VERSION) return null
        val seq = readBigEndian8(packet, 1)
        if (seq <= lastRecvSeq) return null

        val nonce = ByteArray(NONCE_BYTES)
        recvPrefix.copyInto(nonce, destinationOffset = 0)
        writeBigEndian8(nonce, 4, seq)

        val aad = ByteArray(aadPrefix.size + LAN_ENCRYPTED_HEADER_BYTES)
        aadPrefix.copyInto(aad, destinationOffset = 0)
        packet.copyInto(aad, destinationOffset = aadPrefix.size, startIndex = 0, endIndex = LAN_ENCRYPTED_HEADER_BYTES)

        val ciphertextLen = packet.size - LAN_ENCRYPTED_HEADER_BYTES
        val plaintext = ByteArray(ciphertextLen - TAG_BYTES)
        val ok = suite.aesGcm.open(
            key = recvKey,
            nonce = nonce,
            associatedData = aad,
            input = packet,
            inputOffset = LAN_ENCRYPTED_HEADER_BYTES,
            inputLength = ciphertextLen,
            output = plaintext,
            outputOffset = 0,
        )
        if (!ok) {
            plaintext.fill(0)
            return null
        }
        lastRecvSeq = seq
        return plaintext
    }

    companion object {
        fun create(
            roomKey: ByteArray,
            roomUuid: String,
            clientNonce: String,
            serverNonce: String,
            isClient: Boolean,
        ): LanSessionCipher? {
            val suite = platformCipherSuite() ?: return null
            val salt = runCatching {
                Base64.decode(clientNonce) + Base64.decode(serverNonce)
            }.getOrElse {
                "$clientNonce|$serverNonce".encodeToByteArray()
            }
            val c2sKey = hkdfSha256(
                sha256 = suite.sha256,
                ikm = roomKey,
                salt = salt,
                info = "noteelus-lan-c2s:$roomUuid".encodeToByteArray(),
                length = KEY_BYTES,
            )
            val s2cKey = hkdfSha256(
                sha256 = suite.sha256,
                ikm = roomKey,
                salt = salt,
                info = "noteelus-lan-s2c:$roomUuid".encodeToByteArray(),
                length = KEY_BYTES,
            )
            return LanSessionCipher(
                sendKey = if (isClient) c2sKey else s2cKey,
                recvKey = if (isClient) s2cKey else c2sKey,
                roomUuid = roomUuid,
                isClient = isClient,
            )
        }
    }
}

private fun writeBigEndian8(dst: ByteArray, offset: Int, value: Long) {
    for (i in 0 until 8) {
        dst[offset + i] = ((value ushr ((7 - i) * 8)) and 0xFFL).toByte()
    }
}

private fun readBigEndian8(src: ByteArray, offset: Int): Long {
    var result = 0L
    for (i in 0 until 8) {
        result = (result shl 8) or (src[offset + i].toLong() and 0xFFL)
    }
    return result
}
