package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.notee.NoteeFieldSettings
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeFieldSettingsDialog
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeFieldSettingsUiState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_field_settings_add_choice
import noteelus.composeapp.generated.resources.composition_field_settings_apply
import noteelus.composeapp.generated.resources.composition_field_settings_choices
import noteelus.composeapp.generated.resources.composition_field_settings_type_bool
import noteelus.composeapp.generated.resources.composition_field_settings_type_choice
import noteelus.composeapp.generated.resources.composition_field_settings_type_num
import noteelus.composeapp.generated.resources.composition_field_settings_type_str
import noteelus.composeapp.generated.resources.composition_field_settings_value_unfit_hint
import noteelus.composeapp.generated.resources.composition_warning_formulas_read
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FieldSettingsDialogTest {

    // The dialog and its menus move on frame by frame: let a click or a key reach the screen
    // The form scrolls on its own, inside a viewport smaller than the window: back to its top, then
    // down until what matches shows whole, as a user would scroll to it
    private fun reveal(scene: TestScene, matches: (SemanticsNode) -> Boolean) {
        scene.scrollBy(matches, -5_000f)
        settle(scene)
        repeat(20) {
            if (scene.boundsOf(matches) == scene.fullBoundsOf(matches)) return
            scene.scrollBy(matches, 60f)
            settle(scene)
        }
    }

    private fun settle(scene: TestScene) {
        repeat(3) {
            scene.clockMillis += 1_000
            scene.renderFrame()
            Thread.sleep(30)
        }
    }

    // The dialog sizes itself by the window the app gives it
    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) { NoteeTheme { content() } }
    }

    private class FakeState(
        initial: NoteeFieldSettings,
        value: String = "",
        var readersCount: Int = 0,
        var acceptsSetting: (NoteeFieldSettings) -> Boolean = { true },
    ) {
        var validatedSettings: NoteeFieldSettings? = null
        var isDismissed: Boolean = false

        val uiState = NoteeFieldSettingsUiState(
            initial = initial,
            value = value,
            readers = { readersCount },
            accepts = { acceptsSetting(it) },
            onValidate = { validatedSettings = it },
        )

        val onDismiss: () -> Unit = { isDismissed = true }
    }

    // 1. Opening with NoteeFieldSettings("budget", "Budget", "num"): the name field shows budget,
    // the label field Budget, the type field shows « Nombre », no choices section
    @Test
    fun openingShowsInitialFieldsAndNoChoicesSection() = runBlocking {
        val fake = FakeState(NoteeFieldSettings("budget", "Budget", "num"))
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fake.uiState, fake.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            val numText = getString(Res.string.composition_field_settings_type_num)
            val choicesHeader = getString(Res.string.composition_field_settings_choices)
            val fields = scene.textFields
            assertTrue(fields.any { it.first == "budget" })
            assertTrue(fields.any { it.first == "Budget" })
            assertTrue(fields.any { it.first == numText })
            assertTrue(scene.texts.none { it.first.equals(choicesHeader, ignoreCase = true) })
        }
    }

    // 2. Typing in the label field and Valider: onValidate gets the new label and the same name,
    // type, options. Same for the name field
    @Test
    fun typingInLabelOrNameFieldUpdatesValidatedSettings() = runBlocking {
        val applyText = getString(Res.string.composition_field_settings_apply)

        // Typing in label field
        val fakeLabel = FakeState(NoteeFieldSettings("budget", "Budget", "num"))
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fakeLabel.uiState, fakeLabel.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            val labelField = scene.textFields.first { it.first == "Budget" }
            scene.clickAt(labelField.second.x, labelField.second.y)
            settle(scene)
            scene.typeText(" Extra")
            settle(scene)
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyText } == true }
            assertEquals(NoteeFieldSettings("budget", "Budget Extra", "num"), fakeLabel.validatedSettings)
            assertTrue(fakeLabel.isDismissed)
        }

        // Typing in name field
        val fakeName = FakeState(NoteeFieldSettings("budget", "Budget", "num"))
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fakeName.uiState, fakeName.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            val nameField = scene.textFields.first { it.first == "budget" }
            scene.clickAt(nameField.second.x, nameField.second.y)
            settle(scene)
            scene.typeText("2")
            settle(scene)
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyText } == true }
            assertEquals(NoteeFieldSettings("budget2", "Budget", "num"), fakeName.validatedSettings)
            assertTrue(fakeName.isDismissed)
        }
    }

    // 3. Picking « Oui / Non » in the type drop-down: onValidate gets type bool. Picking « Choix »
    // shows the section « Choix » with the initial options as rows, « Ajouter un choix » appends an
    // empty row, a row's remove icon removes it, move down on the first of a,b,c gives b,a,c,
    // move up on the last gives a,c,b; then Valider gives that list and type choice
    @Test
    fun pickingBoolOrChoiceAndManipulatingChoicesList() = runBlocking {
        val applyText = getString(Res.string.composition_field_settings_apply)
        val numText = getString(Res.string.composition_field_settings_type_num)
        val boolText = getString(Res.string.composition_field_settings_type_bool)
        val choiceText = getString(Res.string.composition_field_settings_type_choice)
        val choicesHeader = getString(Res.string.composition_field_settings_choices)
        val addChoiceText = getString(Res.string.composition_field_settings_add_choice)

        // 1. Picking bool
        val fakeBool = FakeState(NoteeFieldSettings("flag", "Flag", "num"))
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fakeBool.uiState, fakeBool.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            val typeField = scene.textFields.first { it.first == numText }
            scene.clickAt(typeField.second.x, typeField.second.y)
            settle(scene)
            val boolItem = scene.popupTexts.first { it.first == boolText }
            scene.clickAt(boolItem.second.center.x, boolItem.second.center.y)
            settle(scene)
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyText } == true }
            assertEquals("bool", fakeBool.validatedSettings?.type)
        }

        // 2. Picking choice and manipulating choices list: a, b, c
        val fakeChoice = FakeState(NoteeFieldSettings("mode", "Mode", "num", listOf("a", "b", "c")))
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fakeChoice.uiState, fakeChoice.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            // Open dropdown and pick Choice
            val typeField = scene.textFields.first { it.first == numText }
            scene.clickAt(typeField.second.x, typeField.second.y)
            settle(scene)
            val choiceItem = scene.popupTexts.first { it.first == choiceText }
            scene.clickAt(choiceItem.second.center.x, choiceItem.second.center.y)
            settle(scene)

            // Section "Choix" is shown
            assertTrue(scene.texts.any { it.first.equals(choicesHeader, ignoreCase = true) })
            assertTrue(scene.textFields.any { it.first == "a" })
            assertTrue(scene.textFields.any { it.first == "b" })
            assertTrue(scene.textFields.any { it.first == "c" })

            // Add a choice appends an empty row
            reveal(scene) { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == addChoiceText } == true }
            settle(scene)
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == addChoiceText } == true }
            settle(scene)
            // The form scrolls on its own: the new row is below what shows
            reveal(scene) { node -> node.config.getOrNull(SemanticsProperties.EditableText)?.text == "" }
            settle(scene)
            assertEquals(4, scene.textFields.filter { it.first in listOf("a", "b", "c", "") }.size)

            // Helper to find clickable icon buttons in a row for a given option text
            fun rowButtons(optionText: String): List<Rect> {
                reveal(scene) { node -> node.config.getOrNull(SemanticsProperties.EditableText)?.text == optionText }
                settle(scene)
                val fieldBounds = scene.allBoundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.EditableText)?.text == optionText
                }.first()
                return scene.allBoundsOf { node -> SemanticsActions.OnClick in node.config }
                    .filter { it.top >= fieldBounds.top - 5f && it.bottom <= fieldBounds.bottom + 5f && it.left > fieldBounds.right }
                    .sortedBy { it.left }
            }

            // Remove the empty row (the 4th row's Trash is its rightmost button)
            val emptyRowTrash = rowButtons("").last()
            scene.clickAt(emptyRowTrash.center.x, emptyRowTrash.center.y)
            settle(scene)
            assertEquals(3, scene.allBoundsOf { node -> node.config.getOrNull(SemanticsProperties.EditableText)?.text in listOf("a", "b", "c") }.size)

            // Move down on the first of a,b,c gives b,a,c
            // On first row ("a"), move up is inactive, so rowButtons has [MoveDown, Trash]
            val aButtons = rowButtons("a")
            val moveDownA = aButtons.first()
            scene.clickAt(moveDownA.center.x, moveDownA.center.y)
            settle(scene)

            // Revert back so we test moving up on the last row of a,b,c giving a,c,b:
            // "a" is now in the middle, so rowButtons("a") has [MoveUp, MoveDown, Trash]
            val aMiddleButtons = rowButtons("a")
            val moveUpA = aMiddleButtons.first()
            scene.clickAt(moveUpA.center.x, moveUpA.center.y)
            settle(scene)

            // Move up on the last ("c"): rowButtons("c") has [MoveUp, Trash]
            val cButtons = rowButtons("c")
            val moveUpC = cButtons.first()
            scene.clickAt(moveUpC.center.x, moveUpC.center.y)
            settle(scene)

            // Apply gives that list (a, c, b) and type choice
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyText } == true }
            assertEquals("choice", fakeChoice.validatedSettings?.type)
            assertEquals(listOf("a", "c", "b"), fakeChoice.validatedSettings?.options)
        }
    }

    // 4. Rename warning: readers = { 2 }, typing x after budget shows the plural text with 2 and budget;
    // typing Backspace hides it; with readers = { 0 } it never shows; a rename of only the case (Budget)
    // does not show it
    @Test
    fun renameWarningShowsOnlyWhenDifferentCaseInsensitiveAndReadersExist() = runBlocking {
        val warningText = getPluralString(Res.plurals.composition_warning_formulas_read, 2, 2, "budget")

        // 1. readers = 2
        val fake2 = FakeState(NoteeFieldSettings("budget", "Budget", "num"), readersCount = 2)
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fake2.uiState, fake2.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            assertTrue(scene.texts.none { it.first == warningText })

            val nameField = scene.textFields.first { it.first == "budget" }
            scene.clickAt(nameField.second.x, nameField.second.y)
            settle(scene)
            scene.typeText("x")
            settle(scene)
            assertTrue(scene.texts.any { it.first == warningText })

            scene.pressKey(Key.Backspace)

            settle(scene)
            assertTrue(scene.texts.none { it.first == warningText })
        }

        // 2. readers = 0: never shows
        val fake0 = FakeState(NoteeFieldSettings("budget", "Budget", "num"), readersCount = 0)
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fake0.uiState, fake0.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            val nameField = scene.textFields.first { it.first == "budget" }
            scene.clickAt(nameField.second.x, nameField.second.y)
            settle(scene)
            scene.typeText("x")
            settle(scene)
            val warningText0 = getPluralString(Res.plurals.composition_warning_formulas_read, 0, 0, "budget")
            assertTrue(scene.texts.none { it.first == warningText || it.first == warningText0 })
        }

        // 3. Rename of only case (Budget) does not show it
        val fakeCase = FakeState(NoteeFieldSettings("budget", "Budget", "num"), readersCount = 2)
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fakeCase.uiState, fakeCase.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            val nameField = scene.textFields.first { it.first == "budget" }
            scene.clickAt(nameField.second.x, nameField.second.y)
            settle(scene)
            // The caret is at the end: the name is erased, then typed again with a capital
            repeat("budget".length) { scene.pressKey(Key.Backspace) }
            scene.typeText("Budget")
            settle(scene)
            assertTrue(scene.texts.none { it.first == warningText })
        }
    }

    // 5. accepts = { false }: Valider does nothing (onValidate not called, onDismiss not called either),
    // the name a b is outlined (check isError through the semantics or that the dialog still shows).
    // Annuler and Esc call onDismiss and never onValidate
    @Test
    fun acceptsFalseDisablesConfirmAndAnnulerOrEscDismisses() = runBlocking {
        val applyText = getString(Res.string.composition_field_settings_apply)
        val cancelText = getString(Res.string.dialog_box_dismiss_button)

        val fake = FakeState(NoteeFieldSettings("a b", "Label", "num"), acceptsSetting = { false })
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fake.uiState, fake.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyText } == true }
            assertNull(fake.validatedSettings)
            assertFalse(fake.isDismissed)

            // Dialog still shows
            assertTrue(scene.texts.any { it.first == applyText })

            // Annuler calls onDismiss and never onValidate
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == cancelText } == true }
            assertTrue(fake.isDismissed)
            assertNull(fake.validatedSettings)
        }

        // Esc calls onDismiss and never onValidate
        val fakeEsc = FakeState(NoteeFieldSettings("budget", "Budget", "num"))
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fakeEsc.uiState, fakeEsc.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            scene.pressKey(Key.Escape)
            settle(scene)
            assertTrue(fakeEsc.isDismissed)
            assertNull(fakeEsc.validatedSettings)
        }
    }

    // 6. The hint: value = "abc" with type num shows the hint with abc; picking « Texte » hides it
    @Test
    fun hintShowsWhenValueDoesNotFitTypeAndHidesWhenItFits() = runBlocking {
        val hintText = getString(Res.string.composition_field_settings_value_unfit_hint, "abc")
        val numText = getString(Res.string.composition_field_settings_type_num)
        val strText = getString(Res.string.composition_field_settings_type_str)

        val fake = FakeState(NoteeFieldSettings("count", "Count", "num"), value = "abc")
        TestScene {
            Themed {
                NoteeFieldSettingsDialog(fake.uiState, fake.onDismiss)
            }
        }.use { scene ->
            settle(scene)
            assertTrue(scene.texts.any { it.first == hintText })

            val typeField = scene.textFields.first { it.first == numText }
            scene.clickAt(typeField.second.x, typeField.second.y)
            settle(scene)
            val strItem = scene.popupTexts.first { it.first == strText }
            scene.clickAt(strItem.second.center.x, strItem.second.center.y)
            settle(scene)

            assertTrue(scene.texts.none { it.first == hintText })
        }
    }
}
