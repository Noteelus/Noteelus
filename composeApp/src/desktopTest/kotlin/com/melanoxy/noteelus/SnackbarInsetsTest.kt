@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.platform.PlatformWindowInsetsProviderNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

// A phone on its side, as Android and iOS report it: the status bar along the top, the camera
// cutout on the right. The scene is 800 by 600
private const val STATUS_BAR_HEIGHT = 100
private const val CUTOUT_WIDTH = 100

private data object PhoneInsets : ModifierNodeElement<PhoneInsetsNode>() {
    override fun create() = PhoneInsetsNode()
    override fun update(node: PhoneInsetsNode) {}
}

private class PhoneInsetsNode : PlatformWindowInsetsProviderNode() {
    override fun calculatePlatformInsets(windowInsets: PlatformWindowInsets) = object : PlatformWindowInsets {
        override val statusBars = PlatformInsets(top = STATUS_BAR_HEIGHT)
        override val systemBars = statusBars
        override val displayCutout = PlatformInsets(right = CUTOUT_WIDTH)
    }
}

class SnackbarInsetsTest {

    // The app draws under the bars of a phone. The snackbar is not in the padded screens, and
    // under the status bar its message would be drawn over the clock and the icons
    @Test
    fun theSnackbarStaysClearOfTheStatusBarAndTheCutout() = runBlocking {
        EditorTestApp().use { app ->
            TestScene {
                Box(Modifier.then(PhoneInsets)) {
                    App(AppConfiguration(800.dp, 600.dp))
                }
            }.use { screen ->
                fun snackbar() = screen.boundsOf {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Replace failed" } == true
                }
                app.waitUntil("App listens to the events") { app.noteeManager.isListenedTo }

                app.ui { app.noteeManager.triggerNoteeSnackBar(NativeText.StringText("Replace failed")) }
                app.waitUntil("the snackbar is shown") { snackbar() != null }
                // To the end of the animation it comes in with
                screen.clockMillis += 5_000
                app.settle()

                val bounds = snackbar()!!
                assertTrue(bounds.top >= STATUS_BAR_HEIGHT, "The snackbar is under the status bar: $bounds")
                assertTrue(bounds.right <= 800 - CUTOUT_WIDTH, "The snackbar is under the cutout: $bounds")
            }
        }
    }
}
