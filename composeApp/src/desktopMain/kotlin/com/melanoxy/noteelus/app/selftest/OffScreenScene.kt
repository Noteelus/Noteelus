@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.melanoxy.noteelus.app.selftest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import kotlinx.coroutines.Dispatchers
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

// A composition drawn into pictures and never onto the screen, as the desktop tests draw the app:
// the same composables, fonts and drawing library as the window, with no window. It runs on the
// Swing main thread like a window, and draws a frame every 50 ms at the real time, so that the
// animations end and the effects run. The ViewModels its screens make are its own, and end with
// it, as a window's end with the window: none of them reads the database once it is closed
internal class OffScreenScene(width: Int, height: Int, content: @Composable () -> Unit) : AutoCloseable {

    private lateinit var scene: ImageComposeScene
    private val start = System.nanoTime()
    private val viewModels = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    init {
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(width, height, Density(1f), Dispatchers.Main) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides viewModels, content = content)
            }
        }
    }

    private val frames = thread(name = "self-test frames", isDaemon = true) {
        try {
            while (true) {
                SwingUtilities.invokeAndWait { scene.render(System.nanoTime() - start) }
                Thread.sleep(50)
            }
        } catch (_: InterruptedException) {
        }
    }

    override fun close() {
        frames.interrupt()
        frames.join(5_000)
        SwingUtilities.invokeAndWait {
            scene.close()
            viewModels.viewModelStore.clear()
        }
    }

    // The texts drawn, and the descriptions of what is drawn without a text, as an icon button
    val texts: List<String> get() = everyNode().flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
    val descriptions: List<String> get() = everyNode().flatMap { node -> node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    private fun everyNode(): List<SemanticsNode> {
        val nodes = mutableListOf<SemanticsNode>()
        fun collect(node: SemanticsNode) {
            nodes += node
            node.children.forEach(::collect)
        }
        SwingUtilities.invokeAndWait { scene.semanticsOwners.forEach { collect(it.unmergedRootSemanticsNode) } }
        return nodes
    }

    // A click in the middle of the first element described so, where a user aims, once it is
    // unclipped and stands still: a panel that reveals via clipToBounds keeps its children's clipped
    // bounds empty until the reveal reaches them, then grows them until the spring settles
    fun clickOn(description: String) {
        var bounds = boundsOf(description)
        repeat(40) {
            Thread.sleep(100)
            val now = boundsOf(description)
            if (now != null && !now.isEmpty && now == bounds) {
                click(now.center)
                return
            }
            bounds = now
        }
        error("« $description » never stood still (last bounds: $bounds)")
    }

    private fun boundsOf(description: String): Rect? {
        var bounds: Rect? = null
        SwingUtilities.invokeAndWait {
            val matches: (SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true ||
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == description } == true
            }
            bounds = scene.semanticsOwners.firstNotNullOfOrNull { owner ->
                firstMatch(owner.rootSemanticsNode) { node ->
                    matches(node) && node.config.getOrNull(SemanticsActions.OnClick) != null
                } ?: firstMatch(owner.rootSemanticsNode, matches)
            }?.boundsInRoot
        }
        return bounds
    }

    private fun click(position: Offset) {
        SwingUtilities.invokeAndWait {
            scene.sendPointerEvent(PointerEventType.Move, position)
            scene.sendPointerEvent(PointerEventType.Press, position, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
        }
    }

    private fun firstMatch(node: SemanticsNode, matches: (SemanticsNode) -> Boolean): SemanticsNode? =
        if (matches(node)) node else node.children.firstNotNullOfOrNull { firstMatch(it, matches) }

    // The next frame, as ARGB pixels row after row
    fun picture(): Picture {
        var picture: Picture? = null
        SwingUtilities.invokeAndWait {
            val pixels = scene.render(System.nanoTime() - start).toComposeImageBitmap().toPixelMap()
            picture = Picture(pixels.width, pixels.height, pixels.buffer)
        }
        return picture!!
    }
}

internal class Picture(val width: Int, val height: Int, val pixels: IntArray) {

    // What a blank picture lacks: colours of their own, and enough of the picture drawn away from
    // its background, the colour most of it has
    fun inkedShare(): Double {
        val background = pixels.asIterable().groupingBy { it }.eachCount().maxBy { it.value }.key
        return pixels.count { distance(it, background) > 48 }.toDouble() / pixels.size
    }

    fun colourCount(): Int = pixels.toSet().size

    // From 0 for black to 1 for white, on average
    fun brightness(): Double = pixels.sumOf { ((it shr 16 and 0xFF) + (it shr 8 and 0xFF) + (it and 0xFF)) / 765.0 } / pixels.size

    private fun distance(a: Int, b: Int): Int =
        (0..2).sumOf { shift -> kotlin.math.abs((a shr (8 * shift) and 0xFF) - (b shr (8 * shift) and 0xFF)) }
}
