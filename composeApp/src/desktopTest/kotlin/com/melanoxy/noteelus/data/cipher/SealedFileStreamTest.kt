package com.melanoxy.noteelus.data.cipher

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

// An attachment sealed and opened as a stream: whole files of every awkward size come back byte for
// byte, and a file cut, reordered, extended, moved or changed is refused
class SealedFileStreamTest {

    private val key = containerKey()

    private fun seal(plain: ByteArray, fileUuid: String = NOTE, key: ContainerKey = this.key): ByteArray {
        val input = ByteArrayInputStream(plain)
        val output = ByteArrayOutputStream()
        cipher.sealFile(key, fileUuid, input::read, output::write)
        return output.toByteArray()
    }

    // What the cipher answers and what the sink holds then: nothing after a refusal
    private fun open(sealed: ByteArray, fileUuid: String = NOTE, key: ContainerKey = this.key): Pair<FileOpening, ByteArray> {
        val sink = TestSink()
        val result = cipher.openFile(key, fileUuid, ByteArrayInputStream(sealed)::read, sink)
        assertEquals(if (result is FileOpening.Opened) 0 else 1, sink.discards, "discards for $result")
        return result to sink.bytes()
    }

    private fun chunksOf(size: Int) = max(1, (size + CHUNK_BYTES - 1) / CHUNK_BYTES)

    @Test
    fun filesOfEveryAwkwardSizeComeBack() {
        val random = Random(7)
        for (size in listOf(0, 1, 15, 16, 17, CHUNK_BYTES - 1, CHUNK_BYTES, CHUNK_BYTES + 1, 2 * CHUNK_BYTES, 3 * CHUNK_BYTES + 5)) {
            val plain = random.nextBytes(size)
            val sealed = seal(plain)
            assertEquals(FILE_HEADER_BYTES + size + TAG_BYTES * chunksOf(size), sealed.size, "the sealed size of $size bytes")
            val (result, opened) = open(sealed)
            assertEquals(size.toLong(), assertIs<FileOpening.Opened>(result, "$size bytes").size)
            assertContentEquals(plain, opened, "$size bytes")
        }
    }

    @Test
    fun theHeaderIsTheMagicTheFormatTheSaltAndThePrefix() {
        val salt = ByteArray(16) { it.toByte() }
        val prefix = ByteArray(7) { (0xA0 + it).toByte() }
        val output = ByteArrayOutputStream()
        ContainerCipher(pinnedSuite(salt, prefix)).sealFile(key, NOTE, ByteArrayInputStream(ByteArray(3))::read, output::write)
        val sealed = output.toByteArray()
        assertEquals("NEF1", sealed.copyOf(4).decodeToString())
        assertEquals(1, sealed[4].toInt())
        assertContentEquals(salt, sealed.copyOfRange(5, 21))
        assertContentEquals(prefix, sealed.copyOfRange(21, 28))
        // The one chunk, last: the prefix, chunk 0, the last mark; the file key from HKDF with the
        // file's associated data as info, and that data after the header as the chunk's
        val binding = "noteelus/1/$CONTAINER/file/$NOTE".encodeToByteArray()
        val fileKey = hkdfSha256(platform.sha256, key.bytes(), salt, binding, 32)
        // Not a piece's key under the same data: a piece's has no salt
        assertTrue(!fileKey.contentEquals(hkdfSha256(platform.sha256, key.bytes(), ByteArray(0), binding, 32)))
        val nonce = prefix + byteArrayOf(0, 0, 0, 0, 1)
        val expected = ByteArray(3 + 16)
        platform.aesGcm.seal(fileKey, nonce, sealed.copyOf(28) + binding, ByteArray(3), 0, 3, expected, 0)
        assertContentEquals(expected, sealed.copyOfRange(28, sealed.size))
    }

