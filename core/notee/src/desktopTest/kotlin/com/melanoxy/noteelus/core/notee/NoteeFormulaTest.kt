package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

class NoteeFormulaTest {

    // Values by name, and the columns of tables as table.column, all in small letters
    private class Names(
        private val values: Map<String, NoteeData> = emptyMap(),
        private val columns: Map<String, NoteeData> = emptyMap(),
    ) : NoteeNames() {
        override fun valueOf(name: String) = values[name.lowercase()]
        override fun columnOf(table: String, column: String) = columns["${table.lowercase()}.${column.lowercase()}"]
    }

    private fun number(value: Double) = NoteeData.Number(value)
    private fun list(vararg items: NoteeData) = NoteeData.Items(items.toList())
    private fun numbers(vararg items: Double) = NoteeData.Items(items.map { NoteeData.Number(it) })

    // What the formula gives, in a few words: a number as the pane shows it, yes or no, a text in
    // quotes, a list in [ ], nothing for empty, and a chip as its code and what it names
    private fun shown(value: NoteeData): String = when (value) {
        is NoteeData.Number -> noteeShownNumber(value)
        is NoteeData.Bool -> if (value.value) "yes" else "no"
        is NoteeData.Text -> "'${value.text}'"
        is NoteeData.Items -> value.items.joinToString(", ", "[", "]") { shown(it) }
        is NoteeData.Record -> "{…}"
        NoteeData.Empty -> ""
        NoteeData.Waiting -> "…"
        is NoteeData.Error -> "${value.problem.code} ${value.problem}${value.args}"
    }

    private fun shown(source: String, names: NoteeNames = Names()) = shown(readNoteeFormula(source).valueIn(names))

    private fun onASmallStack(block: () -> Unit) {
        var failure: Throwable? = null
        val thread = Thread(null, {
            try {
                block()
            } catch (t: Throwable) {
                failure = t
            }
        }, "small stack", 256L * 1024)
        thread.start()
        thread.join()
        failure?.let { throw it }
    }

    @Test
    fun operatorsHoldTheirSidesAsTheGrammarSays() {
        assertEquals(
            listOf("-4", "512", "7", "9", "5", "-6", "yes", "yes", "3", "0,50", "yes", "no"),
            listOf(
                "-2^2", "2^3^2", "1 + 2 * 3", "(1 + 2) * 3", "10 - 2 - 3", "2 * -3", "not 1 == 2", "1 < 2 and 2 < 3 or false",
                "7 % 4", "2^-1", "1 <= 1", "NOT true"
            ).map { shown(it) }
        )
    }

    @Test
    fun aFormulaThatCannotBeComputedGivesItsChip() {
        assertEquals(
            listOf(
                "#DIV/0 DivisionByZero[]", "#DIV/0 DivisionByZero[]", "#NOM? UnknownFunction[unknownfn]", "#NOM? UnknownName[budjet]",
                "#SYNTAX Unreadable[<]", "#SYNTAX NeverClosed[(]", "#SYNTAX NeverClosed[[]", "#SYNTAX NeverClosed[\"]",
                "#SYNTAX Unreadable[]", "#SYNTAX Unreadable[mod]", "#SYNTAX Unreadable[2t]", "#SYNTAX Unreadable[=]",
                "#SYNTAX Unreadable[if(]", "#SYNTAX Unreadable[abs(]", "#SYNTAX Unreadable[,]", "#SYNTAX Unreadable[)]"
            ),
            listOf(
                "1/0", "5 % 0", "unknownfn(1)", "budjet", "1 < 2 < 3", "(1", "[1, 2", "\"a", "", "mod", "2t", "a = 1",
                "if(1 == 1, 2)", "abs(1, 2)", "1, 5", "1)"
            ).map { shown(it) }
        )
    }

    // A , between two digits is a comma written for a point, never two numbers
    @Test
    fun aDecimalCommaIsAChip() {
        assertEquals(
            listOf("#SYNTAX DecimalComma[1,2]", "#SYNTAX DecimalComma[1,5]", "#SYNTAX DecimalComma[8,12]", "[8, 12, 16]", "yes"),
            listOf("round(total * 1,2)", "max([1,5, 2])", "[8,12,16]", "[8, 12, 16]", "[1, 5] == [1, 5]").map { shown(it) }
        )
    }

