package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.PdfBuilder
import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.buildSinglePagePdf
import com.melanoxy.noteelus.testing.core.makeTestJpeg
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PdfContentTest {
    private val defaultRoom = 64L * 1024L * 1024L

    @Test
    fun computesFlippedAppExportGeometryShearAndDirection() {
        // Reproduce app export geometry: page 595x842, CTM flip y->842-y then scale 0.385 translate(28, 40) + (32, 145).
        val font = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding /FirstChar 32 /LastChar 122 /Widths [${(32..122).joinToString(" ") { "500" }}] >>"
        val stream = """
            q
            1 0 0 -1 0 842 cm
            0.385 0 0 0.385 28 40 cm
            q
            1 0 0 1 32 145 cm
            BT /F1 1 Tf 28 0 0 -28 0 27 Tm (Salut) Tj ET
            BT /F1 1 Tf 28 0 7 -28 326.143 27 Tm (Ital) Tj ET
            Q
            Q
            BT /F1 12 Tf 0 1 -1 0 200 300 Tm (Rotated90) Tj ET
            BT /F1 12 Tf 1 0 0 1 50 100 Tm 3 Tr (Hidden) Tj 0 Tr ET
        """.trimIndent()

        val pdf = buildSinglePagePdf(
            contentStream = stream,
            mediaBox = "[0 0 595 842]",
            fontsDict = "<< /F1 5 0 R >>",
            fontObjects = listOf(5 to font),
        )
        val page = assertIs<PdfOpening.Opened>(openPdf(pdf, defaultRoom)).document.readPage(0)
        assertEquals(3, page.pieces.size)
        assertEquals(1, page.rotatedNotRead)

        val p0 = page.pieces[0]
        assertEquals("Salut", p0.text)
        assertEquals(28.0 + 0.385 * 32.0, p0.x, 1e-4)
        assertEquals(842.0 - (40.0 + 0.385 * (145.0 + 27.0)), p0.baseline, 1e-4)
        assertEquals(10.78, p0.fontSize, 1e-4)
        assertTrue(p0.endX > p0.x)
        assertFalse(p0.italic)
        assertFalse(p0.invisible)

        val p1 = page.pieces[1]
        assertEquals("Ital", p1.text)
        assertEquals(28.0 + 0.385 * (32.0 + 326.143), p1.x, 1e-4)
        assertEquals(p0.baseline, p1.baseline, 1e-4)
        assertEquals(10.78, p1.fontSize, 1e-4)
        assertTrue(p1.italic)

        val p2 = page.pieces[2]
        assertEquals("Hidden", p2.text)
        assertTrue(p2.invisible)
    }

    @Test
    fun handlesPositioningOperatorsTjKerningAndSplitConcatenatedContents() {
        val widths = (32..122).joinToString(" ") { "500" }
        val font = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding /FirstChar 32 /LastChar 122 /Widths [$widths] >>"
        val b = PdfBuilder()
        val c1 = b.addContentStream("BT /F1 10 Tf 10 500 Td [(Hello) -260 (World) -100 (!) -1600 (Gap) 600 (Right)] TJ ET", compress = false)
        // Two streams concatenated where stream 1 ends with a number '14' and stream 2 starts with ' TL' or '700 Td'.
        val c2 = b.addContentStream("BT /F1 10 Tf 14 TL 10 400 Td (L1) Tj T* (L2) Tj", compress = false)
        val c3 = b.addContentStream(" 0 -14 TD (L3) ' 1 2 (L4) \" ET", compress = false)
        val fontId = b.addObj(font)
        val pageId = b.allocId()
        val pagesId = b.allocId()
        val catId = b.allocId()
        b.setObj(pageId, "<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 600 800] /Resources << /Font << /F1 $fontId 0 R >> >> /Contents [$c1 0 R $c2 0 R $c3 0 R] >>")
        b.setObj(pagesId, "<< /Type /Pages /Kids [$pageId 0 R] /Count 1 >>")
        b.setObj(catId, "<< /Type /Catalog /Pages $pagesId 0 R >>")

        val page = assertIs<PdfOpening.Opened>(openPdf(b.buildClassic(catId), defaultRoom)).document.readPage(0)
        assertEquals("Hello World!", page.pieces[0].text)
        assertEquals("Gap", page.pieces[1].text)
        assertEquals("Right", page.pieces[2].text)
        assertEquals("L1", page.pieces[3].text)
        assertEquals(400.0, page.pieces[3].baseline, 1e-4)
        assertEquals("L2", page.pieces[4].text)
        assertEquals(386.0, page.pieces[4].baseline, 1e-4)
        assertEquals("L3", page.pieces[5].text)
        assertEquals(358.0, page.pieces[5].baseline, 1e-4)
        assertEquals("L4", page.pieces[6].text)
        assertEquals(344.0, page.pieces[6].baseline, 1e-4)
    }

    @Test
    fun handlesFormXObjectsSelfRecursionImagesInlineTinyAndJpegCap() {
        val jpg = makeTestJpeg(40, 20)
        val tinyJpg = makeTestJpeg(4, 20) // width < 8px -> ignored
        val b = PdfBuilder()
        val catId = b.allocId()
        val pagesId = b.allocId()
        val pageId = b.allocId()
        val fontId = b.addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        val imgRgbId = b.addStream(
            mapOf(
                "Type" to "/XObject",
                "Subtype" to "/Image",
                "Width" to "40",
                "Height" to "20",
                "ColorSpace" to "/DeviceRGB",
                "BitsPerComponent" to "8",
                "Filter" to "/DCTDecode",
            ),
            jpg,
        )
        val imgCmykId = b.addStream(
            mapOf(
                "Type" to "/XObject",
                "Subtype" to "/Image",
                "Width" to "30",
                "Height" to "30",
                "ColorSpace" to "/DeviceCMYK",
                "BitsPerComponent" to "8",
                "Filter" to "/DCTDecode",
            ),
            jpg,
        )
        val imgTinyId = b.addStream(
            mapOf(
                "Type" to "/XObject",
                "Subtype" to "/Image",
                "Width" to "4",
                "Height" to "20",
                "ColorSpace" to "/DeviceRGB",
                "BitsPerComponent" to "8",
                "Filter" to "/DCTDecode",
            ),
            tinyJpg,
        )
        val formId = b.addStream(
            mapOf(
                "Type" to "/XObject",
                "Subtype" to "/Form",
                "BBox" to "[0 0 100 100]",
                "Matrix" to "[1 0 0 1 50 50]",
                "Resources" to "<< /Font << /F1 $fontId 0 R >> >>",
            ),
            asciiBytes("BT /F1 12 Tf 10 20 Td (InsideForm) Tj ET"),
        )
        val cycleFormId = b.allocId()
        b.setStream(
            cycleFormId,
            mapOf(
                "Type" to "/XObject",
                "Subtype" to "/Form",
                "BBox" to "[0 0 100 100]",
                "Resources" to "<< /XObject << /Loop $cycleFormId 0 R >> >>",
            ),
            asciiBytes("/Loop Do"),
        )
        val content = """
            /Form1 Do
            q 100 0 0 50 20 300 cm /ImRgb Do Q
            q 60 0 0 60 200 300 cm /ImCmyk Do Q
            q 10 0 0 20 300 300 cm /ImTiny Do Q
            q 24 0 0 24 400 300 cm BI /W 20 /H 20 /CS /G /BPC 8 ID AAAAAAAAAAAAAAAAAAAA EI Q
            /LoopForm Do
        """.trimIndent()
        val contentId = b.addContentStream(content, compress = false)
        b.setObj(
            pageId,
            "<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 600 800] /Resources << /Font << /F1 $fontId 0 R >> /XObject << /Form1 $formId 0 R /ImRgb $imgRgbId 0 R /ImCmyk $imgCmykId 0 R /ImTiny $imgTinyId 0 R /LoopForm $cycleFormId 0 R >> >> /Contents $contentId 0 R >>"
        )
        b.setObj(pagesId, "<< /Type /Pages /Kids [$pageId 0 R] /Count 1 >>")
        b.setObj(catId, "<< /Type /Catalog /Pages $pagesId 0 R >>")

        val page = assertIs<PdfOpening.Opened>(openPdf(b.buildClassic(catId), defaultRoom)).document.readPage(0)
        assertTrue(page.cutShort)
        val formPiece = page.pieces.single()
        assertEquals("InsideForm", formPiece.text)
        assertEquals(60.0, formPiece.x, 1e-4)
        assertEquals(70.0, formPiece.baseline, 1e-4)

        // ImTiny (< 8px) must be completely excluded and NOT counted in imagesNotKept.
        assertEquals(3, page.images.size)
        assertEquals(2, page.imagesNotKept) // ImCmyk + inline image
        assertContentEquals(jpg, page.images[0].jpeg)
        assertEquals(20.0, page.images[0].x, 1e-4)
        assertEquals(300.0, page.images[0].y, 1e-4)
        assertEquals(100.0, page.images[0].width, 1e-4)
        assertEquals(50.0, page.images[0].height, 1e-4)
        assertNull(page.images[1].jpeg)
        assertNull(page.images[2].jpeg)
        assertEquals(20, page.images[2].pixelsWide)
        assertEquals(20, page.images[2].pixelsHigh)

        // 301 JPEGs across pages caps kept JPEGs at MAX_IMPORTED_PICTURES (300) and stays idempotent on repeat readPage.
        val bManyImg = PdfBuilder()
        val cMany = bManyImg.allocId()
        val psMany = bManyImg.allocId()
        val p1 = bManyImg.allocId()
        val p2 = bManyImg.allocId()
        val sharedJpg = bManyImg.addStream(
            mapOf(
                "Type" to "/XObject",
                "Subtype" to "/Image",
                "Width" to "40",
                "Height" to "20",
                "ColorSpace" to "/DeviceRGB",
                "BitsPerComponent" to "8",
                "Filter" to "/DCTDecode",
            ),
            jpg,
        )
        val draw200 = (1..200).joinToString("\n") { "q 40 0 0 20 10 10 cm /Im Do Q" }
        val draw101 = (1..101).joinToString("\n") { "q 40 0 0 20 10 10 cm /Im Do Q" }
        val cs1 = bManyImg.addContentStream(draw200, compress = false)
        val cs2 = bManyImg.addContentStream(draw101, compress = false)
        bManyImg.setObj(p1, "<< /Type /Page /Parent $psMany 0 R /MediaBox [0 0 200 200] /Resources << /XObject << /Im $sharedJpg 0 R >> >> /Contents $cs1 0 R >>")
        bManyImg.setObj(p2, "<< /Type /Page /Parent $psMany 0 R /MediaBox [0 0 200 200] /Resources << /XObject << /Im $sharedJpg 0 R >> >> /Contents $cs2 0 R >>")
        bManyImg.setObj(psMany, "<< /Type /Pages /Kids [$p1 0 R $p2 0 R] /Count 2 >>")
        bManyImg.setObj(cMany, "<< /Type /Catalog /Pages $psMany 0 R >>")
        val manyDoc = assertIs<PdfOpening.Opened>(openPdf(bManyImg.buildClassic(cMany), defaultRoom)).document
        val read1A = manyDoc.readPage(0)
        val read2 = manyDoc.readPage(1)
        val read1B = manyDoc.readPage(0)
        assertEquals(200, read1A.images.count { it.jpeg != null })
        assertEquals(200, read1B.images.count { it.jpeg != null })
        assertEquals(100, read2.images.count { it.jpeg != null })
        assertEquals(1, read2.imagesNotKept)
        assertNull(read2.images[100].jpeg)
    }

    @Test
    fun extractsLinkAnnotationsCountsOthersAndRecoversUnclosedArray() {
        val b = PdfBuilder()
        val catId = b.allocId()
        val pagesId = b.allocId()
        val pageId = b.allocId()
        val fontId = b.addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        val linkUriId = b.addObj("<< /Type /Annot /Subtype /Link /Rect [10 20 110 40] /A << /S /URI /URI (https://example.com) >> >>")
        val linkInternalId = b.addObj("<< /Type /Annot /Subtype /Link /Rect [10 50 110 70] /Dest [0 /Fit] >>")
        val widgetId = b.addObj("<< /Type /Annot /Subtype /Widget /Rect [10 80 110 100] >>")
        val popupId = b.addObj("<< /Type /Annot /Subtype /Text /Rect [10 110 30 130] >>")
        val contentId = b.addContentStream("BT /F1 12 Tf [10 20 BT /F1 12 Tf 0 1 -1 0 50 60 Tm (AfterBrokenArray) Tj ET", compress = false)
        // Rotated 90 on [0 0 200 400] -> upright 400x200: (x, y) -> (y, 200 - x).
        b.setObj(
            pageId,
            "<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 200 400] /Rotate 90 /Resources << /Font << /F1 $fontId 0 R >> >> /Contents $contentId 0 R /Annots [$linkUriId 0 R $linkInternalId 0 R $widgetId 0 R $popupId 0 R] >>"
        )
        b.setObj(pagesId, "<< /Type /Pages /Kids [$pageId 0 R] /Count 1 >>")
        b.setObj(catId, "<< /Type /Catalog /Pages $pagesId 0 R >>")

        val page = assertIs<PdfOpening.Opened>(openPdf(b.buildClassic(catId), defaultRoom)).document.readPage(0)
        assertEquals(400.0, page.width, 1e-4)
        assertEquals(200.0, page.height, 1e-4)
        assertEquals(1, page.links.size)
        val link = page.links.single()
        assertEquals("https://example.com", link.uri)
        assertEquals(20.0, link.left, 1e-4)
        assertEquals(90.0, link.bottom, 1e-4)
        assertEquals(40.0, link.right, 1e-4)
        assertEquals(190.0, link.top, 1e-4)
        assertEquals(1, page.linksNotKept)
        assertEquals(1, page.formFields)
        assertEquals(1, page.annotations)
        assertTrue(page.pieces.any { it.text == "AfterBrokenArray" })
    }
}
