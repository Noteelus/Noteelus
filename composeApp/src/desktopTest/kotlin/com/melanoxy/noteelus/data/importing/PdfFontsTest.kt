package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.runBounded
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PdfFontsTest {
    private fun fontFromDict(
        fontDict: PdfObj.Dict,
        id: Int = 1,
        resolver: (PdfObj?) -> PdfObj? = { it },
        streamDecoder: (PdfObj.Stream) -> ByteArray? = { null },
    ): PdfFont = buildPdfFont(
        fontId = id,
        fontDict = fontDict,
        resolveObj = resolver,
        decodeStream = streamDecoder,
    )

    @Test
    fun cmapHandlesSingleAndMultiByteCarryArrayAndLimits() {
        val cmapText = """
            /CIDInit /ProcSet findresource begin
            12 dict begin
            begincmap
            2 begincodespacerange
            <00> <7F>
            <8100> <9FFF>
            endcodespacerange
            3 beginbfchar
            <41> <0041>
            <8141> <3042>
            <7E> <00660069>
            endbfchar
            2 beginbfrange
            <00FE> <0101> <00FE>
            <8200> <8202> [<D83DDE00> <0043> <0044>]
            endbfrange
            endcmap
        """.trimIndent()
        val cmap = parsePdfCMap(asciiBytes(cmapText))

        // Keyed by (codeLen, code): 1-byte 0x41 and 2-byte 0x8141 don't collide.
        assertEquals(1, cmap.nextCodeLength(byteArrayOf(0x41, 0x42), 0, 2))
        assertEquals(2, cmap.nextCodeLength(byteArrayOf(0x81.toByte(), 0x41), 0, 1))
        assertEquals("A", cmap.unicodeOf(1, 0x41))
        assertEquals("\u3042", cmap.unicodeOf(2, 0x8141))
        assertEquals("fi", cmap.unicodeOf(1, 0x7E))

        // Wait: 00FE..0101 wasn't in mixed 1/2 codespace above; test dedicated 2-byte carry CMap too.
        val carryCMap = parsePdfCMap(
            asciiBytes(
                """
                1 begincodespacerange
                <0000> <FFFF>
                endcodespacerange
                1 beginbfrange
                <00FE> <0101> <00FE>
                endbfrange
                1 beginbfchar
                <0200> <D83DDE00>
                endbfchar
                1 beginbfrange
                <0300> <0301> [<0066006C> <005A>]
                endbfrange
                """.trimIndent()
            )
        )
        assertEquals("\u00FE", carryCMap.unicodeOf(2, 0x00FE))
        assertEquals("\u00FF", carryCMap.unicodeOf(2, 0x00FF))
        assertEquals("\u0100", carryCMap.unicodeOf(2, 0x0100))
        assertEquals("\u0101", carryCMap.unicodeOf(2, 0x0101))
        assertEquals("\uD83D\uDE00", carryCMap.unicodeOf(2, 0x0200))
        assertEquals("fl", carryCMap.unicodeOf(2, 0x0300))
        assertEquals("Z", carryCMap.unicodeOf(2, 0x0301))

        // Hostile full 32-bit range must terminate cleanly and fast without OOM.
        runBounded(2_000L) {
            val huge = parsePdfCMap(
                asciiBytes(
                    """
                    1 begincodespacerange
                    <00000000> <FFFFFFFF>
                    endcodespacerange
                    1 beginbfrange
                    <00000000> <FFFFFFFF> <0000>
                    endbfrange
                    """.trimIndent()
                )
            )
            assertEquals("\u0000", huge.unicodeOf(4, 0))
        }
    }

    @Test
    fun toUnicodeAlwaysWinsOverType3GNAndWinAnsiEncoding() {
        // Type3 with /Encoding /Differences [0 /g0 /g1 /g2], /Widths, /FontMatrix 0.001, and /ToUnicode.
        val toUniStream = PdfObj.Stream(PdfObj.Dict(emptyMap()), 0, 0)
        val toUniBytes = asciiBytes(
            """
            1 begincodespacerange
            <00> <FF>
            endcodespacerange
            3 beginbfchar
            <00> <0055>
            <01> <006E>
            <02> <0020>
            endbfchar
            """.trimIndent()
        )
        val type3Dict = PdfObj.Dict(
            mapOf(
                "Subtype" to PdfObj.Name("Type3"),
                "FontMatrix" to PdfObj.Array(
                    listOf(0.001, 0.0, 0.0, 0.001, 0.0, 0.0).map { PdfObj.RealNum(it) }
                ),
                "FirstChar" to PdfObj.IntNum(0),
                "LastChar" to PdfObj.IntNum(2),
                "Widths" to PdfObj.Array(listOf(600L, 500L, 250L).map { PdfObj.IntNum(it) }),
                "Encoding" to PdfObj.Dict(
                    mapOf(
                        "Differences" to PdfObj.Array(
                            listOf(
                                PdfObj.IntNum(0),
                                PdfObj.Name("g0"),
                                PdfObj.Name("g1"),
                                PdfObj.Name("g2"),
                            )
                        )
                    )
                ),
                "ToUnicode" to PdfObj.Ref(99, 0),
            )
        )
        val font = fontFromDict(
            fontDict = type3Dict,
            resolver = { if (it == PdfObj.Ref(99, 0)) toUniStream else it },
            streamDecoder = { if (it === toUniStream) toUniBytes else null },
        )
        val decoded = font.decodeString(byteArrayOf(0, 1, 2))
        assertEquals("Un ", decoded.text)
        assertEquals(3, decoded.readableCodes)
        assertEquals(3, decoded.totalCodes)
        assertEquals(1.35, decoded.advanceEm, 1e-6)

        // Simple font with BOTH /WinAnsiEncoding and /ToUnicode mapping byte 0x41 -> 'Z': ToUnicode must win.
        val overrideStream = PdfObj.Stream(PdfObj.Dict(emptyMap()), 0, 0)
        val overrideBytes = asciiBytes(
            """
            1 begincodespacerange <00> <FF> endcodespacerange
            1 beginbfchar <41> <005A> endbfchar
            """.trimIndent()
        )
        val winAnsiPlusToUni = PdfObj.Dict(
            mapOf(
                "Subtype" to PdfObj.Name("Type1"),
                "BaseFont" to PdfObj.Name("Helvetica"),
                "Encoding" to PdfObj.Name("WinAnsiEncoding"),
                "ToUnicode" to PdfObj.Ref(100, 0),
            )
        )
        val overridden = fontFromDict(
            fontDict = winAnsiPlusToUni,
            resolver = { if (it == PdfObj.Ref(100, 0)) overrideStream else it },
            streamDecoder = { if (it === overrideStream) overrideBytes else null },
        )
        assertEquals("Z", overridden.decodeString(byteArrayOf(0x41)).text)
    }

    @Test
    fun decodesMacRomanDifferencesSymbolicAndPartialReadability() {
        // MacRoman without ToUnicode: 0xDB Euro, 0x8E é, 0xDE fi ligature -> decomposed to "fi".
        val macFont = fontFromDict(
            PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("TrueType"),
                    "BaseFont" to PdfObj.Name("Helvetica"),
                    "Encoding" to PdfObj.Name("MacRomanEncoding"),
                )
            )
        )
        val macDecoded = macFont.decodeString(
            byteArrayOf(0xDE.toByte(), 'n'.code.toByte(), ' '.code.toByte(), 0x8E.toByte(), 0xDB.toByte())
        )
        assertEquals("fin \u00E9\u20AC", macDecoded.text)

        // Encoding Dict with /BaseEncoding + /Differences.
        val diffFont = fontFromDict(
            PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("Type1"),
                    "BaseFont" to PdfObj.Name("Helvetica"),
                    "Encoding" to PdfObj.Dict(
                        mapOf(
                            "BaseEncoding" to PdfObj.Name("WinAnsiEncoding"),
                            "Differences" to PdfObj.Array(
                                listOf(PdfObj.IntNum(65), PdfObj.Name("Euro"), PdfObj.Name("A.sc"))
                            ),
                        )
                    ),
                )
            )
        )
        assertEquals("\u20ACA", diffFont.decodeString(byteArrayOf(65, 66)).text)

        // Symbolic font (Flags 4) with NO ToUnicode and NO Encoding: unmapped -> text is null.
        val symbolic = fontFromDict(
            PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("TrueType"),
                    "BaseFont" to PdfObj.Name("AAAAAB+SymbolSubset"),
                    "FontDescriptor" to PdfObj.Dict(mapOf("Flags" to PdfObj.IntNum(4))),
                )
            )
        )
        val symOut = symbolic.decodeString(byteArrayOf(0x41, 0x42))
        assertNull(symOut.text)
        assertEquals(0, symOut.readableCodes)
        assertEquals(2, symOut.totalCodes)

        // Partial readability threshold: 3/4 readable keeps text; 1/3 drops text.
        val partialStream = PdfObj.Stream(PdfObj.Dict(emptyMap()), 0, 0)
        val partialCmap = asciiBytes(
            """
            1 begincodespacerange <00> <FF> endcodespacerange
            3 beginbfchar
            <01> <0041>
            <02> <0042>
            <03> <0043>
            endbfchar
            """.trimIndent()
        )
        val partialFont = fontFromDict(
            fontDict = PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("Type3"),
                    "FontMatrix" to PdfObj.Array(listOf(0.001, 0.0, 0.0, 0.001, 0.0, 0.0).map { PdfObj.RealNum(it) }),
                    "FirstChar" to PdfObj.IntNum(1),
                    "LastChar" to PdfObj.IntNum(4),
                    "Widths" to PdfObj.Array(listOf(500L, 500L, 500L, 600L).map { PdfObj.IntNum(it) }),
                    "ToUnicode" to PdfObj.Ref(50, 0),
                )
            ),
            resolver = { if (it == PdfObj.Ref(50, 0)) partialStream else it },
            streamDecoder = { if (it === partialStream) partialCmap else null },
        )
        val kept = partialFont.decodeString(byteArrayOf(1, 2, 4, 3))
        assertEquals("ABC", kept.text)
        assertEquals(3, kept.readableCodes)
        assertEquals(4, kept.totalCodes)
        assertEquals(2.1, kept.advanceEm, 1e-6)

        val dropped = partialFont.decodeString(byteArrayOf(1, 4, 4))
        assertNull(dropped.text)
        assertEquals(1, dropped.readableCodes)
        assertEquals(3, dropped.totalCodes)
        assertEquals(1.7, dropped.advanceEm, 1e-6)
    }

    @Test
    fun type0WithAndWithoutToUnicodeAndStyleDetection() {
        val cidToUniStream = PdfObj.Stream(PdfObj.Dict(emptyMap()), 0, 0)
        val cidToUniBytes = asciiBytes(
            """
            1 begincodespacerange <0000> <FFFF> endcodespacerange
            2 beginbfchar
            <0001> <0041>
            <000A> <3042>
            endbfchar
            """.trimIndent()
        )
        val cidDescendant = PdfObj.Dict(
            mapOf(
                "Subtype" to PdfObj.Name("CIDFontType0"),
                "BaseFont" to PdfObj.Name("ABCDEF+NotoSans-BoldItalic"),
                "DW" to PdfObj.IntNum(1000),
                "W" to PdfObj.Array(
                    listOf(
                        PdfObj.IntNum(1),
                        PdfObj.Array(listOf(PdfObj.IntNum(500), PdfObj.IntNum(600))),
                        PdfObj.IntNum(10),
                        PdfObj.IntNum(12),
                        PdfObj.IntNum(400),
                    )
                ),
            )
        )
        val type0 = fontFromDict(
            fontDict = PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("Type0"),
                    "BaseFont" to PdfObj.Name("ABCDEF+NotoSans-BoldItalic"),
                    "Encoding" to PdfObj.Name("Identity-H"),
                    "DescendantFonts" to PdfObj.Array(listOf(cidDescendant)),
                    "ToUnicode" to PdfObj.Ref(70, 0),
                )
            ),
            resolver = { if (it == PdfObj.Ref(70, 0)) cidToUniStream else it },
            streamDecoder = { if (it === cidToUniStream) cidToUniBytes else null },
        )
        assertTrue(type0.bold)
        assertTrue(type0.italic)
        assertFalse(type0.monospace)
        val t0Res = type0.decodeString(byteArrayOf(0, 1, 0, 10))
        assertEquals("A\u3042", t0Res.text)
        assertEquals(0.9, t0Res.advanceEm, 1e-6)

        // Type0 without ToUnicode -> unreadable.
        val type0NoUni = fontFromDict(
            PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("Type0"),
                    "BaseFont" to PdfObj.Name("Ryumin-Light"),
                    "Encoding" to PdfObj.Name("Identity-H"),
                    "DescendantFonts" to PdfObj.Array(listOf(cidDescendant)),
                )
            )
        )
        val t0NoUniRes = type0NoUni.decodeString(byteArrayOf(0, 1, 0, 10))
        assertNull(t0NoUniRes.text)
        assertEquals(0, t0NoUniRes.readableCodes)
        assertEquals(2, t0NoUniRes.totalCodes)

        // Style checks: ForceBold flag, F0x0 (unknown bold -> false), Monaco name -> monospace true.
        val forceBold = fontFromDict(
            PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("Type1"),
                    "BaseFont" to PdfObj.Name("CustomFont"),
                    "FontDescriptor" to PdfObj.Dict(mapOf("Flags" to PdfObj.IntNum(0x40000))),
                )
            )
        )
        assertTrue(forceBold.bold)

        val unknownType3 = fontFromDict(
            PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("Type3"),
                    "BaseFont" to PdfObj.Name("F0x0"),
                )
            )
        )
        assertFalse(unknownType3.bold)
        assertFalse(unknownType3.italic)

        val monaco = fontFromDict(
            PdfObj.Dict(
                mapOf(
                    "Subtype" to PdfObj.Name("TrueType"),
                    "BaseFont" to PdfObj.Name("AAAAAB+Monaco"),
                    "FontDescriptor" to PdfObj.Dict(mapOf("Flags" to PdfObj.IntNum(32))),
                )
            )
        )
        assertTrue(monaco.monospace)
        assertNotNull(monaco.id)
    }
}
