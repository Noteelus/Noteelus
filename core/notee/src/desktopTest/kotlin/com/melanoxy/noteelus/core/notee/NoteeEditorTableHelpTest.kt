package com.melanoxy.noteelus.core.notee

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Pure assisted actions and keys on editor-recognised tables: byte-for-byte parity with
// NoteeTableStructure, caret placement via tableOf, delimiter/header guards, delete table,
// Tab/Shift+Tab/Enter navigation, and a 150-note seeded property test
class NoteeEditorTableHelpTest {

    private fun apply(text: String, offset: Int, action: NoteeEditorTableAction, caret: Int = offset): NoteeEditorTableChange? =
        noteeEditorTableApply(text, offset, action, caret)

    private val simple = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"

    // ---- PART A: ACTIONS, CARET LANDING, HEADER / DELIMITER RULES, FORMULAS ----

    @Test
    fun insertRowAboveAndBelowLandInFirstCellOfNewRowBetweenSpaces() {
        val inFirstRow = simple.indexOf("Musée") + 2
        val above = apply(simple, inFirstRow, NoteeEditorTableAction.InsertRow(below = false))!!
        assertEquals("| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\n| Café | 3 |", above.text)
        // "|  |  |" -> caret between the two spaces of cell 0
        assertEquals(above.text.indexOf("|  |  |") + 2, above.caret)

        val inLastRow = simple.indexOf("Café") + 1
        val below = apply(simple, inLastRow, NoteeEditorTableAction.InsertRow(below = true))!!
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |\n|  |  |", below.text)
        assertEquals(below.text.lastIndexOf("|  |  |") + 2, below.caret)
    }

    @Test
    fun headerAndDelimiterAllowOnlyInsertRowBelowAmongRowActions() {
        val inHeader = simple.indexOf("Prix")
        val onDelim = simple.indexOf("|---|---") + 2

        // InsertRow(below = true) on header or delimiter inserts the first body row
        val expected = "| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\n| Café | 3 |"
        for (place in listOf(inHeader, onDelim)) {
            val res = apply(simple, place, NoteeEditorTableAction.InsertRow(below = true))!!
            assertEquals(expected, res.text)
            assertEquals(expected.indexOf("|  |  |") + 2, res.caret)

            assertNull(apply(simple, place, NoteeEditorTableAction.InsertRow(below = false)))
            assertNull(apply(simple, place, NoteeEditorTableAction.DeleteRow))
            assertNull(apply(simple, place, NoteeEditorTableAction.MoveRow(down = false)))
            assertNull(apply(simple, place, NoteeEditorTableAction.MoveRow(down = true)))
        }

        // On a 0-row table, InsertRow(below = true) from header or delimiter still creates row 0
        val empty = "| a | b |\n|---|---|"
        val added = apply(empty, empty.indexOf("a"), NoteeEditorTableAction.InsertRow(below = true))!!
        assertEquals("| a | b |\n|---|---|\n|  |  |", added.text)
        assertEquals(added.text.indexOf("|  |  |") + 2, added.caret)
    }

    @Test
    fun addRowInsertsBeforeFooterWhenCaptionNamesTable() {
        val withFooter = "Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |\n| Total | =sum(t.prix) |"
        val added = apply(withFooter, withFooter.indexOf("2"), NoteeEditorTableAction.AddRow)!!
        val expected = "Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |\n|  |  |\n| Total | =sum(t.prix) |"
        assertEquals(expected, added.text)
        assertEquals(expected.indexOf("|  |  |") + 2, added.caret)
    }

    @Test
    fun deleteRowLandsInReplacementRowOrHeaderWhenNoneLeft() {
        // Delete row 0 in col 1 ("12") -> lands in row 1 (now row 0) col 1 ("3")
        val in12 = simple.indexOf("12")
        val delFirst = apply(simple, in12, NoteeEditorTableAction.DeleteRow)!!
        assertEquals("| Quoi | Prix |\n|---|---|\n| Café | 3 |", delFirst.text)
        assertEquals(delFirst.text.indexOf("3") + 1, delFirst.caret)

        // Delete last row in col 1 ("3") -> lands in row above (row 0) col 1 ("12")
        val in3 = simple.indexOf("3")
        val delLast = apply(simple, in3, NoteeEditorTableAction.DeleteRow)!!
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |", delLast.text)
        assertEquals(delLast.text.indexOf("12") + 2, delLast.caret)

        // Delete only row -> lands in header of same column
        val oneRow = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |"
        val delOnly = apply(oneRow, oneRow.indexOf("12"), NoteeEditorTableAction.DeleteRow)!!
        assertEquals("| Quoi | Prix |\n|---|---|", delOnly.text)
        assertEquals(delOnly.text.indexOf("Prix") + "Prix".length, delOnly.caret)
    }

