package com.melanoxy.noteelus.feature.pane

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.melanoxy.noteelus.core.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeData
import com.melanoxy.noteelus.core.notee.NoteeFormulaProblem
import com.melanoxy.noteelus.core.notee.NoteeResultWay
import com.melanoxy.noteelus.core.notee.NoteeShownResult
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.notee.NoteeWideTable
import com.melanoxy.noteelus.core.notee.findNoteeStyleMarks
import com.melanoxy.noteelus.core.notee.mayHaveNoteeInlineMarkup
import com.melanoxy.noteelus.core.notee.noteeCellWrite
import com.melanoxy.noteelus.core.notee.noteeEditorResultsOf
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.tableOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteeOptimizationEdgeCasesTest {

    // ---- M3: NoteeTableEdits.rowReadsBack vs full readsBack ----

    @Test
    fun rowReadsBackMatchesFullReadsBackAcrossTrickyCellWrites() {
        val table = """
            Table: tricky
            | A | B | C | D |
            |---|---|---|---|
            | plain {bg=red} | {bg=blue} | x \| y | =sum(tricky.d) |
            | `a|b` | mid | trailing | 10 |
            | **Total** | | | =sum(tricky.d) |
        """.trimIndent()
        val read = assertNotNull(tableOf(table))

        val inputs = listOf(
            "",
            " ",
            "plain",
            "new {bg=green}",
            "{bg=red}",
            "{",
            "}",
            "{unclosed",
            "unopened}",
            "a | b",
            "a \\| b",
            "|",
            "\\|",
            "\\",
            "\\\\",
            "\\\\\\",
            "x\\",
            "x\\\\",
            "line1\nline2",
            "line1\r\nline2",
            "line1\rline2",
            "=sum(tricky.d)",
            "=1 | 2",
            "={a}",
            "`open",
            "``two``",
            "[x]",
            "[ ]",
            "# heading",
            "- list",
            "> quote",
            "---",
        )

        for (row in read.rows.indices) {
            for (col in read.rows[row].cells.indices) {
                for (typed in inputs) {
                    val fast = noteeCellWrite(table, read, row, col, typed, checksAll = false)
                    val full = noteeCellWrite(table, read, row, col, typed, checksAll = true)
                    assertEquals(full?.edits, fast?.edits, "edits mismatch at ($row,$col) for '$typed'")
                    assertEquals(full?.text, fast?.text, "text mismatch at ($row,$col) for '$typed'")
                }
            }
        }

        // Also test unpadded cells where trailing odd backslashes directly precede '|'
        val tight = "|a {bg=red}|b|c|\n|---|---|---|\n|x {bg=blue}|y|z|"
        val tightRead = assertNotNull(tableOf(tight))
        for (col in 0..2) {
            for (typed in listOf("\\", "\\\\", "\\\\\\", "v\\", "a|b", "{", "}", "1\n2", "=1+1")) {
                val fast = noteeCellWrite(tight, tightRead, 0, col, typed, checksAll = false)
                val full = noteeCellWrite(tight, tightRead, 0, col, typed, checksAll = true)
                assertEquals(full?.edits, fast?.edits, "tight edits mismatch at (0,$col) for '$typed'")
                assertEquals(full?.text, fast?.text, "tight text mismatch at (0,$col) for '$typed'")
            }
        }

        // Header and separator-like inputs
        assertEquals(
            noteeCellWrite(table, read, NOTEE_HEADER_ROW, 1, "B | 2", checksAll = true)?.edits,
            noteeCellWrite(table, read, NOTEE_HEADER_ROW, 1, "B | 2", checksAll = false)?.edits,
        )
        assertEquals(
            noteeCellWrite(table, read, 0, 0, "---", checksAll = true)?.edits,
            noteeCellWrite(table, read, 0, 0, "---", checksAll = false)?.edits,
        )
    }

    // ---- M3: NoteeNoteValues lazy Node.Table / Node.Column ----

    @Test
    fun lazyTableAndColumnEvaluateMultiColumnWholeTableMissingAndFooters() {
        val text = """
            ::var{limit=15}
            ::var{rowCount=${'$'}{len(t)}}
            ::var{firstSub=${'$'}{t[0].sub}}
            ::var{checkedSum=${'$'}{sum(t.ok)}}
            ::var{viaWholeTable=${'$'}{sum((t).sub)}}
            ::var{missingCol=${'$'}{sum(t.nonexistent)}}

            Table: t
            | Item | Qty | Price | Sub | Ok |
            |---|---:|---:|---:|:---:|
            | A | 2 | 5 | =qty * price | [x] |
            | B | 1 | 20 | =qty * price | [x] |
            | C | 4 | 3 | =qty * price | [ ] |
            | D | 3 | 4 | =qty * price | [x] |
            | **Total** | =sum(t.qty) | | =sum(t.sub) | =sum(t.ok) |
        """.trimIndent()

        val blocks = parseNoteeBlocks(text)
        val values = noteeValuesOf(blocks)
        val table = blocks.filterIsInstance<NoteeBlock.Table>().single()

        assertEquals(4.0, (values.valueOf("rowCount") as NoteeData.Number).value)
        assertEquals(10.0, (values.valueOf("firstSub") as NoteeData.Number).value)
        assertEquals(3.0, (values.valueOf("checkedSum") as NoteeData.Number).value)
        assertEquals(54.0, (values.valueOf("viaWholeTable") as NoteeData.Number).value)
        assertEquals(0.0, (values.valueOf("missingCol") as NoteeData.Number).value)
        assertTrue(values.valueOfFormula("t[0].nonexistent") is NoteeData.Error)
        assertEquals(null, values.columnOf("t", "nonexistent"))

        // Footer row (index 4): excluded from t.qty, t.sub, t.ok
        assertEquals(10.0, (values.valueOfCell(table, 4, 1) as NoteeData.Number).value)
        assertEquals(54.0, (values.valueOfCell(table, 4, 3) as NoteeData.Number).value)
        assertEquals(3.0, (values.valueOfCell(table, 4, 4) as NoteeData.Number).value)
        assertEquals(4, (values.columnOf("t", "qty") as NoteeData.Items).items.size)
        assertEquals(4, (values.valueOf("t") as NoteeData.Items).items.size)
    }

    @Test
    fun lazyTableDetectsCycleAcrossColumnAndFormulaAndSupportsConcurrentReads() {
        runBlocking {
        val cyclicText = """
            Table: cyc
            | A | B |
            |---|---|
            | =sum(cyc.b) | =a + 1 |
        """.trimIndent()
        val cycValues = noteeValuesOf(parseNoteeBlocks(cyclicText))
        val cycTable = parseNoteeBlocks(cyclicText).filterIsInstance<NoteeBlock.Table>().single()
        val cellA = cycValues.valueOfCell(cycTable, 0, 0) as NoteeData.Error
        assertEquals(NoteeFormulaProblem.Cycle, cellA.problem)
        val colB = cycValues.columnOf("cyc", "b") as NoteeData.Error
        assertEquals(NoteeFormulaProblem.Cycle, colB.problem)

        // Concurrent reads on a 133-row table with lazy columns & wholeTable
        val heavyText = buildString {
            appendLine("Table: big")
            appendLine("| Name | Val | Double | Flag |")
            appendLine("|---|---:|---:|:---:|")
            for (r in 0 until 133) {
                val mark = if (r % 2 == 0) "[x]" else "[ ]"
                appendLine("| Row $r | ${r + 1} | =val * 2 | $mark |")
            }
            appendLine("| Total | =sum(big.val) | =sum(big.double) | =sum(big.flag) |")
        }
        val blocks = parseNoteeBlocks(heavyText)
        val table = blocks.filterIsInstance<NoteeBlock.Table>().single()
        val values = noteeValuesOf(blocks)

        val expectedValSum = (1..133).sum().toDouble()
        val expectedDoubleSum = expectedValSum * 2.0
        val expectedTrueCount = ((0 until 133).count { it % 2 == 0 }).toDouble()

        coroutineScope {
            (0 until 16).map { worker ->
                async(Dispatchers.Default) {
                    repeat(5) {
                        val row = (worker * 7 + it) % 133
                        assertEquals((row + 1) * 2.0, (values.valueOfCell(table, row, 2) as NoteeData.Number).value)
                        assertEquals(expectedValSum, (values.valueOfCell(table, 133, 1) as NoteeData.Number).value)
                        assertEquals(expectedDoubleSum, (values.valueOfCell(table, 133, 2) as NoteeData.Number).value)
                        assertEquals(expectedTrueCount, (values.valueOfCell(table, 133, 3) as NoteeData.Number).value)
                        assertEquals(133, (values.columnOf("big", "val") as NoteeData.Items).items.size)
                        assertEquals(133, (values.valueOf("big") as NoteeData.Items).items.size)
                        assertEquals(expectedValSum, (values.valueOfFormula("sum((big).val)") as NoteeData.Number).value)
                        assertEquals((row + 1).toDouble(), (values.valueOfFormula("big[$row].val") as NoteeData.Number).value)
                    }
                }
            }.awaitAll()
        }
        }
    }

    // ---- M3: NoteeInline.mayHaveNoteeInlineMarkup ----

    @Test
    fun mayHaveNoteeInlineMarkupNeverSkipsStringsWithActualInlineSpansOrMarks() {
        val samples = listOf(
            "",
            "plain text",
            "[ ]",
            "[x]",
            "[X]",
            "[x ]",
            "[ x]",
            "[]",
            "![",
            "![a](b)",
            "*",
            "_",
            "__under__",
            "~",
            "~~",
            ":",
            "10:30",
            ":red[text]",
            ":unknown[text]",
            "$",
            "\$5",
            "\$name",
            "\${1+1}",
            "[",
            "]",
            "\\",
            "\\*",
            "`",
            "``a``",
            "<b>html</b>",
            "&amp; &#39; &lt;",
            "[link](https://example.com)",
            "[link](http://example.com)",
            "[link](ftp://example.com)",
            "http://",
            "https://",
            "http://a",
            "https://a",
            "HTTP://EXAMPLE.COM/path",
            "a -> b",
            "-> x",
            "a->b",
            "-->",
            "2*3*4",
            "**bold**",
            "*italic*",
            "~~strike~~",
            "[\u00A0]",
            "[ ] extra",
            "[\n](https://example.com)",
        )

        for (s in samples) {
            val fast = mayHaveNoteeInlineMarkup(s)
            val parsed = parseNoteeInline(s) { NoteeShownValue("VAL", isChip = false) }
            val marks = findNoteeStyleMarks(s)
            val styled = noteeStyledText(s)

            if (!fast) {
                // Fast-path skips parsing: verify that no inline spans, text transformations, or marks exist
                assertEquals(s, parsed.text, "Fast-path wrongly skipped text transform for '$s'")
                assertTrue(parsed.spans.isEmpty(), "Fast-path wrongly skipped spans ${parsed.spans} for '$s'")
                assertTrue(marks.isEmpty(), "Fast-path wrongly skipped marks $marks for '$s'")
                assertEquals(s, styled.text)
                assertTrue(styled.spanStyles.isEmpty())
            }
        }
        assertFalse(mayHaveNoteeInlineMarkup("[ ]"))
        assertFalse(mayHaveNoteeInlineMarkup("[x]"))
        assertFalse(mayHaveNoteeInlineMarkup("[X]"))
        assertFalse(mayHaveNoteeInlineMarkup("<b>html</b> &amp;"))
    }

    // ---- M3: NoteeTableAligner / noteeWindowOfCached incremental differential check ----

    @Test
    fun incrementalTableAlignerAndWindowCacheMatchFreshReferenceAcrossRowAndWidthEdits() {
        fun buildNote(rows: List<String>): String = buildString {
            appendLine("Intro text above")
            appendLine()
            appendLine("Table: w")
            appendLine("| ColA | ColB | ColC | Calc |")
            appendLine("|:---|:---:|---:|---|")
            rows.forEach { appendLine(it) }
        }

        val initialRows = MutableList(133) { r ->
            "| item $r | mid $r | ${100 + r} | =colb |"
        }
        val notes = mutableListOf<String>()
        notes += buildNote(initialRows)

        // 1. Widen column 1 on row 100
        initialRows[100] = "| item 100 | a_very_long_cell_on_row_100_that_widens_col_b | 200 | =colb |"
        notes += buildNote(initialRows)

        // 2. Edit row 50 without changing max column width
        initialRows[50] = "| item 50 edited | mid 50 | 999 | =colb |"
        notes += buildNote(initialRows)

        // 3. Delete row 20 (shifts results and rows below it)
        initialRows.removeAt(20)
        notes += buildNote(initialRows)

        // 4. Insert row at index 10 (shifts results and rows below it)
        initialRows.add(10, "| inserted | hello | 42 | =colb |")
        notes += buildNote(initialRows)

        // 5. Shrink row 100 back so column 1 width shrinks!
        initialRows[100] = "| item 100 | short | 200 | =colb |"
        notes += buildNote(initialRows)

        // 6. Add a row at the bottom
        initialRows.add("| bottom | z | 777 | =colb |")
        notes += buildNote(initialRows)

        val incremental = NoteeTableAligner()
        val maxColumns = 38
        val scrollOffsets = listOf(0, 8, 22)

        for ((step, note) in notes.withIndex()) {
            val blocks = parseNoteeBlocks(note)
            val values = noteeValuesOf(blocks)
            val results = noteeEditorResultsOf(
                text = note,
                blocks = blocks,
                values = values,
                textOf = { data -> (data as? NoteeData.Text)?.text ?: data.toString() },
                inlineOf = { NoteeShownValue("", isChip = false) },
            ).map { r ->
                NoteeShownResult(r.start, r.end, "→${r.text}", r.isError, isBefore = !r.isOpenAtEnd, way = NoteeResultWay.After)
            }

            for (scroll in scrollOffsets) {
                val fresh = NoteeTableAligner()
                val actualView = incremental.viewOf(note, maxColumns, results) { scroll }
                val expectedView = fresh.viewOf(note, maxColumns, results) { scroll }

                assertEquals(
                    expectedView.wideTables.map { Triple(it.start, it.end, it.width) },
                    actualView.wideTables.map { Triple(it.start, it.end, it.width) },
                    "wideTables mismatch at step=$step scroll=$scroll",
                )
                assertEquals(expectedView.shown?.text, actualView.shown?.text, "shown.text mismatch at step=$step scroll=$scroll")

                val expectedShown = expectedView.shown
                val actualShown = actualView.shown
                if (expectedShown != null && actualShown != null) {
                    // Spot check offset mappings and result marks across table boundaries
                    val tableStart = note.indexOf("| ColA")
                    var pos = tableStart
                    while (pos <= note.length) {
                        assertEquals(expectedShown.toShown(pos), actualShown.toShown(pos), "toShown($pos) mismatch at step=$step scroll=$scroll")
                        assertEquals(expectedShown.isHidden(pos), actualShown.isHidden(pos), "isHidden($pos) mismatch at step=$step scroll=$scroll")
                        pos += 37
                    }
                    var shownPos = 0
                    while (shownPos <= expectedShown.shownLength) {
                        assertEquals(expectedShown.toNote(shownPos), actualShown.toNote(shownPos), "toNote($shownPos) mismatch at step=$step scroll=$scroll")
                        shownPos += 37
                    }
                    val expectedMarks = mutableListOf<Triple<Int, Int, Boolean>>()
                    val actualMarks = mutableListOf<Triple<Int, Int, Boolean>>()
                    expectedShown.forEachResult { s, e, err -> expectedMarks += Triple(s, e, err) }
                    actualShown.forEachResult { s, e, err -> actualMarks += Triple(s, e, err) }
                    assertEquals(expectedMarks, actualMarks, "marks mismatch at step=$step scroll=$scroll")
                }
            }
        }
    }

    @Test
    fun editorTableScrollsAccumulatesRapidEventsWithoutStaleOverwrite() {
        val scrolls = EditorTableScrolls()
        val staleTable0 = NoteeWideTable(rank = 0, start = 0, end = 200, width = 100, columns = 40, scroll = 0)
        // Multiple rapid events within the same frame all carry stale scroll = 0
        scrolls.scrollBy(staleTable0, 3f)
        scrolls.scrollBy(staleTable0, 1f)
        scrolls.scrollBy(staleTable0, 2f)
        assertEquals(6, scrolls.snapshot()[0])
        assertEquals(3, scrolls.version)

        // Fractional accumulation across events on the same table
        scrolls.scrollBy(staleTable0, 0.4f)
        scrolls.scrollBy(staleTable0, 0.4f)
        assertEquals(6, scrolls.snapshot()[0])
        scrolls.scrollBy(staleTable0, 0.4f)
        assertEquals(7, scrolls.snapshot()[0])

        // Switching rank resets carried fraction
        val table1 = NoteeWideTable(rank = 1, start = 250, end = 450, width = 80, columns = 40, scroll = 0)
        scrolls.scrollBy(table1, 0.8f)
        assertEquals(null, scrolls.snapshot()[1])

        // Clamping at maxScroll resets fraction and does not overshoot
        scrolls.scrollBy(staleTable0, 500f)
        assertEquals(60, scrolls.snapshot()[0])
        scrolls.scrollBy(staleTable0, -100f)
        assertEquals(0, scrolls.snapshot()[0])
    }

    @Test
    fun editorTableTransformationAndShownAnnotatedDropHiddenSpansAndMatchFreshReference() {
        val rows = List(150) { r ->
            "| Série café #$r | éèêàç € « texte très long numéro $r » | a\u0301 combiné | 😊 ok | ${100 + r} | =colb |"
        }
        val note = buildString {
            appendLine("# Bibliothèque")
            appendLine()
            appendLine("Table: fr")
            appendLine("| Titre | Détails | Accent | Émoji | Valeur | Calc |")
            appendLine("|:---|:---|:---|:---:|---:|---|")
            rows.forEach { appendLine(it) }
        }
        val annotated = AnnotatedString.Builder(note).apply {
            var at = 0
            var colorIdx = 0
            val palette = listOf(Color.Red, Color.Blue, Color.Green, Color.Magenta)
            while (at < note.length) {
                val end = (at + 7).coerceAtMost(note.length)
                addStyle(SpanStyle(color = palette[colorIdx++ % palette.size]), at, end)
                at += 9
            }
        }.toAnnotatedString()
        assertTrue(annotated.spanStyles.size > 1_000)

        val blocks = parseNoteeBlocks(note)
        val values = noteeValuesOf(blocks)
        val editorResults = com.melanoxy.noteelus.core.notee.NoteeEditorResults(
            bufferId = 1L,
            text = note,
            results = noteeEditorResultsOf(
                text = note,
                blocks = blocks,
                values = values,
                textOf = { data -> (data as? NoteeData.Text)?.text ?: data.toString() },
                inlineOf = { NoteeShownValue("", isChip = false) },
            ),
        )
        val shownResults = EditorShownResults(editorResults, EditorResultsWay.After)
        val aligner = NoteeTableAligner()
        val maxColumns = 38
        val baseView = EditorView(maxColumns, shownResults, emptyMap(), SpanStyle(color = Color.Gray), SpanStyle(color = Color.Red))
        var transformation = EditorTablesTransformation(aligner, baseView)

        val probeMaxScroll = transformation.viewOf(note).wideTables.single().maxScroll
        val scrollSamples = listOf(0, 5, 17, 32, probeMaxScroll / 2, probeMaxScroll).distinct()
        for (scroll in scrollSamples) {
            val nextView = EditorView(maxColumns, shownResults, mapOf(0 to scroll), SpanStyle(color = Color.Gray), SpanStyle(color = Color.Red))
            transformation = transformation.forView(nextView, note)
            val actualEditorShown = transformation.viewOf(note)
            val expectedEditorShown = NoteeTableAligner().viewOf(note, maxColumns, shownResults.resultsFor(note)) { scroll }

            assertEquals(expectedEditorShown.shown?.text, actualEditorShown.shown?.text, "shown.text mismatch at scroll=$scroll")
            val shown = assertNotNull(actualEditorShown.shown)

            // Verify RangeMapper matches binary-search methods identically (forward and backward jumps)
            val mapper = shown.rangeMapper()
            val offsets = listOf(0, 1, 20, shown.noteLength / 4, shown.noteLength / 2, shown.noteLength * 3 / 4, shown.noteLength, shown.noteLength / 3, 12, 0)
            for (off in offsets) {
                assertEquals(shown.toShown(off), mapper.toShown(off), "RangeMapper.toShown($off) at scroll=$scroll")
                assertEquals(shown.startToShown(off), mapper.startToShown(off), "RangeMapper.startToShown($off) at scroll=$scroll")
                assertEquals(shown.endToShown(off), mapper.endToShown(off), "RangeMapper.endToShown($off) at scroll=$scroll")
            }

            // Verify shownAnnotated drops all hidden 0-length spans and matches visible spans exactly
            val mapped = shownAnnotated(annotated, shown, resultStyle = SpanStyle(color = Color.Gray), errorStyle = SpanStyle(color = Color.Red))
            assertEquals(shown.text, mapped.text)
            assertTrue(
                mapped.spanStyles.none { it.start >= it.end },
                "expected zero empty spans after filtering hidden spans at scroll=$scroll",
            )
            val expectedVisible = annotated.spanStyles.mapNotNull { span ->
                val s = if (span.start < span.end) shown.startToShown(span.start) else shown.toShown(span.start)
                val e = if (span.start < span.end) shown.endToShown(span.end) else shown.toShown(span.start)
                if (span.start < span.end && s >= e) null else Triple(span.item, s, e)
            }
            val actualNonResult = mapped.spanStyles.filter { it.item != SpanStyle(color = Color.Gray) && it.item != SpanStyle(color = Color.Red) || expectedVisible.any { ev -> ev.first == it.item && ev.second == it.start && ev.third == it.end } }
            for (ev in expectedVisible) {
                assertTrue(
                    mapped.spanStyles.any { it.item == ev.first && it.start == ev.second && it.end == ev.third },
                    "missing visible span $ev at scroll=$scroll",
                )
            }
            assertTrue(actualNonResult.size <= mapped.spanStyles.size)
        }
    }
}
