package com.melanoxy.noteelus.data.services

import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.Deflater
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

// The zip Importer reads (docs/design/encrypted-containers.md, « Decided while building K6 »): what
// Noteelus writes, stored, and what other programs write, deflated; and a zip that lies, which is
// refused, never read wrong
class ZipReaderTest {

    private fun inflated(compressed: ByteArray, size: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val made = inflate(compressed, 0, compressed.size, size.toLong()) { buffer, offset, length -> out.write(buffer, offset, length) }
        assertEquals(size.toLong(), made)
        return out.toByteArray()
    }

    private fun text(seed: Long, size: Int): ByteArray {
        val words = listOf("note", "conteneur", "chiffré", "mot de passe", "l'été", "🚀", "\n", "- [ ] à faire", "# Titre", "```kotlin\nval x = 1\n```")
        val random = Random(seed)
        return buildString { while (length < size) append(words[random.nextInt(words.size)]).append(' ') }.encodeToByteArray().copyOf(size)
    }

    // ---- DEFLATE ----

    @Test
    fun whatTheJdkDeflatesInflatesToTheSameBytesAtEveryLevelAndStrategy() {
        val random = Random(7)
        val noise = ByteArray(200_000).also { random.nextBytes(it) }
        val zeros = ByteArray(300_000)
        val inputs = listOf(
            ByteArray(0), byteArrayOf(42), text(1, 100), text(2, 70_000), text(3, 1_000_000), noise, zeros,
            ByteArray(100_000) { (it % 251).toByte() }, text(4, 40_000) + noise.copyOf(40_000) + text(5, 40_000),
        )
        for (input in inputs) {
            for (level in listOf(0, 1, 4, 6, 9)) {
                for (strategy in listOf(Deflater.DEFAULT_STRATEGY, Deflater.FILTERED, Deflater.HUFFMAN_ONLY)) {
                    assertContentEquals(input, inflated(deflated(input, level, strategy), input.size), "size ${input.size}, level $level, strategy $strategy")
                }
            }
        }
    }

    @Test
    fun aStreamThatSaysMoreThanItsSizeIsStoppedAtTheSizeItSaid() {
        val bomb = deflated(ByteArray(50_000_000))
        assertEquals(true, bomb.size < 100_000, "the bomb is small: ${bomb.size}")
        var given = 0L
        assertFailsWith<InflateException> {
            inflate(bomb, 0, bomb.size, 1_000) { _, _, length -> given += length }
        }
        assertEquals(true, given <= 1_000, "nothing more than the size it said was given: $given")
    }

    @Test
    fun aCutStreamAndAGarbledOneAreRefused() {
        val whole = deflated(text(8, 50_000))
        assertFailsWith<InflateException> { inflated(whole.copyOf(whole.size / 2), 50_000) }
        val random = Random(9)
        repeat(300) {
            val garbled = ByteArray(200).also { random.nextBytes(it) }
            // Garbage is refused or, at the very most, inflates to a few bytes: never a crash of another kind
            try {
                inflate(garbled, 0, garbled.size, 10_000) { _, _, _ -> }
            } catch (e: InflateException) {
                // refused
            }
        }
    }

    @Test
    fun aDistanceBeforeTheStartAndAnOverSubscribedCodeAreRefused() {
        // Fixed block, last: a match of length 3 at distance 1 with nothing before it
        // bits: BFINAL 1, BTYPE 01, then the length symbol 257 (7 bits 0000001) and distance 0 (5 bits)
        val farBack = byteArrayOf(0b00000011, 0b00000010, 0b00000000, 0b00000000)
        assertFailsWith<InflateException> { inflate(farBack, 0, farBack.size, 100) { _, _, _ -> } }
        // A dynamic block whose code-length code gives three symbols a code of length 1: a code of one bit
        // holds two, so these are over-subscribed
        val bits = BitWriter()
        bits.put(1, 1) // the last block
        bits.put(2, 2) // dynamic
        bits.put(0, 5) // 257 literal codes
        bits.put(0, 5) // 1 distance code
        bits.put(7, 4) // 11 code length codes
        repeat(11) { bits.put(1, 3) }
        val overSubscribed = bits.bytes()
        val refused = assertFailsWith<InflateException> { inflate(overSubscribed, 0, overSubscribed.size, 100) { _, _, _ -> } }
        assertEquals("length code", refused.message)
    }

    // Bits as DEFLATE reads them: the lowest first
    private class BitWriter {
        private val out = ByteArrayOutputStream()
        private var buffer = 0
        private var count = 0

        fun put(value: Int, bits: Int) {
            for (i in 0 until bits) {
                buffer = buffer or (((value shr i) and 1) shl count)
                if (++count == 8) { out.write(buffer); buffer = 0; count = 0 }
            }
        }

