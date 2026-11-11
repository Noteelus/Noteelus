package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeFieldSettingsUiState
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_field_settings
import noteelus.composeapp.generated.resources.composition_field_settings_apply
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The settings of a field in the pane: each control writes only its part of the ::var line, in one
// step of Annuler, and the value stays what it was
class FieldSettingsPaneTest {

    private val app = EditorTestApp()

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(
            LocalUriHandler provides platformUriHandler,
            LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp),
        ) {
            ProvideNoteeContextMenus {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private val fields get() = app.renderedItems.filterIsInstance<CompositionItem.Variable>()
    private val variable get() = fields.single().uiState
    private val settings: NoteeFieldSettingsUiState get() = variable.settings!!

    private var opened = 0
    private val settingsLabel = runBlocking { getString(Res.string.composition_field_settings) }
    private val applyLabel = runBlocking { getString(Res.string.composition_field_settings_apply) }

    // The dialog's animations run on the scene's clock
    private fun settle() = repeat(3) {
        scene.clockMillis += 1_000
        scene.renderFrame()
        Thread.sleep(30)
    }

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }

    private fun isText(text: String): (SemanticsNode) -> Boolean =
        { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

    // Each case has a note of its own: the pane could not tell two notes of the same text apart
    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the field is rendered") { fields.singleOrNull()?.key?.startsWith("${app.bufferId}:") == true }
    }

    private val note = "Avant\n\n::var[Budget]{budget=80 options=80,90}\n\nAprès"
    private val reading = "Avant\n\n::var[Budget]{budget=80}\n\nAprès\n\n::var-hide{reste=\${budget - 5}}\n\nIl reste \$budget."

    // Runs the change on the note's field, checks the note after it and after one Annuler
    private suspend fun runs(start: String = note, change: (NoteeFieldSettingsUiState) -> Unit, expected: String) {
        val own = start.replace("Après", "Après $opened")
        val written = expected.replace("Après", "Après $opened")
        openNote(own)
        val state = settings
        app.ui { change(state) }
        app.waitForEditorText(written)
        undo()
        app.waitForEditorText(own)
    }

    @Test
    fun eachControlWritesOnlyItsPartOfTheLineInOneStep() = runBlocking {
        runs(change = { it.onValidate(it.initial.copy(label = "Reste")) }, expected = note.replace("[Budget]", "[Reste]"))
        runs(change = { it.onValidate(it.initial.copy(label = "")) }, expected = note.replace("[Budget]", ""))
        runs(change = { it.onValidate(it.initial.copy(name = "reste")) }, expected = note.replace("budget=", "reste="))
        runs(change = { it.onValidate(it.initial.copy(type = "str")) }, expected = note.replace("::var[", "::var-str[").replace(" options=80,90", ""))
        runs(change = { it.onValidate(it.initial.copy(options = listOf("80", "100", "Très bien"))) }, expected = note.replace("80,90", "80,100,\"Très bien\""))
    }

    @Test
    fun theTypeChoiceGetsItsOptionsAndLeavingItDropsThem() = runBlocking {
        val plain = "Avant\n\n::var[Ville]{ville=Lyon}\n\nAprès"
        runs(
            start = plain,
            change = { it.onValidate(it.initial.copy(type = "choice", options = listOf("Lyon", "Saint Étienne"))) },
            expected = plain.replace("::var[", "::var-choice[").replace("Lyon}", "Lyon options=Lyon,\"Saint Étienne\"}"),
        )
        runs(change = { it.onValidate(it.initial.copy(type = "num")) }, expected = note.replace("::var[", "::var-num[").replace(" options=80,90", ""))
    }

    @Test
    fun theValueIsKeptWhateverTheTypeAndNothingChangedWritesNothing() = runBlocking {
        val text = "Avant\n\n::var[Nom]{nom=Jean}\n\nAprès"
        runs(start = text, change = { it.onValidate(it.initial.copy(type = "num")) }, expected = text.replace("::var[", "::var-num["))
        openNote(text.replace("Après", "Après $opened"))
        val before = app.editorText
        val state = settings
        app.ui { state.onValidate(state.initial) }
        Thread.sleep(300)
        assertEquals(before, app.editorText)
    }

    @Test
    fun everythingAtOnceIsOneStepOfAnnuler() = runBlocking {
        runs(
            change = { it.onValidate(it.initial.copy(name = "reste", label = "Reste", type = "int", options = emptyList())) },
            expected = note.replace("::var[Budget]{budget=80 options=80,90}", "::var-int[Reste]{reste=80}"),
        )
    }

    @Test
    fun aNameThatDoesNotReadIsRefused() = runBlocking {
        openNote(note.replace("Après", "Après $opened"))
        assertTrue(settings.accepts(settings.initial.copy(name = "reste")))
        assertTrue(!settings.accepts(settings.initial.copy(name = "mon budget")))
        assertTrue(!settings.accepts(settings.initial.copy(label = "a ] b")))
        val before = app.editorText
        val state = settings
        app.ui { state.onValidate(state.initial.copy(name = "mon budget")) }
        Thread.sleep(300)
        assertEquals(before, app.editorText)
    }

    // The formulas and the $name that read the field are counted, and a rename never rewrites them
    @Test
    fun aRenameCountsWhatReadsTheNameAndNeverRewritesIt() = runBlocking {
        runs(
            start = reading,
            change = { state ->
                assertEquals(2, state.readers())
                state.onValidate(state.initial.copy(name = "budget2"))
            },
            expected = reading.replace("budget=80", "budget2=80"),
        )
    }

    @Test
    fun aFieldNotForEditingOrInANoteOfANewerVersionHasNoSettings() = runBlocking {
        openNote("::var-ro[Budget]{budget=80}")
        assertNull(variable.settings)
        openNote("::var[Reste]{reste=\${1 + 1}}")
        assertNull(variable.settings)
        openNote("::notee{v=99}\n::var[Budget]{budget=80}")
        assertNull(variable.settings)
        openNote("::var[Budget]{budget=80}")
        assertNotNull(variable.settings); Unit
    }

    // The menu of the field offers the dialog, which writes what is typed in it when Valider is clicked
    @Test
    fun theMenuOpensTheDialogAndValiderWritesItsLabel() = runBlocking {
        val own = "Avant\n\n::var[Budget]{budget=Paul}\n\nAprès $opened"
        openNote(own)
        app.waitUntil("the field is drawn") { scene.texts.any { it.first == "BUDGET :" } }
        val name = scene.texts.first { it.first == "BUDGET :" }.second
        scene.rightClickAt(name.center.x, name.center.y)
        app.waitUntil("the field's menu offers its settings") { scene.popupTexts.any { it.first == settingsLabel } }
        scene.clickOn(isText(settingsLabel))
        app.waitUntil("the dialog is open") { scene.textFields.any { it.first == "budget" } }
        settle()

        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "Budget" }
        app.waitUntil("the label field has the focus") { scene.focusedFieldText == "Budget" }
        scene.typeText("!")
        app.waitUntil("the label is typed") { scene.focusedFieldText == "Budget!" || scene.focusedFieldText == "!Budget" }
        val typed = scene.focusedFieldText!!
        settle()
        scene.clickOn(isText(applyLabel))
        settle()
        app.waitForEditorText(own.replace("[Budget]", "[$typed]"))
        undo()
        app.waitForEditorText(own)
    }
}
