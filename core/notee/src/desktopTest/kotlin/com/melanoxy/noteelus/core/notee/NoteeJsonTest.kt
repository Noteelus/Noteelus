package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

class NoteeJsonTest {

    private class Names(private val values: Map<String, NoteeData>) : NoteeNames() {
        override fun valueOf(name: String) = values[name.lowercase()]
    }

    private fun value(text: String): NoteeData = (readNoteeJson(text) as NoteeJsonResult.Value).data
    private fun unreadable(text: String) = assertEquals(NoteeJsonResult.Unreadable, readNoteeJson(text), text)
    private fun text(text: String) = (value(text) as NoteeData.Text).text
    private fun number(text: String) = (value(text) as NoteeData.Number).value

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
    fun everyKindOfValueIsRead() {
        assertEquals(NoteeData.Bool(true), value("true"))
        assertEquals(NoteeData.Bool(false), value(" false "))
        assertEquals(NoteeData.Empty, value("null"))
        assertEquals(emptyList(), (value("[ ]") as NoteeData.Items).items)
        assertEquals(emptyMap(), (value("{ }") as NoteeData.Record).fields)
        assertEquals(0.4, number("0.4"))
        assertEquals(-12.0, number("-12"))
        assertEquals(1500.0, number("1.5e3"))
        assertEquals(0.015, number("1.5E-2"))
        assertEquals(0.0, number("0"))
        assertEquals(null, (value("12") as NoteeData.Number).typed)
        val record = value("""{"a": [1, "x", {"b": null}], "c": true}""") as NoteeData.Record
        assertEquals(false, record.ignoresCase)
        assertEquals(NoteeData.Bool(true), record.fieldOf("c"))
        assertEquals(null, record.fieldOf("C"))
        val items = (record.fieldOf("a") as NoteeData.Items).items
        assertEquals(3, items.size)
        assertEquals(NoteeData.Text("x"), items[1])
        assertEquals(NoteeData.Empty, (items[2] as NoteeData.Record).fieldOf("b"))
    }

    @Test
    fun stringEscapesAreRead() {
        assertEquals("\" \\ / \b \u000C \n \r \t", text(""""\" \\ \/ \b \f \n \r \t""""))
        assertEquals("Aé€", text(""""Aé€""""))
        assertEquals("😀", text(""""😀""""))
        assertEquals("é€", text("\"é€\""))
        unreadable(""""\x"""")
        unreadable(""""\u12G4"""")
        unreadable(""""\u12"""")
        unreadable("\"a\nb\"")
        unreadable("\"a\tb\"")
        unreadable("\"never closed")
        unreadable("\"a\\")
    }

    // A lone surrogate is kept as the char it is, as the platform's strings hold it
    @Test
    fun aLoneSurrogateIsKept() {
        assertEquals("\uD83D", text(""""\uD83D""""))
        assertEquals("\uDE00x", text(""""\uDE00x""""))
    }

    @Test
    fun aDuplicateKeyLastOneWins() {
        val record = value("""{"a": 1, "b": 2, "a": 3}""") as NoteeData.Record
        assertEquals(NoteeData.Number(3.0), record.fieldOf("a"))
        assertEquals(2, record.fields.size)
    }

    @Test
    fun whatIsNotJsonIsUnreadable() {
        for (bad in listOf(
            "", "  ", "1 2", "{} x", "[] ,", "[1 2]", "[1,]", "[,1]", "{\"a\" 1}", "{\"a\":}", "{\"a\":1,}", "{a:1}",
            "{\"a\":1 \"b\":2}", "01", "-01", "1.", ".5", "+1", "1e", "1e+", "-", "tru", "True", "hello", "nul", "'a'",
            "[", "{", "[1", "{\"a\":1", "]", "}", "1e999", "[1}", "{\"a\":1]", " 1",
        )) unreadable(bad)
    }

    @Test
    fun sixtyFourLevelsAreReadAndMoreAreTooDeep() {
        fun nested(levels: Int) = "[".repeat(levels) + "]".repeat(levels)
        assertTrue(readNoteeJson(nested(64)) is NoteeJsonResult.Value)
        assertEquals(NoteeJsonResult.TooDeep, readNoteeJson(nested(65)))
        // Test 170: a JSON answer nested 100 levels
        assertEquals(NoteeJsonResult.TooDeep, readNoteeJson(nested(100)))
        assertEquals(NoteeJsonResult.TooDeep, readNoteeJson("{\"a\":".repeat(65) + "1" + "}".repeat(65)))
        // Brackets in strings, escaped quotes and closed levels do not count
        assertTrue(readNoteeJson("[" + "\"[\\\"[[[\",".repeat(100) + "1]") is NoteeJsonResult.Value)
        assertTrue(readNoteeJson("[" + "[1],".repeat(100) + "[2]]") is NoteeJsonResult.Value)
    }

    @Test
    fun aHundredThousandLevelsAreTooDeepWithoutACrash() = onASmallStack {
        assertEquals(NoteeJsonResult.TooDeep, readNoteeJson("[".repeat(100_000)))
        assertEquals(NoteeJsonResult.TooDeep, readNoteeJson("{\"a\":".repeat(100_000)))
    }

    @Test
    fun oneMegabyteIsReadAndOneCharMoreIsTooLarge() {
        val atTheLimit = "\"" + "a".repeat(1_048_576 - 2) + "\""
        assertEquals(1_048_576, atTheLimit.length)
        assertTrue(readNoteeJson(atTheLimit) is NoteeJsonResult.Value)
        assertEquals(NoteeJsonResult.TooLarge, readNoteeJson("$atTheLimit "))
        // Too large is told before too deep
        assertEquals(NoteeJsonResult.TooLarge, readNoteeJson("[".repeat(1_048_577)))
    }

    @Test
    fun readingTakesTimeInStepWithTheText() {
        fun timeFor(items: Int): Long {
            val text = (1..items).joinToString(",", "[", "]") { """{"k$it":"v\n$it","n":[1.5,true,null]}""" }
            return measureTime { readNoteeJson(text) }.inWholeMicroseconds
        }
        repeat(3) { timeFor(10_000) }
        val ratio = (1..5).minOf { timeFor(40_000).toDouble() / timeFor(10_000) }
        assertTrue(ratio < 6, "4 times the text takes $ratio times as long")
    }

    // Conformance 153: meteo.rain["1h"]
    @Test
    fun aKeyOfAnAnswerIsReadByAFormula() {
        val names = Names(mapOf("meteo" to value("""{"rain":{"1h":0.4}}""")))
        assertEquals(NoteeData.Number(0.4), readNoteeFormula("""meteo.rain["1h"]""").valueIn(names))
    }

    // Conformance 154: repos.stargazers_count
    @Test
    fun aKeyOfAListOfRecordsGivesAList() {
        val names = Names(mapOf("repos" to value("""[{"stargazers_count":3},{"stargazers_count":5}]""")))
        val list = readNoteeFormula("repos.stargazers_count").valueIn(names) as NoteeData.Items
        assertEquals(listOf(NoteeData.Number(3.0), NoteeData.Number(5.0)), list.items)
    }
}