    // A source that gives a few bytes at a time, as a slow disk or a network does
    @Test
    fun shortReadsMakeTheSameFile() {
        val plain = Random(11).nextBytes(2 * CHUNK_BYTES + 333)
        val trickle = { bytes: ByteArray ->
            val input = ByteArrayInputStream(bytes)
            var turn = 0
            ByteSource { buffer, offset, length -> input.read(buffer, offset, min(length, 1 + turn++ % 7)) }
        }
        val sealed = ByteArrayOutputStream().also { cipher.sealFile(key, NOTE, trickle(plain), it::write) }.toByteArray()
        val opened = TestSink()
        assertIs<FileOpening.Opened>(cipher.openFile(key, NOTE, trickle(sealed), opened))
        assertContentEquals(plain, opened.bytes())
    }

    // 5 MiB sealed into a file on disk and opened from it, never whole in memory: the bytes are made
    // as they are read and hashed as they are written, the stream holds its two buffers only, asks
    // for a chunk at a time, and has never read more than two chunks ahead of what it wrote
    @Test
    fun fiveMegabytesStreamThroughTwoBuffers() {
        val size = 5 * 1024 * 1024
        val disk = File.createTempFile("noteelus-sealed", ".nfile")
        try {
            val madeDigest = MessageDigest.getInstance("SHA-256")
            val random = Random(5)
            var handed = 0L
            var written = 0L
            var maxAhead = 0L
            var maxAsked = 0
            val source = ByteSource { buffer, offset, length ->
                maxAsked = max(maxAsked, length)
                val count = min(length.toLong(), size - handed).toInt()
                if (count == 0) return@ByteSource -1
                random.nextBytes(buffer, offset, offset + count)
                madeDigest.update(buffer, offset, count)
                handed += count
                count
            }
            disk.outputStream().buffered().use { out ->
                cipher.sealFile(key, NOTE, source) { buffer, offset, length ->
                    maxAhead = max(maxAhead, handed - written)
                    written += length
                    out.write(buffer, offset, length)
                }
            }
            assertEquals(size.toLong(), handed)
            assertEquals(FILE_HEADER_BYTES + size + TAG_BYTES * chunksOf(size).toLong(), disk.length())
            assertTrue(maxAsked <= CHUNK_BYTES + 1, "sealing asked for $maxAsked bytes at once")
            assertTrue(maxAhead <= 2L * CHUNK_BYTES, "sealing read $maxAhead bytes ahead of what it wrote")

            val openedDigest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var opened = 0L
            maxAhead = 0
            maxAsked = 0
            val result = disk.inputStream().buffered().use { input ->
                cipher.openFile(
                    key, NOTE,
                    { buffer, offset, length -> maxAsked = max(maxAsked, length); input.read(buffer, offset, length).also { if (it > 0) read += it } },
                    object : OpenedFileSink {
                        override fun write(buffer: ByteArray, offset: Int, length: Int) {
                            maxAhead = max(maxAhead, read - opened)
                            opened += length
                            openedDigest.update(buffer, offset, length)
                        }

                        override fun discard() = error("a whole file was thrown away")
                    },
                )
            }
            assertEquals(size.toLong(), assertIs<FileOpening.Opened>(result).size)
            assertContentEquals(madeDigest.digest(), openedDigest.digest())
            assertTrue(maxAsked <= SEALED_CHUNK_BYTES + 1, "opening asked for $maxAsked bytes at once")
            assertTrue(maxAhead <= FILE_HEADER_BYTES + 2L * SEALED_CHUNK_BYTES, "opening read $maxAhead bytes ahead of what it wrote")
            // The stream's own buffers, made once whatever the file's size
            assertTrue(SEAL_BUFFER_BYTES <= 132 * 1024 && OPEN_BUFFER_BYTES <= 132 * 1024)
        } finally {
            disk.delete()
        }
    }

    // ---- Refusals ----

    private val plain = Random(3).nextBytes(2 * CHUNK_BYTES + 100)
    private val sealed by lazy { seal(plain) }
    private val chunk1 = FILE_HEADER_BYTES + SEALED_CHUNK_BYTES
    private val chunk2 = FILE_HEADER_BYTES + 2 * SEALED_CHUNK_BYTES

