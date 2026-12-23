package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchOptionType
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.snackbar_editor_replace_failed
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// An index error in here would come out of app.ui and fail the test
class EditorSearchTest {

    private val app = EditorTestApp()
    private val replaceFailed: List<NativeText> =
        listOf(NativeText.ResourceText(Res.string.snackbar_editor_replace_failed))

    @AfterTest
    fun closeApp() {
        app.close()
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    // The counter follows a note a moment after the editor opens it, and shows '' until then:
    // a test waits for a count first, for a later '' to come from the note
    private suspend fun waitForCounter(counter: String) {
        app.waitUntil("the counter shows '$counter', it shows '${app.searchCounter}'") {
            app.searchCounter == counter
        }
    }

    // ---- ARROWS ----

    @Test
    fun theArrowsDoNothingWithoutAQuery() = runBlocking {
        openNote("some text")

        app.ui {
            app.clickNextMatch()
            app.clickPreviousMatch()
        }

        assertEquals("some text", app.editorText)
    }

    @Test
    fun theArrowsDoNothingWithoutAMatch() = runBlocking {
        openNote("some text")
        app.ui { app.search("some") }
        waitForCounter("1/1")
        app.ui { app.search("nothing like it") }

        app.ui {
            app.clickNextMatch()
            app.clickPreviousMatch()
        }

        assertEquals("some text", app.editorText)
        waitForCounter("")
    }

    @Test
    fun anArrowWithoutAMatchLeavesTheSearchUsable() = runBlocking {
        openNote("some text")
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }

        app.type("foo")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace() // the match typed is not selected yet: this click shows it
        }
        assertEquals("foo", app.editorText)
        app.ui { app.clickReplace() }

