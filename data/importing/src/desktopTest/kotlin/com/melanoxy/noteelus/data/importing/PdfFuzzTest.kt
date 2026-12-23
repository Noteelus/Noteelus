package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.PdfBuilder
import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.buildSinglePagePdf
import com.melanoxy.noteelus.testing.core.deflateZlib
import com.melanoxy.noteelus.testing.core.readFixtureResource
import com.melanoxy.noteelus.testing.core.runBounded
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PdfFuzzTest {
    private val defaultRoom = 32L * 1024L * 1024L

    private fun readAndWalkAllPages(bytes: ByteArray, room: Long = defaultRoom) {
        when (val res = openPdf(bytes, room)) {
            is PdfOpening.Refused -> Unit
            is PdfOpening.Opened -> {
                val count = minOf(res.document.pageCount, 20)
                for (i in 0 until count) {
                    res.document.readPage(i)
                }
            }
        }
    }

    @Test
    fun handlesRandomAndTruncatedRealPdfsWithoutCrashOrHang() {
        runBounded(10_000L) {
            val rng = Random(20261115)
            repeat(60) { idx ->
                val len = if (idx == 0) 0 else rng.nextInt(1, 4096)
                val garbage = ByteArray(len) { rng.nextInt(256).toByte() }
                if (idx % 3 == 0 && len > 16) {
                    val hdr = asciiBytes("%PDF-1.7\n")
                    hdr.copyInto(garbage, destinationOffset = 0, endIndex = minOf(hdr.size, garbage.size))
                }
                readAndWalkAllPages(garbage)
            }

            val fixtures = listOf("app-essai.pdf", "quartz-mixed.pdf", "lettre.pdf")
            for (name in fixtures) {
                val full = readFixtureResource("/import/pdf/$name")
                for (pct in listOf(0, 1, 5, 10, 25, 50, 75, 90, 99)) {
                    val cut = (full.size * pct) / 100
                    readAndWalkAllPages(full.copyOf(cut))
                }
                // Deterministic byte mutations across header, body, xref, and trailer.
                repeat(25) { mut ->
                    val mutated = full.copyOf()
                    val swaps = 1 + rng.nextInt(8)
                    repeat(swaps) {
                        val pos = rng.nextInt(mutated.size)
                        mutated[pos] = rng.nextInt(256).toByte()
                    }
                    readAndWalkAllPages(mutated)
                }
            }
        }
    }

    @Test
    fun boundsDecompressionBombsHugeTablesAndHostileCycles() {
        runBounded(5_000L) {
            // 1. Decompression bomb under tight room (200 KB).
            val bombPayload = ByteArray(2 * 1024 * 1024) { 'A'.code.toByte() }
            val bBomb = PdfBuilder()
            val cat = bBomb.allocId()
            val pages = bBomb.allocId()
            val page = bBomb.allocId()
            val bombStream = bBomb.addStream(emptyMap(), bombPayload, compress = true)
            bBomb.setObj(cat, "<< /Type /Catalog /Pages $pages 0 R >>")
            bBomb.setObj(pages, "<< /Type /Pages /Kids [$page 0 R] /Count 1 >>")
            bBomb.setObj(page, "<< /Type /Page /Parent $pages 0 R /MediaBox [0 0 500 500] /Contents $bombStream 0 R >>")
            val bombPdf = bBomb.buildClassic(cat)
            val openedBomb = openPdf(bombPdf, room = 200_000L)
            if (openedBomb is PdfOpening.Opened) {
                val p = openedBomb.document.readPage(0)
                assertTrue(p.contentUnreadable > 0 || p.cutShort)
            }

            // 2. Hostile XRef /Size 2,000,000,000 must NOT allocate a 2-billion array.
            val hostileXrefPdf = buildXRefSizeBombPdf()
            readAndWalkAllPages(hostileXrefPdf)

            // 3. Deep 100,000 nesting in page content must complete fast without StackOverflowError.
            val deepContent = "[".repeat(50_000) + "BT (Ok) Tj ET" + "]".repeat(50_000)
            val deepPdf = buildSinglePagePdf(deepContent)
            readAndWalkAllPages(deepPdf)

            // 4. Huge /Columns in PNG predictor must not OOM or hang.
            val badPredictor = buildSinglePagePdf("")
                .let { _ ->
                    val bp = PdfBuilder()
                    val c = bp.allocId()
                    val ps = bp.allocId()
                    val pg = bp.allocId()
                    val st = bp.addStream(
                        mapOf(
                            "Filter" to "/FlateDecode",
                            "DecodeParms" to "<< /Predictor 12 /Columns 1000000000 /Colors 4 >>",
                        ),
                        deflateZlib(byteArrayOf(0, 1, 2, 3)),
                    )
                    bp.setObj(c, "<< /Type /Catalog /Pages $ps 0 R >>")
                    bp.setObj(ps, "<< /Type /Pages /Kids [$pg 0 R] /Count 1 >>")
                    bp.setObj(pg, "<< /Type /Page /Parent $ps 0 R /Contents $st 0 R >>")
                    bp.buildClassic(c)
                }
            val predDoc = assertIs<PdfOpening.Opened>(openPdf(badPredictor, defaultRoom)).document
            assertTrue(predDoc.readPage(0).contentUnreadable > 0)
        }
    }

    private fun buildXRefSizeBombPdf(): ByteArray {
        val rawXref = byteArrayOf(
            0, 0, 0, 0, 255.toByte(),
            1, 0, 0, 18, 0,
            1, 0, 0, 70, 0,
            1, 0, 0, 125, 0,
        )
        val out = java.io.ByteArrayOutputStream()
        out.write(asciiBytes("%PDF-1.5\n"))
        val off1 = out.size()
        out.write(asciiBytes("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"))
        val off2 = out.size()
        out.write(asciiBytes("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"))
        val off3 = out.size()
        out.write(asciiBytes("3 0 obj\n<< /Type /Page /Parent 2 0 R >>\nendobj\n"))
        // Encode actual offsets into table of size 4, but claim /Size 2000000000!
        val table = byteArrayOf(
            0, 0, 0, 0, 255.toByte(),
            1, 0, ((off1 ushr 8) and 0xFF).toByte(), (off1 and 0xFF).toByte(), 0,
            1, 0, ((off2 ushr 8) and 0xFF).toByte(), (off2 and 0xFF).toByte(), 0,
            1, 0, ((off3 ushr 8) and 0xFF).toByte(), (off3 and 0xFF).toByte(), 0,
        )
        val compressed = deflateZlib(table)
        val offXref = out.size()
        out.write(
            asciiBytes(
                "4 0 obj\n<< /Type /XRef /Size 2000000000 /Index [0 2000000000] /W [1 3 1] /Root 1 0 R /Filter /FlateDecode /Length ${compressed.size} >>\nstream\n"
            )
        )
        out.write(compressed)
        out.write(asciiBytes("\nendstream\nendobj\nstartxref\n$offXref\n%%EOF\n"))
        return out.toByteArray()
    }
}
