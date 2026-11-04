package com.melanoxy.noteelus.notee.format

import kotlin.random.Random
import kotlin.test.Test

// Random notes through every insert button: none may crash or give a selection outside the text.
// Code and Link undo themselves on a second press. Graph, Field, Table and Section add again by
// design (another graph or field, a row, a nested section), so they are only checked for crashes
class InsertsFuzzTest {

    private val buttons: List<Triple<String, Boolean, (TextAndSelection) -> TextAndSelection>> = listOf(
        Triple("code", true, TextAndSelection::toggleCode),
        Triple("link", true, TextAndSelection::insertLink),
        Triple("graph", false) { t -> t.insertGraph("Titre") },
        Triple("field", false) { t -> t.insertField("Libellé", "champ") },
        Triple("table", false) { t -> t.insertTableOrRow("Colonne 1", "Colonne 2") },
        Triple("section", false) { t -> t.toggleDetailsSection("Titre") },
    )

    @Test
    fun randomNotesNeverCrashAndASecondPressRestoresThem() {
        val random = Random(20261104)
        val crashes = mutableListOf<String>()
        val notRestored = mutableListOf<String>()
        repeat(20_000) {
            val text = FuzzNotes.note(random)
            val selection = FuzzNotes.selection(text, random)
            for ((name, undoes, press) in buttons) {
                val input = TextAndSelection(text, selection)
                val once = try { press(input) } catch (e: Throwable) {
                    crashes += "$name ${show(input)} -> ${e::class.simpleName}: ${e.message}"; continue
                }
                if (!FuzzNotes.inBounds(once)) { crashes += "$name ${show(input)} -> selection out of bounds ${show(once)}"; continue }
                val twice = try { press(once) } catch (e: Throwable) {
                    crashes += "$name second press ${show(once)} -> ${e::class.simpleName}: ${e.message}"; continue
                }
                if (!FuzzNotes.inBounds(twice)) { crashes += "$name second press ${show(once)} -> selection out of bounds ${show(twice)}"; continue }
                // Text that already holds the constructs' characters can be ambiguous; clean text must come back
                val clean = text.none { it in "`[](){}:|=" }
                if (undoes && twice.text != text && clean) notRestored += "$name ${show(input)} -> ${show(once)} -> ${show(twice)}"
            }
        }
        report(crashes, notRestored)
    }
}