    private fun assertRefused(bytes: ByteArray, what: String, fileUuid: String = NOTE, key: ContainerKey = this.key) {
        assertEquals(FileOpening.Damaged, open(bytes, fileUuid, key).first, what)
    }

    @Test
    fun aCutFileIsRefused() {
        val cuts = listOf(0, 3, 4, 5, 20, 27, FILE_HEADER_BYTES, FILE_HEADER_BYTES + 1, FILE_HEADER_BYTES + 15, FILE_HEADER_BYTES + 16) +
            listOf(chunk1 - 1, chunk1, chunk1 + 1, chunk1 + 16, chunk2 - 1, chunk2, chunk2 + 1, sealed.size - 1)
        for (size in cuts) assertRefused(sealed.copyOf(size), "cut to $size bytes")
    }

    @Test
    fun anExtendedFileIsRefused() {
        assertRefused(sealed + byteArrayOf(0), "one byte added")
        assertRefused(sealed + ByteArray(16), "an empty chunk added")
        assertRefused(sealed + sealed.copyOfRange(chunk2, sealed.size), "its last chunk again")
        assertRefused(sealed + sealed.copyOfRange(FILE_HEADER_BYTES, chunk1), "its first chunk again")
        // An empty file is one empty last chunk: a header alone, or with two of them, is refused
        val empty = seal(ByteArray(0))
        assertRefused(empty.copyOf(FILE_HEADER_BYTES), "an empty file's header alone")
        assertRefused(empty + empty.copyOfRange(FILE_HEADER_BYTES, empty.size), "an empty file's chunk twice")
    }

    @Test
    fun aReorderedFileIsRefused() {
        val swapped = sealed.copyOfRange(0, FILE_HEADER_BYTES) + sealed.copyOfRange(chunk1, chunk2) +
            sealed.copyOfRange(FILE_HEADER_BYTES, chunk1) + sealed.copyOfRange(chunk2, sealed.size)
        assertRefused(swapped, "its first two chunks swapped")
        // A chunk from another sealing of the same file, at its own place: another salt and prefix
        val again = seal(plain)
        assertRefused(sealed.copyOf(chunk1) + again.copyOfRange(chunk1, again.size), "chunks from another sealing")
    }

    @Test
    fun aFileMovedToAnotherUuidOrContainerIsRefused() {
        assertRefused(sealed, "another file's uuid", fileUuid = OTHER_NOTE)
        assertRefused(sealed, "another container", key = containerKey(OTHER_CONTAINER))
        assertRefused(sealed, "another container's uuid, the same key", key = ContainerKey(OTHER_CONTAINER, key.bytes()))
    }

    // Two files of the same container, the same size: no chunk of one is taken in the other, at its
    // own place or another, under either header. Nor is a chunk of the same file sealed again
    @Test
    fun aChunkOfAnotherFileIsRefused() {
        val a = sealed
        val b = seal(plain, fileUuid = OTHER_NOTE)
        assertContentEquals(plain, open(b, fileUuid = OTHER_NOTE).second)
        fun chunk(file: ByteArray, n: Int) = file.copyOfRange(FILE_HEADER_BYTES + n * SEALED_CHUNK_BYTES, min(file.size, FILE_HEADER_BYTES + (n + 1) * SEALED_CHUNK_BYTES))
        for (n in 0..2) {
            val spliced = a.copyOf(FILE_HEADER_BYTES) + (0..2).map { if (it == n) chunk(b, it) else chunk(a, it) }.reduce(ByteArray::plus)
            assertEquals(a.size, spliced.size)
            assertRefused(spliced, "chunk $n of file B in file A")
            assertRefused(spliced, "chunk $n of file B in file A, read as B", fileUuid = OTHER_NOTE)
        }
        // B's chunks whole under A's header, and A's under B's
        assertRefused(a.copyOf(FILE_HEADER_BYTES) + b.copyOfRange(FILE_HEADER_BYTES, b.size), "B's chunks under A's header")
        assertRefused(b.copyOf(FILE_HEADER_BYTES) + a.copyOfRange(FILE_HEADER_BYTES, a.size), "A's chunks under B's header", fileUuid = OTHER_NOTE)
        // B's salt and prefix put in A's header
        assertRefused(b.copyOf(FILE_HEADER_BYTES) + a.copyOfRange(FILE_HEADER_BYTES, a.size), "B's header on A")
        // A file of one chunk put after another's first chunk, and a last chunk moved one place up
        val short = seal(plain.copyOf(100))
        assertRefused(a.copyOf(FILE_HEADER_BYTES + SEALED_CHUNK_BYTES) + short.copyOfRange(FILE_HEADER_BYTES, short.size), "another file's only chunk as the second")
        assertRefused(a.copyOf(FILE_HEADER_BYTES + SEALED_CHUNK_BYTES) + chunk(a, 2), "the last chunk in the second's place")
    }

