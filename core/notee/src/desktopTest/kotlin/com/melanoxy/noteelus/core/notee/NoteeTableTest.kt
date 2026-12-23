package com.melanoxy.noteelus.notee

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.notee.noteeEditorHints
import com.melanoxy.noteelus.core.notee.noteeSlugOf
import com.melanoxy.noteelus.core.notee.noteeTableCellCheckboxOf
import com.melanoxy.noteelus.core.notee.noteeTableEmbedsIn
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.tableOf
import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// How a table of a note is read for the rendered pane in M3: its Table: line, its header, the
// alignment of each column, its rows and the name of each column. Formulas come with M4: a cell that
// starts with = is kept as typed
class NoteeTableTest {

    // The table of the text in a few words: its name and caption, its header with the alignment of
    // each column as the delimiter row writes it (:a, a:, :a:) and its name after =, then each row
    // as its cells apart by ¦, a footer row after Σ
    private fun tableOf(text: String): String {
        val table = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Table>().single()
        val caption = table.caption?.let { "(${it.name ?: "?"} '${it.text}') " } ?: ""
        val header = table.columns.joinToString(" ¦ ") { column ->
            val aligned = when (column.alignment) {
                NoteeTableAlignment.None -> column.header.text
                NoteeTableAlignment.Left -> ":${column.header.text}"
                NoteeTableAlignment.Center -> ":${column.header.text}:"
                NoteeTableAlignment.Right -> "${column.header.text}:"
            }
            "$aligned=${column.name ?: "?"}"
        }
        val rows = table.rows.map { row -> (if (row.isFooter) "Σ " else "") + row.cells.joinToString(" ¦ ") { it.text } }
        return caption + (listOf(header) + rows).joinToString(" / ")
    }

    // ---- CELLS ----

    // Conformance 41 and 42
    @Test
    fun aTableHasAHeaderTheAlignmentOfEachColumnAndRows() {
        assertEquals("A=a ¦ B=b / 1 ¦ 2", tableOf("| A | B |\n|---|---|\n| 1 | 2 |"))
        assertEquals("A=a ¦ B=b / 1 ¦ 2", tableOf("A | B\n--- | ---\n1 | 2"))
        assertEquals(":a=a ¦ :b:=b ¦ c:=c ¦ d=d", tableOf("| a | b | c | d |\n| :--- | :-: | --: | --- |"))
        assertEquals("A=a / 1", tableOf("| A |\n|—-|\n| 1 |"))
    }

    // Conformance 51: a row has as many cells as the header
    @Test
    fun aShortRowGetsEmptyCellsAndALongRowIsCut() {
        assertEquals("A=a ¦ B=b / 1 ¦  / 1 ¦ 2", tableOf("| A | B |\n|---|---|\n| 1 |\n| 1 | 2 | 3 |"))
        assertEquals("A=a ¦ B=b / Ne pas oublier ¦ ", tableOf("| A | B |\n|---|---|\n| Ne pas oublier"))
    }

    // Conformance 52: the pane reads a \| as a | and a \= as an =, a cell keeps them as typed
    @Test
    fun anEscapedPipeIsACharacterOfItsCell() {
        assertEquals("A=a / a \\| b / \\=x", tableOf("| A |\n|---|\n| a \\| b |\n| \\=x |"))
        assertEquals("A=a ¦ B=b / `a|b` ¦ c", tableOf("| A | B |\n|---|---|\n| `a|b` | c |"))
    }

    @Test
    fun aCellIsWhatItHoldsWithoutTheSpacesAroundIt() {
        val text = "|  Pain  |\t1.20 |\n|---|---|\n|   | x |"
        val table = parseNoteeBlocks(text).single() as NoteeBlock.Table

        assertEquals("Pain=pain ¦ 1.20=_1_20 /  ¦ x", tableOf(text))
        assertEquals(listOf("Pain", "1.20"), table.columns.map { text.substring(it.header.start, it.header.end) })
        assertEquals(listOf("", "x"), table.rows.single().cells.map { text.substring(it.start, it.end) })
    }

    // Formulas come with M4: until then a cell that starts with = shows as typed
    @Test
    fun aCellThatStartsWithAnEqualsHoldsAFormula() {
        val table = parseNoteeBlocks("| A | B | C |\n|---|---|---|\n| =qté * prix | \\=x | a = b |").single() as NoteeBlock.Table

        assertEquals(listOf(true, false, false), table.rows.single().cells.map { it.isFormula })
    }

