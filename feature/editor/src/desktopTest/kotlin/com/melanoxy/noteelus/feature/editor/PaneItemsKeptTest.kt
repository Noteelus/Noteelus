package com.melanoxy.noteelus.feature.editor

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.feature.editor.composition.PaneCalls
import com.melanoxy.noteelus.feature.editor.composition.PaneItemsKept
import com.melanoxy.noteelus.feature.pane.CompositionItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

// The pane keeps an item a build makes again the same, and its functions then call those of the
// newest build; an item that changed is the new one, with functions unequal to the old ones
class PaneItemsKeptTest {

    private val kept = PaneItemsKept()

    // A build: a divider and a section with a divider in it, whose deletes say which build made them
    private fun build(build: String, sectionTitle: String = "Section", calls: PaneCalls = PaneCalls(kept::generationOf), deleted: MutableList<String>): List<CompositionItem> {
        val inner = CompositionItem.Divider("inner", onDelete = calls.of0("inner", "delete") { deleted += "inner of $build" })
        val outer = CompositionItem.Divider("outer", onDelete = calls.of0("outer", "delete") { deleted += "outer of $build" })
        val section = CompositionItem.Details(
            "section", title = AnnotatedString(sectionTitle), isOpen = true,
            onOpenChange = calls.of1("section", "open") { _: Boolean -> }, items = listOf(inner),
        )
        return kept.keep(listOf(outer, section), calls)
    }

    @Test
    fun anItemBuiltAgainTheSameIsKeptAndCallsTheNewestBuild() {
        val deleted = mutableListOf<String>()
        val first = build("1", deleted = deleted)
        val second = build("2", deleted = deleted)
        assertSame(first[0], second[0])
        assertSame(first[1], second[1])
        (second[0] as CompositionItem.Divider).onDelete!!()
        ((second[1] as CompositionItem.Details).items[0] as CompositionItem.Divider).onDelete!!()
        assertEquals(listOf("outer of 2", "inner of 2"), deleted)
    }

    @Test
    fun aChangedSectionIsNewButWhatItHoldsIsKept() {
        val deleted = mutableListOf<String>()
        val first = build("1", deleted = deleted)
        val second = build("2", sectionTitle = "Autre", deleted = deleted)
        assertSame(first[0], second[0])
        val oldSection = first[1] as CompositionItem.Details
        val newSection = second[1] as CompositionItem.Details
        assertNotSame(oldSection, newSection)
        assertSame(oldSection.items[0], newSection.items[0])
        // What the pane composed with the old section's function takes the new one
        assertNotEquals<Any>(oldSection.onOpenChange, newSection.onOpenChange)
        (newSection.items[0] as CompositionItem.Divider).onDelete!!()
        assertEquals(listOf("inner of 2"), deleted)
        // The old section's function still calls the build that made it, as before
        val third = build("3", sectionTitle = "Autre", deleted = deleted)
        assertSame(newSection, third[1])
    }

    @Test
    fun aFunctionOfNoItemKeepsNothing() {
        val deleted = mutableListOf<String>()
        val first = build("1", deleted = deleted)
        val calls = PaneCalls(kept::generationOf)
        calls.of0("nowhere", "delete") { }
        val second = build("2", calls = calls, deleted = deleted)
        assertNotSame(first[0], second[0])
        assertNotSame(first[1], second[1])
        (first[0] as CompositionItem.Divider).onDelete!!()
        (second[0] as CompositionItem.Divider).onDelete!!()
        assertEquals(listOf("outer of 1", "outer of 2"), deleted)
    }

    // The pane writes on the main thread while a build ends on another one
    @Test
    fun anItemTouchedWhileABuildEndsIsNewInTheNextOne() {
        var duringTheBuild = {}
        // Compared with the item shown in the middle of keep
        class Delete : () -> Unit {
            override fun invoke() {}
            override fun equals(other: Any?): Boolean { duringTheBuild(); return other is Delete }
            override fun hashCode() = 0
        }
        fun build() = kept.keep(listOf(CompositionItem.Divider("outer", onDelete = Delete())), PaneCalls(kept::generationOf))[0]

        val first = build()
        duringTheBuild = { kept.touched("outer") }
        assertSame(first, build())
        duringTheBuild = {}
        val afterTheTouch = build()
        assertNotSame(first, afterTheTouch)
        assertSame(afterTheTouch, build()) // the mark is good for one build
    }
}
