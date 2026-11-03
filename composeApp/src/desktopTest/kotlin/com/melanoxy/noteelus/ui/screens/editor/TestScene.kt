@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import java.awt.event.KeyEvent as AwtKeyEvent

private const val LONG_PRESS_MILLIS = 800L

// Real composition and real input events, on the main thread like a window, without a window
class TestScene(content: @Composable () -> Unit) : AutoCloseable {

    private lateinit var scene: ImageComposeScene

    // While true the state moves on but nothing recomposes: what a key meets between two frames
    @Volatile
    var isFrozen = false

    // The time of the frames. It stands still unless a test moves it, so an animation stays where
    // it is
    @Volatile
    var clockMillis = 0L

    init {
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(800, 600, Density(1f), Dispatchers.Main, content)
        }
    }

    private val frames = thread(isDaemon = true) {
        try {
            while (true) {
                SwingUtilities.invokeLater { if (!isFrozen) scene.render(clockMillis * 1_000_000) }
                Thread.sleep(16)
            }
        } catch (_: InterruptedException) {
        }
    }

    override fun close() {
        frames.interrupt()
        frames.join()
        SwingUtilities.invokeAndWait { scene.close() }
    }

    fun clickAt(x: Float, y: Float) {
        pressAt(x, y)
        releaseAt(x, y)
    }

    // A click in the middle of the first element that matches, where the user aims at it
    fun clickOn(matches: (SemanticsNode) -> Boolean) {
        var center: Offset? = null
        SwingUtilities.invokeAndWait {
            center = scene.semanticsOwners.firstNotNullOfOrNull {
                firstMatch(it.rootSemanticsNode, matches)
            }?.boundsInRoot?.center
        }
        val target = checkNotNull(center) { "Nothing on the screen to click" }
        clickAt(target.x, target.y)
    }

    private fun firstMatch(node: SemanticsNode, matches: (SemanticsNode) -> Boolean): SemanticsNode? {
        if (matches(node)) return node
        return node.children.firstNotNullOfOrNull { firstMatch(it, matches) }
    }

    fun longPressAt(x: Float, y: Float) {
        pressAt(x, y)
        Thread.sleep(LONG_PRESS_MILLIS)
        releaseAt(x, y)
    }

    private fun pressAt(x: Float, y: Float) {
        SwingUtilities.invokeAndWait {
            val position = Offset(x, y)
            scene.sendPointerEvent(PointerEventType.Move, position)
            scene.sendPointerEvent(
                PointerEventType.Press,
                position,
                buttons = PointerButtons(isPrimaryPressed = true),
                button = PointerButton.Primary
            )
        }
    }

    private fun releaseAt(x: Float, y: Float) {
        SwingUtilities.invokeAndWait {
            scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), button = PointerButton.Primary)
        }
    }

    // The cursor of the text field that has the focus, as the field was last composed: the state
    // it shows can already be ahead of it
    val focusedFieldSelection: TextRange?
        get() {
            var selection: TextRange? = null
            SwingUtilities.invokeAndWait {
                selection = scene.semanticsOwners.firstNotNullOfOrNull {
                    focusedFieldSelection(it.unmergedRootSemanticsNode)
                }
            }
            return selection
        }

    private fun focusedFieldSelection(node: SemanticsNode): TextRange? {
        if (node.config.getOrNull(SemanticsProperties.Focused) == true) {
            node.config.getOrNull(SemanticsProperties.TextSelectionRange)?.let { return it }
        }
        return node.children.firstNotNullOfOrNull { focusedFieldSelection(it) }
    }

    fun pressKey(key: Key, withCommandKey: Boolean = false) {
        val isMac = System.getProperty("os.name").contains("Mac")
        val isMetaPressed = withCommandKey && isMac
        val isCtrlPressed = withCommandKey && !isMac
        SwingUtilities.invokeAndWait {
            listOf(KeyEventType.KeyDown, KeyEventType.KeyUp).forEach { type ->
                scene.sendKeyEvent(
                    KeyEvent(key, type, isMetaPressed = isMetaPressed, isCtrlPressed = isCtrlPressed)
                )
            }
        }
    }

    // A letter reaches a text field as the key typed event of a window, not as a key down
    fun typeText(text: String) {
        SwingUtilities.invokeAndWait {
            val window = JPanel()
            text.forEach { char ->
                val typed = AwtKeyEvent(window, AwtKeyEvent.KEY_TYPED, 0, 0, AwtKeyEvent.VK_UNDEFINED, char)
                scene.sendKeyEvent(
                    KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = char.code, nativeEvent = typed)
                )
            }
        }
    }

    // The colour of one pixel of the next frame
    fun colorAt(x: Int, y: Int): Color {
        var color = Color.Unspecified
        SwingUtilities.invokeAndWait {
            color = scene.render(clockMillis * 1_000_000).toComposeImageBitmap().toPixelMap()[x, y]
        }
        return color
    }
}
