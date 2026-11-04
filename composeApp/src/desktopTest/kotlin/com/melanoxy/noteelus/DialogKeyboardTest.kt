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
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

// A small phone upright with its keyboard up, as Android and iOS report it. The scene is 800 by
// 600: the room left between the two is less than the dialog needs
private const val STATUS_BAR_HEIGHT = 50
private const val KEYBOARD_HEIGHT = 330

private data object PhoneWithKeyboard : ModifierNodeElement<PhoneWithKeyboardNode>() {
    override fun create() = PhoneWithKeyboardNode()
    override fun update(node: PhoneWithKeyboardNode) {}
}

private class PhoneWithKeyboardNode : PlatformWindowInsetsProviderNode() {
    override fun calculatePlatformInsets(windowInsets: PlatformWindowInsets) = object : PlatformWindowInsets {
        override val statusBars = PlatformInsets(top = STATUS_BAR_HEIGHT)
        override val systemBars = statusBars
        override val ime = PlatformInsets(bottom = KEYBOARD_HEIGHT)
    }
}

class DialogKeyboardTest {

    // The name of a new folder is typed with the keyboard up. Under it, Cancel and Ok would be out
    // of reach. Where the dialog goes is up to the platform, as Android sets its window above the
    // keyboard: the dialog keeps to the room left there, its buttons in it
    @Test
    fun theButtonsOfTheNewFolderDialogStayAboveTheKeyboard() = runBlocking {
        EditorTestApp().use { app ->
            TestScene {
                Box(Modifier.then(PhoneWithKeyboard)) {
                    App(AppConfiguration(800.dp, 600.dp))
                }
            }.use { screen ->
                val ok = getString(Res.string.dialog_box_confirm_button)
                val cancel = getString(Res.string.dialog_box_dismiss_button)
                fun button(label: String): (SemanticsNode) -> Boolean = {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
                }
                app.waitUntil("App listens to the events") { app.noteeManager.isListenedTo }

                app.ui { app.sharedComponentViewModel.actionBarUiState.onActionClick(ActionBarAction.CreateNewFolder) }
                app.waitUntil("the dialog is shown") { screen.boundsOf(button(cancel)) != null }
                // To the end of the animation it comes in with
                screen.clockMillis += 5_000
                app.settle()

                val dialog = screen.fullBoundsOf { node -> node.children.any(button(ok)) }!!
                assertTrue(
                    dialog.height <= 600 - STATUS_BAR_HEIGHT - KEYBOARD_HEIGHT,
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
}
