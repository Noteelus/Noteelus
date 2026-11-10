package com.melanoxy.noteelus.data.services

import kotlin.math.roundToLong

// An A4 page in points, the unit of a PDF: 72 to the inch
private const val A4_WIDTH = 595
private const val A4_HEIGHT = 842

// One page of a PDF: a JPEG of so many pixels, drawn across the whole width of the page from its top
class PdfPage(val jpeg: ByteArray, val width: Int, val height: Int)

// How many rows of pixels of a picture so wide fill an A4 page, when it is drawn across its width
fun a4PageHeightFor(width: Int): Int = (width.toLong() * A4_HEIGHT / A4_WIDTH).toInt()

// A PDF that every reader opens, with one A4 page per picture. Each picture is its JPEG as it is:
// a PDF reader decodes JPEG itself (DCTDecode), so that nothing is compressed here. The objects are
// the catalog, the list of the pages, then for each page the page, what it draws and its picture
fun pdfOf(pages: List<PdfPage>): ByteArray {
    val pdf = GrowingBytes()
    val offsets = mutableListOf<Int>() // where each object starts, the first being object 1

    fun obj(text: String) {
        offsets += pdf.size
        pdf.text("${offsets.size} 0 obj\n$text\nendobj\n")
    }

    fun stream(dictionary: String, bytes: ByteArray) {
        offsets += pdf.size
        pdf.text("${offsets.size} 0 obj\n<< $dictionary /Length ${bytes.size} >>\nstream\n")
        pdf.bytes(bytes)
        pdf.text("\nendstream\nendobj\n")
    }

    // A comment of bytes above 127 says the file is binary, for the tools that would read it as text
    pdf.text("%PDF-1.4\n%")
    pdf.bytes(byteArrayOf(0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

    obj("<< /Type /Catalog /Pages 2 0 R >>")
    val kids = pages.indices.joinToString(" ") { "${3 + 3 * it} 0 R" }
    obj("<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>")
    pages.forEachIndexed { index, page ->
        val pageObject = 3 + 3 * index
        obj("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $A4_WIDTH $A4_HEIGHT] " +
                "/Resources << /XObject << /Im ${pageObject + 2} 0 R >> >> /Contents ${pageObject + 1} 0 R >>")
        // The picture fills the width; a last page shorter than the others keeps its top at the top
        val height = page.height.toDouble() * A4_WIDTH / page.width
        val drawing = "q\n$A4_WIDTH 0 0 ${points(height)} 0 ${points(A4_HEIGHT - height)} cm\n/Im Do\nQ"
        stream("", drawing.encodeToByteArray())
        stream("/Type /XObject /Subtype /Image /Width ${page.width} /Height ${page.height} " +
                "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode", page.jpeg)
    }

    // The table of where each object starts: each of its lines is 20 bytes, as readers expect
    val xref = pdf.size
    pdf.text("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
    offsets.forEach { pdf.text("${it.toString().padStart(10, '0')} 00000 n \n") }
    pdf.text("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
    return pdf.toByteArray()
}

// A length in points with two decimals and a dot, whatever the language of the device
private fun points(value: Double): String {
    val hundredths = (value * 100).roundToLong().coerceAtLeast(0)
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
}

// Bytes added one after the other to a buffer that grows: the size of a PDF is known only at its end
private class GrowingBytes {
    private var buffer = ByteArray(1 shl 16)
    var size = 0
        private set

    fun text(value: String) = bytes(value.encodeToByteArray()) // all ASCII

    fun bytes(value: ByteArray) {
        if (size + value.size > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + value.size))
        value.copyInto(buffer, size)
        size += value.size
    }

    fun toByteArray() = buffer.copyOf(size)
}
