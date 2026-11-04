package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.toolbar_undo
import org.jetbrains.compose.resources.StringResource
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NoteeVariableFieldTest {

    private val app = EditorTestApp()

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private suspend fun openNote(text: String): Long {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.settle()
        return notes[0].id
    }

    private fun toolbarButton(label: StringResource) =
        app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == label }

    private fun clickUndo() = app.ui { toolbarButton(Res.string.toolbar_undo).action!!() }

    @Test
    fun yesNoFieldShowsSwitchAndClickingTogglesValueAndUpdatesEditorAndDatabase() = runBlocking {
        val noteId = openNote("::var[Fait]{fait=false}")
        app.waitUntil("the switch is rendered off") {
            scene.toggles.singleOrNull()?.first == ToggleableState.Off
        }

        val toggle = scene.toggles.single()
        scene.clickAt(toggle.second.x, toggle.second.y)

        app.waitForEditorText("::var[Fait]{fait=true}")
        app.waitForDatabaseText(noteId, "::var[Fait]{fait=true}")
        app.waitUntil("the switch is rendered on") {
            scene.toggles.singleOrNull()?.first == ToggleableState.On
        }

        val onToggle = scene.toggles.single()
        scene.clickAt(onToggle.second.x, onToggle.second.y)

        app.waitForEditorText("::var[Fait]{fait=false}")
        app.waitForDatabaseText(noteId, "::var[Fait]{fait=false}")
        app.waitUntil("the switch is rendered off again") {
            scene.toggles.singleOrNull()?.first == ToggleableState.Off
        }
    }

    @Test
    fun yesNoFieldWithTrueInAnyCaseShowsSwitchOn() = runBlocking {
        openNote("::var[Fait]{fait=True}")
        app.waitUntil("the switch is rendered on") {
            scene.toggles.singleOrNull()?.first == ToggleableState.On
        }
    }

    @Test
    fun readOnlyYesNoFieldCannotBeToggledAndWritesNothing() = runBlocking {
        val noteId = openNote("::var-ro[Fait]{fait=false}")
        app.waitUntil("the read-only switch is rendered off") {
            scene.toggles.singleOrNull()?.first == ToggleableState.Off
        }

        val toggle = scene.toggles.single()
        scene.clickAt(toggle.second.x, toggle.second.y)
        app.settle()

        assertEquals("::var-ro[Fait]{fait=false}", app.editorText)
        assertEquals("::var-ro[Fait]{fait=false}", app.databaseText(noteId))
        assertEquals(ToggleableState.Off, scene.toggles.single().first)
    }

    @Test
    fun choiceFieldListsOptionsAndChoosingSecondWritesSpelledAsInOptions() = runBlocking {
        val noteId = openNote("::var[Magasin]{m=marché options=marché,\"Super U\",bio}")
        app.waitUntil("the variable is rendered") {
            app.openVariable?.uiState?.value == "marché"
        }
        app.waitUntil("the choice box shows value") {
            scene.textFields.any { it.first == "marché" }
        }

        val field = scene.textFields.first { it.first == "marché" }
        scene.clickAt(field.second.x, field.second.y)

        app.waitUntil("options menu lists the three options") {
            scene.texts.any { it.first == "marché" } &&
                scene.texts.any { it.first == "Super U" } &&
                scene.texts.any { it.first == "bio" }
        }

        val secondOption = scene.texts.first { it.first == "Super U" }
        scene.clickAt(secondOption.second.center.x, secondOption.second.center.y)

        app.waitForEditorText("::var[Magasin]{m=\"Super U\" options=marché,\"Super U\",bio}")
        app.waitForDatabaseText(noteId, "::var[Magasin]{m=\"Super U\" options=marché,\"Super U\",bio}")
    }

    @Test
    fun switchToggleCanBeUndone() = runBlocking {
        val noteId = openNote("::var[Fait]{fait=false}")
        app.waitUntil("the switch is rendered off") {
            scene.toggles.singleOrNull()?.first == ToggleableState.Off
        }

        val toggle = scene.toggles.single()
        scene.clickAt(toggle.second.x, toggle.second.y)

        app.waitForEditorText("::var[Fait]{fait=true}")
        app.waitForDatabaseText(noteId, "::var[Fait]{fait=true}")

        clickUndo()

        app.waitForEditorText("::var[Fait]{fait=false}")
        app.waitForDatabaseText(noteId, "::var[Fait]{fait=false}")
        app.waitUntil("the switch is rendered off after undo") {
            scene.toggles.singleOrNull()?.first == ToggleableState.Off
        }
    }

    @Test
    fun switchDoesNotTakeKeyboardFocus() = runBlocking {
        openNote("::var[Fait]{fait=false}")
        app.waitUntil("the switch is rendered off") {
            scene.toggles.singleOrNull()?.first == ToggleableState.Off
        }

        val toggle = scene.toggles.single()
        scene.clickAt(toggle.second.x, toggle.second.y)

        assertNull(scene.focusedBounds)
        assertNull(scene.focusedFieldSelection)
    }

    @Test
    fun choiceFieldNotEditDoesNotOpenMenu() = runBlocking {
        openNote("::var-ro[Magasin]{m=marché options=marché,\"Super U\",bio}")
        app.waitUntil("the variable is rendered") {
            app.openVariable?.uiState?.value == "marché"
        }
        val field = scene.textFields.first { it.first == "marché" }
        scene.clickAt(field.second.x, field.second.y)
        app.settle()

        assertFalse(scene.texts.any { it.first == "Super U" })
    }

    @Test
    fun textFieldAndNumberFieldStillBehaveAsBefore() = runBlocking {
        val noteId = openNote("::var[Nom]{nom=Jean}\n::var[Age]{age=42}")
        app.waitUntil("both variables are rendered") {
            scene.textFields.any { it.first == "Jean" } && scene.textFields.any { it.first == "42" }
        }

        val ageField = scene.textFields.first { it.first == "42" }
        assertEquals("42", ageField.first)
        val nameField = scene.textFields.first { it.first == "Jean" }
        assertEquals("Jean", nameField.first)
    }

    @Test
    fun choiceWithValueNotAmongOptionsShowsRedOutline() = runBlocking {
        openNote("::var[M]{m=x options=a,b}")
        app.waitUntil("the variable is rendered") {
            app.openVariable?.uiState?.value == "x"
        }
        app.waitUntil("the field is rendered with error") {
            scene.boundsOf {
                it.config.getOrNull(SemanticsProperties.EditableText)?.text == "x" &&
                    SemanticsProperties.Error in it.config
            } != null
        }
    }

    @Test
    fun choiceWithCommasInQuotesListsAllOptionsCorrectly() = runBlocking {
        val noteId = openNote("::var[Taille]{t=\"1 L\" options=\"0,5 L\",\"1 L\",\"1,5 L\"}")
        app.waitUntil("the variable is rendered") {
            app.openVariable?.uiState?.value == "1 L"
        }
        val field = scene.textFields.first { it.first == "1 L" }
        scene.clickAt(field.second.x, field.second.y)

        app.waitUntil("all quoted options are listed") {
            scene.texts.any { it.first == "0,5 L" } &&
                scene.texts.any { it.first == "1 L" } &&
                scene.texts.any { it.first == "1,5 L" }
        }

        val firstOption = scene.texts.first { it.first == "0,5 L" }
        scene.clickAt(firstOption.second.center.x, firstOption.second.center.y)

        app.waitForEditorText("::var[Taille]{t=\"0,5 L\" options=\"0,5 L\",\"1 L\",\"1,5 L\"}")
        app.waitForDatabaseText(noteId, "::var[Taille]{t=\"0,5 L\" options=\"0,5 L\",\"1 L\",\"1,5 L\"}")
    }

    @Test
    fun choiceSelectionCanBeUndone() = runBlocking {
        val noteId = openNote("::var[M]{m=a options=a,b}")
        app.waitUntil("variable is rendered") { app.openVariable?.uiState?.value == "a" }

        val field = scene.textFields.first { it.first == "a" }
        scene.clickAt(field.second.x, field.second.y)
        app.waitUntil("options are open") { scene.texts.any { it.first == "b" } }

        val optionB = scene.texts.first { it.first == "b" }
        scene.clickAt(optionB.second.center.x, optionB.second.center.y)

        app.waitForEditorText("::var[M]{m=b options=a,b}")
        app.waitForDatabaseText(noteId, "::var[M]{m=b options=a,b}")

        clickUndo()

        app.waitForEditorText("::var[M]{m=a options=a,b}")
        app.waitForDatabaseText(noteId, "::var[M]{m=a options=a,b}")
    }
}
