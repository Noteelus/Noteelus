package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The six levels of # are six different sizes, each smaller than the one before
class NoteeTitleSizeTest {

    @Test
    fun theSixLevelsGoDown() {
        val sizes = NoteeTitleSize.entries.map { it.textSizeInSp.value }
        assertEquals(6, sizes.size)
        assertTrue(sizes.zipWithNext().all { (bigger, smaller) -> bigger > smaller }, "$sizes")
    }
}
