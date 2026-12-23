package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The settings of a graph's fence line, and what the settings panel writes into it: only the part
// it changes, the other settings kept as typed
class NoteeGraphSettingsTest {

    private val body = "\nx: [1, 2]\ny: [3, 4]\n```"

    // The fence block once the edits are written, or null when there are none
    private fun written(fence: String, edits: (String) -> List<NoteeEdit>?): String? {
        val block = fence + body
        return edits(block)?.asReversed()?.fold(block) { text, edit -> text.replaceRange(edit.start, edit.end, edit.text) }?.removeSuffix(body)
    }

    @Test
    fun theSettingsAreReadFromTheBracesThatEndTheFenceLine() {
        assertEquals(NoteeGraphSettings(200, listOf("violet", "blue")), readNoteeGraphSettings("Dépenses {height=200 colors=violet,blue}"))
        assertEquals(NoteeGraphSettings(), readNoteeGraphSettings("Dépenses {2026}"))
        assertEquals(NoteeGraphSettings(), readNoteeGraphSettings("Dépenses"))
        // A height outside the range is drawn at the nearest end, one that is no number at 300
        assertEquals(120, readNoteeGraphSettings("{height=50}").height)
        assertEquals(600, readNoteeGraphSettings("{HEIGHT=9000}").height)
        assertEquals(300, readNoteeGraphSettings("{height=grand}").height)
        // A name this app does not know keeps the colour of its rank
        assertEquals(listOf(null, "gold"), readNoteeGraphSettings("{colors=nope,Gold}").colors)
    }

    @Test
    fun theKindRewritesOnlyTheFenceWord() {
        assertEquals("```graph-bar Dépenses {height=200}", written("```graph-line Dépenses {height=200}") { noteeGraphKindWrite(it, "bar") })
        assertEquals("````graph-pie T", written("````graph T") { noteeGraphKindWrite(it, "pie") })
        // graph alone is already a line graph
        assertNull(written("```graph T") { noteeGraphKindWrite(it, "line") })
        assertEquals("```graph-line T", written("```Graph-Bar T") { noteeGraphKindWrite(it, "line") })
    }

    @Test
    fun theTitleIsWrittenBetweenTheWordAndTheSettings() {
        assertEquals("```graph-bar Courses {height=200 sort=up}", written("```graph-bar Dépenses {height=200 sort=up}") { noteeGraphTitleWrite(it, "Courses") })
        assertEquals("```graph-bar Courses", written("```graph-bar") { noteeGraphTitleWrite(it, "Courses") })
        assertEquals("```graph-bar {height=200}", written("```graph-bar Dépenses {height=200}") { noteeGraphTitleWrite(it, "") })
        assertEquals("```graph-bar a b", written("```graph-bar T") { noteeGraphTitleWrite(it, "a\nb") })
        // A {…} that holds no settings is part of the title
        assertEquals("```graph-bar Budget {2026}", written("```graph-bar T") { noteeGraphTitleWrite(it, "Budget {2026}") })
        // A backtick would end the fence, and a title that reads as settings would not read back
        assertNull(written("```graph-bar T") { noteeGraphTitleWrite(it, "a`b") })
        assertNull(written("```graph-bar T") { noteeGraphTitleWrite(it, "Prix {height=2}") })
        assertNull(written("```graph-bar T") { noteeGraphTitleWrite(it, "T") })
    }

    @Test
    fun theHeightRewritesItsValueOrIsAdded() {
        assertEquals("```graph T {sort=up height=260 #id}", written("```graph T {sort=up height=200 #id}") { noteeGraphHeightWrite(it, 260) })
        assertEquals("```graph T {sort=up height=260}", written("```graph T {sort=up}") { noteeGraphHeightWrite(it, 260) })
        assertEquals("```graph T {height=260}", written("```graph T {}") { noteeGraphHeightWrite(it, 260) })
        assertEquals("```graph T {height=260}", written("```graph T") { noteeGraphHeightWrite(it, 260) })
        assertEquals("```graph T {2026} {height=260}", written("```graph T {2026}") { noteeGraphHeightWrite(it, 260) })
        assertEquals("```graph T {height=260}  ", written("```graph T {height=\"x\"}  ") { noteeGraphHeightWrite(it, 260) })
        assertNull(written("```graph T {height=260}") { noteeGraphHeightWrite(it, 260) })
        assertNull(written("```graph T") { noteeGraphHeightWrite(it, 20) })
    }

    @Test
    fun aColourRewritesItsRankAndNamesTheOnesBeforeIt() {
        assertEquals("```graph T {colors=orange,violet}", written("```graph T") { noteeGraphColorWrite(it, 1, "violet") })
        assertEquals("```graph T {colors=nope,red height=200}", written("```graph T {colors=nope,gold height=200}") { noteeGraphColorWrite(it, 1, "red") })
        assertEquals("```graph T {colors=teal}", written("```graph T {colors=blue}") { noteeGraphColorWrite(it, 0, "teal") })
        assertNull(written("```graph T {colors=blue}") { noteeGraphColorWrite(it, 0, "blue") })
        assertNull(written("```graph T") { noteeGraphColorWrite(it, 0, "mauve") })
    }

    @Test
    fun aLineThatIsNoGraphFenceGetsNothing() {
        assertNull(written("```kotlin T") { noteeGraphHeightWrite(it, 200) })
        assertNull(written("Texte") { noteeGraphKindWrite(it, "bar") })
    }
}
