package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.PdfBuilder
import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.buildSinglePagePdf
import com.melanoxy.noteelus.testing.core.deflateZlib
import com.melanoxy.noteelus.testing.core.readFixtureResource
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

class ImportPdfFuzzTest {

    private val fuzzRoom = 4L * 1024L * 1024L

    private fun checkBounded(label: String, payload: ByteArray) {
        val start = System.currentTimeMillis()
        val outcome = readPdf(payload, fuzzRoom)
        val elapsedMs = System.currentTimeMillis() - start
        assertTrue(
            outcome is ImportedNote || outcome is ImportRefused,
            "Unexpected outcome for $label",
        )
        assertTrue(elapsedMs < 1000L, "$label took ${elapsedMs}ms (>= 1000ms)")
    }

    @Test
    fun allPrefixesOfSmallPdfAreBoundedAndSafe() {
        val pdf = buildSinglePagePdf(
            contentStream = "BT /F1 12 Tf 50 750 Td (Hello prefix world!) Tj 0 -20 Td (Second line.) Tj ET",
        )
        for (len in 0..pdf.size) {
            checkBounded("prefix-$len", pdf.copyOf(len))
        }
    }

    @Test
    fun stridedByteFlipsOfRealFixturesAreBoundedAndSafe() {
        val fixtures = listOf(
            "/import/pdf/app-essai.pdf",
            "/import/pdf/app-menu.pdf",
            "/import/pdf/app-marche.pdf",
            "/import/pdf/lettre.pdf",
            "/import/pdf/quartz-1col.pdf",
            "/import/pdf/quartz-2col.pdf",
            "/import/pdf/quartz-mixed.pdf",
        )
        for (fixture in fixtures) {
            val base = readFixtureResource(fixture)
            checkBounded(fixture, base)
            val stride = maxOf(1, base.size / 30)
            var i = 0
            while (i < base.size) {
                val mutated = base.copyOf()
                mutated[i] = (mutated[i].toInt() xor 0xFF).toByte()
                checkBounded("$fixture-flip-$i", mutated)
                i += stride
            }
        }
    }

    @Test
    fun seededRandomBytesNeverThrowOrHang() {
        val rng = Random(42_002)
        val header = "%PDF-1.4\n".encodeToByteArray()
        for (i in 0 until 200) {
            val len = rng.nextInt(0, 1500)
            val bytes = ByteArray(len) { rng.nextInt(256).toByte() }
            if (i % 2 == 0 && len > header.size) {
                header.copyInto(bytes, 0)
            }
            checkBounded("rng-$i", bytes)
        }
    }

    @Test
    fun hostileConstructsNeverThrowOrHang() {
        // Self-drawing form
        run {
            val b = PdfBuilder()
            val cat = b.allocId()
            val pages = b.allocId()
            val form = b.allocId()
            val page = b.allocId()
            b.setStream(form, mapOf("Type" to "/XObject", "Subtype" to "/Form", "BBox" to "[0 0 100 100]"), asciiBytes("/Fm1 Do"), extraDictRaw = "/Resources << /XObject << /Fm1 $form 0 R >> >>")
            val content = b.addContentStream("/Fm1 Do BT /F1 12 Tf 50 700 Td (After cycle) Tj ET")
            val font = b.addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
            b.setObj(page, "<< /Type /Page /Parent $pages 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Fm1 $form 0 R >> /Font << /F1 $font 0 R >> >> /Contents $content 0 R >>")
            b.setObj(pages, "<< /Type /Pages /Kids [$page 0 R] /Count 1 >>")
            b.setObj(cat, "<< /Type /Catalog /Pages $pages 0 R >>")
            checkBounded("hostile-form-cycle", b.buildClassic(cat))
        }
        // Infinite loop in stream syntax / deep arrays
        checkBounded(
            "hostile-nested-arrays",
            buildSinglePagePdf(contentStream = "[".repeat(400) + "0" + "]".repeat(400) + " Tj"),
        )
        // Bomb zlib stream inside page content
        val zeros = ByteArray(512 * 1024)
        val compressedBomb = deflateZlib(zeros)
        run {
            val b = PdfBuilder()
            val cat = b.allocId()
            val pages = b.allocId()
            val page = b.allocId()
            val stm = b.addStream(mapOf("Filter" to "/FlateDecode"), compressedBomb)
            b.setObj(page, "<< /Type /Page /Parent $pages 0 R /MediaBox [0 0 595 842] /Contents $stm 0 R >>")
            b.setObj(pages, "<< /Type /Pages /Kids [$page 0 R] /Count 1 >>")
            b.setObj(cat, "<< /Type /Catalog /Pages $pages 0 R >>")
            checkBounded("hostile-bomb", b.buildClassic(cat))
        }
    }
}
