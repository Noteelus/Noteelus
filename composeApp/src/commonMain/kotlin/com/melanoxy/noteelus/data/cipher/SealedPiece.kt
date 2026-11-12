package com.melanoxy.noteelus.data.cipher

import kotlin.concurrent.Volatile
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// A sealed piece: the format byte, a fresh random nonce, then what AES-GCM gives (the ciphertext and
// its tag). Its associated data, noteelus/1/<container uuid>/<kind>/<item uuid>, is never stored: the
// reader rebuilds it from where it found the piece, so a piece moved to another note, kind or
// container is refused, not read in the wrong place
internal const val PIECE_FORMAT = 1
internal const val PIECE_OVERHEAD = 1 + NONCE_BYTES + TAG_BYTES

// What a sealed piece is, in its associated data
enum class PieceKind(internal val label: String) {
    NoteHead("note-head"),
    NoteBody("note-body"),
    FolderHead("folder-head"),
    File("file"),
}

// What opening a sealed piece gives. Never an exception: one could carry what it was about into a log
sealed interface PieceOpening {
    // The opened bytes; the caller wipes them once read, where it can
    class Opened(val bytes: ByteArray) : PieceOpening {
        override fun toString() = "Opened(${bytes.size} bytes)"
    }

    // Changed, cut, moved from another item, kind or container, or sealed under another key
    data object Damaged : PieceOpening

    // Sealed by a later Noteelus: it is left as it is, never written over
    data object NewerFormat : PieceOpening
}

// A container's key, open: its 32 bytes in memory only. After wipe() nothing seals or opens with it.
// Java keeps copies of its own while a cipher runs (SecretKeySpec, AES's round keys), which nothing
// can wipe: they go with the garbage collector. The lock must not wipe a key while a seal runs on
// another thread; if it ever does, that seal throws instead of giving a piece sealed under zeros
class ContainerKey internal constructor(val containerUuid: String, bytes: ByteArray) {
    private val key = bytes

    @Volatile
    private var wiped = false

    val isWiped: Boolean get() = wiped

    // A wiped key is 32 zeros, which AES would take as a key. The flag is read before the bytes are
    // used and again after: wipe() sets it before it zeroes them, so a second read that still finds
    // it clear proves the bytes were whole when they were used
    internal fun <T> withBytes(use: (ByteArray) -> T): T {
        checkWhole()
        val result = use(key)
        checkWhole()
        return result
    }

    // For the tests, which compare keys
    internal fun bytes(): ByteArray {
        checkWhole()
        return key
    }

    private fun checkWhole() = check(!wiped) { "the container key was wiped" }

    fun wipe() {
        wiped = true
        key.fill(0)
    }

    override fun toString() = "ContainerKey($containerUuid)"
}

// The uuid as every device writes it, lower case with dashes. A uuid is checked so that no part of
// the associated data can hold a « / » and read as two
@OptIn(ExperimentalUuidApi::class)
internal fun canonicalUuid(uuid: String): String =
    try {
        Uuid.parse(uuid).toString()
    } catch (_: IllegalArgumentException) {
        // Says nothing of the text given
        throw IllegalArgumentException("not a uuid")
    }

internal fun pieceAssociatedData(containerUuid: String, kind: String, itemUuid: String): ByteArray =
    "noteelus/$PIECE_FORMAT/$containerUuid/$kind/$itemUuid".encodeToByteArray()

// The associated data of a key file's wraps: noteelus/1/<container uuid>/key-password or key-recovery
internal fun wrapAssociatedData(containerUuid: String, wrap: String): ByteArray =
    "noteelus/$PIECE_FORMAT/$containerUuid/$wrap".encodeToByteArray()

internal fun sealPiece(suite: CipherSuite, key: ByteArray, associatedData: ByteArray, plain: ByteArray): ByteArray {
    val nonce = suite.random.nextBytes(NONCE_BYTES)
    check(nonce.size == NONCE_BYTES) { "the random source gave a nonce of another size" }
    val sealed = ByteArray(PIECE_OVERHEAD + plain.size)
    sealed[0] = PIECE_FORMAT.toByte()
    nonce.copyInto(sealed, 1)
    suite.aesGcm.seal(key, nonce, associatedData, plain, 0, plain.size, sealed, 1 + NONCE_BYTES)
    return sealed
}

internal fun openPiece(suite: CipherSuite, key: ByteArray, associatedData: ByteArray, sealed: ByteArray): PieceOpening {
    if (sealed.isEmpty()) return PieceOpening.Damaged
    val format = sealed[0].toInt() and 0xFF
    if (format > PIECE_FORMAT) return PieceOpening.NewerFormat
    if (format != PIECE_FORMAT || sealed.size < PIECE_OVERHEAD) return PieceOpening.Damaged
    val nonce = sealed.copyOfRange(1, 1 + NONCE_BYTES)
    val plain = ByteArray(sealed.size - PIECE_OVERHEAD)
    val start = 1 + NONCE_BYTES
    if (suite.aesGcm.open(key, nonce, associatedData, sealed, start, sealed.size - start, plain, 0)) return PieceOpening.Opened(plain)
    plain.fill(0)
    return PieceOpening.Damaged
}
