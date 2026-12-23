package com.melanoxy.noteelus.whiteboard

import com.melanoxy.noteelus.core.notee.whiteboard.BoardAlignOp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardAnchorSide
import com.melanoxy.noteelus.core.notee.whiteboard.BoardArrowHead
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorBinding
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorRouting
import com.melanoxy.noteelus.core.notee.whiteboard.BoardDistributeOp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFillStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardPoint
import com.melanoxy.noteelus.core.notee.whiteboard.BoardShapeKind
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeWidth
import com.melanoxy.noteelus.core.notee.whiteboard.BoardZOrderOp
import com.melanoxy.noteelus.core.notee.whiteboard.ResizeHandle
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardHistory
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardJsonCodec
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardOperations
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardEditorState
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardElementIndexCache
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardTool
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WhiteboardGeometryAndOpsTest {

    @Test
    fun jsonCodecRoundTripsAllEightElementTypesAndIgnoresUnknownFields() {
        val doc = WhiteboardDocument(
            backdrop = BoardBackdrop.GRID,
            snapToGrid = true,
            elements = listOf(
                BoardElement.Frame(id = "f1", x = 0f, y = 0f, width = 600f, height = 400f, title = "System", tintColor = BoardColor.BLUE),
                BoardElement.Shape(id = "s1", frameId = "f1", kind = BoardShapeKind.ROUNDED_RECT, x = 40f, y = 60f, width = 160f, height = 80f, text = "Sync", strokeColor = BoardColor.ACCENT, fillColor = BoardColor.ACCENT, fillStyle = BoardFillStyle.TINT),
                BoardElement.Shape(id = "s2", frameId = "f1", kind = BoardShapeKind.DIAMOND, x = 320f, y = 60f, width = 140f, height = 90f, text = "Ready?"),
                BoardElement.Connector(
                    id = "c1",
                    routing = BoardConnectorRouting.ELBOW,
                    start = BoardPoint(200f, 100f),
                    end = BoardPoint(320f, 105f),
                    startBinding = BoardConnectorBinding("s1", BoardAnchorSide.RIGHT, 0.5f),
                    endBinding = BoardConnectorBinding("s2", BoardAnchorSide.LEFT, 0.5f),
                    startHead = BoardArrowHead.DOT,
                    endHead = BoardArrowHead.FILLED,
                    label = "sync()",
                ),
                BoardElement.Freehand(id = "p1", isHighlighter = true, points = listOf(BoardPoint(20f, 20f), BoardPoint(80f, 35f), BoardPoint(140f, 22f))),
                BoardElement.TextBlock(id = "t1", x = 40f, y = 200f, width = 180f, height = 40f, text = "Heading"),
                BoardElement.StickyNote(id = "st1", x = 250f, y = 200f, text = "Follow up tomorrow", color = BoardColor.GOLD),
                BoardElement.ImageElement(id = "img1", x = 460f, y = 200f, width = 120f, height = 90f, storedName = "11111111-1111-1111-1111-111111111111.png", caption = "Mockup"),
                BoardElement.NoteCard(id = "nc1", x = 40f, y = 270f, noteUuid = "22222222-2222-2222-2222-222222222222", cachedTitle = "Roadmap", cachedExcerpt = "Q4 milestones"),
            ),
        )
        val encoded = WhiteboardJsonCodec.encode(doc)
        val decoded = assertNotNull(WhiteboardJsonCodec.decode(encoded))
        assertEquals(doc, decoded)

        // Forward compatibility: unknown JSON key must not fail decode
        val withExtraField = encoded.replaceFirst("{", "{\"futureFeatureFlag\":42,")
        val decodedFuture = assertNotNull(WhiteboardJsonCodec.decode(withExtraField))
        assertEquals(doc.elements.size, decodedFuture.elements.size)
    }

    @Test
    fun hitTestRotationAnchorsConnectorsAndRdpSimplification() {
        val rect = BoardElement.Shape(
            id = "s1",
            kind = BoardShapeKind.RECTANGLE,
            x = 100f,
            y = 100f,
            width = 120f,
            height = 60f,
            rotationDeg = 90f,
        )
        val byId = mapOf(rect.id to rect)
        // Rotated 90 deg around center (160, 130): height becomes width (60x120 -> x in 130..190, y in 70..190)
        val rb = WhiteboardGeometry.boundsOf(rect, byId)
        assertEquals(130f, rb.left, 0.5f)
        assertEquals(70f, rb.top, 0.5f)
        assertEquals(190f, rb.right, 0.5f)
        assertEquals(190f, rb.bottom, 0.5f)

        val hitRotated = WhiteboardGeometry.hitTest(BoardPoint(160f, 80f), listOf(rect), toleranceWorld = 8f)
        assertEquals("s1", hitRotated?.id)
        val missOutside = WhiteboardGeometry.hitTest(BoardPoint(110f, 130f), listOf(rect), toleranceWorld = 8f)
        assertNull(missOutside)

        // Anchor snapping & connector routing
        val target = BoardElement.Shape(id = "s2", x = 350f, y = 100f, width = 100f, height = 60f)
        val snap = WhiteboardGeometry.findNearestAnchor(BoardPoint(352f, 130f), listOf(rect, target), snapRadiusWorld = 24f)
        assertNotNull(snap)
        assertEquals("s2", snap.binding.elementId)

        val conn = BoardElement.Connector(
            id = "c1",
            routing = BoardConnectorRouting.ELBOW,
            start = BoardPoint(0f, 0f),
            end = BoardPoint(0f, 0f),
            startBinding = BoardConnectorBinding("s1", BoardAnchorSide.RIGHT, 0.5f),
            endBinding = BoardConnectorBinding("s2", BoardAnchorSide.LEFT, 0.5f),
        )
        val resolved = WhiteboardGeometry.resolveConnectorPath(conn, mapOf("s1" to rect, "s2" to target))
        assertTrue(resolved.points.size >= 2)
        assertEquals(350f, resolved.points.last().x, 1f)

        // RDP stroke simplification reduces collinear points while keeping endpoints
        val raw = (0..20).map { i -> BoardPoint(i * 10f, 50f + if (i == 10) 25f else 0.1f) }
        val simplified = WhiteboardGeometry.simplifyStroke(raw, epsilon = 2.0f)
        assertTrue(simplified.size in 3..5)
        assertEquals(raw.first(), simplified.first())
        assertEquals(raw.last(), simplified.last())

        // Resize handles preserve minimum size
        val handles = WhiteboardGeometry.handlePositions(rb, rotationDeg = 0f)
        val hitHandle = WhiteboardGeometry.hitTestHandle(handles.getValue(ResizeHandle.BOTTOM_RIGHT), rb, rotationDeg = 0f, toleranceWorld = 10f)
        assertEquals(ResizeHandle.BOTTOM_RIGHT, hitHandle)
    }

    @Test
    fun operationsAlignDistributeZOrderFrameContainmentAnd100StepHistory() {
        val frame = BoardElement.Frame(id = "f1", zIndex = 0, x = 0f, y = 0f, width = 500f, height = 400f, title = "Zone")
        val a = BoardElement.Shape(id = "a", zIndex = 1, x = 20f, y = 40f, width = 80f, height = 50f)
        val b = BoardElement.Shape(id = "b", zIndex = 2, x = 140f, y = 90f, width = 80f, height = 50f)
        val c = BoardElement.Shape(id = "c", zIndex = 3, x = 360f, y = 140f, width = 80f, height = 50f)
        val arrow = BoardElement.Connector(
            id = "conn",
            zIndex = 4,
            start = BoardPoint(100f, 65f),
            end = BoardPoint(140f, 115f),
            startBinding = BoardConnectorBinding("a", BoardAnchorSide.RIGHT, 0.5f),
            endBinding = BoardConnectorBinding("b", BoardAnchorSide.LEFT, 0.5f),
        )

        var doc = WhiteboardOperations.syncFrameContainment(WhiteboardDocument(elements = listOf(frame, a, b, c, arrow)))
        assertEquals("f1", doc.elements.first { it.id == "a" }.frameId)

        // Moving frame translates its enclosed children too
        doc = WhiteboardOperations.moveElements(doc, setOf("f1"), dx = 50f, dy = 20f)
        val movedA = doc.elements.first { it.id == "a" } as BoardElement.Shape
        assertEquals(70f, movedA.x, 0.01f)
        assertEquals(60f, movedA.y, 0.01f)

        // Align top & distribute horizontally
        doc = WhiteboardOperations.alignElements(doc, setOf("a", "b", "c"), BoardAlignOp.TOP)
        val alignedB = doc.elements.first { it.id == "b" } as BoardElement.Shape
        assertEquals(movedA.y, alignedB.y, 0.01f)

        doc = WhiteboardOperations.distributeElements(doc, setOf("a", "b", "c"), BoardDistributeOp.HORIZONTAL)
        val distA = doc.elements.first { it.id == "a" } as BoardElement.Shape
        val distB = doc.elements.first { it.id == "b" } as BoardElement.Shape
        val distC = doc.elements.first { it.id == "c" } as BoardElement.Shape
        assertTrue(abs((distB.x - distA.x) - (distC.x - distB.x)) < 0.1f)

        // Lock prevents deletion; deleting 'b' detaches bound connector end without removing arrow
        doc = WhiteboardOperations.setLocked(doc, setOf("a"), locked = true)
        doc = WhiteboardOperations.deleteElements(doc, setOf("a", "b"))
        assertTrue(doc.elements.any { it.id == "a" })
        assertFalse(doc.elements.any { it.id == "b" })
        val detachedArrow = doc.elements.first { it.id == "conn" } as BoardElement.Connector
        assertEquals("a", detachedArrow.startBinding?.elementId)
        assertNull(detachedArrow.endBinding)

        // Duplicate clones group together and z-order works cleanly
        doc = WhiteboardOperations.groupElements(doc, setOf("c", "conn"))
        val (dupDoc, dupIds) = WhiteboardOperations.duplicateElements(doc, doc.elements.filter { it.id in setOf("c", "conn") }, 30f, 30f)
        assertEquals(2, dupIds.size)
        val reordered = WhiteboardOperations.reorderElements(dupDoc, setOf("a"), BoardZOrderOp.BRING_TO_FRONT)
        assertEquals("a", reordered.elements.maxByOrNull { it.zIndex }?.id)

        // History caps at 100 steps
        val history = WhiteboardHistory(maxSteps = 100)
        var cur = WhiteboardDocument(gridSize = 0f)
        repeat(120) { i ->
            history.pushUndo(cur)
            cur = cur.copy(gridSize = (i + 1).toFloat())
        }
        var undoCount = 0
        while (history.canUndo) {
            cur = assertNotNull(history.undo(cur))
            undoCount++
        }
        assertEquals(100, undoCount)
        assertNotNull(history.redo(cur))
    }

    @Test
    fun strokeWidthsAreClearlySeparatedAndFreehandAddDoesNotMutatePreviousStroke() {
        // Visually distinct step ratios for shapes/connectors, pen, and highlighter
        assertTrue(BoardStrokeWidth.MEDIUM.px >= BoardStrokeWidth.THIN.px * 1.8f)
        assertTrue(BoardStrokeWidth.THICK.px >= BoardStrokeWidth.MEDIUM.px * 1.8f)
        assertTrue(BoardStrokeWidth.EXTRA_THICK.px >= BoardStrokeWidth.THICK.px * 1.8f)
        assertTrue(BoardStrokeWidth.MEDIUM.penPx >= BoardStrokeWidth.THIN.penPx * 2.0f)
        assertTrue(BoardStrokeWidth.THICK.penPx >= BoardStrokeWidth.MEDIUM.penPx * 2.0f)
        assertTrue(BoardStrokeWidth.EXTRA_THICK.penPx >= BoardStrokeWidth.THICK.penPx * 2.0f)
        assertTrue(BoardStrokeWidth.MEDIUM.highlighterPx > BoardStrokeWidth.THIN.highlighterPx)
        assertTrue(BoardStrokeWidth.THICK.highlighterPx > BoardStrokeWidth.MEDIUM.highlighterPx)
        assertTrue(BoardStrokeWidth.EXTRA_THICK.highlighterPx > BoardStrokeWidth.THICK.highlighterPx)

        // Bounds expand cleanly with stroke thickness for freehand elements
        val thinPen = BoardElement.Freehand(
            id = "pen_s",
            strokeWidth = BoardStrokeWidth.THIN,
            points = listOf(BoardPoint(0f, 0f), BoardPoint(100f, 0f)),
        )
        val thickPen = thinPen.copy(id = "pen_l", strokeWidth = BoardStrokeWidth.THICK)
        assertTrue(WhiteboardGeometry.boundsOf(thickPen).height > WhiteboardGeometry.boundsOf(thinPen).height)

        // Drawing freehand strokes via addElement leaves nothing selected so switching thickness
        // before the next stroke never overwrites the previous stroke
        val state = WhiteboardEditorState(WhiteboardDocument())
        state.selectTool(WhiteboardTool.PEN)
        state.defaultStrokeWidth = BoardStrokeWidth.THIN
        state.addElement(thinPen)
        assertTrue(state.selectedIds.isEmpty())

        state.defaultStrokeWidth = BoardStrokeWidth.THICK
        state.applyStyleToSelection { el ->
            if (el is BoardElement.Freehand) el.copy(strokeWidth = BoardStrokeWidth.THICK) else el
        }
        val firstAfterSwitch = state.document.elements.first { it.id == "pen_s" } as BoardElement.Freehand
        assertEquals(BoardStrokeWidth.THIN, firstAfterSwitch.strokeWidth)

        // Explicitly selecting an existing stroke and changing thickness updates it
        state.selectedIds = setOf("pen_s")
        state.applyStyleToSelection { el ->
            if (el is BoardElement.Freehand) el.copy(strokeWidth = BoardStrokeWidth.THICK) else el
        }
        val firstAfterSelectedEdit = state.document.elements.first { it.id == "pen_s" } as BoardElement.Freehand
        assertEquals(BoardStrokeWidth.THICK, firstAfterSelectedEdit.strokeWidth)
    }

    @Test
    fun drawIndexIsKeptForTheSameListAndRebuiltForAnotherOne() {
        val low = BoardElement.TextBlock(id = "low", x = 0f, y = 0f, width = 10f, height = 10f, zIndex = 1)
        val high = BoardElement.TextBlock(id = "high", x = 0f, y = 0f, width = 10f, height = 10f, zIndex = 2)
        val cache = WhiteboardElementIndexCache()
        val elements = listOf<BoardElement>(high, low)

        val first = cache.indexFor(elements, null)
        assertEquals(listOf<BoardElement>(low, high), first.sortedNonFrames)
        assertTrue(first === cache.indexFor(elements, null))

        val preview = BoardElement.TextBlock(id = "preview", x = 0f, y = 0f, width = 10f, height = 10f, zIndex = 0)
        assertEquals(listOf<BoardElement>(preview, low, high), cache.indexFor(elements, preview).sortedNonFrames)
        assertEquals(listOf<BoardElement>(low), cache.indexFor(listOf<BoardElement>(low), null).sortedNonFrames)
    }
}