    // if, and and or compute only the side they need
    @Test
    fun ifAndAndOrComputeOnlyWhatTheyNeed() {
        val names = Names(mapOf("nb" to number(0.0), "total" to number(10.0), "fait" to NoteeData.Bool(true)))

        assertEquals(
            listOf("0", "no", "yes", "#TYPE NotYesOrNo[0]", "#TYPE NotYesOrNo[0]", "#TYPE NotYesOrNo[1]", "#TYPE NotYesOrNo[0]", "2"),
            listOf(
                "if(nb == 0, 0, total / nb)", "nb != 0 and total / nb > 1", "nb == 0 or total / nb > 1", "if(nb, 1, 2)",
                "nb and fait", "fait and 1", "not nb", "if(fait, 2, 1/0)"
            ).map { shown(it, names) }
        )
    }

    // Strings in any of the quotes of 4.1, names and functions and words in any case, and a $
    // before a name left out
    @Test
    fun stringsCasesAndDollarsReadAsTheNoteWritesThem() {
        val names = Names(mapOf("fait" to NoteeData.Bool(false), "budget" to number(80.0)))

        assertEquals(
            listOf("'}'", "'x'", "'non'", "3", "yes", "160", "160", "'A\"B'", "'ÉTÉ'", "'été'"),
            listOf(
                "if(not fait, \"}\", \"\")", "if(fait, «}», “x”)", "if(fait, ”oui”, ”non”)", "SUM([1, 2])", "TRUE",
                "\$budget * 2", "BUDGET * 2", "\"A\\\"B\"", "upper(\"été\")", "lower(\"ÉTÉ\")"
            ).map { shown(it, names) }
        )
    }

    @Test
    fun listsColumnsAndKeysAreRead() {
        val prices = numbers(2.4, 6.5, 6.3)
        val meteo = NoteeData.Record(mapOf("rain" to NoteeData.Record(mapOf("1h" to number(0.4)), ignoresCase = false)), ignoresCase = false)
        val x = NoteeData.Record(mapOf("current-weather" to NoteeData.Text("soleil")), ignoresCase = false)
        val repos = list(
            NoteeData.Record(mapOf("stargazers_count" to number(3.0)), ignoresCase = false),
            NoteeData.Record(mapOf("stargazers_count" to number(5.0)), ignoresCase = false),
        )
        val names = Names(
            mapOf("meteo" to meteo, "x" to x, "repos" to repos, "a" to list(number(1.0), NoteeData.Empty, number(3.0))),
            mapOf("courses.total" to prices),
        )

        assertEquals(
            listOf(
                "[2,40, 6,50, 6,30]", "15,20", "0,40", "'soleil'", "[3, 5]", "8", "1", "#NOM? UnknownName[[5]]", "3", "2", "4", "2",
                "1", "3", "#NOM? UnknownName[Rain]", "#NOM? UnknownName[budget]"
            ),
            listOf(
                "courses.total", "sum(Courses.Total)", "meteo.rain[\"1h\"]", "x[\"current-weather\"]", "repos.stargazers_count",
                "sum(repos.stargazers_count)", "a[0]", "a[5]", "len(a)", "count(a)", "sum(a)", "avg(a)", "min(a)", "max(a)",
                "meteo.Rain", "budget.total"
            ).map { shown(it, names) }
        )
    }

    // Empty gives empty, and text in arithmetic a #TYPE chip that names it
    @Test
    fun emptyAndTextInArithmetic() {
        val names = Names(mapOf("vide" to NoteeData.Empty, "prix" to NoteeData.Text("1.20 €"), "nom" to NoteeData.Text("Paul")))

        assertEquals(
            listOf("", "", "#TYPE NotANumberWithAUnit[1.20 €, €]", "#TYPE NotANumber[Paul]", "no", "yes", "0", "", "2", "#TYPE NotANumber[Paul]"),
            listOf(
                "vide * 2", "-vide", "prix * 2", "nom + 1", "nom == \"paul\"", "nom == \"Paul\"", "sum([vide])", "avg([vide])",
                "count([nom, 1, vide])", "sum([nom, 1])"
            )
                .map { shown(it, names) }
        )
    }

