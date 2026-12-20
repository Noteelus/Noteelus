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

// Suspending source for streaming directly from a network channel into a sealed file
fun interface SuspendByteSource {
    suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int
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

// Where a sealed file is read by offset, for random-access media streaming
interface RandomAccessByteSource : AutoCloseable {
    val size: Long
    fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int
}

// Thrown when a chunk read on demand fails authentication or is shorter than expected; holds no
// plaintext and no key
class SealedFileDamagedException : IllegalStateException("the sealed file is damaged")

// What opening a random-access reader on a sealed file gives
sealed interface FileReaderOpening {
    class Opened(val reader: SealedFileReader) : FileReaderOpening {
        override fun toString() = "Opened(${reader.size} bytes)"
    }

    data object Damaged : FileReaderOpening

    data object NewerFormat : FileReaderOpening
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
private const val MAX_CACHED_CHUNKS = 96 // 6 MiB bounded plaintext LRU cache across interleaved tracks & prefetch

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

internal suspend fun sealFileStreamSuspend(
    suite: CipherSuite,
    containerKey: ContainerKey,
    binding: ByteArray,
    from: SuspendByteSource,
    to: ByteSink,
) {
    val salt = suite.random.nextBytes(FILE_SALT_BYTES)
    val prefix = suite.random.nextBytes(PREFIX_BYTES)
    check(salt.size == FILE_SALT_BYTES && prefix.size == PREFIX_BYTES) { "the random source gave a salt or a prefix of another size" }
    val header = MAGIC + byteArrayOf(FILE_FORMAT.toByte()) + salt + prefix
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
            held = fillSuspend(from, plain, held, CHUNK_BYTES + 1)
            val last = held <= CHUNK_BYTES
            val length = if (last) held else CHUNK_BYTES
            check(index < MAX_CHUNKS) { "the file is too large to seal" }
            containerKey.checkWhole()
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
        sealed.fill(0)
        nonce.fill(0)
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

internal fun resealFileStream(
    suite: CipherSuite,
    fromContainerKey: ContainerKey,
    fromBinding: ByteArray,
    toContainerKey: ContainerKey,
    toBinding: ByteArray,
    from: ByteSource,
    to: ByteSink,
): FileOpening {
    val inHeader = ByteArray(FILE_HEADER_BYTES)
    val got = fill(from, inHeader, 0, FILE_HEADER_BYTES)
    if (got < MAGIC.size + 1 || !inHeader.copyOf(MAGIC.size).contentEquals(MAGIC)) return FileOpening.Damaged
    val format = inHeader[MAGIC.size].toInt() and 0xFF
    if (format > FILE_FORMAT) return FileOpening.NewerFormat
    if (format != FILE_FORMAT || got < FILE_HEADER_BYTES) return FileOpening.Damaged
    val inSalt = inHeader.copyOfRange(MAGIC.size + 1, MAGIC.size + 1 + FILE_SALT_BYTES)
    val inPrefix = inHeader.copyOfRange(FILE_HEADER_BYTES - PREFIX_BYTES, FILE_HEADER_BYTES)
    val fromFileKey = fromContainerKey.withBytes { derivedKey(suite, it, inSalt, fromBinding) }
    val inAssociatedData = inHeader + fromBinding

    val outSalt = suite.random.nextBytes(FILE_SALT_BYTES)
    val outPrefix = suite.random.nextBytes(PREFIX_BYTES)
    check(outSalt.size == FILE_SALT_BYTES && outPrefix.size == PREFIX_BYTES) { "the random source gave a salt or a prefix of another size" }
    val outHeader = MAGIC + byteArrayOf(FILE_FORMAT.toByte()) + outSalt + outPrefix
    val toFileKey = try {
        toContainerKey.withBytes { derivedKey(suite, it, outSalt, toBinding) }
    } catch (t: Throwable) {
        fromFileKey.fill(0)
        throw t
    }
    val outAssociatedData = outHeader + toBinding

    val inSealed = ByteArray(SEALED_CHUNK_BYTES + 1)
    val plain = ByteArray(CHUNK_BYTES)
    val outSealed = ByteArray(SEALED_CHUNK_BYTES)
    val inNonce = ByteArray(NONCE_BYTES)
    val outNonce = ByteArray(NONCE_BYTES)
    try {
        to.write(outHeader, 0, outHeader.size)
        var held = 0
        var index = 0L
        var size = 0L
        while (true) {
            held = fill(from, inSealed, held, SEALED_CHUNK_BYTES + 1)
            val last = held <= SEALED_CHUNK_BYTES
            val length = if (last) held else SEALED_CHUNK_BYTES
            if (length < TAG_BYTES || index >= MAX_CHUNKS) return FileOpening.Damaged
            chunkNonce(inPrefix, index, last, inNonce)
            if (!suite.aesGcm.open(fromFileKey, inNonce, inAssociatedData, inSealed, 0, length, plain, 0)) {
                return FileOpening.Damaged
            }
            fromContainerKey.checkWhole()
            toContainerKey.checkWhole()
            val plainLen = length - TAG_BYTES
            chunkNonce(outPrefix, index, last, outNonce)
            suite.aesGcm.seal(toFileKey, outNonce, outAssociatedData, plain, 0, plainLen, outSealed, 0)
            to.write(outSealed, 0, plainLen + TAG_BYTES)
            size += plainLen
            if (last) return FileOpening.Opened(size)
            inSealed[0] = inSealed[SEALED_CHUNK_BYTES]
            held = 1
            index++
        }
    } finally {
        fromFileKey.fill(0)
        toFileKey.fill(0)
        plain.fill(0)
        outSealed.fill(0)
        inNonce.fill(0)
        outNonce.fill(0)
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

private suspend fun fillSuspend(from: SuspendByteSource, buffer: ByteArray, held: Int, want: Int): Int {
    var count = held
    while (count < want) {
        val read = from.read(buffer, count, want - count)
        if (read < 0) break
        if (read > 0) count += read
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

// A random-access reader over a sealed file, opening one 64 KiB chunk at a time on demand
class SealedFileReader internal constructor(
    private val suite: CipherSuite,
    private val containerKey: ContainerKey,
    private val fileKey: ByteArray,
    private val prefix: ByteArray,
    private val associatedData: ByteArray,
    private val source: RandomAccessByteSource,
    private val chunkCount: Long,
    // 0 when the last chunk is a full SEALED_CHUNK_BYTES; otherwise its exact sealed byte count
    private val lastChunkSealedBytes: Int,
    val size: Long,
) : AutoCloseable {

    internal class CachedChunk(val bytes: ByteArray, val length: Int)

    private val chunkCache = linkedMapOf<Long, CachedChunk>()
    private var recycledPlain: ByteArray? = null
    private val sealedBuffer = ByteArray(SEALED_CHUNK_BYTES)
    private val nonce = ByteArray(NONCE_BYTES)

    @kotlin.concurrent.Volatile
    private var closed = false

    fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        require(position >= 0 && offset >= 0 && length >= 0 && offset + length <= buffer.size)
        check(!closed) { "the sealed file reader is closed" }
        if (containerKey.isWiped) {
            invalidateCache()
            containerKey.checkWhole()
        }
        if (length == 0) return 0
        if (position >= size) return -1
        val want = minOf(length.toLong(), size - position).toInt()
        var copied = 0
        while (copied < want) {
            val at = position + copied
            val chunkIndex = at / CHUNK_BYTES
            val inChunk = (at % CHUNK_BYTES).toInt()
            val chunk = loadChunk(chunkIndex)
            val available = chunk.length - inChunk
            if (available <= 0) throw SealedFileDamagedException()
            val take = minOf(want - copied, available)
            chunk.bytes.copyInto(buffer, offset + copied, inChunk, inChunk + take)
            copied += take
        }
        return copied
    }

    internal fun verifyLastChunk() {
        loadChunk(chunkCount - 1)
    }

    internal fun prefetchChunk(chunkIndex: Long): Boolean {
        if (closed || containerKey.isWiped || chunkIndex !in 0L until chunkCount) return false
        if (chunkIndex in chunkCache) return false
        loadChunk(chunkIndex)
        return true
    }

    // Fast cache-only lookup for lock-free concurrent readers (must be called under reader mutex).
    // Returns copied byte count (>0) if the requested slice at position is already cached, 0 on miss,
    // or -1 at EOF.
    internal fun copyFromCacheLocked(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        check(!closed) { "the sealed file reader is closed" }
        if (containerKey.isWiped) {
            invalidateCache()
            containerKey.checkWhole()
        }
        if (length == 0) return 0
        if (position >= size) return -1
        val want = minOf(length.toLong(), size - position).toInt()
        val chunkIndex = position / CHUNK_BYTES
        val hit = chunkCache.remove(chunkIndex) ?: return 0
        chunkCache[chunkIndex] = hit
        val inChunk = (position % CHUNK_BYTES).toInt()
        val available = hit.length - inChunk
        if (available <= 0) throw SealedFileDamagedException()
        val take = minOf(want, available)
        hit.bytes.copyInto(buffer, offset, inChunk, inChunk + take)
        return take
    }

    internal fun getCachedChunkLocked(chunkIndex: Long): CachedChunk? {
        if (closed || containerKey.isWiped) return null
        return chunkCache.remove(chunkIndex)?.also { chunkCache[chunkIndex] = it }
    }

    // Snapshots the per-file key for lock-free reading & AES-GCM decryption outside the reader mutex.
    // Returns null if closed, key wiped, out of bounds, or already cached.
    internal fun snapshotKeyForChunkLocked(chunkIndex: Long): ByteArray? {
        if (closed || containerKey.isWiped || chunkIndex !in 0L until chunkCount) return null
        if (chunkIndex in chunkCache) return null
        return fileKey.copyOf()
    }

    // Reads and decrypts a single chunk WITHOUT touching mutable reader state, so slow network
    // Range reads never stall active playback on already-cached chunks. Always wipes keyCopy.
    internal fun fetchAndDecryptChunkLockFree(chunkIndex: Long, keyCopy: ByteArray): CachedChunk {
        val isLast = chunkIndex == chunkCount - 1
        val sealedLength = if (isLast && lastChunkSealedBytes != 0) lastChunkSealedBytes else SEALED_CHUNK_BYTES
        val sealedOffset = FILE_HEADER_BYTES.toLong() + chunkIndex * SEALED_CHUNK_BYTES.toLong()
        val localSealed = ByteArray(sealedLength)
        val localNonce = ByteArray(NONCE_BYTES)
        val plain = ByteArray(CHUNK_BYTES)
        try {
            val got = fillAt(source, sealedOffset, localSealed, sealedLength)
            if (got != sealedLength) {
                plain.fill(0)
                throw SealedFileDamagedException()
            }
            chunkNonce(prefix, chunkIndex, isLast, localNonce)
            if (!suite.aesGcm.open(keyCopy, localNonce, associatedData, localSealed, 0, sealedLength, plain, 0)) {
                plain.fill(0)
                throw SealedFileDamagedException()
            }
            if (containerKey.isWiped || closed) {
                plain.fill(0)
                containerKey.checkWhole()
                throw IllegalStateException("the sealed file reader is closed")
            }
            return CachedChunk(plain, sealedLength - TAG_BYTES)
        } catch (t: Throwable) {
            plain.fill(0)
            throw t
        } finally {
            keyCopy.fill(0)
            localSealed.fill(0)
            localNonce.fill(0)
        }
    }

    // Inserts a chunk decrypted lock-free into the bounded LRU cache (must be called under mutex).
    internal fun putDecryptedChunkLocked(chunkIndex: Long, entry: CachedChunk): CachedChunk {
        if (closed || containerKey.isWiped) {
            entry.bytes.fill(0)
            invalidateCache()
            if (containerKey.isWiped) containerKey.checkWhole()
            throw IllegalStateException("the sealed file reader is closed")
        }
        chunkCache.remove(chunkIndex)?.let { existing ->
            existing.bytes.fill(0)
        }
        chunkCache[chunkIndex] = entry
        while (chunkCache.size > MAX_CACHED_CHUNKS) {
            val eldestKey = chunkCache.keys.first()
            chunkCache.remove(eldestKey)?.let { evicted ->
                evicted.bytes.fill(0)
                recycledPlain?.fill(0)
                recycledPlain = evicted.bytes
            }
        }
        return entry
    }

    internal fun invalidateCacheLocked() {
        invalidateCache()
    }

    private fun loadChunk(chunkIndex: Long): CachedChunk {
        containerKey.checkWhole()
        chunkCache.remove(chunkIndex)?.let { hit ->
            chunkCache[chunkIndex] = hit
            return hit
        }
        val isLast = chunkIndex == chunkCount - 1
        val sealedLength = if (isLast && lastChunkSealedBytes != 0) lastChunkSealedBytes else SEALED_CHUNK_BYTES
        val sealedOffset = FILE_HEADER_BYTES.toLong() + chunkIndex * SEALED_CHUNK_BYTES.toLong()
        val got = fillAt(source, sealedOffset, sealedBuffer, sealedLength)
        if (got != sealedLength) {
            invalidateCache()
            throw SealedFileDamagedException()
        }
        val plain = recycledPlain?.also { recycledPlain = null } ?: ByteArray(CHUNK_BYTES)
        chunkNonce(prefix, chunkIndex, isLast, nonce)
        if (!suite.aesGcm.open(fileKey, nonce, associatedData, sealedBuffer, 0, sealedLength, plain, 0)) {
            plain.fill(0)
            recycledPlain = plain
            invalidateCache()
            throw SealedFileDamagedException()
        }
        if (containerKey.isWiped) {
            plain.fill(0)
            invalidateCache()
            containerKey.checkWhole()
        }
        val entry = CachedChunk(plain, sealedLength - TAG_BYTES)
        chunkCache[chunkIndex] = entry
        while (chunkCache.size > MAX_CACHED_CHUNKS) {
            val eldestKey = chunkCache.keys.first()
            chunkCache.remove(eldestKey)?.let { evicted ->
                evicted.bytes.fill(0)
                recycledPlain?.fill(0)
                recycledPlain = evicted.bytes
            }
        }
        return entry
    }

    private fun invalidateCache() {
        chunkCache.values.forEach { it.bytes.fill(0) }
        chunkCache.clear()
        recycledPlain?.fill(0)
        recycledPlain = null
    }

    // Aborts the underlying RandomAccessByteSource (e.g. an in-flight Drive Range request) without
    // touching the reader's mutable buffers so a blocked readAt() unblocks immediately on close.
    internal fun abortSource() {
        runCatching { source.close() }
    }

    override fun close() {
        if (closed) return
        closed = true
        invalidateCache()
        fileKey.fill(0)
        sealedBuffer.fill(0)
        nonce.fill(0)
        runCatching { source.close() }
    }
}

private fun fillAt(source: RandomAccessByteSource, position: Long, buffer: ByteArray, want: Int): Int {
    var count = 0
    while (count < want) {
        val read = source.readAt(position + count, buffer, count, want - count)
        if (read <= 0) break
        count += read
    }
    return count
}

internal fun openFileReaderStream(
    suite: CipherSuite,
    containerKey: ContainerKey,
    binding: ByteArray,
    source: RandomAccessByteSource,
): FileReaderOpening {
    val header = ByteArray(FILE_HEADER_BYTES)
    val got = fillAt(source, 0L, header, FILE_HEADER_BYTES)
    if (got < MAGIC.size + 1 || !header.copyOf(MAGIC.size).contentEquals(MAGIC)) return FileReaderOpening.Damaged
    val format = header[MAGIC.size].toInt() and 0xFF
    if (format > FILE_FORMAT) return FileReaderOpening.NewerFormat
    if (format != FILE_FORMAT || got < FILE_HEADER_BYTES) return FileReaderOpening.Damaged
    val sealedSize = source.size
    if (sealedSize < FILE_HEADER_BYTES + TAG_BYTES) return FileReaderOpening.Damaged
    val bodyLength = sealedSize - FILE_HEADER_BYTES
    val fullChunks = bodyLength / SEALED_CHUNK_BYTES
    val remainder = bodyLength % SEALED_CHUNK_BYTES
    if (remainder in 1 until TAG_BYTES) return FileReaderOpening.Damaged
    val chunkCount = if (remainder == 0L) fullChunks else fullChunks + 1
    if (chunkCount <= 0L || chunkCount > MAX_CHUNKS) return FileReaderOpening.Damaged
    val plainSize = bodyLength - chunkCount * TAG_BYTES
    val salt = header.copyOfRange(MAGIC.size + 1, MAGIC.size + 1 + FILE_SALT_BYTES)
    val prefix = header.copyOfRange(FILE_HEADER_BYTES - PREFIX_BYTES, FILE_HEADER_BYTES)
    val fileKey = containerKey.withBytes { derivedKey(suite, it, salt, binding) }
    val associatedData = header + binding
    val reader = SealedFileReader(
        suite = suite,
        containerKey = containerKey,
        fileKey = fileKey,
        prefix = prefix,
        associatedData = associatedData,
        source = source,
        chunkCount = chunkCount,
        lastChunkSealedBytes = remainder.toInt(),
        size = plainSize,
    )
    return try {
        // Authenticate the last chunk upfront so truncated, extended, or swapped files are refused before reading
        reader.verifyLastChunk()
        FileReaderOpening.Opened(reader)
    } catch (_: SealedFileDamagedException) {
        reader.close()
        FileReaderOpening.Damaged
    } catch (t: Throwable) {
        reader.close()
        throw t
    }
}
