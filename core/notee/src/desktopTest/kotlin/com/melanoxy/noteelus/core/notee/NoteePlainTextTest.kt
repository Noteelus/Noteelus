package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A text read in a picture is written as what the picture says, whatever marks it holds
class NoteePlainTextTest {

    private fun assertShownAsItIs(text: String) {
        val source = noteePlainTextSource(text) ?: error("nothing is written for « $text »")
        assertTrue(readsAsNoteeParagraphs(source), "paragraphs only for « $text »: $source")
        val shown = parseNoteeInline(source)
        assertEquals(text, shown.text, "what the note shows")
        assertTrue(shown.styleKinds().all { it.isEmpty() }, "no style for « $text »: $source")
    }

    @Test
    fun everyLineShowsAsThePictureSaysIt() {
        listOf(
            "Facture n° 118", "# 12", "## Total", "* pain", "- lait", "+ sel", "1. Farine", "2) Eau", "- [ ] À faire", "> citation",
            "---", "***", "===", "```", "```kotlin", ":::", "::: details", "| Prix | 12 € |", "|---|---|", "a_b_c", "_total_", "**Total** : 12 €",
            "~~barré~~", "`code`", "[lien](https://exemple.fr)", "![image](a.png)", "\$total", "{{total}}", "=1+2", "C:\\Temp\\#1", "a -> b", "x^2^ H~2~O",
            "[ ] case", "<b>gras</b>", "@marie #courses", "*", "#", ">", "|", "\\", "发票 118 总计", "Счёт № 118", "Toplam: 12 ₺",
        ).forEach(::assertShownAsItIs)
    }

    @Test
    fun theLinesOfAPageStayLinesAndItsMarksNeverPairAcrossThem() {
        assertShownAsItIs("Liste\n* pain\n* lait\n\n# 2\n1. Farine *\n2. Eau * 3")
        assertShownAsItIs("| Article | Prix |\n|---|---|\n| Pain | 1,20 |")
        assertShownAsItIs("```\ncode\n```\nTotal")
        assertShownAsItIs("**gras\nsuite**")
        assertShownAsItIs("Titre\n===\nSous-titre\n---")
    }

    private fun under(text: String, paragraph: String, line: String): String? {
        val start = text.indexOf(paragraph)
        val edit = noteeParagraphsUnderLineEdit(text, start until start + paragraph.length, text.indexOf(line) + line.length, "Lu\nici") ?: return null
        return text.replaceRange(edit.start, edit.end, edit.text)
    }

    @Test
    fun theTextGoesUnderThePictureAndWhatFollowsItStays() {
        val a = "![a](a.png)"
        assertEquals("$a\n\nLu\nici", under(a, a, a))
        assertEquals("Avant\n\n$a\n\nLu\nici\n\nFin", under("Avant\n\n$a\n\nFin", a, a))
        assertEquals("Avant\n$a\n\nLu\nici\n\nSuite\n\nFin", under("Avant\n$a\nSuite\n\nFin", "Avant\n$a\nSuite", a))
        assertEquals("$a\r\n\r\nLu\nici\r\n\r\nSuite", under("$a\r\nSuite", "$a\r\nSuite", a))
        assertEquals(":::details[Reçu]\n$a\n\nLu\nici\n\n:::", under(":::details[Reçu]\n$a\n:::", a, a))
        assertNull(under("$a\n\nFin", a.dropLast(1), a), "a range that is no block of the note")
    }
}
