package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The writes of a gallery's pictures (docs/design/pane-pictures.md): the note's exact text after
// a picture is added beside another, deleted, taken out, or joins a gallery
class NoteeGalleryTest {

    // Every embed of the note, in order, from its ![ to the end of its {…}
    private fun spansOf(note: String): List<IntRange> {
        val spans = mutableListOf<IntRange>()
        var start = 0
        while (start <= note.length) {
            var end = start
            while (!isNoteeLineEnd(note, end)) end++
            noteeEmbedSpansOf(note.substring(start, end))?.forEach { spans += (start + it.start) until (start + it.end) }
            if (end >= note.length) break
            start = end + if (note.startsWith("\r\n", end)) 2 else 1
        }
        return spans
    }

    private fun spansOf(note: String, vararg names: String): List<IntRange> =
        spansOf(note).filter { span -> names.any { note.substring(span).contains("($it)") } }

    // ---- ADDED BESIDE ----

    @Test
    fun picturesAddedBesideOneGoOnItsLineAfterIt() {
        val note = "![a](a.png)\n![b](b.png)"
        assertEquals("![a](a.png) ![n](n.png) ![m](m.png)\n![b](b.png)", noteeGalleryWithAdded(note, spansOf(note), 0, listOf("![n](n.png)", "![m](m.png)")))
        assertEquals("![a](a.png)\n![b](b.png){rot=90} ![n](n.png)", noteeGalleryWithAdded("![a](a.png)\n![b](b.png){rot=90}", spansOf("![a](a.png)\n![b](b.png){rot=90}"), 1, listOf("![n](n.png)")))
    }

    // A picture alone and the new one become a gallery: its w and align stay on it, the first
    @Test
    fun aPictureAloneAndTheNewOnesBecomeAGallery() {
        val note = "Avant\n\n![a](a.png){w=50% align=center}\n\nAprès"
        assertEquals("Avant\n\n![a](a.png){w=50% align=center} ![n](n.png)\n\nAprès", noteeGalleryWithAdded(note, spansOf(note), 0, listOf("![n](n.png)")))
    }

    // ---- DELETED ----

    @Test
    fun aPictureDeletedLeavesTheOthersAsTyped() {
        val note = "![a](a.png)\n![b](b.png){crop=0,0,50,50}\n![c](c.png)"
        assertEquals("![a](a.png)\n![c](c.png)", noteeGalleryWithout(note, spansOf(note), 1))
        assertEquals("![a](a.png)\n![b](b.png){crop=0,0,50,50}", noteeGalleryWithout(note, spansOf(note), 2))
        assertEquals("![a](a.png)", noteeGalleryWithout("![a](a.png) ![b](b.png)", spansOf("![a](a.png) ![b](b.png)"), 1))
    }

    // The first picture goes: its w and align are the gallery's, the next one takes them
    @Test
    fun theFirstPictureDeletedLeavesTheGallerysSizeToTheNext() {
        val note = "Avant\n\n![a](a.png){w=50% align=center crop=0,0,50,50}\n![b](b.png){rot=90}\n\nAprès"
        assertEquals("Avant\n\n![b](b.png){rot=90 w=50% align=center}\n\nAprès", noteeGalleryWithout(note, spansOf(note), 0))
        val oneLine = "![a](a.png){w=50%} ![b](b.png)"
        assertEquals("![b](b.png){w=50%}", noteeGalleryWithout(oneLine, spansOf(oneLine), 0))
    }

    // ---- TAKEN OUT ----

    @Test
    fun aPictureTakenOutGoesAloneUnderTheGallery() {
        val note = "Avant\n\n![a](a.png){w=80%}\n![b](b.png){crop=0,0,50,50}\n![c](c.png)\n\nAprès"
        assertEquals("Avant\n\n![a](a.png){w=80%}\n![c](c.png)\n\n![b](b.png){crop=0,0,50,50}\n\nAprès", noteeGalleryWithTakenOut(note, spansOf(note), 1, above = false))
        assertEquals("Avant\n\n![b](b.png){crop=0,0,50,50}\n\n![a](a.png){w=80%}\n![c](c.png)\n\nAprès", noteeGalleryWithTakenOut(note, spansOf(note), 1, above = true))
    }

