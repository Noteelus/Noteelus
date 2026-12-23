package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.platform.PdfPage
import com.melanoxy.noteelus.core.platform.pdfOf
import com.melanoxy.noteelus.testing.core.makeTestJpeg
import com.melanoxy.noteelus.testing.core.readFixtureResource
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PdfRealFilesTest {
    private val defaultRoom = 64L * 1024L * 1024L

    private fun readPdfFixture(name: String): ByteArray = readFixtureResource("/import/pdf/$name")

    private fun readOraclePages(name: String): List<String> =
        readFixtureResource("/import/pdf/oracle/$name.pdfkit.txt")
            .decodeToString()
            .split('\u000C')
            .let { if (it.isNotEmpty() && it.last().isBlank()) it.dropLast(1) else it }

    private fun charBag(text: String): Map<Char, Int> {
        val map = LinkedHashMap<Char, Int>()
        for (ch in text) {
            if (!ch.isWhitespace()) {
                map[ch] = (map[ch] ?: 0) + 1
            }
        }
        return map
    }

    private fun assertMatchesOraclePage(label: String, page: PdfPageContent, oraclePageText: String) {
        val actualText = page.pieces.joinToString(" ") { it.text }
        val actualBag = charBag(actualText)
        val expectedBag = charBag(oraclePageText)
        assertEquals(expectedBag, actualBag, "Character multiset mismatch on $label")
    }

    @Test
    fun readsAppEssaiWithExactGeometryAndOracleMultiset() {
        val doc = assertIs<PdfOpening.Opened>(openPdf(readPdfFixture("app-essai.pdf"), defaultRoom)).document
        assertEquals(null, doc.title)
        assertEquals(1, doc.pageCount)

        val page = doc.readPage(0)
        assertEquals(595.0, page.width, 0.5)
        assertEquals(842.0, page.height, 0.5)
        assertEquals(0, page.textNotRead)
        assertEquals(0, page.contentUnreadable)

        val heading = page.pieces.firstOrNull { it.text.trim() == "Un \u00e9t\u00e9 \u00e0 Lisbonne" }
        assertTrue(heading != null, "Expected heading piece 'Un été à Lisbonne'")
        assertEquals(30.8, heading.fontSize, 0.05)
        // App export uses /F0x0 without bold metadata, so bold loss is expected and not guessed.
        assertFalse(heading.bold)

        val datePiece = page.pieces.firstOrNull { it.text.contains("12 mars") }
        assertTrue(datePiece != null, "Expected date piece '12 mars'")
        assertEquals(735.78, datePiece.baseline, 0.1)
        assertEquals(10.78, datePiece.fontSize, 0.05)

        assertTrue(page.pieces.any { it.italic }, "Expected sheared italic run in app-essai.pdf")

        val oracle = readOraclePages("app-essai")
        assertEquals(1, oracle.size)
        assertMatchesOraclePage("app-essai p0", page, oracle[0])
    }

    @Test
    fun readsAppMenuWithTwoNonJpegImagesAndOracleMultiset() {
        val doc = assertIs<PdfOpening.Opened>(openPdf(readPdfFixture("app-menu.pdf"), defaultRoom)).document
        assertEquals(1, doc.pageCount)

        val page = doc.readPage(0)
        assertEquals(595.0, page.width, 0.5)
        assertEquals(842.0, page.height, 0.5)
        assertEquals(0, page.textNotRead)
        assertEquals(2, page.images.size)
        assertEquals(2, page.imagesNotKept)
        assertTrue(page.images.all { it.jpeg == null && it.pixelsWide == 36 && it.pixelsHigh == 36 })

        val lundi = page.pieces.first { it.text.contains("Lundi") }
        val salade = page.pieces.first { it.text.contains("Salade de lentilles") }
        assertTrue(abs(lundi.baseline - salade.baseline) < 0.1, "Same row must share baseline")

        val oracle = readOraclePages("app-menu")
        assertEquals(1, oracle.size)
        assertMatchesOraclePage("app-menu p0", page, oracle[0])
    }

    @Test
    fun readsAppMarcheAcrossBothPagesAndMatchesOracle() {
        val doc = assertIs<PdfOpening.Opened>(openPdf(readPdfFixture("app-marche.pdf"), defaultRoom)).document
        assertEquals(2, doc.pageCount)
        val oracle = readOraclePages("app-marche")
        assertEquals(2, oracle.size)
        for (i in 0 until doc.pageCount) {
            val page = doc.readPage(i)
            assertEquals(0, page.textNotRead)
            assertMatchesOraclePage("app-marche p$i", page, oracle[i])
        }
    }

    @Test
    fun readsLettreWithInheritedBoxMonacoAndEuro() {
        val doc = assertIs<PdfOpening.Opened>(openPdf(readPdfFixture("lettre.pdf"), defaultRoom)).document
        assertEquals(1, doc.pageCount)
        val page = doc.readPage(0)
        assertEquals(612.0, page.width, 0.5)
        assertEquals(792.0, page.height, 0.5)
        assertEquals(0, page.textNotRead)

        val combined = page.pieces.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ")
        assertTrue(combined.contains("le symbole \u20AC s'affichent"), "Expected euro in lettre.pdf, got:\n$combined")
        assertTrue(page.pieces.all { it.monospace }, "All Monaco runs in lettre.pdf should be monospace")
        assertTrue(page.pieces.none { it.text.isBlank() }, "Blank-only padding lines should not be emitted")

        val oracle = readOraclePages("lettre")
        assertEquals(1, oracle.size)
        assertMatchesOraclePage("lettre p0", page, oracle[0])
    }

    @Test
    fun readsQuartz1ColAndQuartz2ColAndMatchesOracles() {
        val doc1 = assertIs<PdfOpening.Opened>(openPdf(readPdfFixture("quartz-1col.pdf"), defaultRoom)).document
        assertEquals(2, doc1.pageCount)
        val oracle1 = readOraclePages("quartz-1col")
        assertEquals(2, oracle1.size)
        val p10 = doc1.readPage(0)
        val p11 = doc1.readPage(1)
        assertEquals(0, p10.textNotRead)
        assertEquals(0, p11.textNotRead)
        val p10Normalized = p10.pieces.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ")
        assertTrue(p10Normalized.contains("800 \u20AC"), "Expected '800 €' in quartz-1col.pdf, got:\n$p10Normalized")
        assertTrue(p10.pieces.any { it.italic }, "Expected italic pieces in quartz-1col.pdf")
        assertTrue(p10.pieces.any { it.text.contains("fi") }, "Expected decomposed 'fi' ligature in quartz-1col.pdf")
        assertMatchesOraclePage("quartz-1col p0", p10, oracle1[0])
        assertMatchesOraclePage("quartz-1col p1", p11, oracle1[1])

        val doc2 = assertIs<PdfOpening.Opened>(openPdf(readPdfFixture("quartz-2col.pdf"), defaultRoom)).document
        assertEquals(2, doc2.pageCount)
        val oracle2 = readOraclePages("quartz-2col")
        assertEquals(2, oracle2.size)
        for (i in 0..1) {
            val page = doc2.readPage(i)
            assertEquals(0, page.textNotRead)
            assertMatchesOraclePage("quartz-2col p$i", page, oracle2[i])
        }
    }

    @Test
    fun readsQuartzMixedImageLinkUnreadableType0AndOracleExcludingLastLine() {
        val doc = assertIs<PdfOpening.Opened>(openPdf(readPdfFixture("quartz-mixed.pdf"), defaultRoom)).document
        assertEquals(1, doc.pageCount)
        val page = doc.readPage(0)
        assertEquals(595.0, page.width, 0.5)
        assertEquals(842.0, page.height, 0.5)

        assertEquals(1, page.textNotRead)
        assertEquals(1, page.images.size)
        assertEquals(0, page.imagesNotKept)
        val img = page.images.single()
        assertEquals(60.0, img.x, 0.5)
        assertEquals(400.0, img.y, 0.5)
        assertEquals(180.0, img.width, 0.5)
        assertEquals(120.0, img.height, 0.5)
        assertEquals(120, img.pixelsWide)
        assertEquals(80, img.pixelsHigh)
        assertTrue(img.jpeg != null && img.jpeg.isNotEmpty())

        assertEquals(1, page.links.size)
        assertEquals("https://example.org/jardin", page.links.single().uri)

        val oracleLines = readOraclePages("quartz-mixed").single().lines()
        val oracleWithoutUnreadableType0 = oracleLines
            .filterNot { it.startsWith("\u041F\u0440\u0438\u0432\u0435\u0442") }
            .joinToString("\n")
        assertMatchesOraclePage("quartz-mixed p0", page, oracleWithoutUnreadableType0)
    }

    @Test
    fun readsScannedPdfGeneratedByPdfWriterAndRespectsTightRoom() {
        val jpg1 = makeTestJpeg(595, 842)
        val jpg2 = makeTestJpeg(400, 300)
        val scannedBytes = pdfOf(
            listOf(
                PdfPage(jpg1, 595, 842),
                PdfPage(jpg2, 400, 300),
            )
        )
        val doc = assertIs<PdfOpening.Opened>(openPdf(scannedBytes, defaultRoom)).document
        assertEquals(2, doc.pageCount)

        val p0 = doc.readPage(0)
        assertEquals(0, p0.pieces.size)
        assertEquals(1, p0.images.size)
        assertContentEquals(jpg1, p0.images[0].jpeg)
        assertEquals(595.0, p0.images[0].width, 0.5)
        assertEquals(842.0, p0.images[0].height, 0.5)

        val p1 = doc.readPage(1)
        assertEquals(0, p1.pieces.size)
        assertEquals(1, p1.images.size)
        assertContentEquals(jpg2, p1.images[0].jpeg)

        // Tight memory room on app-menu.pdf: TooBig when below 3x file size; opens cleanly at 500 KB.
        val menuBytes = readPdfFixture("app-menu.pdf")
        assertEquals(
            PdfRefusal.TooBig,
            assertIs<PdfOpening.Refused>(openPdf(menuBytes, menuBytes.size * 3L - 1L)).why,
        )
        val tightOpened = assertIs<PdfOpening.Opened>(openPdf(menuBytes, 500_000L)).document
        assertEquals(1, tightOpened.pageCount)
        assertTrue(tightOpened.readPage(0).pieces.isNotEmpty())
    }
}
