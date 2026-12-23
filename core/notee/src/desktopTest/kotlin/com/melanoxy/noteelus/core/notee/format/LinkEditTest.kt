package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the link field edits at a selection, and what Enter writes: the link reads as one, its text
// and address escaped where they must be, or nothing is written
class LinkEditTest {

    private fun edit(text: String, start: Int, end: Int = start) = TextAndSelection(text, TextRange(start, end)).linkEdit()

    private fun write(text: String, start: Int, end: Int, label: String?, address: String): TextAndSelection? {
        val selected = TextAndSelection(text, TextRange(start, end))
        val edit = selected.linkEdit() ?: return null
        return selected.withLinkField(edit, label ?: edit.label, address)
    }

    @Test
    fun theSelectionIsTheTextAndTheCaretGoesAfterTheLink() {
        val edit = edit("see the site", 8, 12)!!
        assertEquals("site", edit.label)
        assertEquals(false, edit.asksText)
        val written = write("see the site", 8, 12, null, "example.com")!!
        assertEquals("see the [site](https://example.com)", written.text)
        assertEquals(TextRange(35), written.selection)
    }

    @Test
    fun theSpacesAtTheEndsOfTheSelectionStayOutOfTheLink() {
        assertEquals("a [b](https://x.org) c", write("a b c", 1, 4, null, "x.org")!!.text)
    }

    @Test
    fun aSelectionThatIsAnAddressIsTheAddressToo() {
        val edit = edit("voir www.ex.com ici", 5, 15)!!
        assertEquals("www.ex.com", edit.address)
        assertEquals("voir [www.ex.com](https://www.ex.com) ici", write("voir www.ex.com ici", 5, 15, null, edit.address)!!.text)
        // A bare address is a link already: the field edits it, its text the address
        val bare = edit("voir https://ex.com ici", 5, 19)!!
        assertEquals("https://ex.com", bare.label)
        assertEquals("https://ex.com", bare.address)
        assertEquals("voir [https://ex.com](https://ex.com) ici", write("voir https://ex.com ici", 5, 19, null, bare.address)!!.text)
    }

    @Test
    fun withNoSelectionTheFieldAsksForTheTextToo() {
        val edit = edit("a b", 2)!!
        assertTrue(edit.asksText)
        assertEquals("", edit.label)
        assertEquals("a [site](https://ex.com)b", write("a b", 2, 2, "site", "ex.com")!!.text)
        // No text: the address is the text
        assertEquals("a [ex.com](https://ex.com)b", write("a b", 2, 2, "", "ex.com")!!.text)
        // No address: nothing
        assertNull(write("a b", 2, 2, "site", "  "))
    }

    @Test
    fun onALinkTheFieldEditsItsTextAndAddress() {
        val note = "x [doc](https://a.com){k=1} y"
        val edit = edit(note, 4)!!
        assertEquals("doc", edit.label)
        assertEquals("https://a.com", edit.address)
        assertTrue(edit.asksText)
        // Its attributes are kept
        assertEquals("x [docs](https://b.com){k=1} y", write(note, 4, 4, "docs", "b.com")!!.text)
        // Its text left as typed keeps its marks
        assertEquals("[**d**](https://b.com)", write("[**d**](https://a.com)", 3, 3, null, "https://b.com")!!.text)
        // A selection inside it edits it too
        assertEquals("x [doc](https://c.com){k=1} y", write(note, 3, 6, null, "c.com")!!.text)
        // An address emptied takes the link away, its text kept
        assertEquals("x doc y", write(note, 4, 4, null, "")!!.text)
        // A caret before its [ or after its ) is outside it: a new link
        assertEquals(null, edit("x [doc](https://a.com) y", 2)!!.link)
        assertEquals(null, edit("x [doc](https://a.com) y", 22)!!.link)
        assertEquals("x [doc](https://a.com)[e](https://e.com) y", write("x [doc](https://a.com) y", 22, 22, "e", "e.com")!!.text)
    }

