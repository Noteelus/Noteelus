package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The value a field is given comes from a parse of the note, which runs after each keystroke and
// can be behind. What is typed in the field must never be lost to it
class NoteeVariableTest {

    // What the field sent, one value per keystroke
    private val sent = CopyOnWriteArrayList<String>()

    // The value of the note as the last parse read it
    private var valueOfTheNote by mutableStateOf("")

    private var other by mutableStateOf("")

    private val screen = TestScene {
        Column {
            NoteeVariable(
                uiState = NoteeVariableUiState(
                    editType = "edit",
                    inputType = "str",
                    onValueChange = { sent += it },
                    name = "age",
                    label = AnnotatedString("Age"),
                    value = valueOfTheNote,
                )
            )
            // Somewhere else to put the focus
            TextField(value = other, onValueChange = { other = it })
        }
    }

    @AfterTest
    fun closeScene() {
        screen.close()
    }

    private val field get() = screen.textFields[0]
    private val otherField get() = screen.textFields[1]

    private suspend fun assertFieldShows(text: String) {
        withTimeoutOrNull(3_000) {
            while (field.first != text) delay(10)
        }
        assertEquals(text, field.first)
    }

    // One key, then the frames that follow it
    private suspend fun typeKey(char: Char) {
        screen.typeText(char.toString())
        delay(100)
    }

    private suspend fun clickTheField() {
        delay(100)
        val (x, y) = field.second
        screen.clickAt(x, y)
        delay(100)
    }

    @Test
    fun keysTypedWhileTheParseIsBehindAreAllKept() = runBlocking {
        clickTheField()

        "432".forEach { typeKey(it) }

        assertEquals(listOf("4", "43", "432"), sent)
        assertFieldShows("432")
    }

    @Test
    fun anOlderValueFromTheNoteDoesNotReplaceWhatIsTyped() = runBlocking {
        clickTheField()
        typeKey('4')
        typeKey('3')

        valueOfTheNote = "4"
        delay(100)
        typeKey('2')

        assertEquals(listOf("4", "43", "432"), sent)
        assertFieldShows("432")
    }

    @Test
    fun theFieldShowsTheValueOfTheNoteWhenItHasNoFocus() = runBlocking {
        valueOfTheNote = "7"
        assertFieldShows("7")

        valueOfTheNote = "8"
        assertFieldShows("8")
    }

    @Test
    fun theFieldShowsTheNoteAgainOnceTheFocusHasGone() = runBlocking {
        clickTheField()
        typeKey('5')
        assertFieldShows("5")

        val (x, y) = otherField.second
        screen.clickAt(x, y)
        delay(100)

        assertFieldShows("")
        valueOfTheNote = "9"
        assertFieldShows("9")
    }
}