    // The first one taken out leaves w and align to the gallery, and goes without them
    @Test
    fun theFirstPictureTakenOutLeavesTheGallerysSize() {
        val note = "![a](a.png){w=80% rot=90}\n![b](b.png)"
        assertEquals("![b](b.png){w=80%}\n\n![a](a.png){rot=90}", noteeGalleryWithTakenOut(note, spansOf(note), 0, above = false))
        assertEquals("![a](a.png){rot=90}\n\n![b](b.png){w=80%}", noteeGalleryWithTakenOut(note, spansOf(note), 0, above = true))
    }

    // A gallery in a paragraph with text around it: the picture stays apart from the text too
    @Test
    fun aPictureTakenOutOfAGalleryAmongTextStaysApartFromIt() {
        val note = "Avant\n![a](a.png)\n![b](b.png)\nAprès"
        assertEquals("Avant\n![b](b.png)\n\n![a](a.png)\n\nAprès", noteeGalleryWithTakenOut(note, spansOf(note), 0, above = false))
        assertEquals("Avant\n\n![b](b.png)\n\n![a](a.png)\nAprès", noteeGalleryWithTakenOut(note, spansOf(note), 1, above = true))
        val oneLine = "![a](a.png) ![b](b.png)"
        assertEquals("![a](a.png)\n\n![b](b.png)", noteeGalleryWithTakenOut(oneLine, spansOf(oneLine), 1, above = false))
    }

    @Test
    fun aPictureAloneIsNoGalleryToLeave() {
        assertNull(noteeGalleryWithTakenOut("![a](a.png)", spansOf("![a](a.png)"), 0, above = false))
    }

    // ---- JOINED ----

    @Test
    fun aPictureAloneJoinsAGalleryAtTheRankItIsDroppedAt() {
        val note = "![a](a.png)\n![b](b.png)\n\nTexte\n\n![x](x.png){crop=10,10,50,50}"
        val gallery = spansOf(note, "a.png", "b.png")
        val x = spansOf(note, "x.png").single()
        assertEquals("![a](a.png)\n![b](b.png) ![x](x.png){crop=10,10,50,50}\n\nTexte", noteeGalleryWithJoined(note, x, gallery, 2))
        assertEquals("![a](a.png)\n![x](x.png){crop=10,10,50,50} ![b](b.png)\n\nTexte", noteeGalleryWithJoined(note, x, gallery, 1))
    }

    // First, it takes the gallery's w and align, its own going with it
    @Test
    fun aPictureThatJoinsFirstTakesTheGallerysSize() {
        val note = "![x](x.png){w=30% rot=90}\n\nTexte\n\n![a](a.png){w=80% align=right}\n![b](b.png)"
        val gallery = spansOf(note, "a.png", "b.png")
        val x = spansOf(note, "x.png").single()
        assertEquals("Texte\n\n![x](x.png){rot=90 w=80% align=right} ![a](a.png)\n![b](b.png)", noteeGalleryWithJoined(note, x, gallery, 0))
    }

    @Test
    fun aPictureOfTheGalleryCannotJoinIt() {
        val note = "![a](a.png)\n![b](b.png)"
        assertNull(noteeGalleryWithJoined(note, spansOf(note)[1], spansOf(note), 0))
    }

