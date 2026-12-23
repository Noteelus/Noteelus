package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.PdfBuilder
import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.buildSinglePagePdf
import com.melanoxy.noteelus.testing.core.makeTestJpeg
import com.melanoxy.noteelus.testing.core.readFixtureResource
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The brief's fuzz, kept apart from Gemini's: every prefix of two small PDFs, a strided sample of the real
// ones (prefixes and flipped bytes), and the files that loop or explode. Each file under one second.
class PdfHostileTest {
    private val room = 64L * 1024L * 1024L

    private fun readEverything(bytes: ByteArray, label: String, limitMillis: Long = 1_000) {
        val started = System.nanoTime()
        when (val opening = openPdf(bytes, room)) {
            is PdfOpening.Refused -> Unit
            is PdfOpening.Opened -> for (i in 0 until minOf(opening.document.pageCount, 50)) opening.document.readPage(i)
        }
        // The whole way to the note: lines, columns, paragraphs, running heads, pictures, the writer
        (readPdf(bytes, room) as? ImportedNote)?.document?.render { "p$it" }
        val millis = (System.nanoTime() - started) / 1_000_000
        assertTrue(millis < limitMillis, "$label took $millis ms")
    }

    private fun fixture(name: String) = readFixtureResource("/import/pdf/$name")

    // A small page with a font, a form XObject, a JPEG and a link, as a classic file and as a 1.5 file
    private fun smallClassic(): ByteArray {
        val jpeg = makeTestJpeg(16, 16)
        return buildSinglePagePdf(
            contentStream = "BT /F1 12 Tf 72 700 Td (Hello) Tj ET q 100 0 0 100 50 300 cm /Im1 Do Q /Fm1 Do",
            extraResources = "/XObject << /Im1 6 0 R /Fm1 7 0 R >>",
            streamObjects = listOf(
                Triple(6, mapOf("Type" to "/XObject", "Subtype" to "/Image", "Width" to "16", "Height" to "16", "ColorSpace" to "/DeviceRGB", "BitsPerComponent" to "8", "Filter" to "/DCTDecode"), jpeg),
                Triple(7, mapOf("Type" to "/XObject", "Subtype" to "/Form", "BBox" to "[0 0 600 800]"), asciiBytes("BT /F1 10 Tf 10 10 Td (Form) Tj ET")),
            ),
        )
    }

