package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.asciiBytes
import com.melanoxy.noteelus.testing.core.runBounded
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PdfSyntaxTest {
    private fun parseOne(text: String, allowRefs: Boolean = true, work: PdfWork = PdfWork(1_000_000L)): PdfObj? =
        PdfTokenizer(asciiBytes(text), work = work).parseObject(allowRefs = allowRefs)

    @Test
    fun parsesPrimitivesAndEdgeNumbers() {
        assertEquals(PdfObj.Null, parseOne("null"))
        assertEquals(PdfObj.Bool(true), parseOne("true"))
        assertEquals(PdfObj.Bool(false), parseOne("false"))
        assertEquals(PdfObj.IntNum(0L), parseOne("0"))
        assertEquals(PdfObj.IntNum(42L), parseOne("+42"))
        assertEquals(PdfObj.IntNum(-17L), parseOne("-17"))
        assertEquals(PdfObj.IntNum(-5L), parseOne("--5"))
        assertEquals(PdfObj.IntNum(0L), parseOne("-"))
        val overflow = assertIs<PdfObj.RealNum>(parseOne("99999999999999999999999"))
        assertTrue(overflow.value > 1e20)

        assertEquals(3.14, assertIs<PdfObj.RealNum>(parseOne("3.14")).value, 1e-9)
        assertEquals(-0.5, assertIs<PdfObj.RealNum>(parseOne("-.5")).value, 1e-9)
        assertEquals(0.25, assertIs<PdfObj.RealNum>(parseOne("+.25")).value, 1e-9)
        assertEquals(12.0, assertIs<PdfObj.RealNum>(parseOne("12.")).value, 1e-9)
    }

    @Test
    fun parsesLiteralStringsEscapesOctalAndNewlines() {
        val nested = assertIs<PdfObj.Str>(parseOne("(a(b(c)d)e)"))
        assertEquals("a(b(c)d)e", nested.bytes.decodeToString())

        val escapes = assertIs<PdfObj.Str>(parseOne("""(line1\nline2\r\t\b\f\(\)\\)"""))
        assertEquals("line1\nline2\r\t\b\u000C()\\", escapes.bytes.decodeToString())

        val octal = assertIs<PdfObj.Str>(parseOne("""(\053\53\7\377\400)"""))
        assertEquals(
            byteArrayOf(0x2B, 0x2B, 0x07, 0xFF.toByte(), 0x00).toList(),
            octal.bytes.toList(),
        )

        val continued = assertIs<PdfObj.Str>(parseOne("(hel\\\nlo \\\r\nwor\\\rld\r\nx\ry)"))
        assertEquals("hello world\nx\ny", continued.bytes.decodeToString())

        val unknownEscape = assertIs<PdfObj.Str>(parseOne("""(\a\q\z)"""))
        assertEquals("aqz", unknownEscape.bytes.decodeToString())
    }

    @Test
    fun parsesHexStringsAndNames() {
        val hex = assertIs<PdfObj.Str>(parseOne("< 48 65\n6C\t6C 6F >"))
        assertEquals("Hello", hex.bytes.decodeToString())

        val oddHex = assertIs<PdfObj.Str>(parseOne("<486>"))
        assertEquals(byteArrayOf(0x48, 0x60).toList(), oddHex.bytes.toList())

        assertEquals(0, assertIs<PdfObj.Str>(parseOne("<>")).bytes.size)

        assertEquals(PdfObj.Name(""), parseOne("/"))
        assertEquals(PdfObj.Name("Type"), parseOne("/Type"))
        assertEquals(PdfObj.Name("A B#C"), parseOne("/A#20B#23C"))
        assertEquals(PdfObj.Name("Bad#2"), parseOne("/Bad#2"))
        assertEquals(PdfObj.Name("Bad#ZZ"), parseOne("/Bad#ZZ"))
    }

    @Test
    fun skipsCommentsAndDistinguishesIndirectReferences() {
        assertEquals(PdfObj.Ref(12, 3), parseOne("12 % comment\n 3 R", allowRefs = true))

        val noRefTok = PdfTokenizer(asciiBytes("12 3 R"))
        assertEquals(PdfObj.IntNum(12L), noRefTok.parseObject(allowRefs = false))
        assertEquals(PdfObj.IntNum(3L), noRefTok.parseObject(allowRefs = false))
        assertEquals(PdfToken.Keyword("R"), noRefTok.nextToken())

        val defTok = PdfTokenizer(asciiBytes("7 0 obj\n42\nendobj"))
        assertEquals(PdfObj.IntNum(7L), defTok.parseObject(allowRefs = true))
        assertEquals(PdfObj.IntNum(0L), defTok.parseObject(allowRefs = true))
        assertEquals(PdfToken.Keyword("obj"), defTok.nextToken())
        assertEquals(PdfObj.IntNum(42L), defTok.parseObject(allowRefs = true))
    }

    @Test
    fun parsesArraysAndDictionariesAndHandlesDepthLimitSafely() {
        val arr = assertIs<PdfObj.Array>(parseOne("[1 (two) /Three << /K 4 >>]"))
        assertEquals(4, arr.items.size)
        val innerDict = assertIs<PdfObj.Dict>(arr.items[3])
        assertEquals(PdfObj.IntNum(4L), innerDict.entries["K"])

        val oddDict = assertIs<PdfObj.Dict>(parseOne("<< /A 1 /Lonely >>"))
        assertEquals(PdfObj.IntNum(1L), oddDict.entries["A"])
        assertNull(oddDict.entries["Lonely"])

        // 64 levels of nesting keeps the leaf value.
        val nested64 = "[".repeat(64) + "1" + "]".repeat(64)
        var cur: PdfObj? = parseOne(nested64)
        repeat(64) {
            cur = assertIs<PdfObj.Array>(cur).items.single()
        }
        assertEquals(PdfObj.IntNum(1L), cur)

        // 65 levels turns the 65th container into Null.
        val nested65 = "[".repeat(65) + "1" + "]".repeat(65)
        cur = parseOne(nested65)
        repeat(64) {
            cur = assertIs<PdfObj.Array>(cur).items.single()
        }
        assertEquals(PdfObj.Null, cur)

        // 100,000 levels must not stack-overflow and must finish fast.
        runBounded(5_000L) {
            val huge = "[".repeat(100_000) + "99" + "]".repeat(100_000) + " 123"
            val objects = parsePdfObjects(asciiBytes(huge), PdfWork(10_000_000L))
            assertEquals(2, objects.size)
            assertEquals(PdfObj.IntNum(123L), objects[1])
        }
    }

    @Test
    fun parsesStreamsAndRecoversFromWrongLength() {
        // Space before LF is tolerated; space after LF belongs to stream payload.
        val rawSpacePayload = "   ABC"
        val streamBytes = asciiBytes("<< /Length ${rawSpacePayload.length} >> stream  \n$rawSpacePayload\nendstream")
        val st = assertIs<PdfObj.Stream>(parsePdfObject(streamBytes))
        val slice = streamBytes.copyOfRange(st.dataOffset, st.dataOffset + st.dataLength)
        assertEquals(rawSpacePayload, slice.decodeToString())

        // Bare CR after stream.
        val crStream = asciiBytes("<< /Length 3 >> stream\rXYZ\nendstream")
        val stCr = assertIs<PdfObj.Stream>(parsePdfObject(crStream))
        assertEquals("XYZ", crStream.copyOfRange(stCr.dataOffset, stCr.dataOffset + stCr.dataLength).decodeToString())

        // Lying /Length (too short and too long) triggers recovery scan for endstream.
        val shortLen = asciiBytes("<< /Length 2 >> stream\nHELLO\nendstream")
        val stFixed1 = assertIs<PdfObj.Stream>(parsePdfObject(shortLen))
        assertEquals("HELLO", shortLen.copyOfRange(stFixed1.dataOffset, stFixed1.dataOffset + stFixed1.dataLength).decodeToString())

        val longLen = asciiBytes("<< /Length 99999 >> stream\nHELLO\r\nendstream")
        val stFixed2 = assertIs<PdfObj.Stream>(parsePdfObject(longLen))
        assertEquals("HELLO", longLen.copyOfRange(stFixed2.dataOffset, stFixed2.dataOffset + stFixed2.dataLength).decodeToString())
    }

    @Test
    fun respectsWorkLimitAndNeverThrowsOnHostileSyntax() {
        val work = PdfWork(20L)
        val many = parsePdfObjects(asciiBytes((1..200).joinToString(" ")), work)
        assertTrue(many.size < 200)
        assertTrue(work.exhausted)

        val broken = listOf("(((", "<FFGG", "/A#", "<< /K", ">>", "]", "<< /Length 5 >> stream\nabc")
        for (input in broken) {
            // Must not throw.
            val objs = parsePdfObjects(asciiBytes(input))
            assertNotNull(objs)
        }
    }
}