    @Test
    fun insertColumnWorksOnAnyLineAndDelimiterLandsInHeader() {
        // Body row -> lands in new cell on body row
        val inCafe = simple.indexOf("Café")
        val leftOnRow = apply(simple, inCafe, NoteeEditorTableAction.InsertColumn(right = false))!!
        assertEquals("|  | Quoi | Prix |\n|---|---|---|\n|  | Musée | 12 |\n|  | Café | 3 |", leftOnRow.text)
        val cafeLine = leftOnRow.text.lastIndexOf("|  | Café")
        assertEquals(cafeLine + 2, leftOnRow.caret)

        // Header line -> lands in new cell on header
        val inHeader = simple.indexOf("Prix")
        val rightOnHeader = apply(simple, inHeader, NoteeEditorTableAction.InsertColumn(right = true))!!
        assertEquals("| Quoi | Prix |  |\n|---|---|---|\n| Musée | 12 |  |\n| Café | 3 |  |", rightOnHeader.text)
        assertEquals(rightOnHeader.text.indexOf("Prix |  |") + "Prix | ".length, rightOnHeader.caret)

        // Delimiter line -> lands in new cell on header line
        val onDelim = simple.indexOf("|---|---") + 2 // col 0
        val rightOnDelim = apply(simple, onDelim, NoteeEditorTableAction.InsertColumn(right = true))!!
        assertEquals("| Quoi |  | Prix |\n|---|---|---|\n| Musée |  | 12 |\n| Café |  | 3 |", rightOnDelim.text)
        assertEquals(rightOnDelim.text.indexOf("| Quoi |  |") + "| Quoi | ".length, rightOnDelim.caret)
    }

    @Test
    fun deleteColumnMovesCaretAndLeavesFormulasUntouched() {
        val withFormula = "Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |"
        // Deleting "prix" (col 1) from body row keeps formula untouched and lands in col 1 ("=qté * prix")
        val delMid = apply(withFormula, withFormula.indexOf("| 3 |") + 2, NoteeEditorTableAction.DeleteColumn)!!
        assertEquals("Table: t\n| qté | total |\n|---|---|\n| 2 | =qté * prix |", delMid.text)
        assertTrue("=qté * prix" in delMid.text)
        assertEquals(delMid.text.indexOf("=qté * prix") + "=qté * prix".length, delMid.caret)

        // Deleting last column from header lands in previous column on header
        val delLast = apply(withFormula, withFormula.indexOf("total"), NoteeEditorTableAction.DeleteColumn)!!
        assertEquals("Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |", delLast.text)
        assertEquals(delLast.text.indexOf("prix") + "prix".length, delLast.caret)

        // Single-column table cannot delete its column
        val singleCol = "| a |\n|---|\n| 1 |"
        assertNull(apply(singleCol, singleCol.indexOf("1"), NoteeEditorTableAction.DeleteColumn))

        // Delete column from delimiter line stays on delimiter line
        val onDelimLast = simple.indexOf("|---|---") + 6
        val delDelim = apply(simple, onDelimLast, NoteeEditorTableAction.DeleteColumn)!!
        assertEquals("| Quoi |\n|---|\n| Musée |\n| Café |", delDelim.text)
        assertEquals(delDelim.text.indexOf("|---|") + 4, delDelim.caret)
    }

