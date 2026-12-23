package com.melanoxy.noteelus.notee

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeLinkedNote
import com.melanoxy.noteelus.core.notee.NoteeSuggestionPlace
import com.melanoxy.noteelus.core.notee.NoteeSuggestionTrigger
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.insertNoteLink
import com.melanoxy.noteelus.core.notee.noteeNoteLinkSuggestionsOf
import com.melanoxy.noteelus.core.notee.noteeSuggestionTriggerAt
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkChoice
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkPickerState
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.noteLinkMatches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

// The notes offered while a ::note line is typed by hand (the owner, 14 November: « pendant la
// création d'un raccourci on est aidé par l'aide contextuelle qui cherche un lien avec ce qu'on
// tape ? »): where they are offered, and the line taking one writes, the picker's own
class NoteeNoteLinkSuggestionsTest {

    private val atlas = NoteeLinkedNote("Projet Atlas", "0f8fad5b-d9cb-469f-a165-70867728950e", "Projets")

    // The trigger where ‸ is
    private fun triggerIn(text: String): NoteeSuggestionTrigger? {
        val caret = text.indexOf('‸')
        return noteeSuggestionTriggerAt(text.removeRange(caret, caret + 1), caret)
    }

    private fun isOffered(text: String) = triggerIn(text)?.place == NoteeSuggestionPlace.NoteLink

    @Test
    fun theLabelOfANoteLinkBeingTypedAtTheStartOfALine() {
        val trigger = triggerIn("# Journal\n\n::note[Proj‸")!!
        assertEquals(NoteeSuggestionPlace.NoteLink, trigger.place)
        assertEquals("Proj", trigger.typed)
        assertEquals("# Journal\n\n".length, trigger.start)
        assertEquals("# Journal\n\n::note[".length, trigger.from)
        // Nothing typed yet, accents and spaces, the ]{} the choice « note » of :: writes
        assertEquals(true, isOffered("::note[‸"))
        assertEquals(true, isOffered("::note[Été à Paris‸\n\nsuite"))
        assertEquals(true, isOffered("::note[‸]{}"))
        assertEquals(true, isOffered("::note[Proj‸]{}\r\nsuite"))
    }

    @Test
    fun nothingOnceTheLabelIsClosedInAParagraphInCodeOrInANewerNotee() {
        // Once ] is typed
        assertEquals(false, isOffered("::note[Projet]‸"))
        assertEquals(false, isOffered("::note[Projet]{‸"))
        // In the label of a link already whole: a choice would write over it
        assertEquals(false, isOffered("::note[Proj‸et]{suivi=0f8fad5b-d9cb-469f-a165-70867728950e}"))
        assertEquals(false, isOffered("::note[Proj‸]"))
        // A link is a line of its own: none in the middle of a paragraph
        assertEquals(false, isOffered("Voir ::note[Proj‸"))
        assertEquals(false, isOffered(" ::note[Proj‸"))
        // In code, and in a note of a newer Notee, which the app does not write in
        assertEquals(false, isOffered("```\n::note[Proj‸\n```"))
        assertEquals(false, isOffered("::notee{v=2}\n\n::note[Proj‸"))
        // [[ is no way in: in Notee 1 it starts a link whose label is in brackets
        assertEquals(false, isOffered("[[Proj‸"))
    }

    @Test
    fun takingANoteWritesThePickersLine() {
        for (before in listOf("", "# Journal\n\n", "# Journal\n", "# Journal\r\n\r\n")) for (after in listOf("", "]{}", "\n\nLa suite.", "]{}\nLa suite.")) {
            val text = "$before::note[Proj$after"
            val caret = "$before::note[Proj".length
            val trigger = noteeSuggestionTriggerAt(text, caret)!!
            val suggestions = noteeNoteLinkSuggestionsOf(trigger, listOf(atlas), "Sans titre")
            val (written, writtenCaret) = suggestions.taken(suggestions.choices.single(), text, caret, caret)!!
            // The line being typed emptied, then « Lier une note » at that place
            val lineEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }.let { if (it > caret && text[it - 1] == '\r') it - 1 else it }
            val emptied = text.removeRange(before.length, lineEnd)
            val picker = TextAndSelection(emptied, TextRange(before.length)).insertNoteLink(atlas.title, atlas.uuid) { false }
            assertEquals(picker.text, written, "« $text »")
            assertEquals(picker.selection.start, writtenCaret)
            assert("::note[Projet Atlas]{projet_atlas=${atlas.uuid}}" in written)
        }
        // A name the note defines already: the next one, as the picker makes it
        val text = "::var[Atlas]{projet_atlas=3}\n\n::note[Proj"
        val trigger = noteeSuggestionTriggerAt(text, text.length)!!
        val suggestions = noteeNoteLinkSuggestionsOf(trigger, listOf(atlas), "Sans titre")
        assertEquals(
            "::var[Atlas]{projet_atlas=3}\n\n::note[Projet Atlas]{projet_atlas_2=${atlas.uuid}}\n\n",
            suggestions.taken(suggestions.choices.single(), text, text.length, text.length)!!.first,
        )
        // A text that moved on since: nothing written over it
        assertNull(suggestions.taken(suggestions.choices.single(), "$text!", text.length + 1, text.length + 1))
        // An untitled note shows « Sans titre », and writes the picker's line all the same
        val untitled = noteeNoteLinkSuggestionsOf(trigger, listOf(atlas.copy(title = "")), "Sans titre")
        assertEquals("Sans titre", untitled.choices.single().label)
    }

    @Test
    fun theTitlesMatchAsInTheExplorerCaseAndAccentsIgnored() {
        assertEquals(true, noteLinkMatches("Été à Paris", "ete"))
        assertEquals(true, noteLinkMatches("Été à Paris", "ÉTÉ À"))
        assertEquals(true, noteLinkMatches("projet atlas", "Projet"))
        assertEquals(true, noteLinkMatches("Projet atlas", ""))
        assertEquals(false, noteLinkMatches("Projet atlas", "zinc"))
        // « Lier une note » matches the same way
        val picker = NoteLinkPickerState(listOf(NoteLinkChoice(1, "u1", "Été à Paris", "Voyages"), NoteLinkChoice(2, "u2", "Budget", "Maison")))
        assertEquals(listOf("Été à Paris"), picker.shownFor("ete").map { it.title })
        assertNotEquals(emptyList(), picker.shownFor(""))
    }
}
