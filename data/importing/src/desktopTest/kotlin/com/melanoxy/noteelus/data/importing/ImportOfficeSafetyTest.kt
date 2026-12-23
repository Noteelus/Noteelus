package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.TestZipEntry
import com.melanoxy.noteelus.testing.core.readFixtureResource
import com.melanoxy.noteelus.testing.core.runBounded
import com.melanoxy.noteelus.testing.core.zipFromEntries
import com.melanoxy.noteelus.testing.core.zipResourceFolder
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImportOfficeSafetyTest {

    private fun allOfficeFixtures(): List<Pair<String, ByteArray>> {
        val madeDocx = "made.docx" to zipResourceFolder("/import/made/docx")
        val madeOdt = "made.odt" to zipResourceFolder("/import/made/odt", mimetypeFirstStored = true)
        val madeRtf = "word-made.rtf" to readFixtureResource("/import/made/word-made.rtf")
        val real = listOf("rapport", "courses", "lettre", "memo").flatMap { base ->
            listOf("docx", "odt", "rtf").map { ext -> "$base.$ext" to readFixtureResource("/import/$base.$ext") }
        }
        return listOf(madeDocx, madeOdt, madeRtf) + real
    }

    @Test
    fun allPrefixesAndRandomByteFlipsNeverCrashAndStayUnderOneSecond() {
        val fixtures = allOfficeFixtures()
        val random = Random(20261116)

        for ((name, full) in fixtures) {
            runBounded(30_000L) {
                val upTo4k = minOf(4_000, full.size)
                for (len in 0..upTo4k) {
                    val t0 = System.nanoTime()
                    val outcome = readImportedFile(full.copyOfRange(0, len), name)
                    if (outcome is ImportedNote) outcome.document.render { "p$it.png" }
                    val elapsedMs = (System.nanoTime() - t0) / 1_000_000
                    assertTrue(elapsedMs < 1_000, "Prefix len=$len of $name took ${elapsedMs}ms")
                }
                var len = 4_001
                while (len <= full.size) {
                    val t0 = System.nanoTime()
                    val outcome = readImportedFile(full.copyOfRange(0, len), name)
                    if (outcome is ImportedNote) outcome.document.render { "p$it.png" }
                    val elapsedMs = (System.nanoTime() - t0) / 1_000_000
                    assertTrue(elapsedMs < 1_000, "Prefix len=$len of $name took ${elapsedMs}ms")
                    len += 997
                }
                repeat(300) { flipIdx ->
                    val mutated = full.copyOf()
                    if (mutated.isNotEmpty()) {
                        val flips = random.nextInt(1, 16)
                        repeat(flips) {
                            val pos = random.nextInt(mutated.size)
                            mutated[pos] = (mutated[pos].toInt() xor random.nextInt(1, 256)).toByte()
                        }
                    }
                    val t0 = System.nanoTime()
                    val outcome = readImportedFile(mutated, name)
                    if (outcome is ImportedNote) outcome.document.render { "p$it.png" }
                    val elapsedMs = (System.nanoTime() - t0) / 1_000_000
                    assertTrue(elapsedMs < 1_000, "Flip #$flipIdx of $name took ${elapsedMs}ms")
                }
            }
        }
    }

    @Test
    fun docxZipBombsAndSmallRoomAreRefusedSafely() {
        val typesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent().encodeToByteArray()

        // 1. Entry claiming 3 GiB uncompressed size in central directory / local header.
        val placeholderDoc = "<w:document/>".encodeToByteArray()
        val zipTemplate = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", typesXml),
                TestZipEntry("word/document.xml", placeholderDoc),
            )
        )
        val threeGiB = 3L shl 30
        val threeGiBBomb = patchZipDeclaredSize(zipTemplate, "word/document.xml", threeGiB.toInt())
        assertEquals(ImportRefusal.TooBig, assertIs<ImportRefused>(readImportedFile(threeGiBBomb, "3gb.docx")).why)

        // 2. Deflated stream whose actual inflated payload exceeds declared size.
        val bigPayload = "A".repeat(20_000).encodeToByteArray()
        val lyingZip = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", typesXml),
                TestZipEntry("word/document.xml", bigPayload),
            )
        ).let { patchZipDeclaredSize(it, "word/document.xml", 10) }
        val lyingOutcome = runBounded(1_000L) { readImportedFile(lyingZip, "bomb.docx") }
        assertIs<ImportRefused>(lyingOutcome)

        // 3. Valid docx whose declared XML parts exceed room / 2 under a small room budget.
        val normalDocx = zipResourceFolder("/import/made/docx")
        val tinyRoom = normalDocx.size.toLong() * 4L // Passes bytes <= room / 3, fails 8 * xml + 3 * pic > room / 2.
        assertEquals(ImportRefusal.TooBig, assertIs<ImportRefused>(readImportedFile(normalDocx, "made.docx", room = tinyRoom)).why)
    }

    @Test
    fun odtBillionTableRepeatsDoNotOomOrHang() {
        val contentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
              xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
              xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0">
              <office:body><office:text>
                <table:table>
                  <table:table-column table:number-columns-repeated="1000000000"/>
                  <table:table-row table:number-rows-repeated="1000000000">
                    <table:table-cell><text:p>A</text:p></table:table-cell>
                    <table:table-cell table:number-columns-repeated="1000000000"><text:p/></table:table-cell>
                  </table:table-row>
                  <table:table-row>
                    <table:table-cell><text:p>B</text:p></table:table-cell>
                    <table:table-cell><text:p>C</text:p></table:table-cell>
                  </table:table-row>
                </table:table>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent().encodeToByteArray()

        val odtBytes = zipFromEntries(
            listOf(
                TestZipEntry("mimetype", "application/vnd.oasis.opendocument.text".encodeToByteArray(), stored = true),
                TestZipEntry("content.xml", contentXml),
            )
        )
        runBounded(1_000L) {
            val outcome = readImportedFile(odtBytes, "billion.odt")
            assertIs<ImportedNote>(outcome).document.render { "p$it.png" }
        }
    }

    @Test
    fun hundredThousandNestedElementsAndBracesCompleteQuicklyWithoutOverflow() {
        val typesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent().encodeToByteArray()

        val deepTblXml = (
            """<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""" +
                "<w:tbl><w:tr><w:tc>".repeat(100_000) +
                "<w:p><w:r><w:t>ok</w:t></w:r></w:p>" +
                "</w:tc></w:tr></w:tbl>".repeat(100_000) +
                "</w:body></w:document>"
            ).encodeToByteArray()
        val deepDocx = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", typesXml),
                TestZipEntry("word/document.xml", deepTblXml),
            )
        )
        runBounded(1_000L) {
            assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(deepDocx, "deep.docx")).why)
        }

        val deepListXml = (
            """<?xml version="1.0" encoding="UTF-8"?><office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:text>""" +
                "<text:list><text:list-item>".repeat(100_000) +
                "<text:p>ok</text:p>" +
                "</text:list-item></text:list>".repeat(100_000) +
                "</office:text></office:body></office:document-content>"
            ).encodeToByteArray()
        val deepOdtList = zipFromEntries(
            listOf(
                TestZipEntry("mimetype", "application/vnd.oasis.opendocument.text".encodeToByteArray(), stored = true),
                TestZipEntry("content.xml", deepListXml),
            )
        )
        runBounded(1_000L) {
            assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(deepOdtList, "deeplist.odt")).why)
        }

        val deepSpanXml = (
            """<?xml version="1.0" encoding="UTF-8"?><office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:text><text:p>""" +
                "<text:span>".repeat(100_000) +
                "ok" +
                "</text:span>".repeat(100_000) +
                "</text:p></office:text></office:body></office:document-content>"
            ).encodeToByteArray()
        val deepOdtSpan = zipFromEntries(
            listOf(
                TestZipEntry("mimetype", "application/vnd.oasis.opendocument.text".encodeToByteArray(), stored = true),
                TestZipEntry("content.xml", deepSpanXml),
            )
        )
        runBounded(1_000L) {
            assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(deepOdtSpan, "deepspan.odt")).why)
        }

        val deepRtf = ("{\\rtf1" + "{".repeat(100_000) + "vivant" + "}".repeat(100_000) + "}").encodeToByteArray()
        runBounded(1_000L) {
            val doc = assertIs<ImportedNote>(readImportedFile(deepRtf, "deep.rtf")).document
            val rendered = doc.render { "p$it.png" }
            assertEquals("vivant", rendered.text)
            assertTrue((rendered.losses[ImportLoss.CutShort] ?: 0) >= 1)
        }
    }

    @Test
    fun pathTraversalAndSpreadsheetPackagesAreUnreadableAndWrongExtensionsReadByContent() {
        val evilZip = zipFromEntries(
            listOf(
                TestZipEntry("../evil.txt", "oops".encodeToByteArray()),
            )
        )
        assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(evilZip, "evil.docx")).why)

        val spreadsheetTypes = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            </Types>
        """.trimIndent().encodeToByteArray()
        val spreadsheetDocxLike = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", spreadsheetTypes),
                TestZipEntry("word/document.xml", "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p><w:r><w:t>x</w:t></w:r></w:p></w:body></w:document>".encodeToByteArray()),
            )
        )
        assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(spreadsheetDocxLike, "fake.docx")).why)

        val wrongExts = listOf("txt", "md", "html", "bin", "docx", "odt", "rtf")
        for ((name, bytes) in allOfficeFixtures()) {
            val expectedDoc = assertIs<ImportedNote>(readImportedFile(bytes, name)).document
            val expectedRender = expectedDoc.render { "pic$it.png" }
            for (wrongExt in wrongExts) {
                val gotDoc = assertIs<ImportedNote>(readImportedFile(bytes, "renamed.$wrongExt")).document
                val gotRender = gotDoc.render { "pic$it.png" }
                assertEquals(expectedDoc.title, gotDoc.title, "$name as .$wrongExt title")
                assertEquals(expectedRender.losses, gotRender.losses, "$name as .$wrongExt losses")
                assertEquals(expectedRender.text, gotRender.text, "$name as .$wrongExt text")
            }
        }
    }

    // Rewrites the 32-bit uncompressed size in both the local header and central directory for an existing zip entry.
    private fun patchZipDeclaredSize(zip: ByteArray, entryName: String, declaredSize: Int): ByteArray {
        val patched = zip.copyOf()
        val nameBytes = entryName.encodeToByteArray()

        fun patchAt(offset: Int, value: Int) {
            patched[offset] = (value and 0xFF).toByte()
            patched[offset + 1] = ((value ushr 8) and 0xFF).toByte()
            patched[offset + 2] = ((value ushr 16) and 0xFF).toByte()
            patched[offset + 3] = ((value ushr 24) and 0xFF).toByte()
        }

        // Local file headers start with 0x04034b50; central directory headers start with 0x02014b50.
        for (i in 0..patched.size - 46) {
            val sig = (patched[i].toInt() and 0xFF) or
                ((patched[i + 1].toInt() and 0xFF) shl 8) or
                ((patched[i + 2].toInt() and 0xFF) shl 16) or
                ((patched[i + 3].toInt() and 0xFF) shl 24)
            if (sig == 0x04034b50 && i + 30 + nameBytes.size <= patched.size) {
                val nLen = (patched[i + 26].toInt() and 0xFF) or ((patched[i + 27].toInt() and 0xFF) shl 8)
                if (nLen == nameBytes.size && patched.copyOfRange(i + 30, i + 30 + nLen).contentEquals(nameBytes)) {
                    patchAt(i + 22, declaredSize)
                }
            } else if (sig == 0x02014b50 && i + 46 + nameBytes.size <= patched.size) {
                val nLen = (patched[i + 28].toInt() and 0xFF) or ((patched[i + 29].toInt() and 0xFF) shl 8)
                if (nLen == nameBytes.size && patched.copyOfRange(i + 46, i + 46 + nLen).contentEquals(nameBytes)) {
                    patchAt(i + 24, declaredSize)
                }
            }
        }
        return patched
    }
}
