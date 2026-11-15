package com.melanoxy.noteelus.data.importing

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PdfEncodingsTest {
    private fun decodeSingleByteJvm(charsetName: String, code: Int): Char? {
        val decoder = Charset.forName(charsetName).newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            val cb = decoder.decode(ByteBuffer.wrap(byteArrayOf(code.toByte())))
            if (cb.length == 1) cb[0] else null
        } catch (_: Exception) {
            null
        }
    }

    @Test
    fun winAnsiMatchesWindows1252WithDocumentedUndefinedSlots() {
        val undefinedInWinAnsi = setOf(0x7F, 0x81, 0x8D, 0x8F, 0x90, 0x9D)
        val diffs = mutableListOf<String>()
        for (c in 0x20..0xFF) {
            val tableChar = WIN_ANSI_TABLE[c]
            val jvmChar = decodeSingleByteJvm("windows-1252", c)
            if (c in undefinedInWinAnsi) {
                assertNull(tableChar, "0x${c.toString(16)} should be null in WIN_ANSI_TABLE")
            } else if (tableChar != jvmChar) {
                diffs += "0x${c.toString(16)}: table=$tableChar jvm=$jvmChar"
            }
        }
        assertEquals(emptyList(), diffs)
        assertEquals('\u20AC', WIN_ANSI_TABLE[0x80])
        assertEquals('\u0153', WIN_ANSI_TABLE[0x9C])
        assertEquals('\u00A0', WIN_ANSI_TABLE[0xA0])
        assertEquals('\u00FF', WIN_ANSI_TABLE[0xFF])
    }

    @Test
    fun macRomanMatchesAppleXMacRomanExceptDocumentedPrivateAndSymbolPoints() {
        // Documented JVM x-MacRoman differences (Apple Logo U+F8FF at 0xF0 is unmapped in PDF MacRoman; 0xDB is Euro).
        val allowedJvmDiffs = setOf(0x7F, 0xF0)
        val unexpectedDiffs = mutableListOf<String>()
        for (c in 0x20..0xFF) {
            val tableChar = MAC_ROMAN_TABLE[c]
            val jvmChar = decodeSingleByteJvm("x-MacRoman", c)
            if (c !in allowedJvmDiffs && tableChar != jvmChar) {
                unexpectedDiffs += "0x${c.toString(16)}: table=${tableChar?.code?.toString(16)} jvm=${jvmChar?.code?.toString(16)}"
            }
        }
        assertEquals(emptyList(), unexpectedDiffs)
        assertEquals('\u20AC', MAC_ROMAN_TABLE[0xDB])
        assertEquals('\u00E9', MAC_ROMAN_TABLE[0x8E])
        assertEquals('\u2019', MAC_ROMAN_TABLE[0xD5])
        assertEquals('\u2026', MAC_ROMAN_TABLE[0xC9])
        assertEquals('\uFB01', MAC_ROMAN_TABLE[0xDE])
        assertEquals('\uFB02', MAC_ROMAN_TABLE[0xDF])
        assertNull(MAC_ROMAN_TABLE[0xF0])
    }

    @Test
    fun standardAndPdfDocEncodingKeySlots() {
        assertEquals('\u2019', STANDARD_ENCODING_TABLE[0x27])
        assertEquals('\u2018', STANDARD_ENCODING_TABLE[0x60])
        assertEquals('\uFB01', STANDARD_ENCODING_TABLE[0xAE])
        assertEquals('\uFB02', STANDARD_ENCODING_TABLE[0xAF])
        assertEquals('\u00C6', STANDARD_ENCODING_TABLE[0xE1])
        assertEquals('\u00E6', STANDARD_ENCODING_TABLE[0xF1])
        assertEquals('\u00DF', STANDARD_ENCODING_TABLE[0xFB])

        assertEquals('\u02D8', PDF_DOC_ENCODING_TABLE[0x18])
        assertEquals('\u2022', PDF_DOC_ENCODING_TABLE[0x80])
        assertEquals('\u20AC', PDF_DOC_ENCODING_TABLE[0xA0])
        assertEquals('\u0153', PDF_DOC_ENCODING_TABLE[0x9C])
        assertEquals('\u00E9', PDF_DOC_ENCODING_TABLE[0xE9])
    }

    @Test
    fun decodesPdfTextStringsAcrossBomsAndPdfDoc() {
        // UTF-16BE with BOM + French accent + surrogate pair 😀 (U+1F600 -> D83D DE00).
        val utf16 = byteArrayOf(
            0xFE.toByte(), 0xFF.toByte(),
            0x00, 0x43, 0x00, 0xE9.toByte(), // Cé
            0xD8.toByte(), 0x3D, 0xDE.toByte(), 0x00, // 😀
        )
        assertEquals("C\u00E9\uD83D\uDE00", decodePdfTextString(utf16))

        // UTF-8 BOM.
        val utf8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Caf\u00E9".toByteArray(Charsets.UTF_8)
        assertEquals("Caf\u00E9", decodePdfTextString(utf8))

        // PDFDocEncoding fallback without BOM (0xA0 -> Euro sign, 0xE9 -> é).
        val pdfDoc = byteArrayOf('1'.code.toByte(), '0'.code.toByte(), ' '.code.toByte(), 0xA0.toByte(), ' '.code.toByte(), 0xE9.toByte())
        assertEquals("10 \u20AC \u00E9", decodePdfTextString(pdfDoc))
    }

    @Test
    fun resolvesAdobeGlyphNamesSuffixesLigaturesAndRejectsSyntheticNames() {
        assertEquals("A", glyphNameToUnicode("A"))
        assertEquals("\u00E9", glyphNameToUnicode("eacute"))
        assertEquals("\u20AC", glyphNameToUnicode("Euro"))
        assertEquals("\u2014", glyphNameToUnicode("emdash"))
        assertEquals("\uFB01", glyphNameToUnicode("fi"))
        assertEquals("\u0394", glyphNameToUnicode("Delta"))

        // Dot suffixes and underscore ligatures.
        assertEquals("A", glyphNameToUnicode("A.sc"))
        assertEquals("\u00E9", glyphNameToUnicode("eacute.oldstyle"))
        assertEquals("fi", glyphNameToUnicode("f_i"))
        assertEquals("ffl", glyphNameToUnicode("f_f_l"))

        // uniXXXX and uXXXXX patterns.
        assertEquals("\u00E9", glyphNameToUnicode("uni00E9"))
        assertEquals("fi", glyphNameToUnicode("uni00660069"))
        assertEquals("\uD83D\uDE00", glyphNameToUnicode("u1F600"))
        assertNull(glyphNameToUnicode("uniD800"))
        assertNull(glyphNameToUnicode("u110000"))

        // Synthetic font glyph names must never be guessed.
        assertNull(glyphNameToUnicode(".notdef"))
        assertNull(glyphNameToUnicode("g0"))
        assertNull(glyphNameToUnicode("g42"))
        assertNull(glyphNameToUnicode("glyph12"))
        assertNull(glyphNameToUnicode("cid19"))
        assertNull(glyphNameToUnicode("G7"))
    }

    @Test
    fun decomposesLatinLigatures() {
        assertEquals(
            "ff fi fl ffi ffl st st",
            decomposeLigatures("\uFB00 \uFB01 \uFB02 \uFB03 \uFB04 \uFB05 \uFB06"),
        )
    }
}
