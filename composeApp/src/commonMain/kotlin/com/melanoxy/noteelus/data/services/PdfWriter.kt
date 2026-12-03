package com.melanoxy.noteelus.data.services

import kotlin.math.roundToLong

// An A4 page in points, the unit of a PDF: 72 to the inch
private const val A4_WIDTH = 595
private const val A4_HEIGHT = 842

// One page of a PDF: a JPEG of so many pixels, drawn across the printable width of the page
class PdfPage(
    val jpeg: ByteArray,
    val width: Int,
    val height: Int,
    val pageWidthPt: Int = A4_WIDTH,
    val pageHeightPt: Int = A4_HEIGHT,
    val sideMarginPt: Float = 0f,
    val topMarginPt: Float = 0f,
    val backgroundColorArgb: Int = 0xFFFFFFFF.toInt(),
    val headerFooterColorArgb: Int = 0xFF7D7D7D.toInt(),
    val headerTitle: String? = null,
    val footerText: String? = null,
)

// How many rows of pixels of a picture so wide fill an A4 page, when it is drawn across its width
fun a4PageHeightFor(width: Int): Int = (width.toLong() * A4_HEIGHT / A4_WIDTH).toInt()

// A PDF that every reader opens, with one page per picture. Each picture is its JPEG as it is:
// a PDF reader decodes JPEG itself (DCTDecode), so that nothing is compressed here.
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

    val needsFont = pages.any { !it.headerTitle.isNullOrBlank() || !it.footerText.isNullOrBlank() }
    val firstPageObj = if (needsFont) 4 else 3

    obj("<< /Type /Catalog /Pages 2 0 R >>")
    val kids = pages.indices.joinToString(" ") { "${firstPageObj + 3 * it} 0 R" }
    obj("<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>")
    if (needsFont) {
        obj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
    }
    pages.forEachIndexed { index, page ->
        val pageObject = firstPageObj + 3 * index
        val fontResource = if (!page.headerTitle.isNullOrBlank() || !page.footerText.isNullOrBlank()) {
            " /Font << /F1 3 0 R >>"
        } else ""
        obj("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${page.pageWidthPt} ${page.pageHeightPt}] " +
                "/Resources << /XObject << /Im ${pageObject + 2} 0 R >>$fontResource >> /Contents ${pageObject + 1} 0 R >>")
        val drawing = buildString {
            if (page.backgroundColorArgb != 0xFFFFFFFF.toInt()) {
                append("${rgbOf(page.backgroundColorArgb)} rg\n0 0 ${page.pageWidthPt} ${page.pageHeightPt} re f\n")
            }
            val printableWidth = (page.pageWidthPt.toDouble() - 2.0 * page.sideMarginPt).coerceAtLeast(1.0)
            val height = page.height.toDouble() * printableWidth / page.width
            val isDefaultA4EdgeToEdge = page.sideMarginPt == 0f &&
                page.topMarginPt == 0f &&
                page.pageWidthPt == A4_WIDTH &&
                page.pageHeightPt == A4_HEIGHT
            if (isDefaultA4EdgeToEdge) {
                append("q\n$A4_WIDTH 0 0 ${points(height)} 0 ${points(A4_HEIGHT - height)} cm\n/Im Do\nQ")
            } else {
                val y = (page.pageHeightPt.toDouble() - page.topMarginPt - height).coerceAtLeast(0.0)
                append("q\n${points(printableWidth)} 0 0 ${points(height)} ${points(page.sideMarginPt.toDouble())} ${points(y)} cm\n/Im Do\nQ")
            }
            page.headerTitle?.takeIf { it.isNotBlank() }?.let { title ->
                val textY = page.pageHeightPt.toDouble() - (page.topMarginPt * 0.58)
                append("\nBT\n${rgbOf(page.headerFooterColorArgb)} rg\n/F1 8.5 Tf\n1 0 0 1 ${points(page.sideMarginPt.toDouble())} ${points(textY)} Tm\n(${pdfEscaped(title)}) Tj\nET")
            }
            page.footerText?.takeIf { it.isNotBlank() }?.let { footer ->
                val approxWidth = footer.length * 4.5
                val textX = ((page.pageWidthPt - approxWidth) / 2.0).coerceAtLeast(page.sideMarginPt.toDouble())
                val textY = (page.topMarginPt.coerceAtLeast(28f) * 0.42).toDouble()
                append("\nBT\n${rgbOf(page.headerFooterColorArgb)} rg\n/F1 8.5 Tf\n1 0 0 1 ${points(textX)} ${points(textY)} Tm\n(${pdfEscaped(footer)}) Tj\nET")
            }
        }
        stream("", ByteArray(drawing.length) { drawing[it].code.toByte() })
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

private fun rgbOf(argb: Int): String {
    val r = ((argb shr 16 and 0xFF) / 255.0)
    val g = ((argb shr 8 and 0xFF) / 255.0)
    val b = ((argb and 0xFF) / 255.0)
    return "${points(r)} ${points(g)} ${points(b)}"
}

private fun pdfEscaped(text: String): String = buildString {
    for (ch in text) {
        val code = ch.code
        val mapped = when {
            code in 32..126 || code in 160..255 -> ch
            ch == '’' || ch == '‘' -> '\''
            ch == '“' || ch == '”' -> '"'
            ch == '–' || ch == '—' -> '-'
            ch == '…' -> '.'
            else -> '?'
        }
        when (mapped) {
            '\\', '(', ')' -> append('\\').append(mapped)
            else -> append(mapped)
        }
    }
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
