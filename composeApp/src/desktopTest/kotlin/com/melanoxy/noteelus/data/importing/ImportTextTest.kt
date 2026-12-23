package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImportTextTest {

    @Test
    fun decodesUtf8WithAndWithoutBomAndNormalizesLineEnds() {
        val plain = "Bonjour\r\nà tous\révénement"
        assertEquals("Bonjour\nà tous\névénement", decodeImportedText(plain.encodeToByteArray()))

        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + plain.encodeToByteArray()
        assertEquals("Bonjour\nà tous\névénement", decodeImportedText(withBom))
    }

    @Test
    fun decodesUtf16LeAndUtf16BeWithBom() {
        val text = "Café € 😀"
        val utf16Be = mutableListOf(0xFE.toByte(), 0xFF.toByte())
        val utf16Le = mutableListOf(0xFF.toByte(), 0xFE.toByte())
        for (ch in text) {
            val code = ch.code
            utf16Be += (code ushr 8).toByte()
            utf16Be += (code and 0xFF).toByte()
            utf16Le += (code and 0xFF).toByte()
            utf16Le += (code ushr 8).toByte()
        }
        assertEquals(text, decodeImportedText(utf16Be.toByteArray()))
        assertEquals(text, decodeImportedText(utf16Le.toByteArray()))
    }

    @Test
    fun decodesWindows1252FallbackAndRejectsUndefinedOrBinaryBytes() {
        // Windows-1252: 0x80='€', 0x9C='œ', 0x92='’', 0xE9='é', 0xAB='«', 0xBB='»'
        val cp1252 = byteArrayOf(
            0x80.toByte(), ' '.code.toByte(), 0x9C.toByte(), 0x75, 0x66, ' '.code.toByte(),
            0xAB.toByte(), 0xE9.toByte(), 0x92.toByte(), 0xBB.toByte()
        )
        assertEquals("€ œuf «é’»", decodeImportedText(cp1252))

        // Five undefined Windows-1252 codepoints must be rejected as binary/unreadable.
        for (bad in listOf(0x81, 0x8D, 0x8F, 0x90, 0x9D)) {
            val bytes = byteArrayOf('a'.code.toByte(), bad.toByte(), 'b'.code.toByte())
            assertNull(decodeImportedText(bytes), "Expected null for undefined cp1252 byte 0x${bad.toString(16)}")
            val outcome = readImportedFile(bytes, "bad.txt")
            assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(outcome).why)
        }

        // NUL byte or control bytes without UTF-16 BOM are binary.
        assertNull(decodeImportedText(byteArrayOf('a'.code.toByte(), 0x00, 'b'.code.toByte())))
        assertNull(decodeImportedText(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertNull(decodeImportedText(byteArrayOf('a'.code.toByte(), 0x07, 'b'.code.toByte())))
    }

    @Test
    fun plainTextKeepsParagraphsLinesAndAllHostileCharactersPlain() {
        val raw = "# Titre\n**gras** et *italique*\n\n::var[x]\n1. un\n- deux\n| a | b |\n\$prix -> 10"
        val outcome = readImportedFile(raw.encodeToByteArray(), "notes.txt")
        val doc = assertIs<ImportedNote>(outcome).document
        assertNull(doc.title)
        assertTrue(doc.pictures.isEmpty())
        assertTrue(doc.losses.isEmpty())

        val written = doc.text { "p$it.png" }
        val blocks = parseNoteeBlocks(written).filterNot { it is NoteeBlock.Blank }
        assertEquals(2, blocks.size)
        val p0 = assertIs<NoteeBlock.Paragraph>(blocks[0])
        val p1 = assertIs<NoteeBlock.Paragraph>(blocks[1])
        val t0 = written.substring(p0.start, p0.end)
        val t1 = written.substring(p1.start, p1.end)
        assertEquals("# Titre\n**gras** et *italique*", parseNoteeInline(t0).text)
        assertEquals("::var[x]\n1. un\n- deux\n| a | b |\n\$prix -> 10", parseNoteeInline(t1).text)
        assertTrue(parseNoteeInline(t0).spans.isEmpty())
        assertTrue(parseNoteeInline(t1).spans.isEmpty())
    }

    @Test
    fun emptyAndWhitespaceTextAndMarkdownFilesReturnVerbatim() {
        assertEquals("", assertIs<ImportVerbatim>(readImportedFile(ByteArray(0), "empty.txt")).text)
        assertEquals("", assertIs<ImportVerbatim>(readImportedFile(ByteArray(0), "empty.md")).text)
        assertEquals("   \n\t  ", assertIs<ImportVerbatim>(readImportedFile("   \r\n\t  ".encodeToByteArray(), "blank.txt")).text)
        val bomOnly = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertEquals("", assertIs<ImportVerbatim>(readImportedFile(bomOnly, "bom.txt")).text)
    }

    @Test
    fun noteeHeaderOrMarkdownReturnsVerbatimEvenWithWrongExtensionForNoteeHeader() {
        val noteeNote = "\uFEFF::notee{v=1}\r\n# Mon Titre\r\n\r\n**Texte**".encodeToByteArray()
        // Sniffed as own note regardless of .txt extension!
        val fromTxtExt = assertIs<ImportVerbatim>(readImportedFile(noteeNote, "note.txt"))
        assertEquals("::notee{v=1}\n# Mon Titre\n\n**Texte**", fromTxtExt.text)

        val mdNote = "# Liste\n\n- [ ] pain\n- **lait**\n".encodeToByteArray()
        val fromMd = assertIs<ImportVerbatim>(readImportedFile(mdNote, "liste.md"))
        assertEquals("# Liste\n\n- [ ] pain\n- **lait**\n", fromMd.text)
    }
}
