package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

class AttachmentsTest {

    // Parses a string with ‸ for a collapsed cursor or « » for a selection.
    private fun s(marked: String): TextAndSelection {
        val caret = marked.indexOf('‸')
        if (caret >= 0) {
            val clean = marked.removeRange(caret, caret + 1)
            return TextAndSelection(clean, TextRange(caret, caret))
        }
        val open = marked.indexOf('«')
        val close = marked.indexOf('»')
        if (open >= 0 && close >= 0) {
            return if (open < close) {
                val clean = marked.substring(0, open) +
                    marked.substring(open + 1, close) +
                    marked.substring(close + 1)
                TextAndSelection(clean, TextRange(open, close - 1))
            } else {
                val clean = marked.substring(0, close) +
                    marked.substring(close + 1, open) +
                    marked.substring(open + 1)
                TextAndSelection(clean, TextRange(open - 1, close))
            }
        }
        return TextAndSelection(marked, TextRange(0, 0))
    }

    // Renders a TextAndSelection back with ‸ or « » markers.
    private fun TextAndSelection.toMarked(): String {
        val min = selection.min.coerceIn(0, text.length)
        val max = selection.max.coerceIn(0, text.length)
        if (selection.collapsed) {
            return text.substring(0, min) + "‸" + text.substring(min)
        }
        return if (selection.start <= selection.end) {
            text.substring(0, min) + "«" + text.substring(min, max) + "»" + text.substring(max)
        } else {
            text.substring(0, min) + "»" + text.substring(min, max) + "«" + text.substring(max)
        }
    }

    @Test
    fun cursorInMiddleOfLine_splitsLineAroundAttachment() {
        val initial = s("abc‸def")
        val result = initial.insertAttachments(listOf(StoredAttachment("x.png", "photo.png")))
        assertEquals("abc\n![photo](x.png)‸\ndef", result.toMarked())
    }

    @Test
    fun cursorAtStartAndEndOfNonEmptyLine() {
        val atStart = s("‸hello")
        assertEquals(
            "![photo](x.png)‸\nhello",
            atStart.insertAttachments(listOf(StoredAttachment("x.png", "photo.png"))).toMarked()
        )

        val atEnd = s("hello‸")
        assertEquals(
            "hello\n![photo](x.png)‸",
            atEnd.insertAttachments(listOf(StoredAttachment("x.png", "photo.png"))).toMarked()
        )
    }

    // On an empty line the files are a block of their own, with the gap a dropped file gets: they
    // never join the paragraph under or above them
    @Test
    fun cursorOnEmptyLineAndInEmptyNote() {
        val betweenLines = s("first\n‸\nlast")
        assertEquals(
            "first\n\n![photo](x.png)‸\n\nlast",
            betweenLines.insertAttachments(listOf(StoredAttachment("x.png", "photo.png"))).toMarked()
        )

        val aboveAParagraph = s("first\n\n‸\nlast")
        assertEquals(
            "first\n\n![photo](x.png)‸\n\nlast",
            aboveAParagraph.insertAttachments(listOf(StoredAttachment("x.png", "photo.png"))).toMarked()
        )

        val underTheLast = s("first\n‸")
        assertEquals(
            "first\n\n![photo](x.png)‸",
            underTheLast.insertAttachments(listOf(StoredAttachment("x.png", "photo.png"))).toMarked()
        )

        val emptyNote = s("‸")
        assertEquals(
            "![photo](x.png)‸",
            emptyNote.insertAttachments(listOf(StoredAttachment("x.png", "photo.png"))).toMarked()
        )
    }

    @Test
    fun specialCharactersInOriginalName_escapesBracketsAndBackslashOnlyInLabel() {
        val weird = s("‸").insertAttachments(listOf(StoredAttachment("x.png", "we]ird (1).png")))
        assertEquals("![we\\]ird (1)](x.png)‸", weird.toMarked())

        val bracket = s("‸").insertAttachments(listOf(StoredAttachment("y[1].png", "a[b.png")))
        assertEquals("![a\\[b](y[1].png)‸", bracket.toMarked())

        val multiDotAndBackslash = s("‸").insertAttachments(
            listOf(
                StoredAttachment("z.png", "photo.final\\v2.png"),
                StoredAttachment("noext", "README"),
            )
        )
        assertEquals("![photo.final\\\\v2](z.png)\n![README](noext)‸", multiDotAndBackslash.toMarked())
    }

    @Test
    fun twoPictures_writtenOnOneLine() {
        val files = listOf(
            StoredAttachment("x.png", "a.png"),
            StoredAttachment("y.jpg", "b.jpg"),
        )
        val result = s("‸").insertAttachments(files)
        assertEquals("![a](x.png) ![b](y.jpg)‸", result.toMarked())
    }

    @Test
    fun nonPictureOnOwnLine_andPicturePdfPictureGivesThreeLines() {
        val pdfOnly = s("‸").insertAttachments(listOf(StoredAttachment("z.pdf", "doc.pdf")))
        assertEquals("![doc](z.pdf)‸", pdfOnly.toMarked())

        val mixed = listOf(
            StoredAttachment("x.png", "a.png"),
            StoredAttachment("z.pdf", "doc.pdf"),
            StoredAttachment("y.jpg", "b.jpg"),
        )
        val mixedResult = s("‸").insertAttachments(mixed)
        assertEquals("![a](x.png)\n![doc](z.pdf)\n![b](y.jpg)‸", mixedResult.toMarked())

        val picturesThenPdf = listOf(
            StoredAttachment("x.png", "a.png"),
            StoredAttachment("y.jpg", "b.jpg"),
            StoredAttachment("z.pdf", "doc.pdf"),
        )
        val picturesThenPdfResult = s("‸").insertAttachments(picturesThenPdf)
        assertEquals("![a](x.png) ![b](y.jpg)\n![doc](z.pdf)‸", picturesThenPdfResult.toMarked())
    }

    @Test
    fun crlfNote_usesCrlfForInsertedLineEnds() {
        val initial = s("line 1\r\nabc‸def")
        val files = listOf(
            StoredAttachment("x.png", "a.png"),
            StoredAttachment("z.pdf", "doc.pdf"),
        )
        val result = initial.insertAttachments(files)
        assertEquals("line 1\r\nabc\r\n![a](x.png)\r\n![doc](z.pdf)‸\r\ndef", result.toMarked())
    }

    @Test
    fun selectionIsNotDeleted_insertsAtSelectionMax() {
        val initial = s("a«bc»d")
        val result = initial.insertAttachments(listOf(StoredAttachment("x.png", "photo.png")))
        assertEquals("abc\n![photo](x.png)‸\nd", result.toMarked())
    }

    @Test
    fun emptyList_returnsSameTextAndSelection() {
        val initial = s("hello «world»")
        val result = initial.insertAttachments(emptyList())
        assertEquals(initial, result)
    }
}