    private fun smallXrefStream(): ByteArray {
        val b = PdfBuilder()
        val catalog = b.allocId()
        val pages = b.allocId()
        val page = b.allocId()
        val content = b.addContentStream("BT /F1 12 Tf 72 700 Td (Hello) Tj ET")
        val font = b.allocId()
        return b.run {
            setObj(catalog, "<< /Type /Catalog /Pages $pages 0 R >>")
            setObj(pages, "<< /Type /Pages /Kids [$page 0 R] /Count 1 >>")
            setObj(page, "<< /Type /Page /Parent $pages 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 $font 0 R >> >> /Contents $content 0 R >>")
            setObj(font, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
            buildXRefStreamPdf(catalog, compressedObjects = mapOf(pages to "<< /Type /Pages /Kids [$page 0 R] /Count 1 >>", font to "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"))
        }
    }

    @Test
    fun everyPrefixOfTwoSmallPdfsIsReadOrRefusedUnderASecond() {
        for ((name, pdf) in listOf("classic" to smallClassic(), "xref stream" to smallXrefStream())) {
            assertTrue(pdf.size < 4_000, "$name is ${pdf.size} bytes")
            readEverything(pdf, "$name whole")
            for (cut in 0..pdf.size) readEverything(pdf.copyOf(cut), "$name cut at $cut")
        }
    }

    @Test
    fun aStridedSampleOfTheRealFilesCutAndFlippedIsReadOrRefusedUnderASecond() {
        val rng = Random(20261115)
        for (name in listOf("lettre.pdf", "quartz-mixed.pdf", "app-essai.pdf")) {
            val full = fixture(name)
            readEverything(full, name)
            for (cut in 0 until full.size step 37) readEverything(full.copyOf(cut), "$name cut at $cut")
            for (at in 0 until full.size step 53) {
                for (value in listOf(0x00, 0xFF, rng.nextInt(256))) {
                    val flipped = full.copyOf()
                    flipped[at] = value.toByte()
                    readEverything(flipped, "$name flipped at $at to $value")
                }
            }
        }
    }

    @Test
    fun randomBytesAreRefusedUnderASecond() {
        val rng = Random(7)
        repeat(300) { n ->
            val bytes = ByteArray(rng.nextInt(0, 4_097)) { rng.nextInt(256).toByte() }
            if (n % 3 == 0 && bytes.size > 8) "%PDF-1.4\n".encodeToByteArray().copyInto(bytes)
            readEverything(bytes, "random $n")
        }
    }

    @Test
    fun aFormThatDrawsItselfAndATreeOfFormsThatWouldRunATrillionTimesStop() {
        // The form draws itself
        val selfDrawing = buildSinglePagePdf(
            contentStream = "/Fm1 Do BT /F1 12 Tf 72 700 Td (Page text) Tj ET",
            extraResources = "/XObject << /Fm1 6 0 R >>",
            streamObjects = listOf(Triple(6, mapOf("Type" to "/XObject", "Subtype" to "/Form", "BBox" to "[0 0 600 800]", "Resources" to "<< /XObject << /Fm1 6 0 R >> /Font << /F1 5 0 R >> >>"), asciiBytes("BT /F1 10 Tf 10 10 Td (loop) Tj ET /Fm1 Do"))),
        )
        readEverything(selfDrawing, "self drawing form")
        val selfPage = (assertIs<PdfOpening.Opened>(openPdf(selfDrawing, room))).document.readPage(0)
        assertTrue(selfPage.pieces.any { it.text == "Page text" }, "the page's own text is still read")

        // Form k draws form k+1 twice: 2^40 invocations if nothing stops it
        val forms = (6..45).map { id ->
            val next = id + 1
            Triple(
                id,
                mapOf("Type" to "/XObject", "Subtype" to "/Form", "BBox" to "[0 0 600 800]", "Resources" to "<< /XObject << /Next $next 0 R >> /Font << /F1 5 0 R >> >>"),
                asciiBytes(if (id < 45) "/Next Do /Next Do BT /F1 8 Tf 1 1 Td (x) Tj ET" else "BT /F1 8 Tf 1 1 Td (leaf) Tj ET"),
            )
        }
        val explosive = buildSinglePagePdf(
            contentStream = "/Next Do BT /F1 12 Tf 72 700 Td (Page text) Tj ET",
            extraResources = "/XObject << /Next 6 0 R >>",
            streamObjects = forms,
        )
        readEverything(explosive, "2^40 forms")
        val page = (assertIs<PdfOpening.Opened>(openPdf(explosive, room))).document.readPage(0)
        assertTrue(page.pieces.size <= 4_001 * 2, "${page.pieces.size} pieces")
    }

    @Test
    fun aLengthThatPointsAtTheStreamItselfAndAPrevThatPointsAtItsOwnTableAreRead() {
        val b = PdfBuilder()
        val catalog = b.allocId()
        val pages = b.allocId()
        val page = b.allocId()
        val content = b.allocId()
        val font = b.allocId()
        b.setObj(catalog, "<< /Type /Catalog /Pages $pages 0 R >>")
        b.setObj(pages, "<< /Type /Pages /Kids [$page 0 R] /Count 1 >>")
        b.setObj(page, "<< /Type /Page /Parent $pages 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 $font 0 R >> >> /Contents $content 0 R >>")
        b.setObj(font, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        b.setStream(content, mapOf("Length" to "$content 0 R"), asciiBytes("BT /F1 12 Tf 72 700 Td (Hello) Tj ET"))
        val selfLength = b.buildClassic(catalog)
        readEverything(selfLength, "Length that points at the stream")
        val read = (assertIs<PdfOpening.Opened>(openPdf(selfLength, room))).document.readPage(0)
        assertEquals(listOf("Hello"), read.pieces.map { it.text })

        // /Prev to the table it is in
        val text = String(smallClassic(), Charsets.ISO_8859_1)
        val startxref = Regex("startxref\\n(\\d+)").find(text)!!.groupValues[1]
        val looping = text.replaceFirst(Regex("/Root (\\d+) 0 R"), "/Root \$1 0 R /Prev $startxref")
        readEverything(looping.toByteArray(Charsets.ISO_8859_1), "Prev that points at its own table")
        val loopedPage = (assertIs<PdfOpening.Opened>(openPdf(looping.toByteArray(Charsets.ISO_8859_1), room))).document.readPage(0)
        assertTrue(loopedPage.pieces.any { it.text == "Hello" })
    }

    @Test
    fun aPageTreeThatLoopsAndAKidThatIsItsOwnParentAreReadOnce() {
        val b = PdfBuilder()
        val catalog = b.allocId()
        val pages = b.allocId()
        val page = b.allocId()
        val other = b.allocId()
        b.setObj(catalog, "<< /Type /Catalog /Pages $pages 0 R >>")
        b.setObj(pages, "<< /Type /Pages /Kids [$page 0 R $other 0 R $pages 0 R] /Count 3 >>")
        b.setObj(page, "<< /Type /Page /Parent $pages 0 R /MediaBox [0 0 612 792] >>")
        b.setObj(other, "<< /Type /Pages /Parent $pages 0 R /Kids [$pages 0 R $other 0 R $page 0 R] /Count 3 >>")
        val pdf = b.buildClassic(catalog)
        readEverything(pdf, "page tree loop")
        val opened = assertIs<PdfOpening.Opened>(openPdf(pdf, room)).document
        assertEquals(1, opened.pageCount)
    }

    @Test
    fun aHundredThousandOneLetterPiecesOnOneLineAndFiftyThousandOneWordLinesAreReadUnderTwoAndAHalfSeconds() {
        val oneLine = StringBuilder("BT /F1 12 Tf 10 700 Td\n")
        repeat(100_000) { oneLine.append("(a) Tj 6 0 Td\n") }
        oneLine.append("ET")
        readEverything(buildSinglePagePdf(contentStream = oneLine.toString(), compressContent = true), "100000 pieces on one baseline", limitMillis = 2_500)

        val manyLines = StringBuilder("BT /F1 12 Tf 72 780 Td 12 TL\n")
        repeat(50_000) { manyLines.append("(word$it) Tj T*\n") }
        manyLines.append("ET")
        readEverything(buildSinglePagePdf(contentStream = manyLines.toString(), compressContent = true), "50000 one-word lines", limitMillis = 2_500)
    }

    @Test
    fun twentyMegabytesOfRandomOperatorsAndAnXrefOfEightByteFieldsAreRefusedOrReadUnderTwoSeconds() {
        val rng = Random(11)
        val ops = listOf("q", "Q", "BT", "ET", "Tj", "TJ", "cm", "Do", "Tf", "Td", "re", "f", "W", "n", "(a)", "[", "]", "<<", ">>", "1", "-3.5", "/F1", "BI", "ID", "EI")
        val content = StringBuilder()
        while (content.length < 20_000_000) content.append(ops[rng.nextInt(ops.size)]).append(' ')
        val big = buildSinglePagePdf(contentStream = content.toString(), compressContent = true)
        readEverything(big, "20 MB of random operators", limitMillis = 2_000)

        val out = ByteArrayOutputStream()
        out.write("%PDF-1.5\n1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n2 0 obj\n<< /Type /Pages /Kids [] /Count 0 >>\nendobj\n".encodeToByteArray())
        val table = ByteArray(24 * 3) { 0xFF.toByte() }
        val xrefAt = out.size()
        out.write("3 0 obj\n<< /Type /XRef /Size 3 /W [8 8 8] /Root 1 0 R /Length ${table.size} >>\nstream\n".encodeToByteArray())
        out.write(table)
        out.write("\nendstream\nendobj\nstartxref\n$xrefAt\n%%EOF\n".encodeToByteArray())
        readEverything(out.toByteArray(), "xref stream with /W [8 8 8]")
    }
}