    @Test
    fun aTableCoversItsCaptionItsHeaderAndItsRows() {
        val text = "texte\nTable: t\n| A |\n|---|\n| 1 |\nfin"
        val blocks = parseNoteeBlocks(text)

        assertEquals(listOf("texte", "Table: t\n| A |\n|---|\n| 1 |", "fin"), blocks.map { text.substring(it.start, it.end) })
        assertEquals(text.indexOf("| 1"), (blocks[1] as NoteeBlock.Table).rows.single().start)
    }

    // A table of any width is read without going deeper on the stack for each cell
    @Test
    fun aVeryWideTableWithACaptionIsReadOnASmallStack() {
        val text = "Table: t\n|" + " a |".repeat(5_000) + "\n" + "|---".repeat(5_000) + "|\n" + "| =sum(t.a) ".repeat(5_000)
        var columns = 0
        var footers = 0
        var failure: Throwable? = null
        val thread = Thread(null, {
            try {
                val table = parseNoteeBlocks(text).single() as NoteeBlock.Table
                columns = table.columns.size
                footers = table.rows.count { it.isFooter }
            } catch (t: Throwable) {
                failure = t
            }
        }, "small stack", 256L * 1024)
        thread.start()
        thread.join()

        assertEquals(null, failure)
        assertEquals(5_000, columns)
        assertEquals(1, footers)
    }

    // ---- TABLE: ----

    // Conformance 49: in any case, with spaces before the :, and the name is the slug of the text
    @Test
    fun aTableLineDirectlyAboveAHeaderNamesTheTable() {
        listOf("Table: courses", "Table : courses", "table:\tcourses  ").forEach { line ->
            assertEquals("(courses 'courses') A=a", tableOf("$line\n| A |\n|---|"), line)
        }
        assertEquals("(courses 'Courses (€)') A=a", tableOf("TABLE: Courses (€)\n| A |\n|---|"))
        assertEquals("(liste_des_courses 'Liste des courses !') A=a", tableOf("Table: Liste des courses !\n| A |\n|---|"))
    }

    // Settings are read as the attributes of a directive, and v1 has none. A {…} that holds none is
    // part of the text
    @Test
    fun theSettingsAtTheEndOfATableLineAreLeftOutOfItsText() {
        assertEquals("(courses 'courses') A=a", tableOf("Table : courses {sort=total}\n| A |\n|---|"))
        assertEquals("(courses_2026 'courses {2026}') A=a", tableOf("Table: courses {2026}\n| A |\n|---|"))
    }

    @Test
    fun aTableLineWithoutALetterOrADigitGivesAnUnnamedTable() {
        assertEquals("(? '€') A=a", tableOf("Table: €\n| A |\n|---|"))
        assertEquals("(? '(prix)') A=a", tableOf("Table: (prix)\n| A |\n|---|"))
    }

    @Test
    fun aTableLineThatNamesNothingIsText() {
        listOf("Table:courses", "Table:", "Table:  ", " Table: courses", "Tables: courses", "Table courses").forEach { line ->
            assertEquals(listOf("paragraph", "table"), parseNoteeBlocks("$line\n| A |\n|---|").map { it::class.simpleName!!.lowercase() }, line)
            assertEquals("A=a", tableOf("$line\n| A |\n|---|"), line)
        }
    }

    // Conformance 50: a blank line keeps it apart from the table
    @Test
    fun aTableLineAnywhereElseIsText() {
        val blocks = parseNoteeBlocks("Table: courses\n\n| A |\n|---|")

        assertEquals(listOf("Paragraph", "Blank", "Table"), blocks.map { it::class.simpleName })
        assertEquals(null, (blocks[2] as NoteeBlock.Table).caption)
        assertEquals(listOf("Paragraph"), parseNoteeBlocks("Table: courses").map { it::class.simpleName })
        assertEquals(listOf("Paragraph"), parseNoteeBlocks("Table: courses\n| A |\n|---|---|").map { it::class.simpleName })
    }

    @Test
    fun aTableLineAndItsTableEndTheParagraphAboveThem() {
        assertEquals(listOf("Paragraph", "Table"), parseNoteeBlocks("texte\nTable: t\n| A |\n|---|").map { it::class.simpleName })
        assertEquals(listOf("Paragraph"), parseNoteeBlocks("texte\nTable: t\nsuite").map { it::class.simpleName })
    }

    // ---- THE NAMES OF THE COLUMNS ----

    @Test
    fun aColumnIsNamedByTheSlugOfItsHeader() {
        // The marks around a word are no letters: **Total** is named total too, after the first one
        assertEquals(
            "Article=article ¦ Qté=qté ¦ Prix (€)=prix ¦ Total (€)=total ¦ **Total**=?",
            tableOf("| Article | Qté | Prix (€) | Total (€) | **Total** |\n|---|---|---|---|---|")
        )
        assertEquals(
            "Poste=poste ¦ 2025=_2025 ¦ 2026=_2026 ¦ Écart=écart ¦ Prix unitaire=prix_unitaire",
            tableOf("Poste | 2025 | 2026 | Écart | Prix unitaire\n---|---|---|---|---")
        )
        // The {settings} that end a header are its own part, not its text
        assertEquals("Prix=prix", tableOf("| Prix {width=80} |\n|---|"))
    }