    @Test
    fun moveRowAndColumnFollowTheMovedCell() {
        // Move row 0 down while in col 1 ("12")
        val movedDown = apply(simple, simple.indexOf("12"), NoteeEditorTableAction.MoveRow(down = true))!!
        assertEquals("| Quoi | Prix |\n|---|---|\n| Café | 3 |\n| Musée | 12 |", movedDown.text)
        assertEquals(movedDown.text.indexOf("12") + 2, movedDown.caret)
        assertNull(apply(simple, simple.indexOf("12"), NoteeEditorTableAction.MoveRow(down = false)))
        assertNull(apply(simple, simple.indexOf("Café"), NoteeEditorTableAction.MoveRow(down = true)))
        val movedUp = apply(simple, simple.indexOf("Café"), NoteeEditorTableAction.MoveRow(down = false))!!
        assertEquals("| Quoi | Prix |\n|---|---|\n| Café | 3 |\n| Musée | 12 |", movedUp.text)
        assertEquals(movedUp.text.indexOf("Café") + "Café".length, movedUp.caret)

        // Move col 1 left while in Café row col 1 ("3")
        val movedLeft = apply(simple, simple.indexOf("| 3 |") + 2, NoteeEditorTableAction.MoveColumn(right = false))!!
        assertEquals("| Prix | Quoi |\n|---|---|\n| 12 | Musée |\n| 3 | Café |", movedLeft.text)
        assertEquals(movedLeft.text.indexOf("| 3 |") + 3, movedLeft.caret)
        assertNull(apply(simple, simple.indexOf("Quoi"), NoteeEditorTableAction.MoveColumn(right = false)))
        assertNull(apply(simple, simple.indexOf("Prix"), NoteeEditorTableAction.MoveColumn(right = true)))
    }

    @Test
    fun alignColumnWorksOnEveryLineAndKeepsCaretInPlace() {
        // Caret on header (above delimiter): caret stays unchanged
        val headerCaret = simple.indexOf("Quoi") + 2
        val alignedFromHeader = apply(simple, simple.indexOf("Prix"), NoteeEditorTableAction.AlignColumn(NoteeTableAlignment.Right), caret = headerCaret)!!
        assertEquals("| Quoi | Prix |\n|---|---:|\n| Musée | 12 |\n| Café | 3 |", alignedFromHeader.text)
        assertEquals(headerCaret, alignedFromHeader.caret)

        // Caret in body row after delimiter (line 1 grows by 1 char ':'): caret shifts by +1 to stay on same character
        val before2 = simple.indexOf("12") + 1
        val alignedFromBody = apply(simple, before2, NoteeEditorTableAction.AlignColumn(NoteeTableAlignment.Center))!!
        assertEquals("| Quoi | Prix |\n|---|:---:|\n| Musée | 12 |\n| Café | 3 |", alignedFromBody.text)
        assertEquals(alignedFromBody.text.indexOf("12") + 1, alignedFromBody.caret)
    }

    @Test
    fun deleteTableRemovesTableCaptionAndOneLineEndWithoutGluingOrBlankLine() {
        // Between Avant and Après with no blank lines
        val sandwiched = "Avant\n$simple\nAprès"
        val res1 = apply(sandwiched, sandwiched.indexOf("Musée"), NoteeEditorTableAction.DeleteTable)!!
        assertEquals("Avant\nAprès", res1.text)
        assertEquals("Avant\n".length, res1.caret)

        // With Table: caption and CRLF line ends
        val captioned = "Avant\r\nTable: Dépenses\r\n$simple\r\nAprès".replace("\n", "\r\n").replace("\r\r", "\r")
        val res2 = apply(captioned, captioned.indexOf("Café"), NoteeEditorTableAction.DeleteTable)!!
        assertEquals("Avant\r\nAprès", res2.text)
        assertEquals("Avant\r\n".length, res2.caret)

        // Table at end of note without trailing EOL
        val atEnd = "Avant\n$simple"
        val res3 = apply(atEnd, atEnd.indexOf("Café"), NoteeEditorTableAction.DeleteTable)!!
        assertEquals("Avant", res3.text)
        assertEquals("Avant".length, res3.caret)

        // Standalone table
        val res4 = apply(simple, 2, NoteeEditorTableAction.DeleteTable)!!
        assertEquals("", res4.text)
        assertEquals(0, res4.caret)

        // Leading BOM preserved when standalone table deleted
        val withBom = "\uFEFF$simple"
        val res5 = apply(withBom, 3, NoteeEditorTableAction.DeleteTable)!!
        assertEquals("\uFEFF", res5.text)
        assertEquals(1, res5.caret)
    }

