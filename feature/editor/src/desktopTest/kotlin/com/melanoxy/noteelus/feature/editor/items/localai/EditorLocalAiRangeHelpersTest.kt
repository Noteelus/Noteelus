package com.melanoxy.noteelus.feature.editor.items.localai

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.noteeSourceOffsetOf
import com.melanoxy.noteelus.core.notee.noteeSourceRangeOf
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.data.notes.repository.noteRepository.LocalCursorLocation
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneEditLocation
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownTextEditor
import com.melanoxy.noteelus.feature.pane.NoteeShownToolbar
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class EditorLocalAiRangeHelpersTest {

    // ---- Shifted-offset snippet relocation ----

    @Test
    fun relocateSnippetReturnsOriginalRangeWhenUnshifted() {
        val text = "Intro\n\nBonjour le monde\n\nOutro"
        val start = text.indexOf("Bonjour")
        val range = start until (start + "Bonjour le monde".length)
        val relocated = relocateSnippetRange(text, range, "Bonjour le monde")
        assertEquals(range, relocated)
    }

    @Test
    fun relocateSnippetFollowsRightAndLeftOffsetShifts() {
        val snippet = "Target paragraph"
        val originalText = "Header\n\n$snippet\n\nFooter"
        val origStart = originalText.indexOf(snippet)
        val origRange = origStart until (origStart + snippet.length)

        // Concurrent remote edit inserted a long prefix before the paragraph
        val shiftedRightText = "Added remote preamble with extra words!\n\n$originalText"
        val rightRange = relocateSnippetRange(shiftedRightText, origRange, snippet)
        assertNotNull(rightRange)
        assertEquals(snippet, shiftedRightText.substring(rightRange.first, rightRange.last + 1))

        // Concurrent edit deleted the header before the paragraph
        val shiftedLeftText = "$snippet\n\nFooter"
        val leftRange = relocateSnippetRange(shiftedLeftText, origRange, snippet)
        assertNotNull(leftRange)
        assertEquals(0 until snippet.length, leftRange)
    }

    @Test
    fun relocateSnippetPicksOccurrenceClosestToOriginalStart() {
        val snippet = "hello"
        val text = "hello one\n\nhello two\n\nhello three"
        val secondIdx = text.indexOf("hello", startIndex = 1)
        val thirdIdx = text.indexOf("hello", startIndex = secondIdx + 1)

        // Original range was near second occurrence, then shifted slightly
        val nearSecond = relocateSnippetRange(text, (secondIdx + 2) until (secondIdx + 2 + snippet.length), snippet)
        assertEquals(secondIdx until (secondIdx + snippet.length), nearSecond)

        // Original range was near third occurrence
        val nearThird = relocateSnippetRange(text, (thirdIdx + 4) until (thirdIdx + 4 + snippet.length), snippet)
        assertEquals(thirdIdx until (thirdIdx + snippet.length), nearThird)
    }

    @Test
    fun relocateSnippetHandlesOverlappingOccurrencesAndEmptySnippet() {
        val text = "aaaaa"
        val nearIdx2 = relocateSnippetRange(text, 3 until 5, "aa")
        assertEquals(3 until 5, nearIdx2)

        val shiftedOverlap = relocateSnippetRange("baaaaa", 3 until 5, "aa")
        assertEquals(3 until 5, shiftedOverlap)

        assertNull(relocateSnippetRange(text, 0 until 0, ""))
    }

    @Test
    fun mutationsDoNotCorruptUnrelatedTextWhenSnippetWasModifiedOrDeleted() {
        val origText = "Alpha\n\nOriginal sentence\n\nOmega"
        val origStart = origText.indexOf("Original sentence")
        val origRange = origStart until (origStart + "Original sentence".length)

        // While the dialog was open, the user or a peer rewrote the snippet completely
        val concurrentText = "Alpha\n\nCompletely different text\n\nOmega"
        val current = TextAndSelection(concurrentText, TextRange(5))

        assertNull(relocateSnippetRange(concurrentText, origRange, "Original sentence"))
        assertEquals(current, applySnippetReplacement(current, origRange, "Original sentence", "Translated"))
        assertEquals(current, applyBilingualInsertion(current, origRange, "Original sentence", "Translated"))
        assertEquals(current, applyInsertBelow(current, origRange, "Original sentence", "Generated"))
    }

    @Test
    fun mutationsApplyAtRelocatedOffsetsWhenShifted() {
        val snippet = "Translate me"
        val origText = "P1\n\n$snippet\n\nP3"
        val origStart = origText.indexOf(snippet)
        val origRange = origStart until (origStart + snippet.length)
        val shiftedText = "Inserted top section\n\n$origText"
        val cur = TextAndSelection(shiftedText, TextRange(0))

        val replaced = applySnippetReplacement(cur, origRange, snippet, "Traduis-moi")
        assertEquals("Inserted top section\n\nP1\n\nTraduis-moi\n\nP3", replaced.text)

        val bilingual = applyBilingualInsertion(cur, origRange, snippet, "Line 1\nLine 2")
        assertEquals("Inserted top section\n\nP1\n\nTranslate me\n> Line 1\n> Line 2\n\nP3", bilingual.text)

        val below = applyInsertBelow(cur, origRange, snippet, "Summary note")
        assertEquals("Inserted top section\n\nP1\n\nTranslate me\n\nSummary note\n\nP3", below.text)
    }

    // ---- Pane-mode selection range resolution ----

    @Test
    fun resolveActiveSelectionRangePrefersLivePaneSelectionOverStaleEditorOffsetZero() {
        val text = "Paragraph 1\n\nParagraph 2\n\nParagraph 3 target"
        val p3Start = text.indexOf("Paragraph 3")
        val p3TargetStart = text.indexOf("target")
        val p3TargetEnd = p3TargetStart + "target".length

        // Active selection in WYSIWYG Pane while raw editor selection stayed at 0
        val resolvedSel = resolveActiveSelectionRange(
            paneSelection = TextRange(p3TargetStart, p3TargetEnd),
            localCursor = null,
            lastPaneEdit = null,
            bufferId = 42L,
            editorSelection = TextRange(0),
            textLength = text.length,
        )
        assertEquals(TextRange(p3TargetStart, p3TargetEnd), resolvedSel)
        assertEquals("target", text.substring(resolvedSel.min, resolvedSel.max))

        // Collapsed caret in paragraph 3 selects paragraph 3 (not paragraph 1 at offset 0)
        val resolvedCaret = resolveActiveSelectionRange(
            paneSelection = TextRange(p3Start + 4),
            localCursor = null,
            lastPaneEdit = null,
            bufferId = 42L,
            editorSelection = TextRange(0),
            textLength = text.length,
        )
        val paraRange = currentRangeOrParagraph(text, resolvedCaret)
        assertNotNull(paraRange)
        assertEquals("Paragraph 3 target", text.substring(paraRange.first, paraRange.last + 1))
    }

    @Test
    fun resolveActiveSelectionRangeFallsBackToPaneCursorAndLastPaneEditAndRespectsBufferId() {
        val text = "Para one\n\nPara two highlight\n\nPara three"
        val hlStart = text.indexOf("highlight")
        val hlEnd = hlStart + "highlight".length

        // Pane focus just dropped (e.g. menu popup), but localCursor + lastPaneEdit belong to this buffer
        val fromPaneCursor = resolveActiveSelectionRange(
            paneSelection = null,
            localCursor = LocalCursorLocation(
                noteId = 7L,
                bufferId = 10L,
                selectionStart = hlStart,
                selectionEnd = hlEnd,
                fromPane = true,
            ),
            lastPaneEdit = PaneEditLocation(bufferId = 10L, offset = hlEnd),
            bufferId = 10L,
            editorSelection = TextRange(0),
            textLength = text.length,
        )
        assertEquals(TextRange(hlStart, hlEnd), fromPaneCursor)

        // Draft note (no localCursor), lastPaneEdit preserves both selection range and collapsed offset
        val fromDraftPaneSelection = resolveActiveSelectionRange(
            paneSelection = null,
            localCursor = null,
            lastPaneEdit = PaneEditLocation(bufferId = 10L, offset = hlEnd, selectionStart = hlStart),
            bufferId = 10L,
            editorSelection = TextRange(0),
            textLength = text.length,
        )
        assertEquals(TextRange(hlStart, hlEnd), fromDraftPaneSelection)

        val fromDraftPaneEdit = resolveActiveSelectionRange(
            paneSelection = null,
            localCursor = null,
            lastPaneEdit = PaneEditLocation(bufferId = 10L, offset = hlStart),
            bufferId = 10L,
            editorSelection = TextRange(0),
            textLength = text.length,
        )
        assertEquals(TextRange(hlStart), fromDraftPaneEdit)

        // Different bufferId is ignored; falls back to raw editor selection
        val wrongBuffer = resolveActiveSelectionRange(
            paneSelection = null,
            localCursor = LocalCursorLocation(
                noteId = 7L,
                bufferId = 99L,
                selectionStart = hlStart,
                selectionEnd = hlEnd,
                fromPane = true,
            ),
            lastPaneEdit = PaneEditLocation(bufferId = 99L, offset = hlEnd),
            bufferId = 10L,
            editorSelection = TextRange(0, 8),
            textLength = text.length,
        )
        assertEquals(TextRange(0, 8), wrongBuffer)

        // Raw editor mode (lastPaneEdit cleared) uses editorSelection even if localCursor exists
        val rawEditorMode = resolveActiveSelectionRange(
            paneSelection = null,
            localCursor = LocalCursorLocation(
                noteId = 7L,
                bufferId = 10L,
                selectionStart = 0,
                selectionEnd = 4,
                fromPane = false,
            ),
            lastPaneEdit = null,
            bufferId = 10L,
            editorSelection = TextRange(0, 4),
            textLength = text.length,
        )
        assertEquals(TextRange(0, 4), rawEditorMode)
    }

    @Test
    fun noteeShownTextEditorFlushAndSelectionRangeFlushesImeAndMapsRichSelection() {
        var noteText = "Intro\n\nHello **world** here"
        val blockStart = noteText.indexOf("Hello")
        var currentBlock = NoteePaneBlock(blockStart, "Hello **world** here")
        val initialShown = AnnotatedString(parseNoteeInline(currentBlock.text, null).text)

        val toolbar = NoteeShownToolbar(
            bufferId = 1L,
            format = { _, _, _, _, _ -> NoteeShownWritten.Refused },
            insertAfter = { _, _ -> },
            onFocus = { _, _ -> },
            sourceOffsetOf = { blk, off -> noteeSourceOffsetOf(blk.start, blk.text, null, off, null) },
            sourceRangeOf = { blk, rng -> noteeSourceRangeOf(blk.start, blk.text, null, rng, null) },
        )

        val editing = NoteeShownEditing(
            block = currentBlock,
            write = { expected, base, baseShown, from, to, typed, _ ->
                val blk = expected ?: currentBlock
                val newShownStr = baseShown.replaceRange(from, to, typed)
                // Simple plain-edit simulation preserving surrounding note prefix
                val newBlockText = if (base == currentBlock.text && from == baseShown.length && to == baseShown.length) {
                    base + typed
                } else {
                    newShownStr
                }
                noteText = noteText.substring(0, blk.start) + newBlockText
                currentBlock = NoteePaneBlock(blk.start, newBlockText)
                NoteeShownWritten.Written(currentBlock, AnnotatedString(parseNoteeInline(newBlockText, null).text))
            },
            isInNote = { true },
            onUndo = {},
            onRedo = {},
            onFocusChange = { _, _ -> },
            toolbar = toolbar,
            blockNow = { currentBlock },
        )

        val editor = NoteeShownTextEditor(initialShown, currentBlock, editing)

        // 1. Active selection on "world" inside "**world**" maps cleanly inside marks
        editor.selectRange(6, 11)
        val selRange = editor.toolbarFocus.flushAndSelectionRange()
        assertNotNull(selRange)
        assertEquals("world", noteText.substring(selRange.min, selRange.max))

        // 2. Active IME composing text is flushed before computing caret source offset
        val shownBeforeIme = editor.value.text
        editor.onValueChange(
            TextFieldValue(
                text = shownBeforeIme + "!",
                selection = TextRange(shownBeforeIme.length + 1),
                composition = TextRange(shownBeforeIme.length, shownBeforeIme.length + 1),
            )
        )
        // Before flush, composing text is not written into noteText yet
        assertEquals("Intro\n\nHello **world** here", noteText)

        val flushedCaret = editor.toolbarFocus.flushAndSelectionRange()
        assertNotNull(flushedCaret)
        // After flush, "!" was committed to noteText and caret sits at end of the flushed note
        assertEquals("Intro\n\nHello **world** here!", noteText)
        assertEquals(TextRange(noteText.length), flushedCaret)
    }

    @Test
    fun currentRangeOrParagraphResolvesAdjacentParagraphFromBlankLines() {
        // Leading blank lines with caret at offset 0 -> snaps forward to Paragraph 1, not whole note
        val leadingBlanks = "\n\nParagraph 1\n\nParagraph 2"
        val rLeading = currentRangeOrParagraph(leadingBlanks, TextRange(0))
        assertNotNull(rLeading)
        assertEquals("Paragraph 1", leadingBlanks.substring(rLeading.first, rLeading.last + 1))

        // Middle whitespace-only blank line -> snaps backward to Para 1, not whole note
        val middleBlankSpaces = "Para 1\n\n   \n\nPara 2"
        val rMiddle = currentRangeOrParagraph(middleBlankSpaces, TextRange(9))
        assertNotNull(rMiddle)
        assertEquals("Para 1", middleBlankSpaces.substring(rMiddle.first, rMiddle.last + 1))

        // Trailing whitespace-only blank line -> snaps backward to Para 1
        val trailingBlankSpaces = "Para 1\n\n   "
        val rTrailing = currentRangeOrParagraph(trailingBlankSpaces, TextRange(10))
        assertNotNull(rTrailing)
        assertEquals("Para 1", trailingBlankSpaces.substring(rTrailing.first, rTrailing.last + 1))

        // Whitespace-only note returns null
        assertNull(currentRangeOrParagraph("   \n\n\t ", TextRange(2)))
    }
}