    // Two headers that would have one name keep their (…) part, and one still repeated has no name
    @Test
    fun twoHeadersOfOneNameKeepTheirBrackets() {
        assertEquals("Prix (HT)=prix_ht ¦ Prix (TTC)=prix_ttc", tableOf("| Prix (HT) | Prix (TTC) |\n|---|---|"))
        assertEquals("Prix=prix ¦ Prix (TTC)=prix_ttc", tableOf("| Prix | Prix (TTC) |\n|---|---|"))
        assertEquals("Prix=prix ¦ prix=?", tableOf("| Prix | prix |\n|---|---|"))
    }

    @Test
    fun aHeaderWithoutALetterOrADigitOrAReservedWordHasNoName() {
        assertEquals("Or=? ¦ Not=? ¦ %=? ¦ €=? ¦ ()=? ¦ True=? ¦ in=?", tableOf("| Or | Not | % | € | () | True | in |\n|---|---|---|---|---|---|---|"))
    }

    @Test
    fun theSlugOfATextIsItsLettersAndDigitsInSmallLetters() {
        assertEquals("prix", noteeSlugOf("Prix (€)"))
        assertEquals("prix_ht", noteeSlugOf("Prix (HT)", keepsBrackets = true))
        assertEquals("_2025", noteeSlugOf("2025"))
        assertEquals("qté", noteeSlugOf("Qté"))
        assertEquals("temperature_2m", noteeSlugOf("temperature_2m"))
        assertEquals("a_b", noteeSlugOf("  a -- b  "))
        assertEquals("a", noteeSlugOf("a (b (c) d) (e"))
        assertEquals("", noteeSlugOf("€ %"))
    }

    // ---- TOTALS ROWS ----

    // A row whose cell in a column reads that column of its own table is the total of it: M4 leaves
    // it out of the column, and it shows like any other row, where it is
    @Test
    fun aRowThatReadsItsOwnColumnIsAFooter() {
        assertEquals(
            "(sorties 'sorties') Sortie=sortie ¦ Prix:=prix / Cinéma ¦ 9,50 / Concert ¦  / Σ **Total** ¦ =sum(sorties.prix)",
            tableOf("Table : sorties\n| Sortie | Prix |\n|---|---:|\n| Cinéma | 9,50 |\n| Concert | |\n| **Total** | =sum(sorties.prix) |")
        )
        assertEquals(
            "(t 't') Prix=prix ¦ Part=part / 2 ¦ =prix / sum(t.prix) / 6 ¦ =prix / sum(t.prix) / Σ =sum(t.prix) ¦ ",
            tableOf("Table: t\n| Prix | Part |\n|---|---|\n| 2 | =prix / sum(t.prix) |\n| 6 | =prix / sum(t.prix) |\n| =sum(t.prix) | |")
        )
    }

    @Test
    fun aRowThatReadsItsColumnInAnyCaseOrAfterADollarIsAFooter() {
        listOf("=sum(T.PRIX)", "=SUM( t.prix )", "=sum(\$t.prix) * 2", "=t.prix[0]").forEach { formula ->
            assertTrue(isFooter("Table: t\n| Prix |\n|---|\n| $formula |"), formula)
        }
    }

    @Test
    fun aRowThatReadsAnotherColumnOrAnotherTableOrAStringIsNoFooter() {
        listOf(
            "=sum(t.prix_ht)", "=sum(u.prix)", "=sum(tt.prix)", "=sum(x.t.prix)", "=\"t.prix\"", "=«t.prix»", "=sum(t.prixx)",
            "=t + prix", "=t(prix)", "=2t.prix",
            "sum(t.prix)", "\\=sum(t.prix)",
        ).forEach { formula ->
            assertFalse(isFooter("Table: t\n| Prix |\n|---|\n| $formula |"), formula)
        }
        // An unnamed table, and a column with no name, have no footer
        assertFalse(isFooter("| Prix |\n|---|\n| =sum(t.prix) |"))
        assertFalse(isFooter("Table: t\n| Prix | Prix |\n|---|---|\n| 1 | =sum(t.prix) |"))
    }

    private fun isFooter(text: String) = (parseNoteeBlocks(text).single() as NoteeBlock.Table).rows.single().isFooter

    // ---- WHAT THE EDITOR SAYS ----

