package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.PdfBuilder
import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.buildSinglePagePdf
import java.nio.charset.Charset
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PdfStructureTest {
    private val defaultRoom = 64L * 1024L * 1024L

    @Test
    fun refusesNotPdfTooBigAndEncrypted() {
        assertEquals(
            PdfRefusal.NotPdf,
            assertIs<PdfOpening.Refused>(openPdf(asciiBytes("Hello world"), defaultRoom)).why,
        )
        assertEquals(
            PdfRefusal.NotPdf,
            assertIs<PdfOpening.Refused>(openPdf(ByteArray(0), defaultRoom)).why,
        )
        val lateHeader = ByteArray(1030) { ' '.code.toByte() } + asciiBytes("%PDF-1.4\n")
        assertEquals(
            PdfRefusal.NotPdf,
            assertIs<PdfOpening.Refused>(openPdf(lateHeader, defaultRoom)).why,
        )

        val tiny = buildSinglePagePdf("BT ET")
        assertEquals(
            PdfRefusal.TooBig,
            assertIs<PdfOpening.Refused>(openPdf(tiny, 0L)).why,
        )
        assertEquals(
            PdfRefusal.TooBig,
            assertIs<PdfOpening.Refused>(openPdf(tiny, tiny.size.toLong() * 3L - 1L)).why,
        )

        val bEnc = PdfBuilder()
        val cat = bEnc.addObj("<< /Type /Catalog /Pages 2 0 R >>")
        bEnc.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        bEnc.setObj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] >>")
        val encBytes = bEnc.buildClassic(rootId = cat, encryptRaw = "<< /Filter /Standard /V 2 >>")
        assertEquals(
            PdfRefusal.Encrypted,
            assertIs<PdfOpening.Refused>(openPdf(encBytes, defaultRoom)).why,
        )

        // /Encrypt null must NOT refuse as encrypted.
        val bNullEnc = PdfBuilder()
        val c2 = bNullEnc.addObj("<< /Type /Catalog /Pages 2 0 R >>")
        bNullEnc.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        bNullEnc.setObj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] >>")
        val nullEncBytes = bNullEnc.buildClassic(rootId = c2, encryptRaw = "null")
        val opened = assertIs<PdfOpening.Opened>(openPdf(nullEncBytes, defaultRoom))
        assertEquals(1, opened.document.pageCount)
    }

    @Test
    fun acceptsJunkBeforeHeaderClassicLineEndingsAndReadsTitle() {
        // Test junk before %PDF- (with offsets relative to header) + 19-byte LF classic xref + PDFDocEncoding title.
        val b = PdfBuilder()
        val cat = b.addObj("<< /Type /Catalog /Pages 2 0 R >>")
        b.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        b.setObj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 500 700] >>")
        // Title in PDFDocEncoding: "Budget \xA0" where 0xA0 is Euro sign in PDFDocEncoding.
        val infoId = b.addObj("<< /Title (Budget \\240 \\351) >>")
        val raw = b.buildClassic(
            rootId = cat,
            infoId = infoId,
            prefixJunk = ByteArray(100) { 'X'.code.toByte() },
            offsetsRelativeToHeader = true,
        )
        // Convert "00000 n \n" (20B entries) into 19-byte "00000 n\n" entries.
        val lf19 = String(raw, Charsets.ISO_8859_1)
            .replace(" n \n", " n\n")
            .replace(" f \n", " f\n")
            .toByteArray(Charsets.ISO_8859_1)

        val opened = assertIs<PdfOpening.Opened>(openPdf(lf19, defaultRoom))
        assertEquals("Budget \u20AC \u00E9", opened.document.title)
        assertEquals(1, opened.document.pageCount)

        // UTF-16BE BOM title.
        val bUtf16 = PdfBuilder()
        val c2 = bUtf16.addObj("<< /Type /Catalog /Pages 2 0 R >>")
        bUtf16.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        bUtf16.setObj(3, "<< /Type /Page /Parent 2 0 R >>")
        val info2 = bUtf16.addObj("<< /Title <FEFF004D006F006E002000E9007400E9> >>")
        val doc2 = assertIs<PdfOpening.Opened>(openPdf(bUtf16.buildClassic(c2, infoId = info2), defaultRoom)).document
        assertEquals("Mon \u00E9t\u00E9", doc2.title)
    }

    @Test
    fun readsXRefStreamObjStmAndHybridXRefStm() {
        // Pure PDF 1.5 XRef stream + compressed ObjStm containing Catalog, Page, and indirect /Length.
        val b = PdfBuilder("1.5")
        val lenId = b.allocId() // 1 (put in ObjStm)
        val contentId = b.addStream(mapOf("Length" to "$lenId 0 R"), asciiBytes("BT ET"), compress = false) // 2 (direct)
        val catId = b.allocId() // 3 (in ObjStm)
        val pagesId = b.allocId() // 4 (in ObjStm)
        val pageId = b.allocId() // 5 (in ObjStm)
        val infoId = b.allocId() // 6 (in ObjStm)
        val pdfBytes = b.buildXRefStreamPdf(
            rootId = catId,
            infoId = infoId,
            compressedObjects = linkedMapOf(
                lenId to "5",
                catId to "<< /Type /Catalog /Pages $pagesId 0 R >>",
                pagesId to "<< /Type /Pages /Kids [$pageId 0 R] /Count 1 >>",
                pageId to "<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 400 600] /Contents $contentId 0 R >>",
                infoId to "<< /Title (ObjStm Title) >>",
            ),
        )
        val structure = parsePdfStructure(pdfBytes, defaultRoom)
        assertNull(structure.refusal)
        assertEquals("ObjStm Title", structure.title)
        assertEquals(1, structure.pages.size)
        assertEquals(400.0, structure.pages[0].width)
        assertEquals(600.0, structure.pages[0].height)
        val streamObj = structure.resolveStream(structure.pages[0].pageDict.entries["Contents"])
        assertNotNull(streamObj)
        assertContentEquals(asciiBytes("BT ET"), structure.decodeStream(streamObj))

        // Hybrid PDF: classic trailer has /XRefStm pointing to XRef stream while classic xref marks compressed objects 'f'.
        val hb = PdfBuilder("1.5")
        val hCat = hb.addObj("<< /Type /Catalog /Pages 2 0 R >>") // 1 (in classic)
        hb.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>") // 2 (in classic)
        val hPage = 3 // stored ONLY in ObjStm referenced by /XRefStm, marked free in classic table!
        val hObjStmBody = "3 0 << /Type /Page /Parent 2 0 R /MediaBox [0 0 333 444] >> "
        val hObjStmId = 4
        // Assemble manually so classic table has /XRefStm and marks obj 3 free.
        val out = java.io.ByteArrayOutputStream()
        out.write(asciiBytes("%PDF-1.5\n"))
        val off1 = out.size()
        out.write(asciiBytes("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"))
        val off2 = out.size()
        out.write(asciiBytes("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"))
        val headerPart = asciiBytes("3 0 ")
        val bodyPart = asciiBytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 333 444] >>")
        val objStmRaw = headerPart + bodyPart
        val off4 = out.size()
        out.write(asciiBytes("4 0 obj\n<< /Type /ObjStm /N 1 /First ${headerPart.size} /Length ${objStmRaw.size} >>\nstream\n"))
        out.write(objStmRaw)
        out.write(asciiBytes("\nendstream\nendobj\n"))
        // XRefStm object 5: W [1 3 1], covers only obj 3 as compressed (type=2, objStm=4, index=0).
        val xrefStmData = byteArrayOf(2, 0, 0, 4, 0)
        val off5 = out.size()
        out.write(asciiBytes("5 0 obj\n<< /Type /XRef /Size 6 /Index [3 1] /W [1 3 1] /Length ${xrefStmData.size} >>\nstream\n"))
        out.write(xrefStmData)
        out.write(asciiBytes("\nendstream\nendobj\n"))
        val classicXrefOff = out.size()
        out.write(asciiBytes("xref\n0 6\n"))
        out.write(asciiBytes("0000000000 65535 f \n"))
        out.write(asciiBytes("${off1.toString().padStart(10, '0')} 00000 n \n"))
        out.write(asciiBytes("${off2.toString().padStart(10, '0')} 00000 n \n"))
        out.write(asciiBytes("0000000000 00001 f \n"))
        out.write(asciiBytes("${off4.toString().padStart(10, '0')} 00000 n \n"))
        out.write(asciiBytes("${off5.toString().padStart(10, '0')} 00000 n \n"))
        out.write(asciiBytes("trailer\n<< /Size 6 /Root $hCat 0 R /XRefStm $off5 >>\nstartxref\n$classicXrefOff\n%%EOF\n"))

        val hStruct = parsePdfStructure(out.toByteArray(), defaultRoom)
        assertEquals(1, hStruct.pages.size)
        assertEquals(333.0, hStruct.pages[0].width)
        assertEquals(444.0, hStruct.pages[0].height)
    }

    @Test
    fun handlesIncrementalUpdatesFreeSuppressionAndCycles() {
        val b = PdfBuilder()
        val cat = b.addObj("<< /Type /Catalog /Pages 2 0 R >>") // 1
        b.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>") // 2
        b.setObj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] >>") // 3
        val info = b.addObj("<< /Title (Old Title) /Author (Removed) >>") // 4
        val oldSecret = b.addObj("(Secret)") // 5
        val base = b.buildClassic(rootId = cat, infoId = info)
        val baseXrefOff = String(base, Charsets.ISO_8859_1)
            .substringAfterLast("startxref\n")
            .substringBefore("\n")
            .trim()
            .toInt()

        val (updated, _) = b.appendIncrementalUpdate(
            basePdf = base,
            prevXrefOffset = baseXrefOff,
            rootId = cat,
            infoId = info,
            updatedObjects = mapOf(
                3 to "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 500 800] >>",
                info to "<< /Title (New Title) >>",
            ),
            freedIds = listOf(oldSecret),
            totalSize = 6,
        )
        val s = parsePdfStructure(updated, defaultRoom)
        assertEquals("New Title", s.title)
        assertEquals(500.0, s.pages.single().width)
        // Freed object must NOT resolve even though its body is in the base section.
        assertNull(s.resolve(PdfObj.Ref(oldSecret, 0)))

        // Cyclic /Prev loop must terminate without hang.
        val cycText = String(updated, Charsets.ISO_8859_1)
            .replace("/Prev $baseXrefOff", "/Prev $baseXrefOff")
            .replace("trailer\n<< /Size 6 /Root 1 0 R /Info 4 0 R >>", "trailer\n<< /Size 6 /Root 1 0 R /Prev 999999 /Info 4 0 R >>")
        // Build explicit A <-> B /Prev cycle pointing back to newer section.
        val secondXrefOff = String(updated, Charsets.ISO_8859_1)
            .substringAfterLast("startxref\n").substringBefore("\n").trim()
        val withPrevLoop = cycText.replace("/Prev $baseXrefOff", "/Prev $secondXrefOff").toByteArray(Charsets.ISO_8859_1)
        val cycStruct = parsePdfStructure(withPrevLoop, defaultRoom)
        assertEquals(1, cycStruct.pages.size)
    }

    @Test
    fun recoversFromWrongStartxrefOmittedXrefAndLyingOffset() {
        val b = PdfBuilder()
        val cat = b.addObj("<< /Type /Catalog /Pages 2 0 R >>")
        b.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        b.setObj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 400] /Contents 4 0 R >>")
        b.setStream(4, emptyMap(), asciiBytes("BT (Recovered) Tj ET"))

        // Wrong startxref.
        val wrongStart = b.buildClassic(rootId = cat, corruptStartXref = 12L)
        val s1 = parsePdfStructure(wrongStart, defaultRoom)
        assertEquals(1, s1.pages.size)
        assertEquals(300.0, s1.pages[0].width)

        // Omitted xref completely.
        val noXref = b.buildClassic(rootId = cat, omitXref = true, corruptStartXref = 0L)
        val s2 = parsePdfStructure(noXref, defaultRoom)
        assertEquals(1, s2.pages.size)

        // Lying xref entry specifically on /Contents (lazy resolution mismatch triggers rebuild ONCE).
        val valid = b.buildClassic(rootId = cat)
        val validText = String(valid, Charsets.ISO_8859_1)
        // Corrupt only obj 4's xref offset (line after obj 3's entry) to point to byte offset 0000000020.
        val lines = validText.split('\n').toMutableList()
        val xrefIdx = lines.indexOf("xref")
        // Entry 0 is xrefIdx+2, obj 1 is +3, obj 2 is +4, obj 3 is +5, obj 4 is +6.
        lines[xrefIdx + 6] = "0000000020 00000 n "
        val lying = lines.joinToString("\n").toByteArray(Charsets.ISO_8859_1)
        val s3 = parsePdfStructure(lying, defaultRoom)
        assertEquals(1, s3.pages.size)
        val st = s3.resolveStream(s3.pages[0].pageDict.entries["Contents"])
        assertNotNull(st)
        assertContentEquals(asciiBytes("BT (Recovered) Tj ET"), s3.decodeStream(st))
    }

    @Test
    fun pageTreeInheritanceRotationCropBoxPageCapAndCycle() {
        val b = PdfBuilder()
        val cat = b.addObj("<< /Type /Catalog /Pages 2 0 R >>")
        // Parent gives MediaBox [0 0 600 800], Rotate 90, CropBox [50 100 550 700] -> cropped 500x600 -> rotated 90 swaps to 600x500.
        b.setObj(
            2,
            "<< /Type /Pages /Kids [3 0 R 4 0 R 5 0 R] /Count 3 /MediaBox [0 0 600 800] /CropBox [50 100 550 700] /Rotate 90 /Resources << /Font << /F1 6 0 R >> >> >>",
        )
        b.setObj(3, "<< /Type /Page /Parent 2 0 R >>")
        b.setObj(4, "<< /Type /Page /Parent 2 0 R /Rotate 180 /CropBox [0 0 400 500] >>")
        // Intermediate Pages node creating a cycle back to root node 2; also page 5 without MediaBox inherits parent.
        b.setObj(5, "<< /Type /Pages /Parent 2 0 R /Kids [2 0 R 7 0 R] /Count 1 >>")
        b.setObj(6, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
        b.setObj(7, "<< /Type /Page /Parent 5 0 R >>")

        val s = parsePdfStructure(b.buildClassic(cat), defaultRoom)
        assertEquals(3, s.pages.size)
        assertEquals(600.0, s.pages[0].width, 1e-6)
        assertEquals(500.0, s.pages[0].height, 1e-6)
        assertEquals(90, s.pages[0].rotation)
        assertNotNull(s.pages[0].resources?.entries?.get("Font"))

        assertEquals(400.0, s.pages[1].width, 1e-6)
        assertEquals(500.0, s.pages[1].height, 1e-6)
        assertEquals(180, s.pages[1].rotation)

        // Default MediaBox when completely missing -> 612x792.
        val bDefault = PdfBuilder()
        val cD = bDefault.addObj("<< /Type /Catalog /Pages 2 0 R >>")
        bDefault.setObj(2, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
        bDefault.setObj(3, "<< /Type /Page /Parent 2 0 R >>")
        val sDef = parsePdfStructure(bDefault.buildClassic(cD), defaultRoom)
        assertEquals(612.0, sDef.pages[0].width)
        assertEquals(792.0, sDef.pages[0].height)

        // 5005 pages caps at MAX_PDF_PAGES (5000) with pagesBeyondLimit == 5.
        val bMany = PdfBuilder()
        val total = 5005
        val catMany = bMany.allocId()
        val pagesMany = bMany.allocId()
        val pageIds = (1..total).map { bMany.allocId() }
        bMany.setObj(catMany, "<< /Type /Catalog /Pages $pagesMany 0 R >>")
        bMany.setObj(pagesMany, "<< /Type /Pages /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Count $total >>")
        for (pid in pageIds) {
            bMany.setObj(pid, "<< /Type /Page /Parent $pagesMany 0 R /MediaBox [0 0 100 100] >>")
        }
        val openedMany = assertIs<PdfOpening.Opened>(openPdf(bMany.buildClassic(catMany), defaultRoom)).document
        assertEquals(MAX_PDF_PAGES, openedMany.pageCount)
        assertEquals(5, openedMany.pagesBeyondLimit)
        // Out of bounds readPage never throws.
        assertEquals(0, openedMany.readPage(-1).pieces.size)
        assertEquals(0, openedMany.readPage(5000).pieces.size)
    }
}
