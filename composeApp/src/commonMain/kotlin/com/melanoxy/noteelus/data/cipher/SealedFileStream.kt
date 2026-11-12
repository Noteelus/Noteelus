package com.melanoxy.noteelus.data.cipher

// A sealed attachment, streamed in chunks as Tink's AES-GCM-HKDF streaming does, so that a large
// video is never whole in memory, on a phone either:
//
//   header   "NEF1", the format byte 1, a 16-byte random salt, a 7-byte random nonce prefix (28 bytes)
//   chunks   each 64 KiB of the file sealed by AES-GCM: 65 536 + 16 bytes, the last one shorter
//
// The file key is HKDF-SHA-256 of the container key, the salt, and as info the file's associated
// data noteelus/1/<container uuid>/file/<file uuid>: a key per file keeps nonces apart however many
// files there are, and a file moved to another uuid or container opens under another key. A chunk's
// nonce is the prefix, its number (4 bytes, big-endian) and 1 for the last chunk, 0 before; its
// associated data is the header followed by the file's. A file cut, reordered or extended is refused.
// An empty file is the header and one empty last chunk, its 16-byte tag

// Where a file is read from: as java.io.InputStream.read, -1 at the end
fun interface ByteSource {
    fun read(buffer: ByteArray, offset: Int, length: Int): Int
}

// Where it is written to: as java.io.OutputStream.write
fun interface ByteSink {
    fun write(buffer: ByteArray, offset: Int, length: Int)
}

// Where an opened file is written. The chunks are opened one by one and each is checked before its
// bytes are written, but a cut file shows only at its end: until Opened comes back, what the sink
// holds is the start of a file nobody vouches for. So the sink says how to throw itself away, and
// the cipher calls discard() itself on every refusal and on every exception, the source's and the
// sink's own included: delete the file, empty the buffer, show nothing of it
interface OpenedFileSink : ByteSink {
    fun discard()
}

// What opening a sealed file gives. On Damaged and NewerFormat the sink was discarded
sealed interface FileOpening {
    class Opened(val size: Long) : FileOpening {
        override fun toString() = "Opened($size bytes)"
    }

    data object Damaged : FileOpening

    data object NewerFormat : FileOpening
}

internal const val CHUNK_BYTES = 64 * 1024
internal const val SEALED_CHUNK_BYTES = CHUNK_BYTES + TAG_BYTES
private val MAGIC = "NEF1".encodeToByteArray()
private const val FILE_FORMAT = 1
private const val FILE_SALT_BYTES = 16
private const val PREFIX_BYTES = 7
internal const val FILE_HEADER_BYTES = 4 + 1 + FILE_SALT_BYTES + PREFIX_BYTES

// The 4 bytes of a chunk's number allow 2^32 chunks, 256 TiB
private const val MAX_CHUNKS = 1L shl 32

// The buffers one stream holds, each made once: a chunk and one byte to see whether another comes,
// and the chunk sealed or opened. Nothing else of the file is kept
internal const val SEAL_BUFFER_BYTES = (CHUNK_BYTES + 1) + SEALED_CHUNK_BYTES
internal const val OPEN_BUFFER_BYTES = (SEALED_CHUNK_BYTES + 1) + CHUNK_BYTES

internal fun sealFileStream(suite: CipherSuite, containerKey: ContainerKey, binding: ByteArray, from: ByteSource, to: ByteSink) {
    val salt = suite.random.nextBytes(FILE_SALT_BYTES)
    val prefix = suite.random.nextBytes(PREFIX_BYTES)
    check(salt.size == FILE_SALT_BYTES && prefix.size == PREFIX_BYTES) { "the random source gave a salt or a prefix of another size" }
    val header = MAGIC + byteArrayOf(FILE_FORMAT.toByte()) + salt + prefix
    // Derived once, from a key checked whole before and after: no chunk is ever sealed under zeros
    val fileKey = containerKey.withBytes { derivedKey(suite, it, salt, binding) }
    val associatedData = header + binding
    val plain = ByteArray(CHUNK_BYTES + 1)
    val sealed = ByteArray(SEALED_CHUNK_BYTES)
    val nonce = ByteArray(NONCE_BYTES)
    try {
        to.write(header, 0, header.size)
        var held = 0
        var index = 0L
        while (true) {
            held = fill(from, plain, held, CHUNK_BYTES + 1)
            // The byte beyond a whole chunk says another chunk follows
            val last = held <= CHUNK_BYTES
            val length = if (last) held else CHUNK_BYTES
            check(index < MAX_CHUNKS) { "the file is too large to seal" }
            chunkNonce(prefix, index, last, nonce)
            suite.aesGcm.seal(fileKey, nonce, associatedData, plain, 0, length, sealed, 0)
            to.write(sealed, 0, length + TAG_BYTES)
            if (last) return
            plain[0] = plain[CHUNK_BYTES]
            held = 1
            index++
        }
    } finally {
        fileKey.fill(0)
        plain.fill(0)
    }
}