    // The hints of the text in a few words: their kind, what they name, and the lines they cover
    private fun hintsOf(text: String): List<String> = noteeEditorHints(text).map { hint ->
        "${hint.kind}${if (hint.args.isEmpty()) "" else hint.args.toString()} '${text.substring(hint.start, hint.end)}'"
    }

    // Conformance 43: the editor names the mismatch
    @Test
    fun aHeaderOverADelimiterRowOfAnotherNumberOfCellsIsHinted() {
        assertEquals(listOf("CellCounts[2, 3] '| A | B |\n|---|---|---|'"), hintsOf("| A | B |\n|---|---|---|"))
        assertEquals(listOf("CellCounts[1, 2] '| A |\n|---|---|'"), hintsOf("Table: t\n| A |\n|---|---|"))
        assertEquals(listOf("CellCounts[2, 1] 'a | b\n---|'"), hintsOf("texte\na | b\n---|\nfin"))
    }

    // Conformance 45
    @Test
    fun aRowKeptApartFromItsTableByABlankLineIsHinted() {
        val table = "| Article | Prix |\n|---|---|\n| Pain | 1.20 |"
        assertEquals(listOf("RowAfterBlankLine '| Café | 6.50 |'"), hintsOf("$table\n\n| Café | 6.50 |"))
        assertEquals(listOf("RowAfterBlankLine 'Café | 6.50'"), hintsOf("$table\n\n\nCafé | 6.50\nfin"))
    }

    // Conformance 50
    @Test
    fun aTableLineKeptApartFromItsTableByABlankLineIsHinted() {
        assertEquals(listOf("CaptionAfterBlankLine 'Table: courses\n\n| A |'"), hintsOf("Table: courses\n\n| A |\n|---|"))
        assertEquals(listOf("CaptionAfterBlankLine 'Table : t\n\n\n| A |'"), hintsOf("texte\nTable : t\n\n\n| A |\n|---|"))
    }

    @Test
    fun whatATableHoldsAsItShouldIsNotHinted() {
        listOf(
            "| A | B |\n|---|---|\n| 1 | 2 |",
            "Table: t\n| A |\n|---|",
            "| citation",
            "texte\n\n| a | b |",
            "| a |\n|---|\n\n| b |\n|---|",
            "| a |\n|---|\n\n> | b |",
            "Table: t\n\ntexte",
            "texte\n\n| A |\n|---|",
            " a | b\n--|",
            "| a |\n|---|\n| b | c |\n|---|---|",
            "Table: t\n---\n| A |\n|---|",
        ).forEach { text -> assertEquals(emptyList(), hintsOf(text), text) }
    }

    @Test
    fun aTableInsideASectionIsHintedToo() {
        assertEquals(listOf("CellCounts[1, 2] '| A |\n|---|---|'"), hintsOf(":::details[A]\n| A |\n|---|---|\n:::"))
        assertEquals(
            listOf("RowAfterBlankLine '| b |'"),
            hintsOf(":::details[A]\n| a |\n|---|\n\n| b |\n:::")
        )
    }

    @Test
    fun tableCellCheckboxParsingMatchesExactBoxSyntax() {
        assertEquals(false, noteeTableCellCheckboxOf("[ ]"))
        assertEquals(false, noteeTableCellCheckboxOf("  [ ]  "))
        assertEquals(true, noteeTableCellCheckboxOf("[x]"))
        assertEquals(true, noteeTableCellCheckboxOf("[X]"))
        assertNull(noteeTableCellCheckboxOf("[ ] done"))
        assertNull(noteeTableCellCheckboxOf("yes"))
        assertNull(noteeTableCellCheckboxOf(""))
    }

    @Test
    fun tableEmbedsAndAttachmentNamesAreExtractedFromTablesIncludingDetails() {
        val coverA = "11111111-1111-4111-8111-111111111111.jpg"
        val coverB = "22222222-2222-4222-8222-222222222222.png"
        val note = """
            Table: arran
            | Cover | Title | Read |
            |---|---|---|
            | ![Elfes T01]($coverA) {bg=blue} | Le Crystal | [ ] {bg=blue} |
            | ![Not local](https://example.com/a.jpg) | Web | [x] |

            :::details[Suite]
            | Cover |
            |---|
            | ![Nains T01]($coverB) |
            :::
        """.trimIndent()

        val embeds = noteeTableEmbedsIn(note)
        assertEquals(listOf(coverA, "https://example.com/a.jpg", coverB), embeds.map { it.dest })
        assertEquals(listOf("Elfes T01", "Not local", "Nains T01"), embeds.map { it.alt })
        assertEquals(setOf(coverA, coverB), attachmentNamesOf(note))
    }
}