        fun bytes(): ByteArray {
            if (count > 0) {
                out.write(buffer)
                buffer = 0
                count = 0
            }
            return out.toByteArray() + ByteArray(8)
        }
    }

    // ---- THE ZIP ----

    @Test
    fun theZipsNoteelusWritesReadBackStoredWithTheirFoldersAndAccents() {
        val entries = listOf(
            ZipEntry("Idées/Plan d'été.md", "# Plan\né".encodeToByteArray(), Instant.fromEpochSeconds(1_700_000_000)),
            ZipEntry("Vide/", ByteArray(0), Instant.fromEpochSeconds(1_700_000_000)),
            ZipEntry("Idées/Zéro.txt", ByteArray(0), Instant.fromEpochSeconds(1_700_000_000)),
        )
        val archive = ZipArchive.of(zipOf(entries))
        assertEquals(listOf("Idées/Plan d'été.md", "Vide", "Idées/Zéro.txt"), archive.entries.map { it.path })
        assertEquals(listOf(false, true, false), archive.entries.map { it.isDirectory })
        assertContentEquals("# Plan\né".encodeToByteArray(), archive.entries[0].bytes())
        assertContentEquals(ByteArray(0), archive.entries[2].bytes())
    }

    @Test
    fun aZipMadeByAnotherProgramReadsDeflatedWithItsDataDescriptors() {
        val notes = listOf("Travail/Un.md" to text(10, 30_000), "Travail/Deux.txt" to text(11, 5), "Travail/Trois.md" to ByteArray(0))
        for (level in listOf(0, 1, 6, 9)) {
            val archive = ZipArchive.of(javaZip(notes, level))
            assertEquals(notes.map { it.first }, archive.entries.map { it.path })
            notes.forEachIndexed { index, (_, bytes) -> assertContentEquals(bytes, archive.entries[index].bytes(), "level $level") }
        }
    }

    @Test
    fun anEntryCanBeReadInPiecesWithoutBeingHeldWhole() {
        val big = ByteArray(5_000_000) { (it * 31).toByte() }
        for (zip in listOf(zipOf(listOf(ZipEntry("grand.bin", big, Instant.fromEpochSeconds(0)))), javaZip(listOf("grand.bin" to big)))) {
            val out = ByteArrayOutputStream()
            var biggest = 0
            ZipArchive.of(zip).entries.single().copyTo { buffer, offset, length -> biggest = maxOf(biggest, length); out.write(buffer, offset, length) }
            assertContentEquals(big, out.toByteArray())
            assertEquals(true, biggest <= 65_536, "pieces of at most 64 KiB: $biggest")
        }
    }

    @Test
    fun aZipWithAZipCommentAndAFakeEndRecordInItReadsByTheRealOne() {
        val zip = rawZip(listOf(stored("a.md", "un".encodeToByteArray())), comment = "PK\u0005\u0006 fausse fin".encodeToByteArray())
        assertEquals(listOf("a.md"), ZipArchive.of(zip).entries.map { it.path })
    }

    @Test
    fun namesAreCleanedOfDotsAndEmptyPartsAndBackslashes() {
        val zip = rawZip(listOf(stored("./a//b/./c.md", "x".encodeToByteArray()), stored("d\\e.md", "y".encodeToByteArray())))
        assertEquals(listOf("a/b/c.md", "d/e.md"), ZipArchive.of(zip).entries.map { it.path })
    }

    // ---- WHAT IS REFUSED, WHOLE ----

    private fun refusal(zip: ByteArray): ZipProblemKind = assertFailsWith<ZipProblem> {
        // Refused at the reading of the directory, or at the first byte asked of an entry
        ZipArchive.of(zip).entries.forEach { if (!it.isDirectory) it.bytes() }
    }.kind

    @Test
    fun aPathThatClimbsOutOrIsAbsoluteOrNamesADriveRefusesTheWholeZip() {
        for (name in listOf("../evil.md", "a/../../evil.md", "..\\evil.md", "/etc/evil.md", "C:/evil.md", "c:\\evil.md", "a/b/../../../c.md", "x\u0000.md")) {
            assertEquals(ZipProblemKind.Unsafe, refusal(rawZip(listOf(stored("bon.md", ByteArray(1)), stored(name, ByteArray(1))))), name)
        }
    }

