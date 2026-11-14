@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.platform.PlatformWindowInsetsProviderNode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_confirm_button
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.dialog_box_hint_folder_name
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A phone with its keyboard up, as Android and iOS report it. The scene is 800 by 600: the room
// left between the two is what the dialog has
internal data class PhoneWithKeyboard(
    val statusBarHeight: Int,
    val keyboardHeight: Int
) : ModifierNodeElement<PhoneWithKeyboardNode>() {
    override fun create() = PhoneWithKeyboardNode(statusBarHeight, keyboardHeight)
    override fun update(node: PhoneWithKeyboardNode) {}
}

internal class PhoneWithKeyboardNode(
    private val statusBarHeight: Int,
    private val keyboardHeight: Int
) : PlatformWindowInsetsProviderNode() {
    override fun calculatePlatformInsets(windowInsets: PlatformWindowInsets) = object : PlatformWindowInsets {
        override val statusBars = PlatformInsets(top = statusBarHeight)
        override val systemBars = statusBars
        override val ime = PlatformInsets(bottom = keyboardHeight)
    }
}

// A small phone upright: the room left is less than the dialog needs, not less than its buttons do
private val PhoneUpright = PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 330)

// The same on its side: the room left is less than its buttons need
private val PhoneOnItsSide = PhoneWithKeyboard(statusBarHeight = 24, keyboardHeight = 456)

// A bigger one on its side: the room left holds the buttons, not a whole field above them
private val BiggerPhoneOnItsSide = PhoneWithKeyboard(statusBarHeight = 24, keyboardHeight = 396)

class DialogKeyboardTest {

    private fun button(label: String): (SemanticsNode) -> Boolean = {
        it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
    }

    // The new folder dialog, shown to the end of the animation it comes in with
    private suspend fun EditorTestApp.showNewFolderDialog(screen: TestScene) {
        waitUntil("App listens to the events") { noteeManager.isListenedTo }
        ui { sharedComponentViewModel.actionBarUiState.onActionClick(ActionBarAction.CreateNewFolder) }
        val cancel = getString(Res.string.dialog_box_dismiss_button)
        waitUntil("the dialog is shown") { screen.boundsOf(button(cancel)) != null }
        showTheAnimationsToTheEnd(screen)
    }

    // An animation starts at the first frame it meets: one frame at the time it was asked, then a
    // jump of the clock to its end
    private suspend fun EditorTestApp.showTheAnimationsToTheEnd(screen: TestScene) {
        settle()
        screen.clockMillis += 5_000
        settle()
    }

    // The name of a new folder is typed with the keyboard up. Under it, Cancel and Ok would be out
    // of reach. Where the dialog goes is up to the platform, as Android sets its window above the
    // keyboard: the dialog keeps to the room left there, its buttons in it
    @Test
    fun theButtonsOfTheNewFolderDialogStayAboveTheKeyboard() = runBlocking {
        EditorTestApp().use { app ->
            TestScene {
                Box(Modifier.then(PhoneUpright)) {
                    App(AppConfiguration(800.dp, 600.dp))
                }
            }.use { screen ->
                val ok = getString(Res.string.dialog_box_confirm_button)
                val cancel = getString(Res.string.dialog_box_dismiss_button)
                app.showNewFolderDialog(screen)

                val dialog = screen.fullBoundsOf { node -> node.children.any(button(ok)) }!!
                assertTrue(
                    dialog.height <= 600 - PhoneUpright.statusBarHeight - PhoneUpright.keyboardHeight,
                    "The dialog is taller than the room the keyboard leaves: $dialog"
                )
                // Each button whole, as tall as a finger needs it
                listOf(ok, cancel).forEach { label ->
                    val bounds = screen.fullBoundsOf(button(label))!!
                    assertTrue(
                        bounds.top >= dialog.top && bounds.bottom <= dialog.bottom &&
                            bounds.height >= ButtonDefaults.MinHeight.value,
                        "$label is cut off or squeezed: $bounds, in the dialog $dialog"
                    )
                }
            }
        }
    }

    // With less room than the buttons need, all of the dialog scrolls: the field the name is typed
    // in stays in sight, and the buttons are under it, whole, for the user to scroll to
    @Test
    fun theNewFolderDialogScrollsToItsButtonsOnAPhoneOnItsSide() = theNewFolderDialogScrollsToItsButtons(PhoneOnItsSide)

    // The same with room for the buttons alone: kept in sight, they would leave the field cut off
    @Test
    fun theNewFolderDialogScrollsToItsButtonsOnABiggerPhoneOnItsSide() =
        theNewFolderDialogScrollsToItsButtons(BiggerPhoneOnItsSide)

    private fun theNewFolderDialogScrollsToItsButtons(phone: PhoneWithKeyboard) = runBlocking {
        EditorTestApp().use { app ->
            TestScene {
                Box(Modifier.then(phone)) {
                    App(AppConfiguration(800.dp, 600.dp))
                }
            }.use { screen ->
                val ok = getString(Res.string.dialog_box_confirm_button)
                val cancel = getString(Res.string.dialog_box_dismiss_button)
                val folderName = getString(Res.string.dialog_box_hint_folder_name)
                val field: (SemanticsNode) -> Boolean = {
                    it.config.getOrNull(SemanticsProperties.EditableText) != null &&
                        it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == folderName } == true
                }
                app.showNewFolderDialog(screen)

                val dialog = screen.fullBoundsOf { node -> node.children.any(button(ok)) }!!
                assertTrue(
                    dialog.height <= 600 - phone.statusBarHeight - phone.keyboardHeight,
                    "The dialog is taller than the room the keyboard leaves: $dialog"
                )

                // The user types the name: the field has the focus
                screen.requestFocus(field)
                app.showTheAnimationsToTheEnd(screen)
                val fieldShown = screen.boundsOf(field)!!
                assertTrue(
                    fieldShown.height > 0 && fieldShown == screen.fullBoundsOf(field),
                    "The field is out of sight or cut off: $fieldShown of ${screen.fullBoundsOf(field)}"
                )

                screen.scrollBy(button(cancel), 1_000f)
                app.showTheAnimationsToTheEnd(screen)
                listOf(ok, cancel).forEach { label ->
                    val bounds = screen.fullBoundsOf(button(label))!!
                    assertEquals(bounds, screen.boundsOf(button(label)), "$label is cut off, in the dialog $dialog")
                    assertTrue(bounds.height >= ButtonDefaults.MinHeight.value, "$label is squeezed: $bounds")
                }
            }
        }
    }
}
