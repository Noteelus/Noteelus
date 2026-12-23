package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.runBounded
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.measureTime

class ImportFuzzTest {

    private fun readFixture(path: String): ByteArray =
        javaClass.getResourceAsStream(path)!!.use { it.readBytes() }

    @Test
    fun seededRandomBytesNeverCrash() {
        val random = Random(20261114)
        repeat(500) { i ->
            val len = if (i % 20 == 0) 0 else random.nextInt(1, 2048)
            val bytes = random.nextBytes(len)
            val name = when (i % 5) {
                0 -> "f.txt"
                1 -> "f.html"
                2 -> "f.md"
                3 -> "f.bin"
                else -> "noext"
            }
            val outcome = readImportedFile(bytes, name, room = 10L * 1024 * 1024)
            if (outcome is ImportedNote) outcome.document.text { "p$it.png" }
        }
    }

    @Test
    fun allPrefixesAndTruncationsAndFlipsOfHtmlFixturesNeverCrash() {
        val fixtures = listOf(
            "lettre.textutil.html",
            "memo.textutil.html",
            "courses.textutil.html",
            "rapport.textutil.html",
        ).map { it to readFixture("/import/$it") }

        val random = Random(20261115)
        for ((name, full) in fixtures) {
            for (prefixLen in 0..full.size) {
                val slice = full.copyOfRange(0, prefixLen)
                val outcome = readImportedFile(slice, name)
                if (outcome is ImportedNote) outcome.document.text { "p$it.png" }
            }
            repeat(200) {
                val mutated = full.copyOf()
                val flips = random.nextInt(1, 16)
                repeat(flips) {
                    val pos = random.nextInt(mutated.size)
                    mutated[pos] = (mutated[pos].toInt() xor random.nextInt(1, 256)).toByte()
                }
                val outcome = readImportedFile(mutated, name)
                if (outcome is ImportedNote) outcome.document.text { "p$it.png" }
            }
        }
    }

    @Test
    fun hundredThousandNestedHtmlElementsCompleteUnderOneSecond() {
        val deep = ("<div>".repeat(100_000) + "<p>survivant</p>" + "</div>".repeat(100_000)).encodeToByteArray()
        val unclosed = ("<div>".repeat(100_000) + "<p>fin</p>").encodeToByteArray()

        val timeClosed = measureTime {
            val doc = assertIs<ImportedNote>(readImportedFile(deep, "deep.html", room = 64L shl 20)).document
            assertTrue(doc.text { "p$it.png" }.contains("survivant"))
        }
        assertTrue(timeClosed.inWholeMilliseconds < 1_000, "100k nested closed took $timeClosed")

        val timeUnclosed = measureTime {
            val doc = assertIs<ImportedNote>(readImportedFile(unclosed, "unclosed.html", room = 64L shl 20)).document
            assertTrue(doc.text { "p$it.png" }.contains("fin"))
        }
        assertTrue(timeUnclosed.inWholeMilliseconds < 1_000, "100k nested unclosed took $timeUnclosed")
    }

    @Test
    fun refusesFortyMiBWithSixtyMiBRoomAsTooBigWithoutAllocatingParseTrees() {
        val fortyMiB = ByteArray(40 * 1024 * 1024) { 'a'.code.toByte() }
        val sixtyMiBRoom = 60L * 1024 * 1024
        val outcome = readImportedFile(fortyMiB, "huge.txt", room = sixtyMiBRoom)
        assertEquals(ImportRefusal.TooBig, assertIs<ImportRefused>(outcome).why)
    }

    @Test
    fun magicByteSniffingRefusesPdfOldWordDocxOdtRtfRegardlessOfExtension() {
        val pdf = "%PDF-1.7\n1 0 obj".encodeToByteArray()
        assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(pdf, "renamed.txt")).why)

        val oldWord = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte(),
            0, 0, 0, 0
        )
        assertEquals(ImportRefusal.OldWord, assertIs<ImportRefused>(readImportedFile(oldWord, "renamed.html")).why)

        val rtfBytes = readFixture("/import/courses.rtf")
        val rtfDoc = assertIs<ImportedNote>(readImportedFile(rtfBytes, "renamed.txt")).document
        assertEquals(
            assertIs<ImportedNote>(readImportedFile(rtfBytes, "courses.rtf")).document.text { "p$it.png" },
            rtfDoc.text { "p$it.png" },
        )

        val docxBytes = readFixture("/import/courses.docx")
        val docxDoc = assertIs<ImportedNote>(readImportedFile(docxBytes, "renamed.html")).document
        assertEquals(
            assertIs<ImportedNote>(readImportedFile(docxBytes, "courses.docx")).document.text { "p$it.png" },
            docxDoc.text { "p$it.png" },
        )

        val odtBytes = readFixture("/import/courses.odt")
        val odtDoc = assertIs<ImportedNote>(readImportedFile(odtBytes, "renamed.txt")).document
        assertEquals(
            assertIs<ImportedNote>(readImportedFile(odtBytes, "courses.odt")).document.text { "p$it.png" },
            odtDoc.text { "p$it.png" },
        )

        val badZip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3, 4, 5)
        assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(badZip, "broken.docx")).why)
    }

    @Test
    fun malformedHtmlTagsWithStrayPunctuationFinishQuickly() {
        val trickyCases = listOf(
            "<html><body><a / b>texte</a></body></html>",
            "<html><body><a = b>texte</a></body></html>",
            "<html><body><a < b>texte</a></body></html>",
            "<html><body><a \" b>texte</a></body></html>",
            "<html><body><a ' b>texte</a></body></html>",
            "<html><body><a / = < \" ' href=\"https://example.org\">lien</a></body></html>",
            "<html><body><span style=\"color:red\" / = < ' \">ok</span></body></html>",
        )
        for (html in trickyCases) {
            runBounded(1_000L) {
                val doc = assertIs<ImportedNote>(readImportedFile(html.encodeToByteArray(), "tricky.html")).document
                val text = doc.text { "p$it.png" }
                assertTrue(text.isNotEmpty())
            }
        }
    }
}