    // What reads an api not answered yet waits for it too, whatever reads it
    @Test
    fun aValueThatWaitsMakesWhatReadsItWait() {
        val names = Names(mapOf("w" to NoteeData.Waiting, "fait" to NoteeData.Bool(true)))

        assertEquals(
            List(10) { "…" },
            listOf("w + 1", "-w", "not w", "w and fait", "fait and w", "if(w, 1, 2)", "sum([w, 1])", "round(w)", "w.x", "w[0]").map { shown(it, names) }
        )
        assertEquals("1", shown("if(fait, 1, w)", names))
    }

    // 4.7: whole, all decimals from 3 to 6, otherwise 2, and n for round(x, n)
    @Test
    fun aComputedNumberShowsWithADecimalComma() {
        assertEquals(
            listOf("0,055", "11,40", "45,7797", "0,33", "0,30", "1200", "6,30", "0,667", "3", "-3", "0,00001", "-4", "64,80"),
            listOf(
                "0.055", "11.4", "45.7797", "1/3", "0.1 + 0.2", "1200", "2.1 * 3", "round(2/3, 3)", "round(2.5)", "round(-2.5)",
                "0.00001", "-4", "80 - 15.2"
            ).map { shown(it) }
        )
        assertEquals("1,20", noteeShownNumber(NoteeData.Number(1.2, typed = "1.20")))
    }

    // Past 64 levels, a formula is too deep to read, on a stack as small as a thread of a phone
    @Test
    fun aFormulaPast64LevelsIsTooDeepWithoutACrash() = onASmallStack {
        val deep = listOf(
            "(".repeat(3000) + "1" + ")".repeat(3000), "not ".repeat(3000) + "true", "[".repeat(3000), "2^".repeat(3000) + "2",
            "-".repeat(3000) + "1", "abs(".repeat(3000) + "1" + ")".repeat(3000), "a[".repeat(3000) + "0" + "]".repeat(3000),
        )
        deep.forEach { assertEquals("#SYNTAX TooDeep[]", shown(it), it.take(20)) }

        assertEquals("1", shown("(".repeat(64) + "1" + ")".repeat(64)))
        assertEquals("#SYNTAX TooDeep[]", shown("(".repeat(65) + "1" + ")".repeat(65)))
    }

    // A long formula is read and computed in one pass, however many terms it has
    @Test
    fun aLongFormulaIsComputedWithoutACrash() = onASmallStack {
        assertEquals("10000", shown(List(10_000) { "1" }.joinToString(" + ")))
        assertEquals("yes", shown(List(10_000) { "true" }.joinToString(" and ")))
        assertEquals("[${List(10_000) { "1" }.joinToString(", ")}]", shown(List(10_000) { "1" }.joinToString(", ", "[", "]")))
    }

    // Each row that reads sum(t.prix) finds the sum computed once for the column
    @Test
    fun aFunctionOfAColumnIsComputedOnceForAllRows() {
        fun timeFor(rows: Int): Long {
            val names = Names(mapOf("prix" to number(1.0)), mapOf("t.prix" to NoteeData.Items(List(rows) { number(1.0) })))
            val formula = readNoteeFormula("prix / sum(t.prix)")
            return measureTime { repeat(rows) { formula.valueIn(names) } }.inWholeMicroseconds
        }
        repeat(3) { timeFor(20_000) }
        val ratio = (1..5).minOf { timeFor(80_000).toDouble() / timeFor(20_000) }
        assertTrue(ratio < 8, "4 times as many rows take $ratio times as long")
    }

    @Test
    fun sumCountsBooleansAndTableCheckboxesWhileCountTalliesAll() {
        assertEquals("2", shown("sum([true, false, true])"))
        assertEquals("2", shown("count([true, false])"))
        assertEquals("#TYPE NotANumber[true]", shown("avg([true, false])"))

        val note = """
            Table: arran
            | Tome | Lu |
            |---|:---:|
            | T01 | [x] |
            | T02 | [ ] |
            | T03 | [X] |
            | **Total** | =sum(arran.lu) |
        """.trimIndent()
        val blocks = parseNoteeBlocks(note)
        val table = blocks.single() as NoteeBlock.Table
        val values = noteeValuesOf(blocks)
        assertEquals("2", noteeShownNumber(values.valueOfCell(table, 3, 1) as NoteeData.Number))
        assertEquals("3", noteeShownNumber(values.valueOfFormula("count(arran.lu)") as NoteeData.Number))
        assertEquals("2", noteeShownNumber(values.valueOfFormula("sum(arran.lu)") as NoteeData.Number))
    }
}
