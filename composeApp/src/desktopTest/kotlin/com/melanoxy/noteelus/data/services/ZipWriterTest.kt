package com.melanoxy.noteelus.data.services

import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.text.Normalizer
import java.time.LocalDateTime
import java.util.TimeZone
import java.util.zip.CRC32
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.time.Instant

// The zip of Télécharger dossier, read back as other apps read it
class ZipWriterTest {

    private val folder = createTempDirectory().toFile()

    @AfterTest
    fun deleteFiles() {
        folder.deleteRecursively()
    }

    private val modifiedAt = Instant.parse("2026-11-04T09:30:47Z")

    private val entries = listOf(
        ZipEntry("Idées d'été/Idées.md", "# Idées\n- [ ] été 🚀\r\n".encodeToByteArray(), modifiedAt),
        ZipEntry("Idées d'été/Vide.md", ByteArray(0), modifiedAt),
        ZipEntry("Idées d'été/Gros.md", Random(1).nextBytes(1024 * 1024), modifiedAt),
    )

    private fun write(entries: List<ZipEntry>): File {
        return File(folder, "Idées d'été.zip").apply { writeBytes(zipOf(entries)) }
    }

    // From the start, as an unzip that streams reads it. It checks each CRC and size
    private fun readInOrder(zip: File, charset: Charset = Charsets.UTF_8): List<Pair<String, ByteArray>> {
        return ZipInputStream(zip.inputStream(), charset).use { input ->
            generateSequence { input.nextEntry }.map { it.name to input.readBytes() }.toList()
        }
    }

    // From the directory at the end, as Finder, Files and Windows read it
    private fun readByDirectory(zip: File, charset: Charset = Charsets.UTF_8): List<Pair<String, ByteArray>> {
        return ZipFile(zip, charset).use { zipFile ->
            zipFile.entries().toList().map { it.name to zipFile.getInputStream(it).readBytes() }
        }
    }

    private fun assertSameFiles(expected: List<ZipEntry>, actual: List<Pair<String, ByteArray>>) {
        assertEquals(expected.map { it.path }, actual.map { it.first })
        expected.zip(actual).forEach { (entry, read) -> assertContentEquals(entry.bytes, read.second, entry.path) }
    }

    @Test
    fun eachFileComesBackWhole() {
        val zip = write(entries)

        assertSameFiles(entries, readInOrder(zip))
        assertSameFiles(entries, readByDirectory(zip))
    }

    @Test
    fun eachFileIsStoredWithItsCrcAndSize() {
        ZipFile(write(entries)).use { zipFile ->
            entries.forEach { entry ->
                val read = zipFile.getEntry(entry.path)
                assertEquals(java.util.zip.ZipEntry.STORED, read.method, entry.path)
                assertEquals(CRC32().apply { update(entry.bytes) }.value, read.crc, entry.path)
                assertEquals(entry.bytes.size.toLong(), read.size, entry.path)
                assertEquals(entry.bytes.size.toLong(), read.compressedSize, entry.path)
            }
        }
    }

    // The flag makes a reader that would take the names for the old DOS characters read UTF-8
    @Test
    fun theNamesSayTheyAreUtf8() {
        val zip = write(entries)
        val dosCharacters = Charset.forName("IBM437")

        assertSameFiles(entries, readInOrder(zip, dosCharacters))
        assertSameFiles(entries, readByDirectory(zip, dosCharacters))
    }

    @Test
    fun fiveHundredFilesComeBackInTheirOrder() {
        val manyEntries = (1..500).map { ZipEntry("Dossier/Note $it.md", "Note $it".encodeToByteArray(), modifiedAt) }
        val zip = write(manyEntries)

        assertSameFiles(manyEntries, readInOrder(zip))
        assertSameFiles(manyEntries, readByDirectory(zip))
    }

    // The format has the local time, with no zone, and counts seconds two by two. In Paris, an
    // hour ahead of UTC in winter and two in summer
    @Test
    fun eachFileHasItsDateInLocalTime() {
        val inSummer = Instant.parse("2026-07-01T09:30:47Z")
        val beforeTheFormat = Instant.parse("1979-06-01T12:00:00Z")
        val realTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        try {
            val zip = write(listOf(
                ZipEntry("a.md", ByteArray(0), modifiedAt),
                ZipEntry("b.md", ByteArray(0), inSummer),
                ZipEntry("c.md", ByteArray(0), beforeTheFormat),
            ))

            ZipFile(zip).use { zipFile ->
                assertEquals(LocalDateTime.of(2026, 11, 4, 10, 30, 46), zipFile.getEntry("a.md").timeLocal)
                assertEquals(LocalDateTime.of(2026, 7, 1, 11, 30, 46), zipFile.getEntry("b.md").timeLocal)
                assertEquals(LocalDateTime.of(1980, 1, 1, 0, 0, 0), zipFile.getEntry("c.md").timeLocal)
                // Read in the same zone, it is the instant of the note again
                assertEquals(Instant.parse("2026-11-04T09:30:46Z").toEpochMilliseconds(), zipFile.getEntry("a.md").time)
            }
        } finally {
            TimeZone.setDefault(realTimeZone)
        }
    }

    // What the Mac does with it: Finder's Archive Utility extracts as ditto does, and unzip is
    // the Terminal's. Elsewhere the tools are missing: the test is skipped, and the report says so
    @Test
    fun theMacUnzipsIt() {
        assumeTrue("ditto and unzip are the Mac's", File("/usr/bin/ditto").canExecute() && File("/usr/bin/unzip").canExecute())
        val zip = write(entries)

        val listing = run("/usr/bin/unzip", "-l", zip.path)
        entries.forEach { assertContains(listing, it.path) }
        assertContains(run("/usr/bin/unzip", "-t", zip.path), "No errors detected")

        val byUnzip = File(folder, "unzip")
        run("/usr/bin/unzip", "-q", zip.path, "-d", byUnzip.path)
        assertExtracted(byUnzip)
        val byDitto = File(folder, "ditto")
        run("/usr/bin/ditto", "-x", "-k", zip.path, byDitto.path)
        assertExtracted(byDitto)
    }

    private fun assertExtracted(extracted: File) {
        // The Mac may write an accent as a second character after its letter
        val files = extracted.walkTopDown().filter { it.isFile }
            .associateBy { Normalizer.normalize(it.relativeTo(extracted).path, Normalizer.Form.NFC) }
        assertEquals(entries.map { it.path }.toSet(), files.keys)
        entries.forEach { entry ->
            val file = files.getValue(entry.path)
            assertContentEquals(entry.bytes, file.readBytes(), entry.path)
            assertEquals("rw-r--r--", PosixFilePermissions.toString(Files.getPosixFilePermissions(file.toPath())), entry.path)
        }
    }

    // In a UTF-8 locale, as in the Terminal: in none, unzip shows each accent as « ?? »
    private fun run(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true)
            .apply { environment()["LANG"] = "en_US.UTF-8" }
            .start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(0, process.waitFor(), "${command.joinToString(" ")}:\n$output")
        return output
    }
}
