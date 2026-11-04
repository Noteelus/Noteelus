package com.melanoxy.noteelus.notee.format

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

class InsertsTest {

    // Helper: parses readable strings with markers « » for selection and ‸ for cursor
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
                // reversed selection
                val clean = marked.substring(0, close) +
                    marked.substring(close + 1, open) +
                    marked.substring(open + 1)
                TextAndSelection(clean, TextRange(open - 1, close))
            }
        }
        return TextAndSelection(marked, TextRange(0, 0))
    }

    // Helper: renders TextAndSelection back with markers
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

    // =========================================================================
    // 1. toggleCode
    // =========================================================================

    @Test
    fun toggleCode_withSelection() {
        val initial = s("hello «world»!")
        val first = initial.toggleCode()
        assertEquals("hello `«world»`!", first.toMarked())
        val second = first.toggleCode()
        assertEquals("hello «world»!", second.toMarked())
    }

    @Test
    fun toggleCode_cursorInWord() {
        val initial = s("hello wo‸rld!")
        val first = initial.toggleCode()
        assertEquals("hello `wo‸rld`!", first.toMarked())
        val second = first.toggleCode()
        assertEquals("hello wo‸rld!", second.toMarked())
    }

    @Test
    fun toggleCode_cursorOutsideWord() {
        val initial = s("hello ‸ world")
        val first = initial.toggleCode()
        assertEquals("hello `‸` world", first.toMarked())
        val second = first.toggleCode()
        assertEquals("hello ‸ world", second.toMarked())
    }

    @Test
    fun toggleCode_onSeveralLines() {
        val initial = s("«alpha\nbeta»")
        val first = initial.toggleCode()
        assertEquals("```‸\nalpha\nbeta\n```", first.toMarked())
        val second = first.toggleCode()
        assertEquals("alpha\nbeta", second.text)
    }

    @Test
    fun toggleCode_crlfPreserved() {
        val initial = s("«alpha\r\nbeta»")
        val first = initial.toggleCode()
        assertEquals("```‸\r\nalpha\r\nbeta\r\n```", first.toMarked())
        val second = first.toggleCode()
        assertEquals("alpha\r\nbeta", second.text)
    }

    @Test
    fun toggleCode_reversedSelection() {
        val initial = s("hello »world«!")
        val first = initial.toggleCode()
        assertEquals("hello `«world»`!", first.toMarked())
        val second = first.toggleCode()
        assertEquals("hello «world»!", second.toMarked())
    }

    @Test
    fun toggleCode_emojiNextToWord() {
        val beforeEmoji = s("😀wo‸rld")
        val firstBefore = beforeEmoji.toggleCode()
        assertEquals("😀`wo‸rld`", firstBefore.toMarked())
        assertEquals("😀wo‸rld", firstBefore.toggleCode().toMarked())

        val afterEmoji = s("wo‸rld😀")
        val firstAfter = afterEmoji.toggleCode()
        assertEquals("`wo‸rld`😀", firstAfter.toMarked())
        assertEquals("wo‸rld😀", firstAfter.toggleCode().toMarked())
    }

    @Test
    fun toggleCode_emptyNote() {
        val initial = s("‸")
        val first = initial.toggleCode()
        assertEquals("```‸\n```", first.toMarked())
        val second = first.toggleCode()
        assertEquals("‸", second.toMarked())
    }

    @Test
    fun toggleCode_cursorAtVeryStartAndEnd() {
        val start = s("‸hello")
        val firstStart = start.toggleCode()
        assertEquals("`‸hello`", firstStart.toMarked())
        assertEquals("‸hello", firstStart.toggleCode().toMarked())

        val end = s("hello‸")
        val firstEnd = end.toggleCode()
        assertEquals("`hello‸`", firstEnd.toMarked())
        assertEquals("hello‸", firstEnd.toggleCode().toMarked())
    }

    // =========================================================================
    // 2. insertGraph
    // =========================================================================

    @Test
    fun insertGraph_emptyNote() {
        val initial = s("‸")
        val first = initial.insertGraph("Title")
        assertEquals("```graph-line «Title»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
        val second = first.insertGraph("Title")
        val expected = "```graph-line Title\n```graph-line «Title»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```\nx: [1, 2, 3]\ny: [8, 12, 16]\n```"
        assertEquals(expected, second.toMarked())
    }

    @Test
    fun insertGraph_cursorInWord() {
        val initial = s("hel‸lo")
        val first = initial.insertGraph("Stats")
        assertEquals("hello\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
    }

    @Test
    fun insertGraph_withSelection() {
        val initial = s("«hello»")
        val first = initial.insertGraph("Stats")
        assertEquals("hello\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
    }

    @Test
    fun insertGraph_cursorOutsideWord() {
        val initial = s("hello ‸ world")
        val first = initial.insertGraph("Stats")
        assertEquals("hello  world\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
    }

    @Test
    fun insertGraph_onSeveralLines() {
        val initial = s("line 1\nline 2‸")
        val first = initial.insertGraph("Stats")
        assertEquals("line 1\nline 2\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
    }

    @Test
    fun insertGraph_crlfPreserved() {
        val initial = s("line 1\r\nline 2‸")
        val first = initial.insertGraph("Stats")
        assertEquals("line 1\r\nline 2\r\n```graph-line «Stats»\r\nx: [1, 2, 3]\r\ny: [8, 12, 16]\r\n```", first.toMarked())
    }

    @Test
    fun insertGraph_reversedSelection() {
        val initial = s("»hello«")
        val first = initial.insertGraph("Stats")
        assertEquals("hello\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
    }

    @Test
    fun insertGraph_emojiNextToWord() {
        val initial = s("😀hel‸lo")
        val first = initial.insertGraph("Stats")
        assertEquals("😀hello\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
    }

    @Test
    fun insertGraph_cursorAtVeryStartAndEnd() {
        val start = s("‸hello")
        val firstStart = start.insertGraph("Stats")
        assertEquals("hello\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", firstStart.toMarked())

        val end = s("hello‸")
        val firstEnd = end.insertGraph("Stats")
        assertEquals("hello\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", firstEnd.toMarked())
    }

    // =========================================================================
    // 3. insertField
    // =========================================================================

    @Test
    fun insertField_emptyNote() {
        val initial = s("‸")
        val first = initial.insertField("Libellé", "champ")
        assertEquals("::var[Libellé]{champ=‸}", first.toMarked())
        val second = first.insertField("Libellé", "champ")
        assertEquals("::var[Libellé]{champ=}\n::var[Libellé]{champ2=‸}", second.toMarked())
    }

    @Test
    fun insertField_nameDeduplication() {
        val withOne = s("::var[Budget]{budget=80}\n‸")
        val first = withOne.insertField("Budget 2", "budget")
        assertEquals("::var[Budget]{budget=80}\n::var[Budget 2]{budget2=‸}", first.toMarked())

        val withTwo = s("::var[A]{budget=80}\n::var[B]{budget2=90}\n‸")
        val second = withTwo.insertField("Budget 3", "budget")
        assertEquals("::var[A]{budget=80}\n::var[B]{budget2=90}\n::var[Budget 3]{budget3=‸}", second.toMarked())
    }

    @Test
    fun insertField_cursorInWord() {
        val initial = s("hel‸lo")
        val first = initial.insertField("Nom", "nom")
        assertEquals("hello\n::var[Nom]{nom=‸}", first.toMarked())
    }

    @Test
    fun insertField_withSelection() {
        val initial = s("«hello»")
        val first = initial.insertField("Nom", "nom")
        assertEquals("hello\n::var[Nom]{nom=‸}", first.toMarked())
    }

    @Test
    fun insertField_cursorOutsideWord() {
        val initial = s("hello ‸ world")
        val first = initial.insertField("Nom", "nom")
        assertEquals("hello  world\n::var[Nom]{nom=‸}", first.toMarked())
    }

    @Test
    fun insertField_onSeveralLines() {
        val initial = s("line 1\nline 2‸")
        val first = initial.insertField("Nom", "nom")
        assertEquals("line 1\nline 2\n::var[Nom]{nom=‸}", first.toMarked())
    }

    @Test
    fun insertField_crlfPreserved() {
        val initial = s("line 1\r\nline 2‸")
        val first = initial.insertField("Nom", "nom")
        assertEquals("line 1\r\nline 2\r\n::var[Nom]{nom=‸}", first.toMarked())
    }

    @Test
    fun insertField_reversedSelection() {
        val initial = s("»hello«")
        val first = initial.insertField("Nom", "nom")
        assertEquals("hello\n::var[Nom]{nom=‸}", first.toMarked())
    }

    @Test
    fun insertField_emojiNextToWord() {
        val initial = s("😀hel‸lo")
        val first = initial.insertField("Nom", "nom")
        assertEquals("😀hello\n::var[Nom]{nom=‸}", first.toMarked())
    }

    @Test
    fun insertField_cursorAtVeryStartAndEnd() {
        val start = s("‸hello")
        val firstStart = start.insertField("Nom", "nom")
        assertEquals("hello\n::var[Nom]{nom=‸}", firstStart.toMarked())

        val end = s("hello‸")
        val firstEnd = end.insertField("Nom", "nom")
        assertEquals("hello\n::var[Nom]{nom=‸}", firstEnd.toMarked())
    }

    // =========================================================================
    // 4. insertLink
    // =========================================================================

    @Test
    fun insertLink_withSelection() {
        val initial = s("click «here» now")
        val first = initial.insertLink()
        assertEquals("click [here](https://‸) now", first.toMarked())
        val second = first.insertLink()
        assertEquals("click «here» now", second.toMarked())
    }

    @Test
    fun insertLink_cursorInWord() {
        val initial = s("click he‸re now")
        val first = initial.insertLink()
        assertEquals("click [here](https://‸) now", first.toMarked())
        val second = first.insertLink()
        assertEquals("click «here» now", second.toMarked())
    }

    @Test
    fun insertLink_cursorOutsideWord() {
        val initial = s("click  ‸ now")
        val first = initial.insertLink()
        assertEquals("click  [‸](https://) now", first.toMarked())
        val second = first.insertLink()
        assertEquals("click  ‸ now", second.toMarked())
    }

    @Test
    fun insertLink_onSeveralLines() {
        val initial = s("«alpha\nbeta»")
        val first = initial.insertLink()
        assertEquals("«[alpha](https://)\n[beta](https://)»", first.toMarked())
        val second = first.insertLink()
        assertEquals("«alpha\nbeta»", second.toMarked())
    }

    @Test
    fun insertLink_crlfPreserved() {
        val initial = s("«alpha\r\nbeta»")
        val first = initial.insertLink()
        assertEquals("«[alpha](https://)\r\n[beta](https://)»", first.toMarked())
        val second = first.insertLink()
        assertEquals("«alpha\r\nbeta»", second.toMarked())
    }

    @Test
    fun insertLink_reversedSelection() {
        val initial = s("click »here« now")
        val first = initial.insertLink()
        assertEquals("click [here](https://‸) now", first.toMarked())
        val second = first.insertLink()
        assertEquals("click «here» now", second.toMarked())
    }

    @Test
    fun insertLink_emojiNextToWord() {
        val beforeEmoji = s("😀he‸re")
        val firstBefore = beforeEmoji.insertLink()
        assertEquals("😀[here](https://‸)", firstBefore.toMarked())
        assertEquals("😀«here»", firstBefore.insertLink().toMarked())

        val afterEmoji = s("he‸re😀")
        val firstAfter = afterEmoji.insertLink()
        assertEquals("[here](https://‸)😀", firstAfter.toMarked())
        assertEquals("«here»😀", firstAfter.insertLink().toMarked())
    }

    @Test
    fun insertLink_emptyNote() {
        val initial = s("‸")
        val first = initial.insertLink()
        assertEquals("[‸](https://)", first.toMarked())
        val second = first.insertLink()
        assertEquals("‸", second.toMarked())
    }

    @Test
    fun insertLink_cursorAtVeryStartAndEnd() {
        val start = s("‸hello")
        val firstStart = start.insertLink()
        assertEquals("[hello](https://‸)", firstStart.toMarked())

        val end = s("hello‸")
        val firstEnd = end.insertLink()
        assertEquals("[hello](https://‸)", firstEnd.toMarked())
    }

    // =========================================================================
    // 5. toggleDetailsSection
    // =========================================================================

    @Test
    fun toggleDetailsSection_emptyNote() {
        val initial = s("‸")
        val first = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\n‸\n:::", first.toMarked())
        val onOpener = s(":::details[Title]‸\n\n:::")
        val second = onOpener.toggleDetailsSection("Title")
        assertEquals("‸", second.toMarked())
    }

    @Test
    fun toggleDetailsSection_withSelection() {
        val initial = s("«content»")
        val first = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\n«content»\n:::", first.toMarked())
        val onOpener = s(":::details[Title]‸\ncontent\n:::")
        val second = onOpener.toggleDetailsSection("Title")
        assertEquals("content", second.text)
    }

    @Test
    fun toggleDetailsSection_cursorInWord() {
        val initial = s("hel‸lo")
        val first = initial.toggleDetailsSection("Title")
        assertEquals("hello\n:::details[Title]\n‸\n:::", first.toMarked())
        val onOpener = s("hello\n:::details[Title]‸\n\n:::")
        val second = onOpener.toggleDetailsSection("Title")
        assertEquals("hello\n", second.text)
    }

    @Test
    fun toggleDetailsSection_cursorOutsideWord() {
        val initial = s("hello ‸ world")
        val first = initial.toggleDetailsSection("Title")
        assertEquals("hello  world\n:::details[Title]\n‸\n:::", first.toMarked())
    }

    @Test
    fun toggleDetailsSection_onSeveralLines() {
        val initial = s("«line 1\nline 2»")
        val first = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\n«line 1\nline 2»\n:::", first.toMarked())
        val onOpener = s(":::details[Title]‸\nline 1\nline 2\n:::")
        val second = onOpener.toggleDetailsSection("Title")
        assertEquals("line 1\nline 2", second.text)
    }

    @Test
    fun toggleDetailsSection_crlfPreserved() {
        val initial = s("«line 1\r\nline 2»")
        val first = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\r\n«line 1\r\nline 2»\r\n:::", first.toMarked())
        val onOpener = s(":::details[Title]‸\r\nline 1\r\nline 2\r\n:::")
        val second = onOpener.toggleDetailsSection("Title")
        assertEquals("line 1\r\nline 2", second.text)
    }

    @Test
    fun toggleDetailsSection_reversedSelection() {
        val initial = s("»line 1\nline 2«")
        val first = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\n«line 1\nline 2»\n:::", first.toMarked())
        val onOpener = s(":::details[Title]‸\nline 1\nline 2\n:::")
        val second = onOpener.toggleDetailsSection("Title")
        assertEquals("line 1\nline 2", second.text)
    }

    @Test
    fun toggleDetailsSection_emojiNextToWord() {
        val initial = s("😀hel‸lo")
        val first = initial.toggleDetailsSection("Title")
        assertEquals("😀hello\n:::details[Title]\n‸\n:::", first.toMarked())
    }

    @Test
    fun toggleDetailsSection_cursorAtVeryStartAndEnd() {
        val start = s("‸hello")
        val firstStart = start.toggleDetailsSection("Title")
        assertEquals("hello\n:::details[Title]\n‸\n:::", firstStart.toMarked())

        val end = s("hello‸")
        val firstEnd = end.toggleDetailsSection("Title")
        assertEquals("hello\n:::details[Title]\n‸\n:::", firstEnd.toMarked())
    }

    // =========================================================================
    // 6. insertTableOrRow
    // =========================================================================

    @Test
    fun insertTableOrRow_outsideTable_emptyNote() {
        val initial = s("‸")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("| «Col1» | Col2 |\n|---|---|\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_withSelection() {
        val initial = s("«hello»")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("hello\n| «Col1» | Col2 |\n|---|---|\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_cursorInWord() {
        val initial = s("hel‸lo")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("hello\n| «Col1» | Col2 |\n|---|---|\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_cursorOutsideWord() {
        val initial = s("hello ‸ world")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("hello  world\n| «Col1» | Col2 |\n|---|---|\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_onSeveralLines() {
        val initial = s("line 1\nline 2‸")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("line 1\nline 2\n| «Col1» | Col2 |\n|---|---|\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_crlfPreserved() {
        val initial = s("line 1\r\nline 2‸")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("line 1\r\nline 2\r\n| «Col1» | Col2 |\r\n|---|---|\r\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_reversedSelection() {
        val initial = s("»hello«")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("hello\n| «Col1» | Col2 |\n|---|---|\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_emojiNextToWord() {
        val initial = s("😀hel‸lo")
        val first = initial.insertTableOrRow("Col1", "Col2")
        assertEquals("😀hello\n| «Col1» | Col2 |\n|---|---|\n|  |  |", first.toMarked())
    }

    @Test
    fun insertTableOrRow_outsideTable_cursorAtVeryStartAndEnd() {
        val start = s("‸hello")
        val firstStart = start.insertTableOrRow("Col1", "Col2")
        assertEquals("hello\n| «Col1» | Col2 |\n|---|---|\n|  |  |", firstStart.toMarked())

        val end = s("hello‸")
        val firstEnd = end.insertTableOrRow("Col1", "Col2")
        assertEquals("hello\n| «Col1» | Col2 |\n|---|---|\n|  |  |", firstEnd.toMarked())
    }

    @Test
    fun insertTableOrRow_insideTable_addsRow() {
        val table = s("| A | B |\n|---|---|\n| 1‸ | 2 |")
        val result = table.insertTableOrRow("Col1", "Col2")
        assertEquals("| A | B |\n|---|---|\n| 1 | 2 |\n| ‸ |  |", result.toMarked())
    }

    @Test
    fun insertTableOrRow_insideTable_cursorOnHeader() {
        val table = s("| A‸ | B |\n|---|---|\n| 1 | 2 |")
        val result = table.insertTableOrRow("Col1", "Col2")
        assertEquals("| A | B |\n|---|---|\n| ‸ |  |\n| 1 | 2 |", result.toMarked())
    }

    @Test
    fun insertTableOrRow_insideTable_cursorOnDelimiter() {
        val table = s("| A | B |\n|---|---‸|\n| 1 | 2 |")
        val result = table.insertTableOrRow("Col1", "Col2")
        assertEquals("| A | B |\n|---|---|\n| ‸ |  |\n| 1 | 2 |", result.toMarked())
    }

    @Test
    fun insertTableOrRow_insideTable_threeColumns() {
        val table = s("| A | B | C |\n|---|---|---|\n| 1 | 2‸ | 3 |")
        val result = table.insertTableOrRow("Col1", "Col2")
        assertEquals("| A | B | C |\n|---|---|---|\n| 1 | 2 | 3 |\n| ‸ |  |  |", result.toMarked())
    }

    // =========================================================================
    // Review Bug Tests (1 to 7)
    // =========================================================================

    // 1. toggleCode: fence pairing in order from top of text
    @Test
    fun toggleCode_fencePairing_firstCloser() {
        val initial = s("```kotlin\na\n```‸\ntext\n```python\nb\n```")
        val result = initial.toggleCode()
        assertEquals("a\ntext\n```python\nb\n```", result.text)
    }

    // 2. toggleCode: cursor between two code spans (odd count of backticks before cursor on line)
    @Test
    fun toggleCode_cursorBetweenTwoCodeSpans() {
        val initial = s("`a` a‸nd `b`")
        val result = initial.toggleCode()
        assertEquals("`a` `and` `b`", result.text)
    }

    @Test
    fun toggleCode_cursorAtOffset0BeforeTick() {
        val initial = s("‸`a`")
        val result = initial.toggleCode()
        assertEquals("```a`", result.text)
    }

    // 3. toggleCode and toggleDetailsSection: multi-line selection ending at column 0 of a line
    @Test
    fun toggleCode_multiLineSelectionEndingAtStartOfLine() {
        val initial = TextAndSelection("one\ntwo\nthree", TextRange(0, 8))
        val result = initial.toggleCode()
        assertEquals("```\none\ntwo\n```\nthree", result.text)
    }

    @Test
    fun toggleDetailsSection_multiLineSelectionEndingAtStartOfLine() {
        val initial = TextAndSelection("one\ntwo\nthree", TextRange(0, 8))
        val result = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\none\ntwo\n:::\nthree", result.text)
    }

    // 4. insertLink: removal only when URL is https:// and [ matches ]; non-link [ ignored
    @Test
    fun insertLink_checkboxNotTouched() {
        val initial = s("- [ ] s‸ee [doc](https://x)")
        val result = initial.insertLink()
        assertEquals("- [ ] [see](https://‸) [doc](https://x)", result.toMarked())
    }

    @Test
    fun insertLink_realUrlUnchanged() {
        val initial = s("[Do‸cs](https://real.url)")
        val result = initial.insertLink()
        assertEquals("[Do‸cs](https://real.url)", result.toMarked())
    }

    @Test
    fun insertLink_untouchedTemplateRemoved() {
        val initial = s("[Docs](https://‸)")
        val result = initial.insertLink()
        assertEquals("«Docs»", result.toMarked())
    }

    // 5. insertGraph and insertField: second press strict template check
    @Test
    fun insertGraph_differentTitleOrEditedBody_doesNotDelete() {
        val initial = s("```graph-line Ventes‸\nx: [1, 2, 3]\ny: [8, 12, 16]\n```")
        val result = initial.insertGraph("Stats")
        assertEquals("```graph-line Ventes\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", result.toMarked())

        val edited = s("```graph-line Stats‸\nx: [9, 9, 9]\ny: [8, 12, 16]\n```")
        val resultEdited = edited.insertGraph("Stats")
        assertEquals("```graph-line Stats\n```graph-line «Stats»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```\nx: [9, 9, 9]\ny: [8, 12, 16]\n```", resultEdited.toMarked())
    }

    @Test
    fun insertField_differentLabel_doesNotDelete() {
        val initial = s("::var[Nom]{nom=‸}")
        val result = initial.insertField("Libellé", "libelle")
        assertEquals("::var[Nom]{nom=}\n::var[Libellé]{libelle=‸}", result.toMarked())
    }

    // 6. insertTableOrRow: cursor on header row puts new row after delimiter
    @Test
    fun insertTableOrRow_cursorOnHeader_goesAfterDelimiter() {
        val table = s("| A‸ | B |\n|---|---|\n| 1 | 2 |")
        val result = table.insertTableOrRow("Col1", "Col2")
        assertEquals("| A | B |\n|---|---|\n| ‸ |  |\n| 1 | 2 |", result.toMarked())
    }

    // 7. toggleDetailsSection: removal only from opening/closing line, with nested pairing
    @Test
    fun toggleDetailsSection_cursorOnBody_insertsNested() {
        val initial = s(":::details[A]\nbo‸dy\n:::")
        val result = initial.toggleDetailsSection("Title")
        assertEquals(":::details[A]\nbody\n:::details[Title]\n‸\n:::\n:::", result.toMarked())
    }

    @Test
    fun toggleDetailsSection_nestedPairing_closerRemovesMatchingOpener() {
        val initial = s(":::details[A]\n:::details[B]\nx\n:::\n:::‸")
        val result = initial.toggleDetailsSection("Title")
        assertEquals(":::details[B]\nx\n:::", result.text)
    }

    // =========================================================================
    // Second Review Tests
    // =========================================================================

    // 1. Graph and Field never remove anything
    @Test
    fun insertField_twice_givesTwoFields() {
        val initial = s("‸")
        val first = initial.insertField("Libellé", "champ")
        assertEquals("::var[Libellé]{champ=‸}", first.toMarked())
        val second = first.insertField("Libellé", "champ")
        assertEquals("::var[Libellé]{champ=}\n::var[Libellé]{champ2=‸}", second.toMarked())
    }

    @Test
    fun insertGraph_twice_givesTwoGraphs() {
        val initial = s("‸")
        val first = initial.insertGraph("Titre")
        assertEquals("```graph-line «Titre»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```", first.toMarked())
        val second = first.insertGraph("Titre")
        val expected = "```graph-line Titre\n```graph-line «Titre»\nx: [1, 2, 3]\ny: [8, 12, 16]\n```\nx: [1, 2, 3]\ny: [8, 12, 16]\n```"
        assertEquals(expected, second.toMarked())
    }

    // 2. Code and Section removal keep line break after closing line
    @Test
    fun toggleCode_emptyLineWithNewline_keepsLineBreakOnRemoval() {
        val initial = s("‸\n")
        val first = initial.toggleCode()
        assertEquals("```‸\n```\n", first.toMarked())
        val second = first.toggleCode()
        assertEquals("‸\n", second.toMarked())

        val initialCrlf = s("‸\r\n")
        val firstCrlf = initialCrlf.toggleCode()
        assertEquals("```‸\r\n```\r\n", firstCrlf.toMarked())
        val secondCrlf = firstCrlf.toggleCode()
        assertEquals("‸\r\n", secondCrlf.toMarked())
    }

    @Test
    fun toggleCode_contentWithRest_keepsLineBreakAfterClosingLine() {
        val initial = s("«a\nb»\nrest")
        val first = initial.toggleCode()
        assertEquals("```‸\na\nb\n```\nrest", first.toMarked())
        val onFirstLine = s("```‸\na\nb\n```\nrest")
        val second = onFirstLine.toggleCode()
        assertEquals("a\nb\nrest", second.text)
    }

    @Test
    fun toggleDetailsSection_emptyLineWithNewline_keepsLineBreakOnRemoval() {
        val initial = s("‸\n")
        val first = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\n‸\n:::\n", first.toMarked())
        val onOpener = s(":::details[Title]‸\n\n:::\n")
        val second = onOpener.toggleDetailsSection("Title")
        assertEquals("‸\n", second.toMarked())

        val initialCrlf = s("‸\r\n")
        val firstCrlf = initialCrlf.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\r\n‸\r\n:::\r\n", firstCrlf.toMarked())
        val onOpenerCrlf = s(":::details[Title]‸\r\n\r\n:::\r\n")
        val secondCrlf = onOpenerCrlf.toggleDetailsSection("Title")
        assertEquals("‸\r\n", secondCrlf.toMarked())
    }

    @Test
    fun toggleDetailsSection_contentWithRest_keepsLineBreakAfterClosingLine() {
        val initial = s("«a\nb»\nrest")
        val first = initial.toggleDetailsSection("Title")
        assertEquals(":::details[Title]\n«a\nb»\n:::\nrest", first.toMarked())
        val onFirstLine = s(":::details[Title]‸\na\nb\n:::\nrest")
        val second = onFirstLine.toggleDetailsSection("Title")
        assertEquals("a\nb\nrest", second.text)
    }

    // 3. Link trims the selection
    @Test
    fun insertLink_onlySpacesSelection_behavesLikeCursorAtStart() {
        val initial = s("« »")
        val first = initial.insertLink()
        assertEquals("[‸](https://) ", first.toMarked())
        val second = first.insertLink()
        assertEquals(" ", second.text)
        assertEquals("‸ ", second.toMarked())
    }

    @Test
    fun insertLink_selectionWithSpacesAtEnds_trimsSelection() {
        val initial = TextAndSelection("a b c", TextRange(1, 4))
        val result = initial.insertLink()
        assertEquals("a [b](https://‸) c", result.toMarked())
    }
}
