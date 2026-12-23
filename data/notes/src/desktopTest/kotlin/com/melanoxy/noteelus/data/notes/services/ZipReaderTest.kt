package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.Crc32
import com.melanoxy.noteelus.core.platform.InflateException
import com.melanoxy.noteelus.core.platform.ZIP_MAX_ENTRIES
import com.melanoxy.noteelus.core.platform.ZIP_MAX_WHOLE_ENTRY_BYTES
import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.ZipEntry
import com.melanoxy.noteelus.core.platform.ZipProblem
import com.melanoxy.noteelus.core.platform.ZipProblemKind
import com.melanoxy.noteelus.core.platform.inflate
import com.melanoxy.noteelus.core.platform.zipOf
import com.melanoxy.noteelus.data.notes.vault.contents
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.testing.core.FILE_ATTRIBUTES
import com.melanoxy.noteelus.testing.core.FROM_UNIX
import com.melanoxy.noteelus.testing.core.RawEntry
import com.melanoxy.noteelus.testing.core.SYMLINK_ATTRIBUTES
import com.melanoxy.noteelus.testing.core.crcOf
import com.melanoxy.noteelus.testing.core.deflated
import com.melanoxy.noteelus.testing.core.deflatedEntry
import com.melanoxy.noteelus.testing.core.javaZip
import com.melanoxy.noteelus.testing.core.rawZip
import com.melanoxy.noteelus.testing.core.stored
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import java.util.zip.Deflater
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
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
    fun aMethodThisVersionDoesNotReadRefusesTheWholeZipAsTheJdkRefusesIt() {
        // Changed by the check of K6: the JDK refuses such a zip whole, and so does Importer now
        val problem = assertFailsWith<ZipProblem> { ZipArchive.of(rawZip(listOf(stored("bon.md", "ok".encodeToByteArray()), RawEntry("rare.bin", ByteArray(4), method = 12)))) }
        assertEquals(ZipProblemKind.Unreadable, problem.kind)
    }

    @Test
    fun aPlainFolderThatHoldsAFileNamedLikeAPieceIsNotAContainer() {
        // A user's own « x.nnote » and « y.nkey » beside a note, and a plain index.json: its notes come in
        val zip = rawZip(listOf(
            stored("Dossier/x.nnote", "pas une note scellée".encodeToByteArray()),
            stored("Dossier/y.nkey", "pas une clé".encodeToByteArray()),
            stored("Dossier/index.json", "{\"kind\":\"mine\"}".encodeToByteArray()),
            stored("Dossier/note.md", "une note".encodeToByteArray()),
        ))
        val contents = ZipArchive.of(zip).contents()
        assertEquals(emptyList(), contents.folders.map { it.displayName })
        assertEquals(listOf("Dossier/note.md"), contents.notes.map { it.path })
    }

    // ---- WHAT THE CHECK OF K6 FOUND (ZipFuzzTest found them against the JDK) ----

    @Test
    fun aSizeItsBytesCannotMakeIsRefusedBeforeAnythingIsAllocated() {
        // 2 GiB said by 1 KB of deflate, and 64 MiB by 1 KB: no inflater makes more than 1032 bytes of one
        for (said in listOf(1L shl 31, 64L shl 20)) {
            val small = deflated(ByteArray(1000) { 1 }).copyOf(1000)
            val problem = assertFailsWith<ZipProblem> { ZipArchive.of(rawZip(listOf(RawEntry("note.md", small, method = 8, size = minOf(said, (1L shl 30)), crc = 0)))) }
            assertEquals(ZipProblemKind.Unreadable, problem.kind)
        }
        // A size that could be true is not allocated before its bytes come: 60 MiB said, 60 KB there
        val threads = java.lang.management.ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val data = deflated(ByteArray(60_000) { (it % 251).toByte() })
        val archive = ZipArchive.of(rawZip(listOf(RawEntry("note.md", data, method = 8, size = minOf(60L shl 20, data.size * 1000L), crc = 0))))
        @Suppress("DEPRECATION") val id = Thread.currentThread().id
        val before = threads.getThreadAllocatedBytes(id)
        assertFailsWith<ZipProblem> { archive.entries.single().bytes() }
        assertTrue(threads.getThreadAllocatedBytes(id) - before < 8L shl 20, "allocated from the size said")
    }

    @Test
    fun twoEntriesOnTheSameBytesAreRefused() {
        // The overlapping bomb: an entry's whole local header « b.md » held inside the bytes of « a.md »,
        // and the directory's line of « b.md » pointing at it. Each name agrees with its header
        val inner = rawZip(listOf(stored("b.md", "x".encodeToByteArray()))).copyOf(30 + 4 + 1)
        val bytes = rawZip(listOf(stored("a.md", inner), stored("b.md", "x".encodeToByteArray())))
        val second = bytes.size - 22 - (46 + 4)
        bytes[second + 42] = 34; bytes[second + 43] = 0; bytes[second + 44] = 0; bytes[second + 45] = 0
        assertFailsWith<ZipProblem> { ZipArchive.of(bytes) }
        assertEquals(2, ZipArchive.of(rawZip(listOf(stored("a.md", inner), stored("b.md", "x".encodeToByteArray())))).entries.size)
    }

    @Test
    fun aDirectoryThatIsNotWhereTheEndRecordSaysOrLongerThanItsEntriesIsRefused() {
        val zip = rawZip(listOf(stored("a.md", "un".encodeToByteArray())))
        // Bytes before the zip, as a self-extracting one has: the JDK reads it from the end record's place
        assertFailsWith<ZipProblem> { ZipArchive.of(ByteArray(10) + zip) }
        // Bytes between the directory and the end record, every offset still true: the JDK then reads
        // the directory 7 bytes further on, so this reader must not read it where it says either
        val end = zip.size - 22
        val gap = zip.copyOfRange(0, end) + ByteArray(7) + zip.copyOfRange(end, zip.size)
        assertFailsWith<ZipProblem> { ZipArchive.of(gap) }
        // One entry said where the directory holds a second line
        val two = rawZip(listOf(stored("a.md", "un".encodeToByteArray()), stored("b.md", "deux".encodeToByteArray())))
        val twoEnd = two.size - 22
        two[twoEnd + 8] = 1; two[twoEnd + 10] = 1
        assertFailsWith<ZipProblem> { ZipArchive.of(two) }
    }

    @Test
    fun namesNotFlaggedUtf8AreReadAsCp437AndAFlaggedOneThatIsNotUtf8IsRefused() {
        val cp437 = java.nio.charset.Charset.forName("IBM437")
        val all = String(ByteArray(128) { (it + 0x80).toByte() }, cp437)
        val raw = ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out, cp437).use { it.putNextEntry(java.util.zip.ZipEntry(all)); it.closeEntry() }
        }.toByteArray()
        assertEquals(all, ZipArchive.of(raw).entries.single().path)
        // « é » in UTF-8 is C3 A9; E9 2E is not UTF-8. Both headers changed alike
        val flagged = rawZip(listOf(RawEntry("caf\u00e9.md", ByteArray(0)))).also { bytes ->
            for (at in 0 until bytes.size - 1) if (bytes[at] == 0xC3.toByte() && bytes[at + 1] == 0xA9.toByte()) { bytes[at] = 0xE9.toByte(); bytes[at + 1] = 0x2E }
        }
        assertFailsWith<ZipProblem> { ZipArchive.of(flagged) }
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

    @Test
    fun streamingRandomAccessZipArchiveReadsStoredAndDeflatedWithoutLoadingWholeFile() = kotlinx.coroutines.runBlocking {
        val file = File.createTempFile("streamed-zip-", ".zip").apply { deleteOnExit() }
        try {
            val bigSize = 60 * 1024 * 1024 // 60 MiB stored entry + deflated entry
            val bigCrc = Crc32().apply {
                val block = ByteArray(64 * 1024) { (it % 251).toByte() }
                var remaining = bigSize
                while (remaining > 0) {
                    val n = minOf(block.size, remaining)
                    update(block, 0, n)
                    remaining -= n
                }
            }.value()
            val noteBytes = "Une note compressée en deflate\n".repeat(400).encodeToByteArray()
            val noteCrc = Crc32().apply { update(noteBytes, 0, noteBytes.size) }.value()
            val deflatedNote = deflated(noteBytes)

            val entriesMeta = mutableListOf<Triple<ByteArray, Int, Int>>() // name, method, crc
            java.io.FileOutputStream(file).use { fos ->
                val offsets = mutableListOf<Long>()
                val sizes = mutableListOf<Pair<Long, Long>>() // comp, uncomp
                fun writeLocalHeader(name: ByteArray, method: Int, crc: Int, compSize: Long, uncompSize: Long) {
                    val hdr = java.nio.ByteBuffer.allocate(30).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    hdr.putInt(0x04034b50)
                    hdr.putShort(20)
                    hdr.putShort(0x0800)
                    hdr.putShort(method.toShort())
                    hdr.putInt(0)
                    hdr.putInt(crc)
                    hdr.putInt(compSize.toInt())
                    hdr.putInt(uncompSize.toInt())
                    hdr.putShort(name.size.toShort())
                    hdr.putShort(0)
                    fos.write(hdr.array())
                    fos.write(name)
                }

                // 1. Big stored file
                val bigName = "media/film.bin".encodeToByteArray()
                offsets += fos.channel.position()
                writeLocalHeader(bigName, 0, bigCrc, bigSize.toLong(), bigSize.toLong())
                val block = ByteArray(64 * 1024) { (it % 251).toByte() }
                var remaining = bigSize
                while (remaining > 0) {
                    val n = minOf(block.size, remaining)
                    fos.write(block, 0, n)
                    remaining -= n
                }
                entriesMeta += Triple(bigName, 0, bigCrc)
                sizes += bigSize.toLong() to bigSize.toLong()

                // 2. Deflated note
                val noteName = "note.md".encodeToByteArray()
                offsets += fos.channel.position()
                writeLocalHeader(noteName, 8, noteCrc, deflatedNote.size.toLong(), noteBytes.size.toLong())
                fos.write(deflatedNote)
                entriesMeta += Triple(noteName, 8, noteCrc)
                sizes += deflatedNote.size.toLong() to noteBytes.size.toLong()

                // Central directory
                val dirStart = fos.channel.position()
                for (i in entriesMeta.indices) {
                    val (name, method, crc) = entriesMeta[i]
                    val (compSize, uncompSize) = sizes[i]
                    val cd = java.nio.ByteBuffer.allocate(46).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    cd.putInt(0x02014b50)
                    cd.putShort(20)
                    cd.putShort(20)
                    cd.putShort(0x0800)
                    cd.putShort(method.toShort())
                    cd.putInt(0)
                    cd.putInt(crc)
                    cd.putInt(compSize.toInt())
                    cd.putInt(uncompSize.toInt())
                    cd.putShort(name.size.toShort())
                    cd.putShort(0)
                    cd.putShort(0)
                    cd.putShort(0)
                    cd.putShort(0)
                    cd.putInt(0)
                    cd.putInt(offsets[i].toInt())
                    fos.write(cd.array())
                    fos.write(name)
                }
                val dirSize = fos.channel.position() - dirStart
                val eocd = java.nio.ByteBuffer.allocate(22).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                eocd.putInt(0x06054b50)
                eocd.putShort(0)
                eocd.putShort(0)
                eocd.putShort(entriesMeta.size.toShort())
                eocd.putShort(entriesMeta.size.toShort())
                eocd.putInt(dirSize.toInt())
                eocd.putInt(dirStart.toInt())
                eocd.putShort(0)
                fos.write(eocd.array())
            }

            val threads = java.lang.management.ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
            @Suppress("DEPRECATION") val id = Thread.currentThread().id
            val source = assertNotNull(PlatformFile(file).openRandomAccess())
            val before = threads.getThreadAllocatedBytes(id)
            ZipArchive.of(source).use { archive ->
                val storedEntry = archive.entries.first { it.path == "media/film.bin" }
                var streamedCount = 0L
                storedEntry.copyTo { _, _, length -> streamedCount += length }
                assertEquals(bigSize.toLong(), streamedCount)

                val deflatedEntry = archive.entries.first { it.path == "note.md" }
                assertContentEquals(noteBytes, deflatedEntry.bytes())
            }
            val allocated = threads.getThreadAllocatedBytes(id) - before
            assertTrue(allocated < 8L shl 20, "Expected < 8 MiB allocated when streaming 60 MiB zip, got $allocated")

            // Verify close() closes source on both normal close and invalid-zip refusal
            var closedOk = false
            val zipBytes = zipOf(listOf(ZipEntry("a.md", "ok".encodeToByteArray(), Instant.fromEpochSeconds(0))))
            val trackedSource = object : RandomAccessByteSource by ByteArrayRandomAccessSource(zipBytes) {
                override fun close() { closedOk = true }
            }
            ZipArchive.of(trackedSource).use { assertEquals(1, it.entries.size) }
            assertTrue(closedOk, "ZipArchive.close() must close its RandomAccessByteSource")

            var closedOnError = false
            val badSource = object : RandomAccessByteSource by ByteArrayRandomAccessSource("not a zip at all".encodeToByteArray()) {
                override fun close() { closedOnError = true }
            }
            assertFailsWith<ZipProblem> { ZipArchive.of(badSource) }
            assertTrue(closedOnError, "ZipArchive.of failure must close its RandomAccessByteSource")
            assertFalse(ZipArchive.of(zipBytes).entries.isEmpty())
        } finally {
            file.delete()
        }
    }
}
