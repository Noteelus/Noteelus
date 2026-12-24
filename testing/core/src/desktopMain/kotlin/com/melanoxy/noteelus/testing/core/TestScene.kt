@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.coroutines.Dispatchers
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import java.awt.event.KeyEvent as AwtKeyEvent

private const val LONG_PRESS_MILLIS = 800L

// Real composition and real input events, on the main thread like a window, without a window
// The size of every test scene, in pixels at density 1
private const val SCENE_HEIGHT = 600f

// A picture can ask for another size, in pixels, and more pixels to a dp, as a phone's width at a
// Retina density for the menus' design
class TestScene(
    private val width: Int = 800,
    private val height: Int = 600,
    val density: Float = 1f,
    // The scene's first frame drawn by the test too, as the frame an editor appears in
    isDrawnByTheTestOnlyAtFirst: Boolean = false,
    content: @Composable () -> Unit,
) : AutoCloseable {

    private lateinit var scene: ImageComposeScene

    // The compose scene inside the image's, which the window's own input reaches: the drag of
    // files from the Finder goes to its root (DraggedFiles.kt)
    val composeScene: ComposeScene
        get() = ImageComposeScene::class.java.getDeclaredField("scene").apply { isAccessible = true }.get(scene) as ComposeScene

    // While true the state moves on but nothing recomposes: what a key meets between two frames
    @Volatile
    var isFrozen = false

    // The time of the frames. It stands still unless a test moves it, so an animation stays where
    // it is
    @Volatile
    var clockMillis = 0L

    // While true only the test draws frames, with renderFrame: a test that counts the work of each
    // frame gets the same count however fast the machine is
    @Volatile
    var isDrawnByTheTestOnly = isDrawnByTheTestOnlyAtFirst

    // A window hands an Esc that nothing on the screen took to the back handlers, as Back on a
    // phone. The scene has no window, so it does the same here
    private val backInput = DirectNavigationEventInput()

    init {
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(width, height, Density(density), Dispatchers.Main) {
                val dispatcher = LocalNavigationEventDispatcherOwner.current!!.navigationEventDispatcher
                DisposableEffect(dispatcher) {
                    dispatcher.addInput(backInput)
                    onDispose { dispatcher.removeInput(backInput) }
                }
                content()
            }
        }
    }

    private val frames = thread(isDaemon = true) {
        try {
            while (true) {
                if (!isDrawnByTheTestOnly) SwingUtilities.invokeLater { if (!isFrozen && !isDrawnByTheTestOnly) scene.render(clockMillis * 1_000_000) }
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

    // A click with Shift held down
    fun shiftClickAt(x: Float, y: Float) {
        val shift = PointerKeyboardModifiers(isShiftPressed = true)
        SwingUtilities.invokeAndWait {
            val position = Offset(x, y)
            scene.sendPointerEvent(PointerEventType.Move, position, keyboardModifiers = shift)
            scene.sendPointerEvent(
                PointerEventType.Press, position,
                buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary, keyboardModifiers = shift,
            )
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary, keyboardModifiers = shift)
        }
    }

    // A click with Cmd held down on the Mac, Ctrl elsewhere
    fun commandClickAt(x: Float, y: Float) {
        val isMac = System.getProperty("os.name").contains("Mac")
        val command = PointerKeyboardModifiers(isMetaPressed = isMac, isCtrlPressed = !isMac)
        SwingUtilities.invokeAndWait {
            val position = Offset(x, y)
            scene.sendPointerEvent(PointerEventType.Move, position, keyboardModifiers = command)
            scene.sendPointerEvent(
                PointerEventType.Press, position,
                buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary, keyboardModifiers = command,
            )
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary, keyboardModifiers = command)
        }
    }

    // A press and release with the secondary button, as a right click does
    fun rightClickAt(x: Float, y: Float) {
        SwingUtilities.invokeAndWait {
            val position = Offset(x, y)
            scene.sendPointerEvent(PointerEventType.Move, position)
            scene.sendPointerEvent(
                PointerEventType.Press,
                position,
                buttons = PointerButtons(isSecondaryPressed = true),
                button = PointerButton.Secondary
            )
            scene.sendPointerEvent(
                PointerEventType.Release,
                position,
                button = PointerButton.Secondary
            )
        }
    }

    // Back as a phone sends it, by the gesture or the key, past any key handler on the screen: what
    // takes Esc does not see it
    fun back() {
        SwingUtilities.invokeAndWait { backInput.backCompleted() }
    }

    // Selects the word there in a text field
    fun doubleClickAt(x: Float, y: Float) {
        clickAt(x, y)
        clickAt(x, y)
    }

    // Composes and draws one frame now, at the clock's time. What a state reached is read by the
    // modifiers only once it is composed, and the next frame of the thread may come after an event
    fun renderFrame() {
        SwingUtilities.invokeAndWait { if (!isFrozen) scene.render(clockMillis * 1_000_000) }
    }

    // A click in the middle of the first element that matches, where the user aims at it
    fun clickOn(matches: (SemanticsNode) -> Boolean) {
        val target = checkNotNull(boundsOf(matches)?.center) { "Nothing on the screen to click" }
        clickAt(target.x, target.y)
    }

    // Where the first element that matches is on the screen, or null while there is none
    // The frame as a PNG, for the theme's snapshots
    fun png(): ByteArray {
        var bytes = ByteArray(0)
        SwingUtilities.invokeAndWait { bytes = scene.render().encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes }
        return bytes
    }

    // The frame as a PNG at the clock's time, for the pictures of an animation: png() draws at time
    // zero, which takes a running animation back before its start and ends it at once
    fun pngAtTheClock(): ByteArray {
        var bytes = ByteArray(0)
        SwingUtilities.invokeAndWait { bytes = scene.render(clockMillis * 1_000_000).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes }
        return bytes
    }

    // The popups open on the scene, as menus: each has semantics of its own, beside the scene's
    val popupCount: Int
        get() {
            var count = 0
            SwingUtilities.invokeAndWait { count = scene.semanticsOwners.size - 1 }
            return count
        }

    // The texts of the open popups alone, as a menu's labels, top to bottom
    val popupTexts: List<Pair<String, Rect>>
        get() {
            var texts = emptyList<Pair<String, Rect>>()
            SwingUtilities.invokeAndWait {
                texts = scene.semanticsOwners.drop(1).flatMap { textsIn(it.unmergedRootSemanticsNode) }
            }
            return texts.sortedWith(compareBy({ it.second.top }, { it.second.left }))
        }

    // The bounds of every node of the open popups, as a menu's container and its entries
    val popupNodeBounds: List<Rect>
        get() {
            val found = mutableListOf<Rect>()
            fun collect(node: SemanticsNode) {
                found += node.boundsInRoot
                node.children.forEach(::collect)
            }
            SwingUtilities.invokeAndWait { scene.semanticsOwners.drop(1).forEach { collect(it.unmergedRootSemanticsNode) } }
            return found
        }

    // Every node that matches, each with its own bounds: the tree before rows merge their texts
    fun allBoundsOf(matches: (SemanticsNode) -> Boolean): List<Rect> {
        val found = mutableListOf<Rect>()
        fun collect(node: SemanticsNode) {
            if (matches(node)) found += node.boundsInRoot
            node.children.forEach(::collect)
        }
        SwingUtilities.invokeAndWait {
            scene.semanticsOwners.forEach { collect(it.unmergedRootSemanticsNode) }
        }
        return found
    }

    fun boundsOf(matches: (SemanticsNode) -> Boolean): Rect? {
        var bounds: Rect? = null
        SwingUtilities.invokeAndWait {
            bounds = scene.semanticsOwners.firstNotNullOfOrNull {
                firstMatch(it.rootSemanticsNode, matches)
            }?.boundsInRoot
        }
        return bounds
    }

    // The same, all of it, with what its parents cut off or hide
    fun fullBoundsOf(matches: (SemanticsNode) -> Boolean): Rect? {
        var bounds: Rect? = null
        SwingUtilities.invokeAndWait {
            bounds = scene.semanticsOwners.firstNotNullOfOrNull {
                firstMatch(it.rootSemanticsNode, matches)
            }?.let { Rect(it.positionInRoot, it.size.toSize()) }
        }
        return bounds
    }

    private fun firstMatch(node: SemanticsNode, matches: (SemanticsNode) -> Boolean): SemanticsNode? {
        if (matches(node)) return node
        return node.children.firstNotNullOfOrNull { firstMatch(it, matches) }
    }

    // One turn of the mouse wheel there, of so many pixels: what is under the mouse sees the wheel
    fun wheelAt(x: Float, y: Float, deltaY: Float = 0f) {
        SwingUtilities.invokeAndWait {
            scene.sendPointerEvent(PointerEventType.Move, Offset(x, y))
            scene.sendPointerEvent(PointerEventType.Scroll, Offset(x, y), scrollDelta = Offset(0f, deltaY))
        }
    }

    // A move sideways of a trackpad there, or of the wheel with ⇧ when shift is set
    fun wheelSidewaysAt(x: Float, y: Float, deltaX: Float, shift: Boolean = false) {
        SwingUtilities.invokeAndWait {
            scene.sendPointerEvent(PointerEventType.Move, Offset(x, y))
            scene.sendPointerEvent(
                PointerEventType.Scroll, Offset(x, y),
                scrollDelta = if (shift) Offset(0f, deltaX) else Offset(deltaX, 0f),
                keyboardModifiers = PointerKeyboardModifiers(isShiftPressed = shift),
            )
        }
    }

    // The mouse comes over there and stays, as for a tooltip
    fun hoverAt(x: Float, y: Float) {
        SwingUtilities.invokeAndWait { scene.sendPointerEvent(PointerEventType.Move, Offset(x, y)) }
    }

    fun longPressAt(x: Float, y: Float) {
        pressAt(x, y)
        Thread.sleep(LONG_PRESS_MILLIS)
        releaseAt(x, y)
    }

    // A finger, as on a phone: it goes down on the first point, stays there for a long press when
    // asked, moves through the others and lifts on the last. The clock moves on by clockWhileHeld
    // during the long press, so that what fades meanwhile does fade, as on a phone
    fun touch(points: List<Offset>, isLongPress: Boolean = false, steps: Int = 10, clockWhileHeld: Long = 0) {
        fun send(type: PointerEventType, at: Offset, isDown: Boolean) = SwingUtilities.invokeAndWait {
            scene.sendPointerEvent(
                type, at, type = PointerType.Touch,
                buttons = PointerButtons(isPrimaryPressed = isDown), button = PointerButton.Primary,
            )
            if (!isFrozen) scene.render(clockMillis * 1_000_000)
        }
        send(PointerEventType.Press, points.first(), isDown = true)
        if (isLongPress) {
            Thread.sleep(LONG_PRESS_MILLIS / 2)
            clockMillis += clockWhileHeld
            Thread.sleep(LONG_PRESS_MILLIS / 2)
            renderFrame()
        }
        points.zipWithNext().forEach { (from, to) ->
            for (step in 1..steps) send(PointerEventType.Move, from + (to - from) * (step.toFloat() / steps), isDown = true)
        }
        send(PointerEventType.Release, points.last(), isDown = false)
    }

    // A finger in parts, for what shows while it is still down: down at one point, held for a long
    // press, moved, and lifted when the test says
    fun touchDown(at: Offset, isLongPress: Boolean = true) {
        sendTouch(PointerEventType.Press, at, isDown = true)
        if (isLongPress) {
            Thread.sleep(LONG_PRESS_MILLIS)
            renderFrame()
        }
    }

    fun touchMove(from: Offset, to: Offset, steps: Int = 10) {
        for (step in 1..steps) sendTouch(PointerEventType.Move, from + (to - from) * (step.toFloat() / steps), isDown = true)
    }

    fun touchUp(at: Offset) = sendTouch(PointerEventType.Release, at, isDown = false)

    private fun sendTouch(type: PointerEventType, at: Offset, isDown: Boolean) = SwingUtilities.invokeAndWait {
        scene.sendPointerEvent(
            type, at, type = PointerType.Touch,
            buttons = PointerButtons(isPrimaryPressed = isDown), button = PointerButton.Primary,
        )
        if (!isFrozen) scene.render(clockMillis * 1_000_000)
    }

    // Scrolls down by so many pixels what holds the first element that matches, as a screen reader
    // asks it to. It goes there as an animation does: the clock has to move for it to get there.
    // The mouse wheel goes by the time of the events, which the clock of the frames does not keep
    fun scrollBy(matches: (SemanticsNode) -> Boolean, y: Float) {
        SwingUtilities.invokeAndWait {
            var node = scene.semanticsOwners.firstNotNullOfOrNull { firstMatch(it.unmergedRootSemanticsNode, matches) }
            while (node != null && SemanticsActions.ScrollBy !in node.config) node = node.parent
            val scroll = checkNotNull(node?.config?.get(SemanticsActions.ScrollBy)?.action) { "Nothing there scrolls" }
            scroll(0f, y)
        }
    }

    // Scrolls the nearest scrolling parent just enough to bring the first match fully on the scene,
    // as a user would before clicking it. Nothing moves if it is already there or nothing scrolls
    fun scrollIntoView(matches: (SemanticsNode) -> Boolean) {
        repeat(20) {
            var delta = 0f
            var scroll: ((Float, Float) -> Boolean)? = null
            SwingUtilities.invokeAndWait {
                val target = scene.semanticsOwners.firstNotNullOfOrNull { firstMatch(it.unmergedRootSemanticsNode, matches) }
                    ?: error("Nothing on the screen matches")
                // Unclipped: a node below the scroller's edge is clipped flat against it otherwise
                val bounds = Rect(target.positionInRoot, target.size.toSize())
                delta = when {
                    bounds.top < 0f -> bounds.top - 16f
                    bounds.bottom > SCENE_HEIGHT -> bounds.bottom - SCENE_HEIGHT + 16f
                    else -> 0f
                }
                var node: SemanticsNode? = target
                while (node != null && SemanticsActions.ScrollBy !in node.config) node = node.parent
                scroll = node?.config?.get(SemanticsActions.ScrollBy)?.action
            }
            if (delta == 0f || scroll == null) return
            SwingUtilities.invokeAndWait { scroll!!(0f, delta) }
            // The scroll is animated and the clock stands still. The animation starts at the first
            // frame it meets, so let one frame pass, then move the clock past its end
            Thread.sleep(150)
            clockMillis += 5_000
            Thread.sleep(250)
        }
    }

    // Moves the first slider that matches to a value, as a drag of its thumb would
    fun setProgress(matches: (SemanticsNode) -> Boolean, value: Float) {
        SwingUtilities.invokeAndWait {
            val node = scene.semanticsOwners.firstNotNullOfOrNull { firstMatch(it.unmergedRootSemanticsNode, matches) }
            val setProgress = checkNotNull(node?.config?.getOrNull(SemanticsActions.SetProgress)?.action) { "Nothing there is a slider" }
            setProgress(value)
        }
    }

    // Gives the focus to the first element that matches, as a tap gives it to a field, where it is
    fun requestFocus(matches: (SemanticsNode) -> Boolean) {
        SwingUtilities.invokeAndWait {
            val node = scene.semanticsOwners.firstNotNullOfOrNull { firstMatch(it.rootSemanticsNode, matches) }
            val requestFocus = checkNotNull(node?.config?.getOrNull(SemanticsActions.RequestFocus)?.action) {
                "Nothing there takes the focus"
            }
            requestFocus()
        }
    }

    fun drag(startX: Float, startY: Float, endX: Float, endY: Float, steps: Int = 10) {
        drag(listOf(Offset(startX, startY), Offset(endX, endY)), steps = steps)
    }

    fun drag(from: Offset, to: Offset, steps: Int = 10) {
        drag(listOf(from, to), steps = steps)
    }

    fun drag(points: List<Offset>, steps: Int = 10) {
        require(points.size >= 2) { "Drag requires at least start and end points" }
        val start = points.first()
        pressAt(start.x, start.y)
        for (i in 0 until points.size - 1) {
            val from = points[i]
            val to = points[i + 1]
            for (step in 1..steps) {
                val fraction = step.toFloat() / steps
                val current = from + (to - from) * fraction
                SwingUtilities.invokeAndWait {
                    scene.sendPointerEvent(
                        PointerEventType.Move,
                        current,
                        buttons = PointerButtons(isPrimaryPressed = true)
                    )
                    if (!isFrozen) scene.render(clockMillis * 1_000_000)
                }
            }
        }
        val end = points.last()
        releaseAt(end.x, end.y)
    }

    // A mouse drag in parts, for what happens while the button is still down: pressed at one
    // point, moved through others, released when the test says
    fun press(at: Offset) = pressAt(at.x, at.y)

    fun moveHeld(from: Offset, to: Offset, steps: Int = 10) {
        for (step in 1..steps) SwingUtilities.invokeAndWait {
            scene.sendPointerEvent(PointerEventType.Move, from + (to - from) * (step.toFloat() / steps), buttons = PointerButtons(isPrimaryPressed = true))
            if (!isFrozen) scene.render(clockMillis * 1_000_000)
        }
    }

    fun release(at: Offset) = releaseAt(at.x, at.y)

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

    // What the text field that has the focus shows, or null while no field has it
    val focusedFieldText: String?
        get() {
            var text: String? = null
            SwingUtilities.invokeAndWait {
                text = scene.semanticsOwners.firstNotNullOfOrNull { focusedNode(it.unmergedRootSemanticsNode) }
                    ?.config?.getOrNull(SemanticsProperties.EditableText)?.text
            }
            return text
        }

    // What the text field that has the focus in the top layer shows, as a focusable popup's, which
    // takes the keys while the field under it keeps its own focus, and how many layers there are
    val topFocusedFieldText: String?
        get() {
            var text: String? = null
            SwingUtilities.invokeAndWait {
                text = scene.semanticsOwners.reversed().firstNotNullOfOrNull { focusedNode(it.unmergedRootSemanticsNode) }
                    ?.config?.getOrNull(SemanticsProperties.EditableText)?.text
            }
            return text
        }

    val layerCount: Int
        get() {
            var count = 0
            SwingUtilities.invokeAndWait { count = scene.semanticsOwners.size }
            return count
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

    // What the text field that has the focus shows, with its styles
    val focusedFieldStyledText: androidx.compose.ui.text.AnnotatedString?
        get() {
            var text: androidx.compose.ui.text.AnnotatedString? = null
            SwingUtilities.invokeAndWait {
                text = scene.semanticsOwners.firstNotNullOfOrNull { focusedNode(it.unmergedRootSemanticsNode) }
                    ?.config?.getOrNull(SemanticsProperties.EditableText)
            }
            return text
        }

    // Selects from start until end in the text field that has the focus, as a drag of the mouse
    // would: the field gets the selection through its own onValueChange
    fun selectInFocusedField(start: Int, end: Int) {
        SwingUtilities.invokeAndWait {
            val node = scene.semanticsOwners.firstNotNullOfOrNull { focusedNode(it.unmergedRootSemanticsNode) }
            val setSelection = checkNotNull(node?.config?.getOrNull(SemanticsActions.SetSelection)?.action) { "No field has the focus" }
            setSelection(start, end, false)
        }
    }

    private fun focusedFieldSelection(node: SemanticsNode): TextRange? {
        if (node.config.getOrNull(SemanticsProperties.Focused) == true) {
            node.config.getOrNull(SemanticsProperties.TextSelectionRange)?.let { return it }
        }
        return node.children.firstNotNullOfOrNull { focusedFieldSelection(it) }
    }

    // Where the element that has the focus is, field or button, on the screen or off it, or null
    // while none has it
    val focusedBounds: Rect?
        get() {
            var bounds: Rect? = null
            SwingUtilities.invokeAndWait {
                bounds = scene.semanticsOwners.firstNotNullOfOrNull {
                    focusedNode(it.unmergedRootSemanticsNode)
                }?.let { Rect(it.positionInRoot, it.size.toSize()) }
            }
            return bounds
        }

    private fun focusedNode(node: SemanticsNode): SemanticsNode? {
        if (node.config.getOrNull(SemanticsProperties.Focused) == true) return node
        return node.children.firstNotNullOfOrNull { focusedNode(it) }
    }

    // The text fields on the screen, in the order they are drawn: what each one shows, and its center
    val textFields: List<Pair<String, Offset>>
        get() {
            var fields = emptyList<Pair<String, Offset>>()
            SwingUtilities.invokeAndWait {
                fields = scene.semanticsOwners.flatMap { textFieldsIn(it.unmergedRootSemanticsNode) }
            }
            return fields
        }

    private fun textFieldsIn(node: SemanticsNode): List<Pair<String, Offset>> {
        val here = node.config.getOrNull(SemanticsProperties.EditableText)?.let { listOf(it.text to node.boundsInRoot.center) }
        return here.orEmpty() + node.children.flatMap { textFieldsIn(it) }
    }

    // The texts on the screen, in the order they are drawn: what each one shows, and where
    val texts: List<Pair<String, Rect>>
        get() {
            var texts = emptyList<Pair<String, Rect>>()
            SwingUtilities.invokeAndWait {
                texts = scene.semanticsOwners.flatMap { textsIn(it.unmergedRootSemanticsNode) }
            }
            return texts
        }

    private fun textsIn(node: SemanticsNode): List<Pair<String, Rect>> {
        val here = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text to node.boundsInRoot }
        return here + node.children.flatMap { textsIn(it) }
    }

    // The boxes on the screen that can be ticked, in the order they are drawn: whether each one is,
    // and its center
    val toggles: List<Pair<ToggleableState, Offset>>
        get() {
            var toggles = emptyList<Pair<ToggleableState, Offset>>()
            SwingUtilities.invokeAndWait {
                toggles = scene.semanticsOwners.flatMap { togglesIn(it.unmergedRootSemanticsNode) }
            }
            return toggles
        }

    private fun togglesIn(node: SemanticsNode): List<Pair<ToggleableState, Offset>> {
        val here = node.config.getOrNull(SemanticsProperties.ToggleableState)?.let { listOf(it to node.boundsInRoot.center) }
        return here.orEmpty() + node.children.flatMap { togglesIn(it) }
    }

    // The command key is Cmd on the Mac and Ctrl elsewhere. The control key is Ctrl everywhere, and
    // Alt is ⌥ on the Mac
    fun pressKey(key: Key, withCommandKey: Boolean = false, withControlKey: Boolean = false, withShift: Boolean = false, withAlt: Boolean = false) {
        val isMac = System.getProperty("os.name").contains("Mac")
        val isMetaPressed = withCommandKey && isMac
        val isCtrlPressed = (withCommandKey && !isMac) || withControlKey
        SwingUtilities.invokeAndWait {
            listOf(KeyEventType.KeyDown, KeyEventType.KeyUp).forEach { type ->
                val event = KeyEvent(
                    key, type, isMetaPressed = isMetaPressed, isCtrlPressed = isCtrlPressed, isShiftPressed = withShift, isAltPressed = withAlt
                )
                val isTaken = scene.sendKeyEvent(event)
                if (!isTaken && key == Key.Escape && type == KeyEventType.KeyDown) backInput.backCompleted()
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
