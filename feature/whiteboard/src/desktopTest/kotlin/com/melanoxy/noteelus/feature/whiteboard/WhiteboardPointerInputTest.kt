@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.melanoxy.noteelus.feature.whiteboard

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScenePointer
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.notee.whiteboard.BoardCamera
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardShapeKind
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.testing.core.TestScene
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WhiteboardPointerInputTest {

    private val shape = BoardElement.Shape(id = "s1", kind = BoardShapeKind.RECTANGLE, x = 100f, y = 100f, width = 200f, height = 120f)

    // A camera that is not the default one, or the editor fits the board to the window
    private val board = WhiteboardDocument(elements = listOf(shape), camera = BoardCamera(panX = 10f, panY = 0f, zoom = 1f))

    // The whole canvas under real pointer events, each pointer with its type
    private class Hands(val scene: TestScene) {
        private val down = LinkedHashMap<Long, Pair<Offset, PointerType>>()

        fun down(id: Long, x: Float, y: Float, type: PointerType = PointerType.Touch) {
            down[id] = Offset(x, y) to type
            send(PointerEventType.Press)
        }

        fun move(id: Long, x: Float, y: Float) {
            down[id] = Offset(x, y) to down.getValue(id).second
            send(PointerEventType.Move)
        }

        fun up(id: Long) {
            send(PointerEventType.Release, lifted = id)
            down.remove(id)
        }

        // What the system does to every pointer at once, as when it takes a touch for a palm
        fun cancel() {
            SwingUtilities.invokeAndWait { scene.composeScene.cancelPointerInput() }
            down.clear()
        }

        private fun send(event: PointerEventType, lifted: Long? = null) = SwingUtilities.invokeAndWait {
            val isMouse = down.values.any { it.second == PointerType.Mouse }
            scene.composeScene.sendPointerEvent(
                eventType = event,
                pointers = down.map { (id, at) -> ComposeScenePointer(PointerId(id), at.first, pressed = id != lifted, type = at.second) },
                buttons = PointerButtons(isPrimaryPressed = isMouse && lifted == null),
                button = if (isMouse && event != PointerEventType.Move) PointerButton.Primary else null,
            )
        }
    }

    private fun onBoard(
        tool: WhiteboardTool,
        test: Hands.(state: WhiteboardEditorState, stored: List<WhiteboardDocument>) -> Unit,
    ) {
        val stored = mutableListOf<WhiteboardDocument>()
        val state = WhiteboardEditorState(board, onCommitDocument = { stored += it })
        state.selectTool(tool)
        TestScene {
            NoteeTheme {
                WhiteboardEditorCanvas(state = state, assets = WhiteboardRenderAssets())
            }
        }.use { scene ->
            scene.colorAt(1, 1)
            Hands(scene).test(state, stored)
        }
    }

    private fun assertUntouched(state: WhiteboardEditorState, stored: List<WhiteboardDocument>) {
        assertEquals(board.elements, state.document.elements)
        assertNull(state.previewElement)
        assertFalse(state.canUndo)
        assertTrue(stored.isEmpty())
    }

    @Test
    fun whatAPointerDoesFollowsItsTypeTheToolAndTheStylusSeen() {
        fun act(type: PointerType, tool: WhiteboardTool = WhiteboardTool.PEN, seen: Boolean = false, readOnly: Boolean = false, pan: Boolean = false) =
            boardPointerActOf(type, tool, isStylusSeen = seen, isReadOnly = readOnly, isPanAsked = pan)

        assertEquals(BoardPointerAct.TOOL, act(PointerType.Touch))
        assertEquals(BoardPointerAct.PAN, act(PointerType.Touch, seen = true))
        assertEquals(BoardPointerAct.TOOL, act(PointerType.Stylus, seen = true))
        assertEquals(BoardPointerAct.TOOL, act(PointerType.Mouse, seen = true))
        assertEquals(BoardPointerAct.PAN, act(PointerType.Mouse, pan = true))
        WhiteboardTool.entries.forEach { assertEquals(BoardPointerAct.ERASE, act(PointerType.Eraser, tool = it, seen = true)) }
        // A board that is only read is never erased
        assertEquals(BoardPointerAct.PAN, act(PointerType.Eraser, tool = WhiteboardTool.HAND, readOnly = true))
        listOf(PointerType.Touch, PointerType.Stylus, PointerType.Mouse).forEach {
            assertEquals(BoardPointerAct.PAN, act(it, tool = WhiteboardTool.HAND))
        }
    }

    @Test
    fun onlyAFingerLosesTheBoardToAnotherPointer() {
        fun step(leader: PointerType, isDown: Boolean, others: List<PointerType>, isUpConsumed: Boolean = false) =
            leaderStepOf(leader, isLeaderDown = isDown, isLeaderUpConsumed = isUpConsumed, othersDown = others)

        val touch = listOf(PointerType.Touch)
        assertEquals(LeaderStep.FOLLOW, step(PointerType.Touch, true, emptyList()))
        assertEquals(LeaderStep.CANCELLED, step(PointerType.Touch, true, touch))
        assertEquals(LeaderStep.CANCELLED, step(PointerType.Touch, true, listOf(PointerType.Stylus)))
        assertEquals(LeaderStep.FOLLOW, step(PointerType.Stylus, true, touch))
        assertEquals(LeaderStep.FOLLOW, step(PointerType.Eraser, true, touch))
        assertEquals(LeaderStep.LIFTED, step(PointerType.Touch, false, touch))
        // Cancelled by the system: only a touch drops what it was doing
        assertEquals(LeaderStep.CANCELLED, step(PointerType.Touch, false, emptyList(), isUpConsumed = true))
        listOf(PointerType.Mouse, PointerType.Stylus, PointerType.Eraser).forEach {
            assertEquals(LeaderStep.LIFTED, step(it, false, emptyList(), isUpConsumed = true))
        }
    }

    @Test
    fun aTouchTheSystemCancelsLeavesNothing() {
        listOf(WhiteboardTool.PEN, WhiteboardTool.RECT, WhiteboardTool.ARROW, WhiteboardTool.TEXT, WhiteboardTool.STICKY, WhiteboardTool.ERASER).forEach { tool ->
            onBoard(tool) { state, stored ->
                down(1, 110f, 160f)
                move(1, 170f, 190f)
                cancel()
                assertUntouched(state, stored)
                assertEquals(tool, state.activeTool)
                assertFalse(state.isActivelyInteracting)

                // The next touch is a new gesture of the tool, not the end of a pan
                down(2, 110f, 160f)
                move(2, 170f, 190f)
                up(2)
                assertEquals(1, stored.size, "$tool works again after the cancel")
                assertEquals(board.camera, state.document.camera)
            }
        }
    }

    @Test
    fun aStylusTheSystemCancelsKeepsItsStroke() = onBoard(WhiteboardTool.PEN) { state, stored ->
        down(1, 400f, 300f, PointerType.Stylus)
        move(1, 460f, 320f)
        cancel()
        assertEquals(2, state.document.elements.size)
        assertEquals(1, stored.size)
    }

    @Test
    fun aSecondFingerCancelsTheStrokeAndBothMoveAndZoomTheBoard() = onBoard(WhiteboardTool.PEN) { state, stored ->
        down(1, 400f, 300f)
        move(1, 440f, 300f)
        assertTrue(state.previewElement is BoardElement.Freehand)

        down(2, 540f, 300f)
        assertUntouched(state, stored)

        // Twice as far apart, around the first finger
        move(2, 640f, 300f)
        assertEquals(2f, state.document.camera.zoom, 0.01f)
        assertEquals((440f - 10f), screenToWorld(Offset(440f, 300f), state.document.camera).x, 0.5f)
        // The one that stays still moves the board, and draws nothing
        up(2)
        val panY = state.document.camera.panY
        move(1, 440f, 320f)
        move(1, 440f, 350f)
        assertTrue(state.document.camera.panY > panY)
        up(1)
        assertUntouched(state, stored)

        // The next finger alone draws again
        down(3, 100f, 400f)
        move(3, 160f, 420f)
        up(3)
        assertEquals(2, state.document.elements.size)
        assertEquals(1, stored.size)
    }

    @Test
    fun aSecondFingerPutsBackWhatTheFirstMovedErasedOrChanged() {
        // From the middle of the shape, and from its bottom right corner once it is selected
        listOf(WhiteboardTool.SELECT to false, WhiteboardTool.SELECT to true, WhiteboardTool.ERASER to false).forEach { (tool, isResize) ->
            onBoard(tool) { state, stored ->
                if (isResize) state.selectedIds = setOf("s1")
                val selected = state.selectedIds
                val start = when {
                    isResize -> Offset(310f, 220f)
                    tool == WhiteboardTool.ERASER -> Offset(110f, 160f)
                    else -> Offset(210f, 160f)
                }
                down(1, start.x, start.y)
                move(1, start.x + 60f, start.y + 40f)
                assertTrue(state.document.elements != board.elements, "$tool changes the board while it is dragged")

                down(2, 600f, 500f)
                assertUntouched(state, stored)
                assertEquals(selected, state.selectedIds)
                up(1)
                up(2)
                assertUntouched(state, stored)
            }
        }
    }

    @Test
    fun aPinchPlacesNothingAndOneFingerPlacesAsItLifts() = onBoard(WhiteboardTool.STICKY) { state, stored ->
        down(1, 400f, 300f)
        down(2, 500f, 300f)
        up(1)
        up(2)
        assertUntouched(state, stored)

        down(3, 400f, 300f)
        assertUntouched(state, stored)
        up(3)
        assertTrue(state.document.elements.last() is BoardElement.StickyNote)
    }

    @Test
    fun theMousePlacesAsItComesDown() = onBoard(WhiteboardTool.STICKY) { state, _ ->
        down(1, 400f, 300f, PointerType.Mouse)
        assertTrue(state.document.elements.last() is BoardElement.StickyNote)
        up(1)
    }

    @Test
    fun onceTheStylusIsSeenItDrawsAndAFingerOnlyMovesTheBoard() = onBoard(WhiteboardTool.PEN) { state, stored ->
        // The palm rests first: the stylus takes the board from it, then the palm changes nothing
        down(1, 600f, 500f)
        move(1, 604f, 505f)
        down(2, 400f, 300f, PointerType.Stylus)
        move(2, 440f, 300f)
        move(1, 620f, 520f)
        move(2, 480f, 330f)
        up(2)
        val afterStroke = state.document
        assertEquals(2, afterStroke.elements.size)
        assertEquals(board.camera, afterStroke.camera)
        // A second stroke while the palm still rests
        down(3, 300f, 400f, PointerType.Stylus)
        move(3, 360f, 420f)
        up(3)
        up(1)
        assertEquals(3, state.document.elements.size)
        assertEquals(2, stored.size)

        down(4, 400f, 300f)
        move(4, 430f, 280f)
        up(4)
        assertEquals(3, state.document.elements.size)
        assertEquals(BoardCamera(panX = 40f, panY = -20f, zoom = 1f), state.document.camera)
        assertEquals(2, stored.size)
    }

    @Test
    fun theBoardGoesBackWhenTheStylusFollowsThePalm() = onBoard(WhiteboardTool.PEN) { state, stored ->
        state.isStylusSeen = true
        // Two contacts of the palm move and zoom the board before the stylus is down
        down(1, 600f, 500f)
        move(1, 620f, 520f)
        down(2, 700f, 500f)
        move(2, 740f, 540f)
        assertTrue(state.document.camera != board.camera)

        down(3, 400f, 300f, PointerType.Stylus)
        assertEquals(board.camera, state.document.camera)
        move(3, 460f, 300f)
        up(3)
        val stroke = state.document.elements.last() as BoardElement.Freehand
        assertEquals(screenToWorld(Offset(400f, 300f), board.camera), stroke.points.first())
        assertEquals(board.camera, state.document.camera)
        assertEquals(1, stored.size)
    }

    @Test
    fun theEraserEndLeavesNothingErasedInTheSelection() = onBoard(WhiteboardTool.SELECT) { state, stored ->
        state.selectedIds = setOf("s1")
        down(1, 110f, 160f, PointerType.Eraser)
        up(1)
        assertTrue(state.document.elements.isEmpty())
        assertTrue(state.selectedIds.isEmpty())
        assertEquals(1, stored.size)
    }

    @Test
    fun theEraserEndErasesWithAnyTool() = onBoard(WhiteboardTool.PEN) { state, stored ->
        down(1, 110f, 160f, PointerType.Eraser)
        move(1, 116f, 160f)
        up(1)
        assertTrue(state.document.elements.isEmpty())
        assertEquals(1, stored.size)
        assertEquals(WhiteboardTool.PEN, state.activeTool)
        state.undo()
        assertEquals(board.elements, state.document.elements)
    }

    @Test
    fun theMouseStillDraws() = onBoard(WhiteboardTool.PEN) { state, stored ->
        state.isStylusSeen = true
        down(1, 400f, 300f, PointerType.Mouse)
        move(1, 460f, 320f)
        up(1)
        assertEquals(2, state.document.elements.size)
        assertEquals(board.camera, state.document.camera)
        assertEquals(1, stored.size)
    }

    @Test
    fun aCancelKeepsABoardThatCameFromElsewhere() {
        val state = WhiteboardEditorState(board)
        state.previewLiveTransform(board.copy(elements = listOf(shape.copy(x = 300f))))
        val received = board.copy(elements = listOf(shape.copy(text = "from the other device")))
        state.syncExternalDocument(received)
        state.cancelGesture(emptySet())
        assertEquals(received, state.document)
        assertFalse(state.canUndo)
    }
}