    @Test
    fun withoutLinkKeepsTheTextSelectedAndDropsTheAttributes() {
        val selected = TextAndSelection("x [**doc**](https://a.com){k=1} y", TextRange(5))
        val removed = selected.withoutLink(selected.linkEdit()!!)!!
        assertEquals("x **doc** y", removed.text)
        assertEquals(TextRange(2, 9), removed.selection)
        // A bare address has no text to keep
        val bare = TextAndSelection("https://a.com", TextRange(3))
        assertNull(bare.withoutLink(bare.linkEdit()!!))
    }

    @Test
    fun aTypedTextIsEscapedOnlyWhereItWouldReadOtherwise() {
        assertEquals("[l'école, ici.](https://a.com)", write("", 0, 0, "l'école, ici.", "a.com")!!.text)
        val written = write("", 0, 0, "a [b] *c* \$d", "a.com")!!.text
        assertEquals("[a \\[b\\] \\*c\\* \\\$d](https://a.com)", written)
        assertEquals("a [b] *c* \$d", parseNoteeInline(written).text)
    }

    @Test
    fun anAddressGetsItsSchemeAndItsEscapes() {
        assertEquals("https://ex.com", linkDestinationOf(" ex.com "))
        assertEquals("http://ex.com", linkDestinationOf("http://ex.com"))
        assertEquals("HTTPS://ex.com", linkDestinationOf("HTTPS://ex.com"))
        assertEquals("https://ex.com/a%20b", linkDestinationOf("ex.com/a b"))
        assertEquals("https://ex.com/a_(b)", linkDestinationOf("ex.com/a_(b)"))
        assertEquals("https://ex.com/a\\(b", linkDestinationOf("ex.com/a(b"))
        assertEquals("https://ex.com/C:%5Cx", linkDestinationOf("ex.com/C:\\x"))
        // A host and its port has no scheme
        assertEquals("https://localhost:8080/a", linkDestinationOf("localhost:8080/a"))
        assertEquals("https://ex.com:8080", linkDestinationOf("ex.com:8080"))
        // Only a web address opens from a note: another scheme is refused
        assertNull(linkDestinationOf("mailto:a@b.fr"))
        assertNull(linkDestinationOf("ftp://ex.com"))
        // Each one reads as the link it is meant to be
        listOf("ex.com/a b", "ex.com/a(b", "ex.com/a)b", "ex.com/C:\\x").forEach { address ->
            val text = write("see", 0, 3, null, address)!!.text
            val link = parseNoteeInline(text).spans.filterIsInstance<NoteeSpan.Link>().single()
            assertEquals("see", parseNoteeInline(text).text, text)
            assertEquals(0 to 3, link.start to link.end, text)
        }
    }

    @Test
    fun aSelectionThatCutsALinkALineOrAValueIsRefused() {
        assertNull(edit("[doc](https://a.com) end", 3, 24))
        assertNull(edit("x [doc](https://a.com)", 0, 4))
        assertNull(edit("one\ntwo", 1, 6))
        assertNull(edit("\$budget", 2, 4))
        assertNull(edit("a **b c** d", 0, 4))
        // A selection that holds a value whole is fine
        assertEquals("[\$budget](https://a.com) x", write("\$budget x", 0, 7, null, "a.com")!!.text)
    }

    // Random notes and selections: none crashes, and the caret stays in the text
    @Test
    fun randomNotesNeverCrash() {
        val random = kotlin.random.Random(20261111)
        repeat(5_000) {
            val text = FuzzNotes.note(random)
            val selected = TextAndSelection(text, FuzzNotes.selection(text, random))
            val edit = selected.linkEdit() ?: return@repeat
            val written = selected.withLinkField(edit, if (edit.asksText) "t" else edit.label, "ex.com/a b")
            if (written != null) assertTrue(written.selection.max <= written.text.length, text)
            selected.withoutLink(edit)
        }
    }

    @Test
    fun theLinksOfATextAreTheOnesThePaneReads() {
        val links = noteeLinksOf("a [b](https://x.com){k=1} https://y.com [c](d) `[e](https://z.com)`")
        assertEquals(listOf("https://x.com", "https://y.com"), links.map { it.url })
        assertEquals(listOf(false, true), links.map { it.isBare })
        assertEquals(2 to 20, links[0].start to links[0].end)
        assertEquals(25, links[0].attributesEnd)
    }
}
