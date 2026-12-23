package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// How a line made only of embeds, ![légende](nom.ext), is read (4.14)
class NoteeEmbedTest {

    // The embeds of a line as "alt|dest" with the {…} after them if there is one, or null
    private fun embeds(line: String): List<String>? = readNoteeEmbeds(line)?.map {
        "${it.alt}|${it.dest}" + (it.attributes ?: "")
    }

    @Test
    fun oneEmbedIsReadWithItsAltAndItsDestination() {
        assertEquals(listOf("a|a.jpg"), embeds("![a](a.jpg)"))
        assertEquals(listOf("|a.jpg"), embeds("![](a.jpg)"))
    }

    @Test
    fun embedsSeparatedBySpacesAreReadInOrder() {
        assertEquals(listOf("a|a.jpg", "b|b.png"), embeds("![a](a.jpg) ![b](b.png)"))
        assertEquals(listOf("a|a.jpg", "b|b.png"), embeds("  ![a](a.jpg)\t  ![b](b.png) "))
        assertEquals(listOf("a|a.jpg", "b|b.png"), embeds("![a](a.jpg)![b](b.png)"))
    }

    @Test
    fun theAttributesAfterAnEmbedAreKeptAsTyped() {
        assertEquals(listOf("a|a.jpg{width=50%}"), embeds("![a](a.jpg){width=50%}"))
        assertEquals(listOf("a|a.jpg{ t=\"x}y\" }", "b|b.jpg"), embeds("![a](a.jpg){ t=\"x}y\" } ![b](b.jpg)"))
    }

    @Test
    fun bracesThatAreNoAttributesMakeTheLineText() {
        assertNull(embeds("![a](a.jpg){t=\"x}"))
        assertNull(embeds("![a](a.jpg){width=50%"))
        assertNull(embeds("![a](a.jpg){!!}"))
        assertNull(embeds("![a](a.jpg) {width=50%}"))
    }

    @Test
    fun aLineWithAnythingElseIsNotMadeOfEmbeds() {
        assertNull(embeds(""))
        assertNull(embeds("   "))
        assertNull(embeds("text ![a](a.jpg)"))
        assertNull(embeds("![a](a.jpg) text"))
        assertNull(embeds("[a](a.jpg)"))
    }

    @Test
    fun anEmbedThatDoesNotCloseIsNotAnEmbed() {
        assertNull(embeds("![a(a.jpg)"))
        assertNull(embeds("![a](a.jpg"))
        assertNull(embeds("![a] (a.jpg)"))
        assertNull(embeds("![a](a b.jpg)"))
        assertNull(embeds("![a]()"))
    }

    @Test
    fun anEscapeInTheAltShowsTheMarkAsTyped() {
        assertEquals(listOf("a]b|a.jpg"), embeds("![a\\]b](a.jpg)"))
        assertEquals(listOf("a\\b|a.jpg"), embeds("![a\\b](a.jpg)"))
    }

    @Test
    fun parenthesesInTheDestinationMustBalance() {
        assertEquals(listOf("a|a(1).jpg"), embeds("![a](a(1).jpg)"))
        assertNull(embeds("![a](a(1.jpg)"))
    }

    // A long line of unclosed starts is read in a time that grows with its length
    @Test
    fun aLongLineOfStartsIsReadQuickly() {
        val line = "![a](".repeat(50_000)
        val start = System.nanoTime()
        assertNull(embeds(line))
        assertEquals(true, (System.nanoTime() - start) / 1_000_000 < 2_000)
    }

}
