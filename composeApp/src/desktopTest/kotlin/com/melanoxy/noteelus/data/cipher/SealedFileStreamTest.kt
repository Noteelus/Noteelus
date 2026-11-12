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

    private fun open(sealed: ByteArray, fileUuid: String = NOTE, key: ContainerKey = this.key): Pair<FileOpening, ByteArray> {
        val input = ByteArrayInputStream(sealed)
        val output = ByteArrayOutputStream()
        val result = cipher.openFile(key, fileUuid, input::read, output::write)
        return result to output.toByteArray()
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
        val opened = ByteArrayOutputStream()
        assertIs<FileOpening.Opened>(cipher.openFile(key, NOTE, trickle(sealed), opened::write))
        assertContentEquals(plain, opened.toByteArray())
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
                ) { buffer, offset, length ->
                    maxAhead = max(maxAhead, read - opened)
                    opened += length
                    openedDigest.update(buffer, offset, length)
                }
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
        assertRefused(sealed, "another container's uuid, the same key", key = ContainerKey(OTHER_CONTAINER, key.bytes().copyOf()))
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

    // The contract the reader keeps: a chunk is written only once its tag is checked, so a file
    // changed in its second chunk gives its first chunk, then the refusal, and the caller throws
    // away what it got
    @Test
    fun aRefusalComesAfterTheChunksBeforeIt() {
        val (result, opened) = open(sealed.copyOf().also { it[chunk1 + 10] = (it[chunk1 + 10] + 1).toByte() })
        assertEquals(FileOpening.Damaged, result)
        assertContentEquals(plain.copyOf(CHUNK_BYTES), opened)
    }
}
