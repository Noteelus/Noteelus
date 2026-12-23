package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoteeNoteValuesTest {

    private val referenceTable = """
        ::var[Budget (€)]{budget=80}
        Table: courses
        | Article | Qté | Prix (€) | Total (€)   |
        |---------|----:|---------:|------------:|
        | Pâtes   | 2   | 1.20     | =qté * prix |
        | Café    | 1   | 6.50     | =qté * prix |
        | Fruits  | 3   | 2.10     | =qté * prix |

        ::var-hide{reste=${'$'}{budget - sum(courses.total)}}
    """.trimIndent()

    private fun shown(value: NoteeData?): String = when (value) {
        null -> "null"
        is NoteeData.Number -> noteeShownNumber(value)
        is NoteeData.Bool -> if (value.value) "yes" else "no"
        is NoteeData.Text -> "'${value.text}'"
        is NoteeData.Items -> value.items.joinToString(", ", "[", "]") { shown(it) }
        is NoteeData.Record -> "{…}"
        NoteeData.Empty -> ""
        NoteeData.Waiting -> "…"
        is NoteeData.Error -> "${value.problem.code}${value.args}"
    }

    private fun valuesOf(text: String) = parseNoteeBlocks(text).let { noteeValuesOf(it) to it }

    // Each cell of the table, row by row
    private fun cellsOf(text: String, table: Int = 0): List<List<String>> {
        val (values, blocks) = valuesOf(text)
        val block = blocks.filterIsInstance<NoteeBlock.Table>()[table]
        return block.rows.mapIndexed { row, cells -> cells.cells.indices.map { shown(values.valueOfCell(block, row, it)) } }
    }

    private fun fieldsOf(text: String): List<String> {
        val (values, blocks) = valuesOf(text)
        return blocks.filterIsInstance<NoteeBlock.Directive>().map { shown(values.valueOfField(it)) }
    }

    @Test
    fun theReferenceTableIsComputed() {
        val (values, _) = valuesOf(referenceTable)

        assertEquals(
            listOf(listOf("'Pâtes'", "2", "1,20", "2,40"), listOf("'Café'", "1", "6,50", "6,50"), listOf("'Fruits'", "3", "2,10", "6,30")),
            cellsOf(referenceTable)
        )
        assertEquals(listOf("15,20", "64,80", "21,60", "160"), listOf("sum(courses.total)", "reste", "reste / 3", "\$budget * 2").map { shown(values.valueOfFormula(it)) })
        assertEquals("['Pâtes', 'Café', 'Fruits']", shown(values.valueOfFormula("courses.article")))
        assertEquals(listOf("80", "64,80"), fieldsOf(referenceTable))
    }

    @Test
    fun aCellThatIsNoNumberGivesItsTotalAChip() {
        val text = "Table: t\n| Qté | Prix | Total |\n|---|---|---|\n| 2 | 1.20 € | =qté * prix |\n| 1 | | =qté * prix |\n| 1 | 1,5 | =qté * prix |"

        assertEquals(
            listOf(listOf("2", "'1.20 €'", "#TYPE[1.20 €, €]"), listOf("1", "", ""), listOf("1", "1,5", "1,50")),
            cellsOf(text)
        )
        // An empty price is left out of the sum, a chip is not
        assertEquals("#TYPE[1.20 €, €]", shown(valuesOf(text).first.valueOfFormula("sum(t.total)")))
        assertEquals("1,50", shown(valuesOf(text.replace("1.20 €", "")).first.valueOfFormula("sum(t.total)")))
    }

    // A footer reads the column it is in; it is left out of that column, and computed after it
    @Test
    fun aFooterShowsTheTotalOfItsColumnAndIsNotInIt() {
        val text = "Table: t\n| Article | Prix | Part |\n|---|---|---|\n| a | 2 | =prix / sum(t.prix) |\n| b | 6 | =prix / sum(t.prix) |\n| **Total** | =sum(t.prix) | |"

        assertEquals(listOf(listOf("'a'", "2", "0,25"), listOf("'b'", "6", "0,75"), listOf("'**Total**'", "8", "")), cellsOf(text))
        assertEquals("[2, 6]", shown(valuesOf(text).first.valueOfFormula("t.prix")))
    }

    // In a cell, a column of its row comes before a field of that name
    @Test
    fun aCellReadsTheColumnsOfItsRowFirst() {
        assertEquals(listOf(listOf("2", "4")), cellsOf("::var{prix=100}\nTable: t\n| Prix | Double |\n|---|---|\n| 2 | =prix * 2 |"))
    }

    // The headers 2025 and 2026 are the columns _2025 and _2026: 2026 - 2025 is a subtraction
    @Test
    fun aColumnIsReadByItsNameAndANumberIsANumber() {
        val text = "Table: b\n| Poste | 2025 | 2026 | Écart | Prix (HT) | Prix (TTC) |\n|---|---|---|---|---|---|\n| Loyer | 10 | 12 | =_2026 - _2025 + (2026 - 2025) | 1 | =prix_ht * 1.2 |"

        assertEquals(listOf(listOf("'Loyer'", "10", "12", "3", "1", "1,20")), cellsOf(text))
    }

    @Test
    fun fieldsTakeTheTypeTheyAreWrittenWith() {
        val text = "::var{a=12,50}\n::var{b=\"80\"}\n::var{c=True}\n::var-int{d=4}\n::var{e=}\n::var{f=06000}\n::var-num{g=abc}\n::var{h=\${a * 2}}\n::var{i=\${b + 1}}"

        assertEquals(listOf("12,50", "'80'", "yes", "4", "", "'06000'", "'abc'", "25", "#TYPE[80]"), fieldsOf(text))
    }

    @Test
    fun valuesThatReadEachOtherAreACycle() {
        assertEquals(listOf("#CYCLE[]", "#CYCLE[]", "#CYCLE[]", "1"), fieldsOf("::var{a=\${b + 1}}\n::var{b=\${a + 1}}\n::var{c=\${c}}\n::var{d=1}"))
        assertEquals(listOf(listOf("#CYCLE[]", "#CYCLE[]")), cellsOf("Table: t\n| A | B |\n|---|---|\n| =b | =a |"))
    }

    // The order is found without calling itself for each field: a chain of 10,000 fields is
    // computed on a small stack
    @Test
    fun aChainOf10000FieldsIsComputedWithoutACrash() {
        val text = (listOf("::var{f0=1}") + (1 until 10_000).map { "::var{f$it=\${f${it - 1} + 1}}" }).joinToString("\n")
        var last = ""
        var failure: Throwable? = null
        val thread = Thread(null, {
            try {
                last = shown(noteeValuesOf(parseNoteeBlocks(text)).valueOfFormula("f9999"))
            } catch (t: Throwable) {
                failure = t
            }
        }, "small stack", 256L * 1024)
        thread.start()
        thread.join()
        failure?.let { throw it }
        assertEquals("10000", last)
    }

    // Every cell of a table, as the pane shows them, in a time that grows with the rows: a cell is
    // found by where its table starts, and a column by its name, without going through the table
    @Test
    fun theCellsOfATableAreComputedInATimeThatGrowsWithItsRows() {
        fun tableOf(rows: Int) = "Table: t\n| A | B | C |\n|---|---|---|\n" + (1..rows).joinToString("\n") { "| $it | =a * 2 | =b / sum(t.b) |" }
        fun timeFor(rows: Int): Long {
            val text = tableOf(rows)
            val blocks = parseNoteeBlocks(text)
            val table = blocks.filterIsInstance<NoteeBlock.Table>().single()
            return kotlin.time.measureTime {
                val values = noteeValuesOf(blocks)
                table.rows.indices.forEach { row -> repeat(3) { values.valueOfCell(table, row, it) } }
            }.inWholeMicroseconds
        }
        repeat(3) { timeFor(2_000) }
        val ratio = (1..5).minOf { timeFor(8_000).toDouble() / timeFor(2_000) }
        assertTrue(ratio < 5.5, "4 times as many rows take $ratio times as long")
    }

    // One namespace per note, in any case: the second definition names nothing and is marked
    @Test
    fun aNameDefinedTwiceNamesTheFirstDefinition() {
        val text = "::var{budget=80}\n::var{Budget=90}\nTable: budget\n| a |\n|---|\n| 1 |"
        val (values, _) = valuesOf(text)

        assertEquals("80", shown(values.valueOfFormula("BUDGET")))
        assertEquals(setOf(text.indexOf("::var{Budget"), text.indexOf("Table:")), values.definedTwice)
    }

    // An api names its last answer on this device, and before any, « … », which what reads it
    // waits for too (171). Its name is one of the note's
    @Test
    fun anApiNamesItsAnswerOrWaitsForIt() {
        val text = "```api meteo\nGET https://api.open-meteo.com/v1/forecast\n```\n::var{chaud=\${meteo.current.t > 20}}\n::var{meteo=1}"
        val blocks = parseNoteeBlocks(text)
        val before = noteeValuesOf(blocks)
        val answer = NoteeData.Record(mapOf("current" to NoteeData.Record(mapOf("t" to NoteeData.Number(21.5)), ignoresCase = false)), ignoresCase = false)
        val after = noteeValuesOf(blocks) { name -> answer.takeIf { name == "meteo" } }

        assertEquals(listOf("…", "…", "…"), listOf("meteo.current.t", "chaud", "meteo.current.t * 2 + 1").map { shown(before.valueOfFormula(it)) })
        assertEquals(listOf("21,50", "yes"), listOf("meteo.current.t", "chaud").map { shown(after.valueOfFormula(it)) })
        assertEquals(setOf(text.indexOf("::var{meteo")), before.definedTwice)
    }

    // Inside a section, as anywhere else
    @Test
    fun theFieldsOfASectionAreValuesOfTheNote() {
        val (values, _) = valuesOf(":::details[A]\n::var{a=2}\n:::\n::var{b=\${a * 3}}")

        assertEquals("6", shown(values.valueOfFormula("b")))
        assertEquals("#NOM?[inconnu]", shown(values.valueOfFormula("inconnu")))
    }
}
