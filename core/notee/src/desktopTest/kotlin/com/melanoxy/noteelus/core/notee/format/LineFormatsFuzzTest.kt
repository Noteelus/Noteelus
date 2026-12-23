package com.melanoxy.noteelus.core.notee.format

import kotlin.random.Random
import kotlin.test.Test

// Random notes through every line button: no button may crash or give a selection outside the
// text, and on lines without line marks a second press must restore the note exactly
class LineFormatsFuzzTest {

    private val buttons: List<Pair<String, (TextAndSelection) -> TextAndSelection>> = listOf(
        "heading1" to { t -> t.setHeading(1) },
        "heading2" to { t -> t.setHeading(2) },
        "heading3" to { t -> t.setHeading(3) },
        "normal" to { t -> t.setHeading(0) },
        "quote" to TextAndSelection::toggleQuote,
        "checkbox" to TextAndSelection::toggleCheckbox,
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
                // Lines that already start with a mark can be ambiguous; plain lines must come back.
                // Normal (level 0) only removes, so it has nothing to restore
                val clean = text.none { it in "#>-*[]|" }
                if (name != "normal" && twice.text != text && clean) notRestored += "$name ${show(input)} -> ${show(once)} -> ${show(twice)}"
            }
        }
        report(crashes, notRestored)
    }
}
