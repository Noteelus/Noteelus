package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.platform.PdfPage
import com.melanoxy.noteelus.core.platform.pdfOf
import com.melanoxy.noteelus.testing.core.PdfBuilder
import com.melanoxy.noteelus.testing.core.buildSinglePagePdf
import com.melanoxy.noteelus.testing.core.deflateZlib
import com.melanoxy.noteelus.testing.core.makeTestJpeg
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImportPdfTest {

    private val defaultRoom = 32L * 1024L * 1024L

    private fun simpleTextPdf(
        title: String?,
        heading: String? = null,
        body: String = "Hello PDF world.",
    ): ByteArray {
        val b = PdfBuilder()
        val catalogId = b.allocId()
        val pagesId = b.allocId()
        val fontId = b.addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        val streamText = buildString {
            append("BT\n")
            if (heading != null) {
                append("/F1 20 Tf 50 750 Td ($heading) Tj\n")
                append("/F1 12 Tf 0 -40 Td ($body) Tj\n")
            } else {
                append("/F1 12 Tf 50 750 Td ($body) Tj\n")
            }
            append("ET\n")
        }
        val contentId = b.addContentStream(streamText, compress = false)
        val pageId = b.allocId()
        b.setObj(
            pageId,
            "<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 $fontId 0 R >> >> /Contents $contentId 0 R >>",
        )
        b.setObj(pagesId, "<< /Type /Pages /Kids [$pageId 0 R] /Count 1 >>")
        b.setObj(catalogId, "<< /Type /Catalog /Pages $pagesId 0 R >>")
        val infoId = title?.let {
            val esc = it.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
            b.addObj("<< /Title ($esc) >>")
        }
        return b.buildClassic(rootId = catalogId, infoId = infoId)
    }

    private fun multiPagePdf(pageCount: Int, contentOf: (Int) -> String): ByteArray {
        val b = PdfBuilder()
        val catalogId = b.allocId()
        val rootPagesId = b.allocId()
        val fontId = b.addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")

        val kidsOfRoot = mutableListOf<Int>()
        val pageIds = (0 until pageCount).map { idx ->
            val pid = b.allocId()
            pid to idx
        }
        val groupSize = 64
        for (start in 0 until pageCount step groupSize) {
            val end = minOf(start + groupSize, pageCount)
            val nodeId = b.allocId()
            kidsOfRoot += nodeId
            val leafIds = mutableListOf<Int>()
            for (k in start until end) {
                val (pid, idx) = pageIds[k]
                leafIds += pid
                val cid = b.addContentStream(contentOf(idx), compress = false)
                b.setObj(
                    pid,
                    "<< /Type /Page /Parent $nodeId 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 $fontId 0 R >> >> /Contents $cid 0 R >>",
                )
            }
            val kidsStr = leafIds.joinToString(" ") { "$it 0 R" }
            b.setObj(nodeId, "<< /Type /Pages /Parent $rootPagesId 0 R /Kids [$kidsStr] /Count ${leafIds.size} >>")
        }
        val rootKids = kidsOfRoot.joinToString(" ") { "$it 0 R" }
        b.setObj(rootPagesId, "<< /Type /Pages /Kids [$rootKids] /Count $pageCount >>")
        b.setObj(catalogId, "<< /Type /Catalog /Pages $rootPagesId 0 R >>")
        return b.buildClassic(rootId = catalogId)
    }

    @Test
    fun refusalsEncryptedNothingReadableTooBigAndUnreadable() {
        val garbage = readPdf("not a pdf at all".encodeToByteArray(), defaultRoom)
        assertTrue(garbage is ImportRefused && garbage.why == ImportRefusal.Unreadable)

        val tinyRoom = readPdf(simpleTextPdf(title = "Doc"), room = 10L)
        assertTrue(tinyRoom is ImportRefused && tinyRoom.why == ImportRefusal.TooBig)

        val bEnc = PdfBuilder()
        val cId = bEnc.allocId()
        val pId = bEnc.allocId()
        val pgId = bEnc.allocId()
        bEnc.setObj(pgId, "<< /Type /Page /Parent $pId 0 R /MediaBox [0 0 595 842] >>")
        bEnc.setObj(pId, "<< /Type /Pages /Kids [$pgId 0 R] /Count 1 >>")
        bEnc.setObj(cId, "<< /Type /Catalog /Pages $pId 0 R >>")
        val encPdf = bEnc.buildClassic(rootId = cId, encryptRaw = "<< /Filter /Standard /V 2 /R 3 >>")
        val encOutcome = readPdf(encPdf, defaultRoom)
        assertTrue(encOutcome is ImportRefused && encOutcome.why == ImportRefusal.Encrypted)

        // Flate-only image (non-JPEG) and no text -> NothingReadable
        val flatePixels = deflateZlib(ByteArray(32 * 32 * 3))
        val flatePdf = buildSinglePagePdf(
            contentStream = "q 100 0 0 100 50 500 cm /Im1 Do Q",
            extraResources = "/XObject << /Im1 7 0 R >>",
            streamObjects = listOf(
                Triple(
                    7,
                    mapOf(
                        "Type" to "/XObject",
                        "Subtype" to "/Image",
                        "Width" to "32",
                        "Height" to "32",
                        "ColorSpace" to "/DeviceRGB",
                        "BitsPerComponent" to "8",
                        "Filter" to "/FlateDecode",
                    ),
                    flatePixels,
                )
            ),
        )
        val noReadableImg = readPdf(flatePdf, defaultRoom)
        assertTrue(noReadableImg is ImportRefused && noReadableImg.why == ImportRefusal.NothingReadable)

        // Page with unreadable font only (no ToUnicode Type0 Identity-H) -> NothingReadable
        val badFontPdf = buildSinglePagePdf(
            contentStream = "BT /F2 12 Tf 50 700 Td <00010002> Tj ET",
            fontsDict = "<< /F2 8 0 R >>",
            fontObjects = listOf(
                8 to "<< /Type /Font /Subtype /Type0 /BaseFont /FakeCJK /Encoding /Identity-H /DescendantFonts [9 0 R] >>",
                9 to "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /FakeCJK >>",
            ),
        )
        val unreadableFontOnly = readPdf(badFontPdf, defaultRoom)
        assertTrue(unreadableFontOnly is ImportRefused && unreadableFontOnly.why == ImportRefusal.NothingReadable)
    }

    @Test
    fun titleFilteringAndHeadingFallback() {
        val valid = readPdf(simpleTextPdf(title = "Mon beau rapport", heading = "Titre", body = "Corps"), defaultRoom) as ImportedNote
        assertEquals("Mon beau rapport", valid.document.title)

        val rejectedTitles = listOf(
            "",
            "   ",
            "x".repeat(201),
            "notes.pdf",
            "draft.DOCX",
            "report.doc",
            "text.odt",
            "memo.rtf",
            "readme.txt",
            "doc.pages",
            "paper.tex",
            "layout.indd",
            "Microsoft Word - Brouillon",
            "Untitled Document",
            "Sans titre 1",
        )
        for (bad in rejectedTitles) {
            val withHeading = readPdf(simpleTextPdf(title = bad, heading = "Real Heading", body = "Body text here"), defaultRoom) as ImportedNote
            assertEquals("Real Heading", withHeading.document.title, "Rejected title: '$bad'")
            val noHeading = readPdf(simpleTextPdf(title = bad, heading = null, body = "Body text only"), defaultRoom) as ImportedNote
            assertEquals(null, noHeading.document.title, "No heading fallback for: '$bad'")
        }
    }

    @Test
    fun twoHundredPagesInOrderUnderThreeSeconds() {
        val pdf = multiPagePdf(200) { idx ->
            "BT /F1 12 Tf 50 650 Td (Page $idx line.) Tj ET"
        }
        val start = System.currentTimeMillis()
        val outcome = readPdf(pdf, 64L * 1024L * 1024L)
        val elapsedMs = System.currentTimeMillis() - start
        assertTrue(elapsedMs < 3000L, "Took ${elapsedMs}ms")
        val doc = (outcome as ImportedNote).document
        val expected = (0 until 200).joinToString("\n\n") { "Page $it line." }
        assertEquals(expected, doc.text { "pic$it.jpg" })
    }

    @Test
    fun fiveThousandAndOnePagesSetsCutShort() {
        val pdf = multiPagePdf(5001) { idx ->
            "BT /F1 12 Tf 50 650 Td (P$idx) Tj ET"
        }
        val outcome = readPdf(pdf, 64L * 1024L * 1024L) as ImportedNote
        assertEquals(1, outcome.document.losses[ImportLoss.CutShort])
    }

    @Test
    fun unreadableFontTextBeforeAndAfterKeptAndCounted() {
        val pdf = buildSinglePagePdf(
            contentStream = "BT /F1 12 Tf 50 750 Td (Before unreadable.) Tj 0 -20 Td /F2 12 Tf <0001> Tj 0 -20 Td /F1 12 Tf (After unreadable.) Tj ET",
            fontsDict = "<< /F1 5 0 R /F2 8 0 R >>",
            fontObjects = listOf(
                5 to "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>",
                8 to "<< /Type /Font /Subtype /Type0 /BaseFont /BadCID /Encoding /Identity-H /DescendantFonts [9 0 R] >>",
                9 to "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /BadCID >>",
            ),
        )
        val doc = (readPdf(pdf, defaultRoom) as ImportedNote).document
        assertEquals("Before unreadable.\n\nAfter unreadable.", doc.text { "pic$it.jpg" })
        assertEquals(1, doc.losses[ImportLoss.TextNotRead])
    }

    @Test
    fun ocrPageDropsLargeScanImageAndKeepsInvisibleText() {
        val scanJpeg = makeTestJpeg(100, 100)
        // Page 595x842, image drawn 595x842 (100% >= 80%), text rendered with 3 Tr (invisible)
        val pdf = buildSinglePagePdf(
            contentStream = "q 595 0 0 842 0 0 cm /Im1 Do Q BT 3 Tr /F1 12 Tf 50 750 Td (Scanned OCR text.) Tj ET",
            mediaBox = "[0 0 595 842]",
            extraResources = "/XObject << /Im1 7 0 R >>",
            streamObjects = listOf(
                Triple(
                    7,
                    mapOf(
                        "Type" to "/XObject",
                        "Subtype" to "/Image",
                        "Width" to "100",
                        "Height" to "100",
                        "ColorSpace" to "/DeviceRGB",
                        "BitsPerComponent" to "8",
                        "Filter" to "/DCTDecode",
                    ),
                    scanJpeg,
                )
            ),
        )
        val doc = (readPdf(pdf, defaultRoom) as ImportedNote).document
        assertEquals("Scanned OCR text.", doc.text { "pic$it.jpg" })
        assertTrue(doc.pictures.isEmpty())
        assertEquals(mapOf(ImportLoss.PicturesNotKept to 1), doc.losses)
    }

    @Test
    fun linksAnnotationsAndFormFieldsCounted() {
        val pdf = buildSinglePagePdf(
            contentStream = "BT /F1 12 Tf 50 750 Td (Open link here) Tj 0 -20 Td (Mail me) Tj ET",
            extraPageEntries = "/Annots [10 0 R 11 0 R 12 0 R 13 0 R]",
            extraObjects = listOf(
                10 to "<< /Type /Annot /Subtype /Link /Rect [49 746 150 762] /A << /S /URI /URI (https://example.org) >> >>",
                11 to "<< /Type /Annot /Subtype /Link /Rect [49 726 120 742] /A << /S /URI /URI (mailto:user@example.org) >> >>",
                12 to "<< /Type /Annot /Subtype /Text /Rect [10 10 20 20] /Contents (A comment) >>",
                13 to "<< /Type /Annot /Subtype /Widget /FT /Tx /Rect [10 30 100 50] >>",
            ),
        )
        val doc = (readPdf(pdf, defaultRoom) as ImportedNote).document
        assertEquals("[Open link here](https://example.org)\n\nMail me", doc.text { "pic$it.jpg" })
        assertEquals(1, doc.losses[ImportLoss.LinksNotKept])
        assertEquals(2, doc.losses[ImportLoss.Annotations])
    }

    @Test
    fun pdfOfTwoScannedJpegPagesProducesPicturesWithoutTextLoss() {
        val jpg1 = makeTestJpeg(120, 80)
        val jpg2 = makeTestJpeg(100, 120)
        val pdf = pdfOf(listOf(PdfPage(jpg1, 120, 80), PdfPage(jpg2, 100, 120)))
        val doc = (readPdf(pdf, defaultRoom) as ImportedNote).document
        assertEquals(2, doc.pictures.size)
        assertTrue(doc.pictures[0].bytes.contentEquals(jpg1))
        assertTrue(doc.pictures[1].bytes.contentEquals(jpg2))
        assertEquals("![](pic0.jpg)\n\n![](pic1.jpg)", doc.text { "pic$it.jpg" })
        assertEquals(mapOf(ImportLoss.PagesWithoutText to 2), doc.losses)
    }
}