    // A picture that is a block of its own leaves as a moved block does (4.2): the larger gap
    // around it stays between its neighbours, not both of them less a line
    @Test
    fun aPictureThatJoinsLeavesTheLargerGapBehind() {
        val note = "Un\n\n\n\n![x](x.png)\n\n\nDeux\n\n![a](a.png) ![b](b.png)"
        val gallery = spansOf(note, "a.png", "b.png")
        val x = spansOf(note, "x.png").single()
        assertEquals("Un\n\n\n\nDeux\n\n![a](a.png) ![b](b.png) ![x](x.png)", noteeGalleryWithJoined(note, x, gallery, 2))
        val under = "Un\n\n\n![x](x.png)\n\n\n\nDeux\n\n![a](a.png) ![b](b.png)"
        assertEquals("Un\n\n\n\nDeux\n\n![a](a.png) ![b](b.png) ![x](x.png)", noteeGalleryWithJoined(under, spansOf(under, "x.png").single(), spansOf(under, "a.png", "b.png"), 2))
    }

    // ---- FILES DROPPED ON PICTURES ----

    // Files dropped on a picture join its gallery at their rank: on the left half of the first,
    // first, with the gallery's w and align; else before the picture at that rank, on its line
    @Test
    fun picturesDroppedOnAGalleryJoinItAtTheirRank() {
        val note = "![a](a.png){w=80% align=right}\n![b](b.png)"
        val spans = spansOf(note)
        val new = listOf("![n](n.png)", "![m](m.png)")
        assertEquals("![n](n.png){w=80% align=right} ![m](m.png) ![a](a.png)\n![b](b.png)", noteeGalleryWithInserted(note, spans, 0, new))
        assertEquals("![a](a.png){w=80% align=right}\n![n](n.png) ![m](m.png) ![b](b.png)", noteeGalleryWithInserted(note, spans, 1, new))
        assertEquals("![a](a.png){w=80% align=right}\n![b](b.png) ![n](n.png) ![m](m.png)", noteeGalleryWithInserted(note, spans, 2, new))
        assertNull(noteeGalleryWithInserted(note, spans, 3, new))
        assertNull(noteeGalleryWithInserted(note, spans, 0, emptyList()))
    }

    // A picture alone is a gallery of one: its left half before it, its right half after it
    @Test
    fun picturesDroppedOnAPictureAloneMakeAGalleryWithIt() {
        val note = "Avant\n\n![a](a.png){w=30% rot=90}\n\nAprès"
        val spans = spansOf(note)
        assertEquals("Avant\n\n![a](a.png){w=30% rot=90} ![n](n.png)\n\nAprès", noteeGalleryWithInserted(note, spans, 1, listOf("![n](n.png)")))
        assertEquals("Avant\n\n![n](n.png){w=30%} ![a](a.png){rot=90}\n\nAprès", noteeGalleryWithInserted(note, spans, 0, listOf("![n](n.png)")))
    }

    // What joins no gallery goes under the block that holds it: the paragraph of text around it too
    @Test
    fun theBlockOfAGalleryEndsWhereItsParagraphEnds() {
        val alone = "Avant\n\n![a](a.png) ![b](b.png)\n\nAprès"
        assertEquals(alone.indexOf("\n\nAprès"), noteeGalleryBlockEnd(alone, spansOf(alone)))
        val inText = "Avant\n![a](a.png)\nSuite\n\nAprès"
        assertEquals(inText.indexOf("\n\nAprès"), noteeGalleryBlockEnd(inText, spansOf(inText)))
        val inSection = ":::details[S]{open}\n![a](a.png)\n:::"
        assertEquals(inSection.indexOf("\n:::"), noteeGalleryBlockEnd(inSection, spansOf(inSection)))
    }

    // ---- THE ONE EDIT ----

    @Test
    fun theEditBetweenTwoNotesIsTheSmallest() {
        assertEquals(NoteeEdit(6, 6, "X"), noteeEditBetween("Avant Après", "Avant XAprès"))
        assertEquals(NoteeEdit(0, 5, ""), noteeEditBetween("Avant Après", " Après"))
        assertNull(noteeEditBetween("a", "a"))
    }
}