    @Test
    fun aSymbolicLinkAndADeviceRefuseTheWholeZip() {
        val link = RawEntry("lien", "../../secret".encodeToByteArray(), madeBy = FROM_UNIX, attributes = SYMLINK_ATTRIBUTES)
        assertEquals(ZipProblemKind.Unsafe, refusal(rawZip(listOf(stored("bon.md", ByteArray(1)), link))))
        val device = RawEntry("dev", ByteArray(0), madeBy = FROM_UNIX, attributes = 0x2180L shl 16)
        assertEquals(ZipProblemKind.Unsafe, refusal(rawZip(listOf(device))))
        // A file, a folder and a link whose host is not Unix carry no mode: only Unix says it
        val file = RawEntry("fichier", "x".encodeToByteArray(), madeBy = FROM_UNIX, attributes = FILE_ATTRIBUTES)
        assertEquals(listOf("fichier"), ZipArchive.of(rawZip(listOf(file))).entries.map { it.path })
    }

    @Test
    fun aZipThatPromisesTooManyBytesIsRefusedBeforeAnyIsInflated() {
        val bomb = deflated(ByteArray(1_000_000))
        // 3 entries of 1 GiB: 3 GiB in all
        val heavy = (1..3).map { RawEntry("$it.bin", bomb, method = 8, size = 1L shl 30, crc = 0) }
        assertEquals(ZipProblemKind.TooBig, refusal(rawZip(heavy)))
        assertEquals(ZipProblemKind.TooBig, refusal(rawZip(listOf(RawEntry("1.bin", bomb, method = 8, size = (1L shl 30) + 1, crc = 0)))))
    }

    @Test
    fun theMostAZipWithoutZip64HoldsReads() {
        val many = (0 until ZIP_MAX_ENTRIES).map { stored("$it.md", ByteArray(0)) }
        assertEquals(ZIP_MAX_ENTRIES, ZipArchive.of(rawZip(many)).entries.size)
    }

    @Test
    fun aStreamThatInflatesToMoreThanItSaidAndOneThatInflatesToLessAreRefusedWhenRead() {
        val data = ByteArray(100_000)
        val zip = deflated(data)
        // Says 10 bytes, holds 100 000
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(RawEntry("a.bin", zip, method = 8, size = 10, crc = crcOf(data.copyOf(10)))))))
        // Says 200 000, holds 100 000
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(RawEntry("a.bin", zip, method = 8, size = 200_000, crc = crcOf(data))))))
    }

    @Test
    fun aCrcThatDoesNotHoldAndATruncatedZipAreRefused() {
        val data = "texte".encodeToByteArray()
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(RawEntry("a.md", data, crc = crcOf(data) xor 1)))))
        val zip = zipOf(listOf(ZipEntry("a.md", data, Instant.fromEpochSeconds(0))))
        for (cut in listOf(0, 10, zip.size / 2, zip.size - 1)) assertEquals(ZipProblemKind.Unreadable, refusal(zip.copyOf(cut)), "cut at $cut")
        assertEquals(ZipProblemKind.Unreadable, refusal("ceci n'est pas un zip du tout, mais assez long pour avoir une fin".encodeToByteArray()))
    }

    @Test
    fun anEncryptedEntryZip64SeveralDisksAndTwoNamesForOneEntryAreRefused() {
        val data = "x".encodeToByteArray()
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(RawEntry("a.md", data, flags = 0x0801)))))
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(RawEntry("a.md", data, size = 0xFFFFFFFFL, compressedSize = 0xFFFFFFFFL)))))
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(stored("a.md", data)), endRecord = { end -> end.also { it[4] = 1 } })))
        // The directory says one name, the header of the file another
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(RawEntry("index.json", data, localName = "autre.json")))))
        // Two entries of one path
        assertEquals(ZipProblemKind.Unreadable, refusal(rawZip(listOf(stored("a.md", data), stored("a.md", data)))))
    }

    @Test
    fun aMethodThisVersionDoesNotReadIsRefusedWhenItsEntryIsAskedFor() {
        val archive = ZipArchive.of(rawZip(listOf(stored("bon.md", "ok".encodeToByteArray()), RawEntry("rare.bin", ByteArray(4), method = 12))))
        assertContentEquals("ok".encodeToByteArray(), archive.entries[0].bytes())
        assertFailsWith<ZipProblem> { archive.entries[1].bytes() }
    }

    @Test
    fun anEntryTooBigToBeHeldWholeIsRefusedForBytesButReadInPieces() {
        val size = (ZIP_MAX_WHOLE_ENTRY_BYTES + 1).toInt()
        val data = ByteArray(size)
        val entry = ZipArchive.of(rawZip(listOf(deflatedEntry("grand.bin", data)))).entries.single()
        assertEquals(ZipProblemKind.TooBig, assertFailsWith<ZipProblem> { entry.bytes() }.kind)
        var given = 0L
        entry.copyTo { _, _, length -> given += length }
        assertEquals(size.toLong(), given)
    }
}