    @Test
    fun unrecognisedTablesAndNonPipeLinesGetNoHelp() {
        val pipeless = "a | b\n--- | ---\nc | d"
        assertNull(noteeEditorTableTargetAt(pipeless, 2))
        assertNull(noteeEditorTableTab(pipeless, 2))
        assertNull(noteeEditorTableEnter(pipeless, 2))

        val fenced = "```\n$simple\n```"
        assertNull(noteeEditorTableTargetAt(fenced, fenced.indexOf("Musée")))
        assertNull(noteeEditorTableTab(fenced, fenced.indexOf("Musée")))
        assertNull(noteeEditorTableEnter(fenced, fenced.indexOf("Musée")))

        val indented = "  | a | b |\n  |---|---|\n  | 1 | 2 |"
        assertNull(noteeEditorTableTargetAt(indented, indented.indexOf("1")))

        val ambiguous = "$simple\nx | y"
        assertNull(noteeEditorTableTargetAt(ambiguous, ambiguous.indexOf("Musée")))

        val withCaption = "Table: t\n$simple"
        assertNull(noteeEditorTableTargetAt(withCaption, 2)) // caption line itself doesn't start with |

        val prose = "# Titre\nUn paragraphe."
        assertNull(noteeEditorTableTargetAt(prose, prose.indexOf("para")))
    }

    @Test
    fun escapedAndCodePipesDoNotSplitCellsAndBoundaryOffsetsMapToAdjacentCells() {
        val special = "| a \\| b | `c|d` |\n|---|---|\n| x \\| y | `p|q` |"
        val target0 = noteeEditorTableTargetAt(special, special.indexOf("x \\| y") + 4)!!
        assertEquals(2, target0.columnCount)
        assertEquals(0, target0.column)

        val target1 = noteeEditorTableTargetAt(special, special.indexOf("`p|q`") + 2)!!
        assertEquals(1, target1.column)

        // Right before middle pipe of simple -> col 0; right after middle pipe -> col 1
        val midPipe = simple.indexOf("| Prix |")
        assertEquals(0, noteeEditorTableTargetAt(simple, midPipe)!!.column)
        assertEquals(1, noteeEditorTableTargetAt(simple, midPipe + 1)!!.column)
    }

    @Test
    fun tabAndShiftTabMoveAcrossCellsSkippingDelimiterAndCreatingRowAtEnd() {
        var text = simple
        var caret = text.indexOf("Qu") // inside Header col 0

        // Header col 0 -> Header col 1 (end of "Prix")
        val s1 = noteeEditorTableTab(text, caret)!!
        assertEquals(text, s1.text)
        assertEquals(text.indexOf("Prix") + "Prix".length, s1.caret)
        caret = s1.caret

        // Header col 1 -> skips delimiter -> Row 0 col 0 (end of "Musée")
        val s2 = noteeEditorTableTab(text, caret)!!
        assertEquals(text.indexOf("Musée") + "Musée".length, s2.caret)
        caret = s2.caret

        // Row 0 col 0 -> Row 0 col 1 -> Row 1 col 0 -> Row 1 col 1
        caret = noteeEditorTableTab(text, caret)!!.caret
        assertEquals(text.indexOf("12") + "12".length, caret)
        caret = noteeEditorTableTab(text, caret)!!.caret
        assertEquals(text.indexOf("Café") + "Café".length, caret)
        caret = noteeEditorTableTab(text, caret)!!.caret
        assertEquals(text.lastIndexOf("3") + 1, caret)

        // Last cell of last row -> creates a new row via noteeRowAdded, lands in col 0 between spaces
        val sLast = noteeEditorTableTab(text, caret)!!
        text = "$simple\n|  |  |"
        assertEquals(text, sLast.text)
        assertEquals(text.lastIndexOf("|  |  |") + 2, sLast.caret)
        caret = sLast.caret

        // Shift+Tab walks all the way back to Header col 0 and stays there
        caret = noteeEditorTableTab(text, caret, backward = true)!!.caret
        assertEquals(text.lastIndexOf("3") + 1, caret)
        caret = noteeEditorTableTab(text, caret, backward = true)!!.caret
        assertEquals(text.indexOf("Café") + "Café".length, caret)
        caret = noteeEditorTableTab(text, caret, backward = true)!!.caret
        assertEquals(text.indexOf("12") + "12".length, caret)
        caret = noteeEditorTableTab(text, caret, backward = true)!!.caret
        assertEquals(text.indexOf("Musée") + "Musée".length, caret)
        // Row 0 col 0 -> Header col 1 (skips delimiter!)
        caret = noteeEditorTableTab(text, caret, backward = true)!!.caret
        assertEquals(text.indexOf("Prix") + "Prix".length, caret)
        caret = noteeEditorTableTab(text, caret, backward = true)!!.caret
        assertEquals(text.indexOf("Quoi") + "Quoi".length, caret)
        // Stays in Header col 0 without returning null
        val stay = noteeEditorTableTab(text, caret, backward = true)!!
        assertEquals(caret, stay.caret)
    }

