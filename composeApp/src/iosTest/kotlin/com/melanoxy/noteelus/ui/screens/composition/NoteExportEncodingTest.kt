package com.melanoxy.noteelus.ui.screens.composition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The Skia of iOS writes the JPEGs of Exporter en image and en PDF, as the one of the Mac does.
// Built with the iOS code, it runs only on a simulator or an iPhone
class NoteExportEncodingTest {

    // White, with a black line every 50 rows: three A4 pages of 800 pixels wide
    private val raster = NoteRaster(800, 3_000, IntArray(800 * 3_000) { if (it / 800 % 50 == 0) 0xFF000000.toInt() else -1 }, emptyList())

    @Test
    fun aNoteIsWrittenAsAJpeg() {
        val jpeg = jpegOfNote(raster)

        assertEquals(listOf(0xFF, 0xD8), jpeg.take(2).map { it.toInt() and 0xFF }) // the start of a JPEG
    }

    @Test
    fun aLongNoteIsWrittenAsAPdfOfSeveralPages() {
        val pdf = pdfOfNote(
            raster,
            PdfPageSpec(
                sideMarginPt = 0f,
                topMarginPt = 0f,
                bottomMarginPt = 0f,
                contentWidthDp = 800,
                scalePtPerDp = 595f / 800f,
            ),
        ).decodeToString()

        assertTrue(pdf.startsWith("%PDF-1.4"))
        assertTrue("/Count 3 " in pdf, "three pages")
    }
}
