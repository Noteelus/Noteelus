package com.melanoxy.noteelus.feature.pane

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.format.StoredAttachment
import com.melanoxy.noteelus.core.notee.format.insertAttachments
import com.melanoxy.noteelus.core.notee.noteeBlockInsertAfterLineEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertEdit
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import kotlin.test.Test
import kotlin.test.assertEquals

// What the pane's + writes for each kind: the toolbar's own block, under the chosen block, with a
// blank line on each side, and the part the toolbar selects
class PaneBlockWritesTest {

    private val words = mapOf(
        PaneInsertKind.Heading1 to listOf("Titre"),
        PaneInsertKind.Heading2 to listOf("Titre"),
        PaneInsertKind.Heading3 to listOf("Titre"),
        PaneInsertKind.Table to listOf("Colonne 1", "Colonne 2"),
        PaneInsertKind.Graph to listOf("Titre"),
        PaneInsertKind.Field to listOf("Libellé", "champ"),
        PaneInsertKind.Section to listOf("Titre"),
    )

    // The note once written, with [ ] around what the editor selects
    private fun inserted(note: String, afterPart: Int, kind: PaneInsertKind): String {
        val after = parseNoteeBlocks(note).filter { it !is NoteeBlock.Blank }[afterPart].let { it.start until it.end }
        val (block, selection) = paneBlockOf(note, after, kind.toolbarWrite(words[kind].orEmpty())!!)!!
        val (edit, start) = noteeBlockInsertEdit(note, after, block)!!
        val written = note.withNoteeEdits(listOf(edit))
        val from = start + selection.min
        val to = start + selection.max
        return written.substring(0, from) + "[" + written.substring(from, to) + "]" + written.substring(to)
    }

    @Test
    fun eachKindWritesWhatTheToolbarWrites() {
        val note = "Un\n\nDeux\n"
        assertEquals("Un\n\n[]\n\nDeux\n", inserted(note, 0, PaneInsertKind.Text))
        assertEquals("Un\n\n# [Titre]\n\nDeux\n", inserted(note, 0, PaneInsertKind.Heading1))
        assertEquals("Un\n\n## [Titre]\n\nDeux\n", inserted(note, 0, PaneInsertKind.Heading2))
        assertEquals("Un\n\n### [Titre]\n\nDeux\n", inserted(note, 0, PaneInsertKind.Heading3))
        assertEquals("Un\n\n- []\n\nDeux\n", inserted(note, 0, PaneInsertKind.BulletList))
        assertEquals("Un\n\n1. []\n\nDeux\n", inserted(note, 0, PaneInsertKind.NumberedList))
        assertEquals("Un\n\n- [ ] []\n\nDeux\n", inserted(note, 0, PaneInsertKind.Checklist))
        assertEquals("Un\n\n>[]\n\nDeux\n", inserted(note, 0, PaneInsertKind.Quote))
        assertEquals("Un\n\n```[]\n```\n\nDeux\n", inserted(note, 0, PaneInsertKind.Code))
        assertEquals("Un\n\n| [Colonne 1] | Colonne 2 |\n|---|---|\n|  |  |\n\nDeux\n", inserted(note, 0, PaneInsertKind.Table))
        assertEquals("Un\n\n```graph-line [Titre]\nx: [1, 2, 3]\ny: [8, 12, 16]\n```\n\nDeux\n", inserted(note, 0, PaneInsertKind.Graph))
        assertEquals("Un\n\n::var[Libellé]{champ=[]}\n\nDeux\n", inserted(note, 0, PaneInsertKind.Field))
        assertEquals("Un\n\n:::details[Titre]\n[]\n:::\n\nDeux\n", inserted(note, 0, PaneInsertKind.Section))
        assertEquals("Un\n\nDeux\n\n---[]\n", inserted(note, 1, PaneInsertKind.Divider))
    }

    @Test
    fun aFieldTakesANameNoOtherFieldHas() {
        val note = "::var[Age]{champ=4}\n"
        assertEquals("::var[Age]{champ=4}\n\n::var[Libellé]{champ2=[]}\n", inserted(note, 0, PaneInsertKind.Field))
    }

    @Test
    fun aTableUnderATableIsANewTable() {
        val note = "| a |\n|---|\n| 1 |"
        assertEquals("| a |\n|---|\n| 1 |\n\n| [Colonne 1] | Colonne 2 |\n|---|---|\n|  |  |", inserted(note, 0, PaneInsertKind.Table))
    }

    @Test
    fun aNoteWithCrLfGetsCrLf() {
        val note = "Un\r\n"
        assertEquals("Un\r\n\r\n:::details[Titre]\r\n[]\r\n:::\r\n", inserted(note, 0, PaneInsertKind.Section))
    }

    @Test
    fun insertingAfterALineSplitsAMultiLineParagraphForBlocksAndMultipleAttachments() {
        val note = "Ligne 1\nLigne 2\nLigne 3"
        val lineEnd = note.indexOf('\n')
        val attachments = listOf(
            StoredAttachment("a.pdf", "billet1.pdf"),
            StoredAttachment("b.pdf", "billet2.pdf"),
        )
        val (block, _) = paneBlockAfterLine(note, lineEnd) { it.insertAttachments(attachments) }!!
        val (edit, start) = noteeBlockInsertAfterLineEdit(note, lineEnd, block)!!
        val written = note.withNoteeEdits(listOf(edit))
        assertEquals("Ligne 1\n\n![billet1](a.pdf)\n![billet2](b.pdf)\n\nLigne 2\nLigne 3", written)
        assertEquals("![billet1](a.pdf)\n![billet2](b.pdf)", written.substring(start, start + block.length))

        val crlf = "Ligne 1\r\nLigne 2"
        val crlfEnd = crlf.indexOf('\r')
        val (quoteBlock, quoteSel) = paneBlockAfterLine(crlf, crlfEnd, PaneInsertKind.Quote.toolbarWrite(emptyList())!!)!!
        val (quoteEdit, quoteStart) = noteeBlockInsertAfterLineEdit(crlf, crlfEnd, quoteBlock)!!
        val quoteWritten = crlf.withNoteeEdits(listOf(quoteEdit))
        assertEquals("Ligne 1\r\n\r\n>\r\n\r\nLigne 2", quoteWritten)
        assertEquals(quoteStart + 1, quoteStart + quoteSel.max)
    }
}