// Does not discard: ContainerCipher.openFile, the only caller, does
internal fun openFileStream(suite: CipherSuite, containerKey: ContainerKey, binding: ByteArray, from: ByteSource, to: ByteSink): FileOpening {
    val header = ByteArray(FILE_HEADER_BYTES)
    val got = fill(from, header, 0, FILE_HEADER_BYTES)
    if (got < MAGIC.size + 1 || !header.copyOf(MAGIC.size).contentEquals(MAGIC)) return FileOpening.Damaged
    val format = header[MAGIC.size].toInt() and 0xFF
    if (format > FILE_FORMAT) return FileOpening.NewerFormat
    if (format != FILE_FORMAT || got < FILE_HEADER_BYTES) return FileOpening.Damaged
    val salt = header.copyOfRange(MAGIC.size + 1, MAGIC.size + 1 + FILE_SALT_BYTES)
    val prefix = header.copyOfRange(FILE_HEADER_BYTES - PREFIX_BYTES, FILE_HEADER_BYTES)
    // A key wiped meanwhile throws here, rather than calling a whole file damaged
    val fileKey = containerKey.withBytes { derivedKey(suite, it, salt, binding) }
    val associatedData = header + binding
    val sealed = ByteArray(SEALED_CHUNK_BYTES + 1)
    val plain = ByteArray(CHUNK_BYTES)
    val nonce = ByteArray(NONCE_BYTES)
    try {
        var held = 0
        var index = 0L
        var size = 0L
        while (true) {
            held = fill(from, sealed, held, SEALED_CHUNK_BYTES + 1)
            // The last chunk is the one the file ends in: a cut or an extended file makes the wrong
            // chunk last, and its tag is refused
            val last = held <= SEALED_CHUNK_BYTES
            val length = if (last) held else SEALED_CHUNK_BYTES
            // A header with no chunk, or a cut tag
            if (length < TAG_BYTES || index >= MAX_CHUNKS) return FileOpening.Damaged
            chunkNonce(prefix, index, last, nonce)
            if (!suite.aesGcm.open(fileKey, nonce, associatedData, sealed, 0, length, plain, 0)) return FileOpening.Damaged
            // The container locked meanwhile: nothing more of it comes out in clear
            containerKey.checkWhole()
            to.write(plain, 0, length - TAG_BYTES)
            size += length - TAG_BYTES
            if (last) return FileOpening.Opened(size)
            sealed[0] = sealed[SEALED_CHUNK_BYTES]
            held = 1
            index++
        }
    } finally {
        fileKey.fill(0)
        plain.fill(0)
    }
}

// The prefix, the chunk's number big-endian, and whether it is the last
private fun chunkNonce(prefix: ByteArray, index: Long, last: Boolean, nonce: ByteArray) {
    prefix.copyInto(nonce)
    nonce[7] = (index ushr 24).toByte()
    nonce[8] = (index ushr 16).toByte()
    nonce[9] = (index ushr 8).toByte()
    nonce[10] = index.toByte()
    nonce[11] = if (last) 1 else 0
}

// Reads until the buffer holds want bytes or the source ends; gives how many it holds
private fun fill(from: ByteSource, buffer: ByteArray, held: Int, want: Int): Int {
    var count = held
    while (count < want) {
        val read = from.read(buffer, count, want - count)
        if (read < 0) break
        count += read
    }
    return count
}

// An opened file kept in memory, for a picture: its bytes are given only once the whole file is
// checked, and wiped if it is not
internal class MemorySink : OpenedFileSink {
    private var bytes = ByteArray(0)
    private var size = 0

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        if (size + length > bytes.size) {
            val grown = bytes.copyOf(maxOf(size + length, 2 * bytes.size))
            bytes.fill(0)
            bytes = grown
        }
        buffer.copyInto(bytes, size, offset, offset + length)
        size += length
    }

    override fun discard() {
        bytes.fill(0)
        bytes = ByteArray(0)
        size = 0
    }

    // The bytes written, and nothing left here
    fun take(): ByteArray = bytes.copyOf(size).also { discard() }
}