        app.waitForEditorText("QQ")
    }

    @Test
    fun theArrowsWalkTheMatchesAndCycle() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/3")
        assertEquals(TextRange(0, 3), app.selection)

        app.ui { app.clickNextMatch() }
        waitForCounter("2/3")
        assertEquals(TextRange(4, 7), app.selection)

        app.ui { app.clickPreviousMatch() }
        app.ui { app.clickPreviousMatch() }
        waitForCounter("3/3")
        assertEquals(TextRange(8, 11), app.selection)
    }

    // The counter is empty there, so the user starts from its first match
    @Test
    fun theArrowsStartFromTheFirstMatchOfANoteNotSearchedYet() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo foo foo", "Two" to "foo foo foo foo foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo foo foo")
        app.waitForTabs(2)
        app.ui { app.search("foo") }
        app.ui { app.clickPreviousMatch() }
        waitForCounter("3/3")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("foo foo foo foo foo")
        app.ui { app.clickNextMatch() }

        waitForCounter("1/5")
        assertEquals(TextRange(0, 3), app.selection)
    }

    // Or from its last one, going back
    @Test
    fun thePreviousArrowStartsFromTheLastMatchOfANoteNotSearchedYet() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo foo foo", "Two" to "foo foo foo foo foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo foo foo")
        app.waitForTabs(2)
        app.ui { app.toggleSearchOption(SearchOptionType.CYCLE_SEARCH) }
        app.ui { app.search("foo") }
        waitForCounter("1/3")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("foo foo foo foo foo")
        app.ui { app.clickPreviousMatch() }

        waitForCounter("5/5")
        assertEquals(TextRange(16, 19), app.selection)
    }

    // A replace all can leave no match outside its replacements, and nothing selected: the arrows
    // start from an end, as in a note not searched yet
    @Test
    fun thePreviousArrowGoesToTheLastMatchWhenNoneIsSelected() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/3")
        app.ui {
            app.replaceBy("foo2")
            app.clickReplaceAll()
        }
        app.waitForEditorText("foo2 foo2 foo2")
        waitForCounter("0/3")

        app.ui { app.clickPreviousMatch() }

        waitForCounter("3/3")
        assertEquals(TextRange(10, 13), app.selection)
    }

    @Test
    fun thePreviousArrowGoesToTheLastMatchWhenNoneIsSelectedWithoutCycleSearch() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.toggleSearchOption(SearchOptionType.CYCLE_SEARCH) }
        app.ui { app.search("foo") }
        waitForCounter("1/3")
        app.ui {
            app.replaceBy("foo2")
            app.clickReplaceAll()
        }
        app.waitForEditorText("foo2 foo2 foo2")
        waitForCounter("0/3")

        app.ui { app.clickPreviousMatch() }

        waitForCounter("3/3")
        assertEquals(TextRange(10, 13), app.selection)
    }

    @Test
    fun theNextArrowGoesToTheFirstMatchWhenNoneIsSelected() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/3")
        app.ui {
            app.replaceBy("foo2")
            app.clickReplaceAll()
        }
        app.waitForEditorText("foo2 foo2 foo2")
        waitForCounter("0/3")

        app.ui { app.clickNextMatch() }

        waitForCounter("1/3")
        assertEquals(TextRange(0, 3), app.selection)
    }

    @Test
    fun theArrowsStopAtTheEndsWithoutCycleSearch() = runBlocking {
        openNote("foo foo")
        app.ui { app.toggleSearchOption(SearchOptionType.CYCLE_SEARCH) }
        app.ui { app.search("foo") }

        app.ui { app.clickPreviousMatch() }
        waitForCounter("1/2")

        app.ui { app.clickNextMatch() }
        app.ui { app.clickNextMatch() }
        waitForCounter("2/2")
    }

    @Test
    fun theArrowsWorkOnTheTextAsItIsNow() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }
        app.ui { app.clickNextMatch() }
        waitForCounter("3/3")

        app.type("foo")
        app.ui { app.clickNextMatch() }

        waitForCounter("1/1")
        assertEquals(TextRange(0, 3), app.selection)
    }

    @Test
    fun anArrowStaysInsideTheMatchesLeft() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/3")

        app.type("foo")
        app.ui { app.clickNextMatch() }

        waitForCounter("1/1")
    }

    // Nothing at or after the match the user is on: the search goes round to the first match
    @Test
    fun aRefinedQueryWithNothingAfterTheCursorGoesBackToItsFirstMatch() = runBlocking {
        openNote("ab ac ab")
        app.ui { app.search("a") }
        app.ui { app.clickNextMatch() }
        app.ui { app.clickNextMatch() }
        waitForCounter("3/3")

        app.ui { app.search("ac") }

        waitForCounter("1/1")
        assertEquals(TextRange(3, 5), app.selection)
    }

    // ---- WHERE A QUERY STARTS ----

    // Like a browser: the first match at or after the cursor is the one shown, not the first of
    // the note
    @Test
    fun aQueryStartsFromTheCursor() = runBlocking {
        openNote("foo bar foo baz foo")
        app.select(TextRange(5))

        app.ui { app.search("foo") }

        waitForCounter("2/3")
        assertEquals(TextRange(8, 11), app.selection)
    }

    @Test
    fun aQueryStartsOnAMatchRightAtTheCursor() = runBlocking {
        openNote("foo bar foo baz foo")
        app.select(TextRange(8))

        app.ui { app.search("foo") }

        waitForCounter("2/3")
        assertEquals(TextRange(8, 11), app.selection)
    }

    // A selection that is not a match starts the search at its start, here made backwards from 'f'
    @Test
    fun aQueryStartsFromTheStartOfASelection() = runBlocking {
        openNote("foo bar foo baz foo")
        app.select(TextRange(9, 6))

        app.ui { app.search("foo") }

        waitForCounter("2/3")
        assertEquals(TextRange(8, 11), app.selection)
    }

    // A browser goes round too, Cycle search or not: the arrows alone keep to that option
    @Test
    fun aQueryWithNothingAfterTheCursorShowsTheFirstMatch() = runBlocking {
        openNote("foo bar foo baz")
        app.ui { app.toggleSearchOption(SearchOptionType.CYCLE_SEARCH) }
        app.select(TextRange(12))

        app.ui { app.search("foo") }

        waitForCounter("1/2")
        assertEquals(TextRange(0, 3), app.selection)
    }

    // Each key typed in the bar searches again from the match shown: it stays while it still
    // matches, and moves on to the next one when it does not
    @Test
    fun typingMoreKeepsTheMatchShownWhileItStillMatches() = runBlocking {
        openNote("fob fox fob foo")
        app.select(TextRange(4))

        app.ui { app.search("f") }
        waitForCounter("2/4")
        assertEquals(TextRange(4, 5), app.selection)

        app.ui { app.search("fo") }
        waitForCounter("2/4")
        assertEquals(TextRange(4, 6), app.selection)

        app.ui { app.search("fob") }
        waitForCounter("2/2")
        assertEquals(TextRange(8, 11), app.selection)

        app.ui { app.search("foo") }
        waitForCounter("1/1")
        assertEquals(TextRange(12, 15), app.selection)
    }

    // ---- REPLACE ----

    @Test
    fun replaceTakesTheSelectedMatch() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }

        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForEditorText("foo QQ foo")
    }

    // A double-click or a long press on a match: the user picked it, and the counter follows
    @Test
    fun replaceTakesTheMatchTheUserSelects() = runBlocking {
        openNote("foo bar foo baz foo")
        app.ui { app.search("foo") }
        waitForCounter("1/3")

        app.select(TextRange(8, 11))
        waitForCounter("2/3")
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }

        app.waitForEditorText("foo bar X baz foo")
        waitForCounter("2/2")
        assertEquals(TextRange(14, 17), app.selection)
    }

    // Selected from its end back to its start
    @Test
    fun replaceTakesTheMatchTheUserSelectsBackwards() = runBlocking {
        openNote("foo bar foo baz foo")
        app.ui { app.search("foo") }
        waitForCounter("1/3")

        app.select(TextRange(11, 8))
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }

        app.waitForEditorText("foo bar X baz foo")
    }

    @Test
    fun replaceAfterTypingTakesTheMatchTheUserSelects() = runBlocking {
        openNote("foo bar")
        app.ui { app.search("foo") }
        waitForCounter("1/1")

        app.type("foo bar foo")
        app.select(TextRange(8, 11))
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }

        app.waitForEditorText("foo bar X")
        assertEquals(emptyList<NativeText>(), app.noteeManager.snackbars)
    }

    // The field of the note before can still send a change, which is dropped: it says nothing of
    // what the user selects in this one
    @Test
    fun aChangeFromTheFieldOfTheNoteBeforeLeavesTheMatchAlone() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "one", "Two" to "foo foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("one")
        app.waitForTabs(2)
        val bufferOfOne = app.bufferId
        app.ui { app.clickTab(1) }
        app.waitForEditorText("foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/2")

        // Its whole text selected, as long as the query
        app.ui { app.editorViewModel.onEditorTextFieldValueChange(bufferOfOne, TextFieldValue("one", TextRange(0, 3))) }
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }

        app.waitForEditorText("X foo")
    }

    // What the user selects is not a match: Replace still takes the one they went to
    @Test
    fun aSelectionThatIsNotAMatchLeavesTheMatchTheUserWentTo() = runBlocking {
        openNote("foo bar foo")
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }
        waitForCounter("2/2")

        app.select(TextRange(4, 7))
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }

        app.waitForEditorText("foo bar X")
    }

    @Test
    fun replaceAfterARefinedQueryTakesItsMatch() = runBlocking {
        openNote("ab ac ab")
        app.ui { app.search("a") }
        app.ui { app.clickNextMatch() }
        app.ui { app.clickNextMatch() }

        app.ui {
            app.search("ac")
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForEditorText("ab QQ ab")
    }

    @Test
    fun replaceOnEditedTextTakesTheMatchWhereItIsNow() = runBlocking {
        openNote("hello target")
        app.ui { app.search("target") }

        app.type("more words, hello target")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace() // typing moved the selection off the match: this click shows it again
        }
        assertEquals(TextRange(18, 24), app.selection)
        app.ui { app.clickReplace() }

        app.waitForEditorText("more words, hello QQ")
    }

    @Test
    fun replaceAfterTheSelectedMatchWentAwayChangesNothing() = runBlocking {
        openNote("foo bar foo")
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }
        waitForCounter("2/2")

        app.type("foo")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        assertEquals("foo", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
        waitForCounter("1/1") // what is left can be seen, and replaced with a second click
    }

    @Test
    fun replaceOnTextThatLostTheQueryChangesNothing() = runBlocking {
        openNote("foo bar")
        app.ui { app.search("foo") }

        app.type("bar")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        assertEquals("bar", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
    }

    @Test
    fun replaceOnAnotherNoteUsesItsOwnText() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "padding then foo", "Two" to "foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("padding then foo")
        app.waitForTabs(2)
        app.ui { app.search("foo") }
        waitForCounter("1/1")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("foo")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace() // nothing is selected in this note yet: this click shows its match
        }
        assertEquals(TextRange(0, 3), app.selection)
        app.ui { app.clickReplace() }

        app.waitForEditorText("QQ")
        app.waitForDatabaseText(notes[1].id, "QQ")
        assertEquals("padding then foo", app.databaseText(notes[0].id))
    }

    @Test
    fun replaceKeepsToTheSearchOptions() = runBlocking {
        openNote("concat cat")
        app.ui { app.toggleSearchOption(SearchOptionType.FULL_WORD) }
        app.ui { app.search("cat") }
        waitForCounter("1/1")

        app.type("cat concat cat")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace() // typing moved the selection off the match: this click shows it again
        }
        waitForCounter("1/2")
        app.ui { app.clickReplace() }

        app.waitForEditorText("QQ concat cat")
    }

    @Test
    fun replaceWithAnEmptyFieldStaysARefusal() = runBlocking {
        openNote("foo")
        app.ui { app.search("foo") }

        app.ui { app.clickReplace() }

        assertEquals("foo", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
    }

    @Test
    fun replaceWithAnEmptyQueryStaysARefusal() = runBlocking {
        openNote("foo")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        assertEquals("foo", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
    }

    // ---- REPLACE ALL ----

    @Test
    fun replaceAllOnEditedTextTakesTheMatchesWhereTheyAreNow() = runBlocking {
        openNote("foo x foo")
        app.ui { app.search("foo") }

        app.type("a longer line with foo, then foo and foo")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplaceAll()
        }

        app.waitForEditorText("a longer line with QQ, then QQ and QQ")
    }

    @Test
    fun replaceAllOnTextThatLostTheQueryChangesNothing() = runBlocking {
        openNote("foo x foo")
        app.ui { app.search("foo") }

        app.type("nothing")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplaceAll()
        }

        assertEquals("nothing", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
    }

    @Test
    fun replaceAllWithAnEmptyFieldStaysARefusal() = runBlocking {
        openNote("foo")
        app.ui { app.search("foo") }

        app.ui { app.clickReplaceAll() }

        assertEquals("foo", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
    }

    @Test
    fun aReplacementHoldingTheQueryIsNotReplacedAgain() = runBlocking {
        openNote("a a")
        app.ui { app.search("a") }

        app.ui {
            app.replaceBy("aa")
            app.clickReplaceAll()
        }

        app.waitForEditorText("aa aa")
    }

    // Not at the start of the note, which would scroll the editor to the top
    @Test
    fun aReplaceAllKeepsTheCursorAfterTheLastReplacement() = runBlocking {
        openNote("foo bar foo baz")
        app.ui { app.search("foo") }
        waitForCounter("1/2")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplaceAll()
        }

        app.waitForEditorText("QQ bar QQ baz")
        waitForCounter("")
        assertEquals(TextRange(9), app.selection)
    }

    @Test
    fun aReplaceAllDoesNotSelectAMatchInsideItsReplacements() = runBlocking {
        openNote("foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/2")

        app.ui {
            app.replaceBy("foo2")
            app.clickReplaceAll()
        }

        app.waitForEditorText("foo2 foo2")
        waitForCounter("0/2")
        assertEquals(TextRange(9), app.selection)
    }

    // The replacement puts a space before the second 'foo', which only now starts a word
    @Test
    fun aReplaceAllSelectsAMatchItMadeOutsideItsReplacements() = runBlocking {
        openNote("foofoo")
        app.ui { app.toggleSearchOption(SearchOptionType.START_WITH) }
        app.ui { app.search("foo") }
        waitForCounter("1/1")

        app.ui {
            app.replaceBy("a ")
            app.clickReplaceAll()
        }

        app.waitForEditorText("a foo")
        assertEquals(TextRange(2, 5), app.selection)
    }

    // ---- AFTER A REPLACE ----

    @Test
    fun aReplaceKeepsTheQueryAndTheReplacement() = runBlocking {
        openNote("foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/2")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForEditorText("QQ foo")
        assertEquals("foo", app.searchQuery)
        assertEquals("QQ", app.replacement)
        waitForCounter("1/1") // what is left is shown
        assertEquals(TextRange(3, 6), app.selection)
    }

    @Test
    fun aReplaceAllKeepsTheQueryAndTheReplacement() = runBlocking {
        openNote("foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/2")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplaceAll()
        }

        app.waitForEditorText("QQ QQ")
        assertEquals("foo", app.searchQuery)
        assertEquals("QQ", app.replacement)
        waitForCounter("") // nothing is left to find
    }

    @Test
    fun aReplaceAllAfterAReplaceTakesTheMatchesLeft() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }
        app.waitForEditorText("QQ foo foo")
        waitForCounter("1/2")

        app.ui { app.clickReplaceAll() }

        app.waitForEditorText("QQ QQ QQ")
        assertEquals(emptyList<NativeText>(), app.noteeManager.snackbars)
    }

    @Test
    fun aSecondReplaceTakesTheNextMatch() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }
        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }
        app.waitForEditorText("foo QQ foo")
        waitForCounter("2/2")
        assertEquals(TextRange(7, 10), app.selection)

        app.ui { app.clickReplace() }

        app.waitForEditorText("foo QQ QQ")
        assertEquals(emptyList<NativeText>(), app.noteeManager.snackbars)
    }

    @Test
    fun aReplaceGoesOnFromAMatchRightAfterIt() = runBlocking {
        openNote("foofoofoo")
        app.ui { app.search("foo") }
        waitForCounter("1/3")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForEditorText("QQfoofoo")
        waitForCounter("1/2")
        assertEquals(TextRange(2, 5), app.selection)
    }

    // Not at the start of the note, which would scroll the editor to the top
    @Test
    fun aReplaceThatLeavesNoMatchKeepsTheCursorAfterTheReplacement() = runBlocking {
        openNote("bar foo")
        app.ui { app.search("foo") }
        waitForCounter("1/1")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForEditorText("bar QQ")
        waitForCounter("")
        assertEquals(TextRange(6), app.selection)
    }

    @Test
    fun aReplaceOfTheLastMatchGoesBackToTheFirst() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.search("foo") }
        app.ui { app.clickPreviousMatch() }
        waitForCounter("3/3")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForEditorText("foo foo QQ")
        waitForCounter("1/2")
        assertEquals(TextRange(0, 3), app.selection)
    }

    @Test
    fun aReplaceOfTheLastMatchStaysAtTheEndWithoutCycleSearch() = runBlocking {
        openNote("foo foo foo")
        app.ui { app.toggleSearchOption(SearchOptionType.CYCLE_SEARCH) }
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }
        app.ui { app.clickNextMatch() }
        waitForCounter("3/3")

        app.ui {
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForEditorText("foo foo QQ")
        waitForCounter("2/2")
        assertEquals(TextRange(4, 7), app.selection)
    }

    @Test
    fun aReplaceOfTheLastMatchDoesNotSelectItsReplacementWithoutCycleSearch() = runBlocking {
        openNote("foo foo")
        app.ui { app.toggleSearchOption(SearchOptionType.CYCLE_SEARCH) }
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }
        waitForCounter("2/2")

        app.ui {
            app.replaceBy("foo2")
            app.clickReplace()
        }

        app.waitForEditorText("foo foo2")
        waitForCounter("1/2")
        assertEquals(TextRange(0, 3), app.selection) // the match before, not the one inside 'foo2'
    }

    @Test
    fun aReplaceWithOnlyItsReplacementLeftSelectsNothing() = runBlocking {
        openNote("foo")
        app.ui { app.search("foo") }

        app.ui {
            app.replaceBy("foo2")
            app.clickReplace()
        }

        app.waitForEditorText("foo2")
        waitForCounter("0/1")
        assertEquals(TextRange(4), app.selection)
        app.ui { app.clickReplace() } // nothing is selected: this click shows the match
        assertEquals("foo2", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
    }

    @Test
    fun aReplaceWithOnlyItsReplacementLeftSelectsNothingWithoutCycleSearch() = runBlocking {
        openNote("foo")
        app.ui { app.toggleSearchOption(SearchOptionType.CYCLE_SEARCH) }
        app.ui { app.search("foo") }

        app.ui {
            app.replaceBy("foo2")
            app.clickReplace()
        }

        app.waitForEditorText("foo2")
        waitForCounter("0/1")
        assertEquals(TextRange(4), app.selection)
    }

    @Test
    fun aSecondReplaceDoesNotTakeAReplacementHoldingTheQuery() = runBlocking {
        openNote("a a")
        app.ui { app.search("a") }
        app.ui {
            app.replaceBy("aa")
            app.clickReplace()
        }
        app.waitForEditorText("aa a")

        app.ui { app.clickReplace() }

        app.waitForEditorText("aa aa")
    }

    @Test
    fun aReplaceAfterTypingDoesNotTakeAMatchThatIsNotSelected() = runBlocking {
        openNote("foo bar foo")
        app.ui { app.search("foo") }
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }
        app.waitForEditorText("X bar foo")
        assertEquals(TextRange(6, 9), app.selection)

        app.type("foo X bar foo") // 'foo ' typed at the start, the cursor leaves the match
        app.ui { app.clickReplace() }

        assertEquals("foo X bar foo", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
        waitForCounter("1/2") // what is there now is shown, for a second click to take
        assertEquals(TextRange(0, 3), app.selection)
    }

    @Test
    fun aReplaceAfterSwitchingNotesDoesNotTakeAMatchThatIsNotSelected() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo foo", "Two" to "bar foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo foo")
        app.waitForTabs(2)
        app.ui { app.search("foo") }
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }
        app.waitForEditorText("X foo")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("bar foo")
        app.ui { app.clickReplace() }

        assertEquals("bar foo", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
        assertEquals(TextRange(4, 7), app.selection) // the match of this note is shown
    }

    @Test
    fun theCounterBelongsToTheNoteShown() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo foo", "Two" to "foo foo foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo foo")
        app.waitForTabs(2)
        app.ui { app.search("foo") }
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }
        app.waitForEditorText("X foo")
        waitForCounter("1/1")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("foo foo foo")
        waitForCounter("") // this note has not been searched yet
        app.ui { app.clickReplace() } // and nothing is selected in it: this click shows its matches

        waitForCounter("1/3")
        assertEquals("foo foo foo", app.editorText)
    }

    // The same text, but not the note the user went through
    @Test
    fun aReplaceAfterSwitchingToANoteWithTheSameTextDoesNotTakeAMatch() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo foo", "Two" to "foo foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo foo")
        app.waitForTabs(2)
        app.ui { app.search("foo") }
        app.ui { app.clickNextMatch() }
        waitForCounter("2/2")

        app.ui { app.clickTab(1) }
        app.waitUntil("the second note is open") { app.openNoteId == notes[1].id }
        app.ui {
            app.replaceBy("X")
            app.clickReplace()
        }

        assertEquals("foo foo", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)
        app.noteRepository.noteEditorSession.flush()
        assertEquals("foo foo", app.databaseText(notes[1].id))
    }

    @Test
    fun theArrowsWorkAfterAReplaceAll() = runBlocking {
        openNote("foo foo")
        app.ui { app.search("foo") }
        waitForCounter("1/2")
        app.ui {
            app.replaceBy("QQ")
            app.clickReplaceAll()
        }
        app.waitForEditorText("QQ QQ")

        app.ui {
            app.clickNextMatch()
            app.clickPreviousMatch()
        }

        assertEquals("QQ QQ", app.editorText)
        waitForCounter("")
    }

    // ---- A MERGE FROM ANOTHER DEVICE DURING A REPLACE ----

    // The text another device merges between the moment the click reads the note and the one it
    // writes it: the session asks which notes are read-only in the middle of each write
    private fun mergeDuringTheNextWrite(merged: String) {
        val session = app.noteRepository.noteEditorSession
        val noteId = session.editorStateFlow.value.noteId!!
        var isMerged = false
        session.readOnlyNoteIds = {
            if (!isMerged) {
                isMerged = true
                session.applyLiveRemoteMerge(noteId) { merged }
            }
            emptySet()
        }
    }

    @Test
    fun replaceAllKeepsATextMergedMeanwhile() = runBlocking {
        openNote("foo foo")
        app.ui { app.search("foo") }

        app.ui {
            app.replaceBy("QQ")
            mergeDuringTheNextWrite("foo foo from the other device")
            app.clickReplaceAll()
        }

        assertEquals("foo foo from the other device", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)

        app.ui { app.clickReplaceAll() }
        app.waitForEditorText("QQ QQ from the other device")
    }

    @Test
    fun replaceKeepsATextMergedMeanwhile() = runBlocking {
        openNote("foo foo")
        app.ui { app.search("foo") }

        app.ui {
            app.replaceBy("QQ")
            mergeDuringTheNextWrite("foo foo from the other device")
            app.clickReplace()
        }

        assertEquals("foo foo from the other device", app.editorText)
        assertEquals(replaceFailed, app.noteeManager.snackbars)

        app.ui { app.clickReplace() }
        app.waitForEditorText("QQ foo from the other device")
    }
}