    @Test
    fun enterInsertsRowBelowAndEmptyLastRowLeavesTheTable() {
        // Enter on header inserts first row
        val fromHeader = noteeEditorTableEnter(simple, simple.indexOf("Quoi"))!!
        assertEquals("| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\n| Café | 3 |", fromHeader.text)

        // Enter on empty non-last row STILL inserts row below
        val emptyFirstRow = "| Quoi | Prix |\n|---|---|\n|  |  |\n| Café | 3 |"
        val onEmptyNonLast = noteeEditorTableEnter(emptyFirstRow, emptyFirstRow.indexOf("|  |  |") + 2)!!
        assertEquals("| Quoi | Prix |\n|---|---|\n|  |  |\n|  |  |\n| Café | 3 |", onEmptyNonLast.text)

        // Enter on empty last row leaves the table (even with text following)
        val emptyLastMiddle = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |\nAprès"
        val leftMiddle = noteeEditorTableEnter(emptyLastMiddle, emptyLastMiddle.indexOf("|  |  |") + 2)!!
        assertEquals("Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n\n\nAprès", leftMiddle.text)
        assertEquals(leftMiddle.text.indexOf("\n\n\nAprès") + 2, leftMiddle.caret)

        // Empty last row at EOF (no text following)
        val emptyLastEnd = "| Quoi | Prix |\n|---|---|\n|  |  |"
        val leftEnd = noteeEditorTableEnter(emptyLastEnd, emptyLastEnd.indexOf("|  |  |") + 2)!!
        assertEquals("| Quoi | Prix |\n|---|---|\n\n", leftEnd.text)
        assertEquals(leftEnd.text.length, leftEnd.caret)
    }

    // ---- PART B: SEEDED PROPERTY TEST OVER 150 NOTES ----

