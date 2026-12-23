package com.melanoxy.noteelus.core.notee.format

import kotlin.random.Random
import kotlin.test.Test

// Random notes through every inline button: no button may crash or give a selection outside the
// text, and a second press with the selection the first gave back must restore the note exactly
class InlineMarksFuzzTest {

    private val buttons: List<Pair<String, (TextAndSelection) -> TextAndSelection>> = listOf(
        "bold" to TextAndSelection::toggleBold,
        "italic" to TextAndSelection::toggleItalic,
        "strike" to TextAndSelection::toggleStrikethrough,
        "underline" to TextAndSelection::toggleUnderline,
        "highlight" to TextAndSelection::toggleHighlight,
        "red" to { t -> t.toggleTextColor(TextColor.Red) },
    )

    @Test
    fun randomNotesNeverCrashAndASecondPressRestoresThem() {
        val random = Random(20261104)
        val crashes = mutableListOf<String>()
        val notRestored = mutableListOf<String>()
        repeat(20_000) {
            val text = FuzzNotes.note(random)
            val selection = FuzzNotes.selection(text, random)
            for ((name, press) in buttons) {
                val input = TextAndSelection(text, selection)
                val once = try { press(input) } catch (e: Throwable) {
                    crashes += "$name ${show(input)} -> ${e::class.simpleName}: ${e.message}"; continue
                }
                if (!FuzzNotes.inBounds(once)) { crashes += "$name ${show(input)} -> selection out of bounds ${show(once)}"; continue }
                val twice = try { press(once) } catch (e: Throwable) {
                    crashes += "$name second press ${show(once)} -> ${e::class.simpleName}: ${e.message}"; continue
                }
                // Text that already holds mark characters can be ambiguous; clean text must come back
                val clean = text.none { it in "*~[]:`" }
                if (twice.text != text && clean) notRestored += "$name ${show(input)} -> ${show(once)} -> ${show(twice)}"
            }
        }
        report(crashes, notRestored)
    }
}
