package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.ascii85Encode
import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.deflateZlib
import com.melanoxy.noteelus.testing.core.lzwEncode
import com.melanoxy.noteelus.testing.core.pngPredictEncode
import com.melanoxy.noteelus.testing.core.runLengthEncode
import com.melanoxy.noteelus.testing.core.tiffPredictEncode
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class PdfFiltersTest {
    private fun dictOf(vararg pairs: Pair<String, PdfObj>): PdfObj.Dict = PdfObj.Dict(pairs.toMap())

    @Test
    fun flateDecodeRoundTripAndCorruptAdler32Ignored() {
        val payload = asciiBytes("Bonjour Noteelus! " + "PDF filter test ".repeat(20))
        val compressed = deflateZlib(payload)
        val out = decodePdfStream(compressed, dict = dictOf("Filter" to PdfObj.Name("Fl")), maxOutput = 10_000L)
        assertContentEquals(payload, out)

        // Corrupt trailing Adler-32 checksum bytes must still decode cleanly.
        val badAdler = compressed.copyOf()
        for (i in badAdler.size - 4 until badAdler.size) badAdler[i] = (badAdler[i].toInt() xor 0x55).toByte()
        val outBadAdler = decodePdfStream(badAdler, dict = dictOf("Filter" to PdfObj.Name("FlateDecode")), maxOutput = 10_000L)
        assertContentEquals(payload, outBadAdler)
    }

    @Test
    fun flateRejectsPresetDictCorruptStreamAndBomb() {
        val payload = asciiBytes("A".repeat(4096))
        val compressed = deflateZlib(payload)

        // Set FDICT bit (0x20) in FLG and recalculate FCHECK modulo 31 so header stays mod 31.
        val withFdict = compressed.copyOf()
        val cmf = withFdict[0].toInt() and 0xFF
        val flgBase = ((withFdict[1].toInt() and 0xFF) or 0x20) and 0xE0
        val rem = ((cmf shl 8) or flgBase) % 31
        val fcheck = (31 - rem) % 31
        withFdict[1] = (flgBase or fcheck).toByte()
        assertNull(decodePdfStream(withFdict, dict = dictOf("Filter" to PdfObj.Name("FlateDecode")), maxOutput = 100_000L))

        // Truncated stream returns null.
        val truncated = compressed.copyOf(compressed.size / 2)
        assertNull(decodePdfStream(truncated, dict = dictOf("Filter" to PdfObj.Name("FlateDecode")), maxOutput = 100_000L))

        // Expansion cap: exact size allowed, one byte less returns null.
        val exact = decodePdfStream(compressed, dict = dictOf("Filter" to PdfObj.Name("FlateDecode")), maxOutput = 4096L)
        assertContentEquals(payload, exact)
        assertNull(decodePdfStream(compressed, dict = dictOf("Filter" to PdfObj.Name("FlateDecode")), maxOutput = 4095L))
    }

    @Test
    fun predictorsTiffAndPng() {
        // TIFF Predictor 2 with 8-bit RGB, 4 columns, 2 rows.
        val rgb8 = ByteArray(2 * 4 * 3) { i -> ((i * 37) and 0xFF).toByte() }
        val encodedTiff8 = deflateZlib(tiffPredictEncode(rgb8, columns = 4, colors = 3, bpc = 8))
        val decodedTiff8 = decodePdfStream(
            encodedTiff8,
            dict = dictOf(
                "Filter" to PdfObj.Name("FlateDecode"),
                "DecodeParms" to dictOf(
                    "Predictor" to PdfObj.IntNum(2),
                    "Columns" to PdfObj.IntNum(4),
                    "Colors" to PdfObj.IntNum(3),
                    "BitsPerComponent" to PdfObj.IntNum(8),
                ),
            ),
            maxOutput = 10_000L,
        )
        assertContentEquals(rgb8, decodedTiff8)

        // TIFF Predictor 2 with 16-bit RGB, 3 columns, 2 rows.
        val rgb16 = ByteArray(2 * 3 * 3 * 2) { i -> ((i * 53 + 11) and 0xFF).toByte() }
        val encodedTiff16 = deflateZlib(tiffPredictEncode(rgb16, columns = 3, colors = 3, bpc = 16))
        val decodedTiff16 = decodePdfStream(
            encodedTiff16,
            dict = dictOf(
                "Filter" to PdfObj.Name("FlateDecode"),
                "DecodeParms" to dictOf(
                    "Predictor" to PdfObj.IntNum(2),
                    "Columns" to PdfObj.IntNum(3),
                    "Colors" to PdfObj.IntNum(3),
                    "BitsPerComponent" to PdfObj.IntNum(16),
                ),
            ),
            maxOutput = 10_000L,
        )
        assertContentEquals(rgb16, decodedTiff16)

        // PNG predictors 0 (None), 1 (Sub), 2 (Up), 3 (Average), 4 (Paeth) combined row-by-row.
        val rawPng = ByteArray(5 * 4 * 3) { i -> ((i * 29 + 7) and 0xFF).toByte() }
        val rowBytes = 4 * 3
        val pngRows = ByteArrayOutputStream()
        for (filterType in 0..4) {
            val prevSlice = if (filterType == 0) ByteArray(rowBytes) else rawPng.copyOfRange((filterType - 1) * rowBytes, filterType * rowBytes)
            val twoRows = prevSlice + rawPng.copyOfRange(filterType * rowBytes, (filterType + 1) * rowBytes)
            val predictedTwo = pngPredictEncode(twoRows, columns = 4, colors = 3, bpc = 8, filterType = filterType)
            // Keep second encoded row (which used prevSlice as previous row).
            pngRows.write(predictedTwo, 1 + rowBytes, 1 + rowBytes)
        }
        val decodedPng = decodePdfStream(
            deflateZlib(pngRows.toByteArray()),
            dict = dictOf(
                "Filter" to PdfObj.Name("FlateDecode"),
                "DecodeParms" to dictOf(
                    "Predictor" to PdfObj.IntNum(15),
                    "Columns" to PdfObj.IntNum(4),
                    "Colors" to PdfObj.IntNum(3),
                    "BitsPerComponent" to PdfObj.IntNum(8),
                ),
            ),
            maxOutput = 10_000L,
        )
        assertContentEquals(rawPng, decodedPng)
    }

    @Test
    fun asciiHexAscii85LzwRunLengthAndChains() {
        val sample = byteArrayOf(0, 0, 0, 0, 1, 2, 2, 2, 2, 65, 66, 67, 68, 69)

        // ASCIIHex with whitespace & odd tail digit 'A>' -> 0xA0.
        val ahxOdd = asciiBytes("41 42\nA>")
        assertContentEquals(
            byteArrayOf(0x41, 0x42, 0xA0.toByte()),
            decodePdfStream(ahxOdd, dict = dictOf("Filter" to PdfObj.Name("AHx")), maxOutput = 100L),
        )
        assertNull(decodePdfStream(asciiBytes("41ZZ>"), dict = dictOf("Filter" to PdfObj.Name("AHx")), maxOutput = 100L))

        // ASCII85 with 'z', partial group, bad 'z' placement, missing '~>'.
        for (len in 0..sample.size) {
            val sub = sample.copyOf(len)
            val enc = ascii85Encode(sub, withEod = true)
            assertContentEquals(
                sub,
                decodePdfStream(enc, dict = dictOf("Filter" to PdfObj.Name("A85")), maxOutput = 100L),
            )
        }
        assertNull(decodePdfStream(asciiBytes("az~>"), dict = dictOf("Filter" to PdfObj.Name("A85")), maxOutput = 100L))
        assertNull(decodePdfStream(asciiBytes("87cUR"), dict = dictOf("Filter" to PdfObj.Name("A85")), maxOutput = 100L))

        // LZW with EarlyChange=1 (default) and EarlyChange=0.
        val longText = asciiBytes(("LZW compression test 12345 ").repeat(30))
        assertContentEquals(
            longText,
            decodePdfStream(lzwEncode(longText, earlyChange = 1), dict = dictOf("Filter" to PdfObj.Name("LZWDecode")), maxOutput = 10_000L),
        )
        assertContentEquals(
            longText,
            decodePdfStream(
                lzwEncode(longText, earlyChange = 0),
                dict = dictOf(
                    "Filter" to PdfObj.Name("LZW"),
                    "DecodeParms" to dictOf("EarlyChange" to PdfObj.IntNum(0)),
                ),
                maxOutput = 10_000L,
            ),
        )

        // RunLengthDecode and truncated RunLength.
        val rle = runLengthEncode(sample, withEod = true)
        assertContentEquals(sample, decodePdfStream(rle, dict = dictOf("Filter" to PdfObj.Name("RL")), maxOutput = 100L))
        assertNull(decodePdfStream(byteArrayOf(5, 1, 2), dict = dictOf("Filter" to PdfObj.Name("RL")), maxOutput = 100L))

        // Filter chain: ASCII85Decode then FlateDecode with PNG Up predictor.
        val table = ByteArray(15) { i -> (i * 10).toByte() }
        val chained = ascii85Encode(deflateZlib(pngPredictEncode(table, columns = 5, colors = 1, filterType = 2)))
        val outChain = decodePdfStream(
            chained,
            dict = dictOf(
                "Filter" to PdfObj.Array(listOf(PdfObj.Name("ASCII85Decode"), PdfObj.Name("FlateDecode"))),
                "DecodeParms" to PdfObj.Array(
                    listOf(
                        PdfObj.Null,
                        dictOf("Predictor" to PdfObj.IntNum(12), "Columns" to PdfObj.IntNum(5)),
                    )
                ),
            ),
            maxOutput = 1000L,
        )
        assertContentEquals(table, outChain)

        // Unsupported image filter returns null.
        assertNull(decodePdfStream(byteArrayOf(1, 2, 3), dict = dictOf("Filter" to PdfObj.Name("DCTDecode")), maxOutput = 100L))
    }
}
