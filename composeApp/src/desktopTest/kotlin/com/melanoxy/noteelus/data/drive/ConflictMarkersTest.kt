package com.melanoxy.noteelus.data.drive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConflictMarkersTest {

    private fun block(mine: List<String>, theirs: List<String>) =
        listOf(MARKER_THIS_DEVICE) + mine + MARKER_BETWEEN + theirs + MARKER_DRIVE

    @Test
    fun twoEqualTextsGiveThatText() {
        assertEquals("a\nb\n", mergeWithMarkers("a\nb\n", "a\nb\n"))
    }

    @Test
    fun onlyTheLinesThatDifferGoBetweenMarkers() {
        val merged = mergeWithMarkers("title\nmine\nend", "title\ntheirs\nend")
        assertEquals((listOf("title") + block(listOf("mine"), listOf("theirs")) + "end").joinToString("\n"), merged)
    }

    @Test
    fun eachPartThatDiffersIsABlockOfItsOwn() {
        val merged = mergeWithMarkers("a\nX\nb\nc\nY\nd", "a\nb\nc\nZ\nd")
        val expected = listOf("a") + block(listOf("X"), emptyList()) + listOf("b", "c") + block(listOf("Y"), listOf("Z")) + "d"
        assertEquals(expected.joinToString("\n"), merged)
    }

    @Test
    fun linesAddedAtTheEndOnOneSide() {
        val merged = mergeWithMarkers("a\nb", "a\nb\nc\nd")
        assertEquals((listOf("a", "b") + block(emptyList(), listOf("c", "d"))).joinToString("\n"), merged)
    }

    @Test
    fun anEmptyNoteIsOneEmptyLine() {
        assertEquals(block(listOf(""), listOf("text")).joinToString("\n"), mergeWithMarkers("", "text"))
    }

    @Test
    fun onlyTheLabelledMarkersCount() {
        assertTrue(hasConflictMarkers(mergeWithMarkers("a", "b")))
        assertTrue(hasConflictMarkers("text\n$MARKER_DRIVE"))
        // A heading underlined with = is Markdown, not a marker
        assertFalse(hasConflictMarkers("Title\n=======\ntext"))
        assertFalse(hasConflictMarkers("<<<<<<< not ours"))
    }
}