    @Test
    fun everyFileHasItsOwnSaltPrefixAndKey() {
        val small = ByteArray(10)
        val headers = (1..2_000).map { seal(small).copyOf(FILE_HEADER_BYTES) }
        assertEquals(2_000, headers.map { it.copyOfRange(5, 21).toHex() }.toSet().size, "salts")
        assertEquals(2_000, headers.map { it.copyOfRange(21, 28).toHex() }.toSet().size, "prefixes")
        val first = seal(small)
        val second = seal(small)
        assertTrue(!first.copyOfRange(FILE_HEADER_BYTES, first.size).contentEquals(second.copyOfRange(FILE_HEADER_BYTES, second.size)), "two sealings give the same chunk")
    }

    // ---- The sink is thrown away by the cipher itself ----

    @Test
    fun aWholeFileIsKeptAndARefusedOneThrownAway() {
        val whole = TestSink()
        assertIs<FileOpening.Opened>(cipher.openFile(key, NOTE, ByteArrayInputStream(sealed)::read, whole))
        assertEquals(0, whole.discards)
        assertContentEquals(plain, whole.bytes())

        for ((what, bytes) in listOf(
            "cut at a chunk's end" to sealed.copyOf(chunk2),
            "its last byte changed" to sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() },
            "a newer format" to sealed.copyOf().also { it[4] = 2 },
            "empty" to ByteArray(0),
        )) {
            val sink = TestSink()
            val result = cipher.openFile(key, NOTE, ByteArrayInputStream(bytes)::read, sink)
            assertTrue(result == FileOpening.Damaged || result == FileOpening.NewerFormat, what)
            assertEquals(1, sink.discards, what)
            assertEquals(0, sink.bytes().size, what)
        }
    }

    @Test
    fun aFileIsThrownAwayWhenTheSourceTheSinkOrTheKeyFails() {
        // The disk fails after the first chunks were written
        val failing = TestSink()
        val input = ByteArrayInputStream(sealed)
        var reads = 0
        assertFailsWith<java.io.IOException> {
            cipher.openFile(key, NOTE, { buffer, offset, length -> if (reads++ > 3) throw java.io.IOException() else input.read(buffer, offset, min(length, 40_000)) }, failing)
        }
        assertEquals(1, failing.discards)

        // The sink itself fails
        var discarded = 0
        assertFailsWith<java.io.IOException> {
            cipher.openFile(key, NOTE, ByteArrayInputStream(sealed)::read, object : OpenedFileSink {
                override fun write(buffer: ByteArray, offset: Int, length: Int) = throw java.io.IOException()

                override fun discard() {
                    discarded++
                }
            })
        }
        assertEquals(1, discarded)

        // The container is locked while its file is being opened: no chunk more comes out, and what
        // came out is thrown away
        val locking = containerKey()
        val file = seal(plain, key = locking)
        var chunks = 0
        val sink = object : OpenedFileSink {
            val inner = TestSink()

            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                chunks++
                inner.write(buffer, offset, length)
                locking.wipe()
            }

            override fun discard() = inner.discard()
        }
        assertFailsWith<IllegalStateException> { cipher.openFile(locking, NOTE, ByteArrayInputStream(file)::read, sink) }
        assertEquals(1, chunks)
        assertEquals(1, sink.inner.discards)

        // A text that is not a uuid: nothing was read or written, and the sink is not touched
        assertFailsWith<IllegalArgumentException> { cipher.openFile(key, "pas un uuid", ByteArrayInputStream(sealed)::read, failing) }
        assertEquals(1, failing.discards)
    }

    @Test
    fun aFileInMemoryIsGivenWholeOrNotAtAll() {
        assertContentEquals(plain, assertIs<PieceOpening.Opened>(cipher.openFileInMemory(key, NOTE, ByteArrayInputStream(sealed)::read)).bytes)
        assertContentEquals(ByteArray(0), assertIs<PieceOpening.Opened>(cipher.openFileInMemory(key, NOTE, ByteArrayInputStream(seal(ByteArray(0)))::read)).bytes)
        assertEquals(PieceOpening.Damaged, cipher.openFileInMemory(key, NOTE, ByteArrayInputStream(sealed.copyOf(chunk2))::read))
        assertEquals(PieceOpening.Damaged, cipher.openFileInMemory(key, OTHER_NOTE, ByteArrayInputStream(sealed)::read))
        assertEquals(PieceOpening.NewerFormat, cipher.openFileInMemory(key, NOTE, ByteArrayInputStream(sealed.copyOf().also { it[4] = 9 })::read))
        // The buffer of a refused file is wiped, not only dropped
        val memory = MemorySink()
        val chunk = ByteArray(1_000) { 7 }
        memory.write(chunk, 0, chunk.size)
        memory.write(chunk, 10, 500)
        assertContentEquals(chunk + chunk.copyOfRange(10, 510), memory.take())
        assertEquals(0, memory.take().size)
    }

    @Test
    fun aChangedByteIsRefused() {
        val places = listOf(0, 3, 5, 20, 21, 27, FILE_HEADER_BYTES, chunk1 - 1, chunk1, chunk2 - 1, chunk2, sealed.size - 1)
        for (i in places) assertRefused(sealed.copyOf().also { it[i] = (it[i] + 1).toByte() }, "byte $i changed")
    }

    @Test
    fun aFileOfAnotherFormatIsNeverReadAsThisOne() {
        assertEquals(FileOpening.NewerFormat, open(sealed.copyOf().also { it[4] = 2 }).first)
        assertEquals(FileOpening.NewerFormat, open(sealed.copyOf(5).also { it[4] = 2 }).first, "a newer header, cut")
        assertRefused(sealed.copyOf().also { it[4] = 0 }, "format 0")
        assertRefused("NEF2".encodeToByteArray() + sealed.copyOfRange(4, sealed.size), "another magic")
    }

    // Random tamperings of a file of three chunks: one bit flipped anywhere is refused
    @Test
    fun oneFlippedBitAnywhereIsRefused() {
        val random = Random(42)
        repeat(300) { round ->
            val bit = random.nextInt(sealed.size * 8)
            val changed = sealed.copyOf().also { it[bit / 8] = (it[bit / 8].toInt() xor (1 shl (bit % 8))).toByte() }
            val result = open(changed).first
            assertTrue(result == FileOpening.Damaged || result == FileOpening.NewerFormat, "round $round, bit $bit: $result")
        }
    }

    // Why the sink must be thrown away: a chunk is written only once its tag is checked, so a file
    // changed in its second chunk, or cut after its first, gives its whole first chunk before the
    // refusal. The stream alone leaves it there; the cipher's openFile discards it
    @Test
    fun aRefusalComesAfterTheChunksBeforeIt() {
        val binding = "noteelus/1/$CONTAINER/file/$NOTE".encodeToByteArray()
        for (bytes in listOf(sealed.copyOf().also { it[chunk1 + 10] = (it[chunk1 + 10] + 1).toByte() }, sealed.copyOf(chunk1))) {
            val raw = ByteArrayOutputStream()
            val result = openFileStream(platform, key, binding, ByteArrayInputStream(bytes)::read, raw::write)
            assertEquals(FileOpening.Damaged, result)
            // A file cut at its first chunk's end gives nothing: that chunk is then read as the last
            if (bytes.size > chunk1) assertContentEquals(plain.copyOf(CHUNK_BYTES), raw.toByteArray()) else assertEquals(0, raw.size())
            val (refusal, kept) = open(bytes)
            assertEquals(FileOpening.Damaged, refusal)
            assertEquals(0, kept.size)
        }
        // Cut inside its last chunk: the two whole chunks before it were written
        val raw = ByteArrayOutputStream()
        assertEquals(FileOpening.Damaged, openFileStream(platform, key, binding, ByteArrayInputStream(sealed.copyOf(sealed.size - 1))::read, raw::write))
        assertContentEquals(plain.copyOf(2 * CHUNK_BYTES), raw.toByteArray())
    }

    // ---- Random-access chunk reader ----

    private class MemoryRandomAccessSource(private val bytes: ByteArray) : RandomAccessByteSource {
        var closes = 0
        private var closed = false
        override val size: Long get() = bytes.size.toLong()
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
            if (position >= bytes.size) return -1
            val take = min(length, bytes.size - position.toInt())
            bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + take)
            return take
        }
        override fun close() {
            if (closed) return
            closed = true
            closes++
        }
    }

    @Test
    fun randomAccessReaderMatchesEveryAwkwardSizeAndSeekPattern() {
        val random = Random(19)
        for (size in listOf(0, 1, 15, 16, 17, CHUNK_BYTES - 1, CHUNK_BYTES, CHUNK_BYTES + 1, 2 * CHUNK_BYTES, 3 * CHUNK_BYTES + 5)) {
            val data = random.nextBytes(size)
            val sealedBytes = seal(data)
            val source = MemoryRandomAccessSource(sealedBytes)
            val opening = cipher.openFileReader(key, NOTE, source)
            val reader = assertIs<FileReaderOpening.Opened>(opening, "size $size").reader
            assertEquals(size.toLong(), reader.size)

            // Zero-length read and EOF read
            val emptyBuf = ByteArray(16)
            assertEquals(0, reader.readAt(0L, emptyBuf, 0, 0))
            assertEquals(-1, reader.readAt(size.toLong(), emptyBuf, 0, 16))
            assertEquals(-1, reader.readAt(size.toLong() + 5, emptyBuf, 0, 16))

            // Sequential small reads
            val seq = ByteArrayOutputStream()
            var pos = 0L
            val chunk = ByteArray(4_096)
            while (pos < reader.size) {
                val n = reader.readAt(pos, chunk, 0, chunk.size)
                assertTrue(n > 0)
                seq.write(chunk, 0, n)
                pos += n
            }
            assertContentEquals(data, seq.toByteArray(), "sequential $size")

            // Cross-chunk, random-offset, and backward seeks (cache hit & miss)
            if (size > 0) {
                repeat(40) {
                    val start = random.nextInt(size)
                    val len = min(size - start, random.nextInt(1, min(size, CHUNK_BYTES + 500) + 1))
                    val out = ByteArray(len + 8)
                    val got = reader.readAt(start.toLong(), out, 4, len)
                    assertEquals(len, got)
                    assertContentEquals(data.copyOfRange(start, start + len), out.copyOfRange(4, 4 + len), "random seek $start+$len in $size")
                }
            }

            reader.close()
            assertEquals(1, source.closes)
            assertFailsWith<IllegalStateException> { reader.readAt(0L, emptyBuf, 0, 1) }
        }
    }

    @Test
    fun randomAccessReaderRefusesTamperingTruncationAndWipedKeys() {
        val cuts = listOf(0, 3, 4, 5, 20, 27, FILE_HEADER_BYTES, FILE_HEADER_BYTES + 1, FILE_HEADER_BYTES + 15, FILE_HEADER_BYTES + 16) +
            listOf(chunk1 - 1, chunk1, chunk1 + 1, chunk1 + 16, chunk2 - 1, chunk2, chunk2 + 1, sealed.size - 1)
        for (size in cuts) {
            val source = MemoryRandomAccessSource(sealed.copyOf(size))
            assertEquals(FileReaderOpening.Damaged, cipher.openFileReader(key, NOTE, source), "cut to $size")
            assertEquals(1, source.closes)
        }

        for ((what, bytes) in listOf(
            "extended by 1 byte" to (sealed + byteArrayOf(0)),
            "extended by empty chunk" to (sealed + ByteArray(16)),
            "wrong key" to sealed,
            "format 0" to sealed.copyOf().also { it[4] = 0 },
            "bad magic" to ("NEF2".encodeToByteArray() + sealed.copyOfRange(4, sealed.size)),
            "last chunk tampered" to sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() },
            "header tampered" to sealed.copyOf().also { it[10] = (it[10] + 1).toByte() },
        )) {
            val useKey = if (what == "wrong key") containerKey(OTHER_CONTAINER) else key
            val source = MemoryRandomAccessSource(bytes)
            assertEquals(FileReaderOpening.Damaged, cipher.openFileReader(useKey, NOTE, source), what)
            assertEquals(1, source.closes, what)
        }

        // Wrong file UUID
        run {
            val source = MemoryRandomAccessSource(sealed)
            assertEquals(FileReaderOpening.Damaged, cipher.openFileReader(key, OTHER_NOTE, source))
            assertEquals(1, source.closes)
        }

        // Newer format
        run {
            val source = MemoryRandomAccessSource(sealed.copyOf().also { it[4] = 2 })
            assertEquals(FileReaderOpening.NewerFormat, cipher.openFileReader(key, NOTE, source))
            assertEquals(1, source.closes)
        }

        // Non-UUID throws and closes source
        run {
            val source = MemoryRandomAccessSource(sealed)
            assertFailsWith<IllegalArgumentException> { cipher.openFileReader(key, "not-a-uuid", source) }
            assertEquals(1, source.closes)
        }

        // Tampered middle chunk passes upfront open (last chunk is intact), then throws SealedFileDamagedException on read
        run {
            val middleTampered = sealed.copyOf().also { it[chunk1 + 10] = (it[chunk1 + 10] + 1).toByte() }
            val source = MemoryRandomAccessSource(middleTampered)
            val reader = assertIs<FileReaderOpening.Opened>(cipher.openFileReader(key, NOTE, source)).reader
            val buf = ByteArray(16)
            // Chunk 0 still reads fine
            assertEquals(16, reader.readAt(0L, buf, 0, 16))
            assertContentEquals(plain.copyOf(16), buf)
            // Chunk 1 throws SealedFileDamagedException
            assertFailsWith<SealedFileDamagedException> { reader.readAt(CHUNK_BYTES.toLong(), buf, 0, 16) }
            reader.close()
            assertEquals(1, source.closes)
        }

        // Wiping the container key blocks further reads even on the cached chunk
        run {
            val ephemeralKey = containerKey()
            val bytes = seal(plain, key = ephemeralKey)
            val source = MemoryRandomAccessSource(bytes)
            val reader = assertIs<FileReaderOpening.Opened>(cipher.openFileReader(ephemeralKey, NOTE, source)).reader
            val buf = ByteArray(16)
            assertEquals(16, reader.readAt(0L, buf, 0, 16))
            assertContentEquals(plain.copyOf(16), buf)
            ephemeralKey.wipe()
            assertFailsWith<IllegalStateException> { reader.readAt(0L, buf, 0, 16) }
            reader.close()
            assertEquals(1, source.closes)
        }
    }
}