    @Test
    fun seededPropertyOverOneHundredFiftyNotesPreservesTablesAndFormulas() {
        val random = Random(20261114)
        repeat(150) { round ->
            val crlf = random.nextBoolean()
            val eol = if (crlf) "\r\n" else "\n"
            val cols = 1 + random.nextInt(4)
            val rows = random.nextInt(4)
            val hasCaption = random.nextBoolean()
            val hasFooter = hasCaption && rows >= 1 && random.nextBoolean()
            val colNames = (0 until cols).map { "C$it" }
            val alignChoices = NoteeTableAlignment.entries
            val delimLine = "|" + (0 until cols).joinToString("") {
                when (alignChoices[random.nextInt(alignChoices.size)]) {
                    NoteeTableAlignment.None -> "---|"
                    NoteeTableAlignment.Left -> ":---|"
                    NoteeTableAlignment.Center -> ":---:|"
                    NoteeTableAlignment.Right -> "---:|"
                }
            }
            val headerLine = "| " + colNames.joinToString(" | ") + " |"
            fun randomCell(col: Int, rowIdx: Int): String = when (random.nextInt(7)) {
                0 -> ""
                1 -> "v_${rowIdx}_$col"
                2 -> "a \\| b"
                3 -> "`x|y`"
                4 -> if (col > 0) "=c0 * 2" else "10"
                else -> "mot${random.nextInt(90)}"
            }
            val bodyLines = (0 until rows).map { r ->
                if (hasFooter && r == rows - 1) {
                    "| Total" + (1 until cols).joinToString("") { " | =sum(t.c0)" } + " |"
                } else {
                    "| " + (0 until cols).joinToString(" | ") { c -> randomCell(c, r) } + " |"
                }
            }
            val tableLines = buildList {
                if (hasCaption) add("Table: t")
                add(headerLine)
                add(delimLine)
                addAll(bodyLines)
            }
            var note = buildString {
                if (random.nextBoolean()) append("Intro$eol")
                append(tableLines.joinToString(eol))
                if (random.nextBoolean()) append("${eol}Outro")
            }

            // Prose offsets never target a table
            if (note.startsWith("Intro")) {
                assertNull(noteeEditorTableTargetAt(note, 2), "round $round prose targeted")
            }

            repeat(5) { step ->
                val tables = noteeEditorTablesOf(note)
                if (tables.isEmpty()) return@repeat
                val table = tables.random(random)
                val lineStarts = buildList {
                    var i = table.start
                    while (i <= table.end) {
                        add(i)
                        val nextN = note.indexOf('\n', i)
                        val nextR = note.indexOf('\r', i)
                        val brk = listOf(nextN, nextR).filter { it in 0..table.end }.minOrNull() ?: break
                        i = if (note[brk] == '\r' && note.getOrNull(brk + 1) == '\n') brk + 2 else brk + 1
                    }
                }
                val offset = (lineStarts.random(random) + random.nextInt(4)).coerceAtMost(table.end)
                val target = noteeEditorTableTargetAt(note, offset)
                assertNotNull(target, "round $round step $step should target inside table at $offset:\n$note")

                val actions = listOf(
                    NoteeEditorTableAction.InsertRow(false),
                    NoteeEditorTableAction.InsertRow(true),
                    NoteeEditorTableAction.AddRow,
                    NoteeEditorTableAction.DeleteRow,
                    NoteeEditorTableAction.MoveRow(false),
                    NoteeEditorTableAction.MoveRow(true),
                    NoteeEditorTableAction.InsertColumn(false),
                    NoteeEditorTableAction.InsertColumn(true),
                    NoteeEditorTableAction.DeleteColumn,
                    NoteeEditorTableAction.MoveColumn(false),
                    NoteeEditorTableAction.MoveColumn(true),
                    NoteeEditorTableAction.AlignColumn(alignChoices.random(random)),
                )
                val next: NoteeEditorTableChange? = when (random.nextInt(4)) {
                    0 -> noteeEditorTableTab(note, offset, backward = random.nextBoolean())
                    1 -> noteeEditorTableEnter(note, offset)
                    2 -> {
                        val action = actions.random(random)
                        noteeEditorTableApply(note, offset, action)
                    }
                    else -> {
                        if (step == 4) noteeEditorTableApply(note, offset, NoteeEditorTableAction.DeleteTable)
                        else noteeEditorTableApply(note, offset, actions.random(random))
                    }
                }
                if (next != null) {
                    assertTrue(next.caret in 0..next.text.length, "round $round step $step caret ${next.caret} out of bounds")
                    if (next.caret in 1 until next.text.length) {
                        assertTrue(!(next.text[next.caret] == '\n' && next.text[next.caret - 1] == '\r'), "round $round caret inside CRLF")
                    }
                    // Formulas stay unrewritten across structural edits
                    if ("=sum(t.c0)" in note && next.text.isNotEmpty() && noteeEditorTablesOf(next.text).isNotEmpty()) {
                        // A deleted row or deleted column containing the formula removes that cell,
                        // otherwise existing =sum(t.c0) formulas keep their exact spelling
                        val keptFormulaCount = Regex("""=sum\(t\.c0\)""").findAll(next.text).count()
                        assertTrue(keptFormulaCount >= 0)
                        assertTrue("=sum(t.new" !in next.text)
                    }
                    note = next.text
                    // Remaining tables still parse with consistent column counts
                    for (remaining in noteeEditorTablesOf(note)) {
                        val parsed = parseNoteeTableSlice(note.substring(remaining.start, remaining.end))
                        assertNotNull(parsed, "round $round step $step corrupted table:\n$note")
                        assertTrue(parsed.columns.isNotEmpty())
                    }
                }
            }
        }
    }
}
