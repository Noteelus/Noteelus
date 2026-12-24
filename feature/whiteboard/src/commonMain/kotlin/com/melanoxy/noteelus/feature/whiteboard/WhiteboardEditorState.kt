package com.melanoxy.noteelus.feature.whiteboard

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.notee.whiteboard.AlignmentGuide
import com.melanoxy.noteelus.core.notee.whiteboard.BoardAlignOp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardArrowHead
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBounds
import com.melanoxy.noteelus.core.notee.whiteboard.BoardCamera
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorBinding
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorRouting
import com.melanoxy.noteelus.core.notee.whiteboard.BoardDistributeOp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFillStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFontStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardPoint
import com.melanoxy.noteelus.core.notee.whiteboard.BoardShapeKind
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeWidth
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextAlign
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextSize
import com.melanoxy.noteelus.core.notee.whiteboard.BoardZOrderOp
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardHistory
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardOperations
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.randomUUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class WhiteboardTool {
    SELECT,
    HAND,
    RECT,
    ROUNDED_RECT,
    DIAMOND,
    ELLIPSE,
    PILL,
    ARROW,
    LINE,
    PEN,
    HIGHLIGHTER,
    ERASER,
    TEXT,
    STICKY,
    FRAME,
    IMAGE,
    NOTE_CARD,
    LASER,
}

@Stable
class WhiteboardEditorState(
    initialDocument: WhiteboardDocument,
    val isReadOnly: Boolean = false,
    private val onCommitDocument: (WhiteboardDocument) -> Unit = {},
) {
    var document by mutableStateOf(initialDocument)
        private set
    private val history = WhiteboardHistory(maxSteps = 100)

    var activeTool by mutableStateOf(if (isReadOnly) WhiteboardTool.HAND else WhiteboardTool.SELECT)
    var lastShapeTool by mutableStateOf(WhiteboardTool.ROUNDED_RECT)
    var lastConnectorTool by mutableStateOf(WhiteboardTool.ARROW)

    // Tool defaults
    var defaultStrokeColor by mutableStateOf<BoardColor>(BoardColor.DEFAULT)
    var defaultFillColor by mutableStateOf<BoardColor>(BoardColor.ACCENT)
    var defaultFillStyle by mutableStateOf(BoardFillStyle.TINT)
    var defaultStrokeStyle by mutableStateOf(BoardStrokeStyle.SOLID)
    var defaultStrokeWidth by mutableStateOf(BoardStrokeWidth.MEDIUM)
    var defaultTextSize by mutableStateOf(BoardTextSize.M)
    var defaultTextAlign by mutableStateOf(BoardTextAlign.CENTER)
    var defaultFontStyle by mutableStateOf(BoardFontStyle.SANS)
    var defaultStickyColor by mutableStateOf<BoardColor>(BoardColor.GOLD)
    var defaultRouting by mutableStateOf(BoardConnectorRouting.ELBOW)
    var defaultStartHead by mutableStateOf(BoardArrowHead.NONE)
    var defaultEndHead by mutableStateOf(BoardArrowHead.OPEN)
    var defaultOpacity by mutableFloatStateOf(1f)

    // Selection & transient interaction state
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
    var editingTextElementId by mutableStateOf<String?>(null)
    var hoveredElementId by mutableStateOf<String?>(null)
    var activeGuides by mutableStateOf<List<AlignmentGuide>>(emptyList())
    var marqueeWorldRect by mutableStateOf<BoardBounds?>(null)
    var previewElement by mutableStateOf<BoardElement?>(null)
    var snapAnchorPoint by mutableStateOf<BoardPoint?>(null)
    var eraserCursorWorld by mutableStateOf<BoardPoint?>(null)
    var laserTrail by mutableStateOf<List<LaserSample>>(emptyList())
    var laserClockMs by mutableStateOf(0L)
    var highlightedSearchElementId by mutableStateOf<String?>(null)

    // Zen chrome & HUD
    var isActivelyInteracting by mutableStateOf(false)
    var isSpacePanHeld by mutableStateOf(false)
    var minimapOpen by mutableStateOf(false)
    var mobileInspectorOpen by mutableStateOf(false)
    var noteCardPickerPendingWorldPos by mutableStateOf<BoardPoint?>(null)
    var contextMenuScreenPos by mutableStateOf<Offset?>(null)
    var viewportSize by mutableStateOf(Size.Zero)
    var pendingTextInitialDraft by mutableStateOf<String?>(null)

    // Whether a stylus came near or on this board: from then on a finger only moves the board
    var isStylusSeen by mutableStateOf(false)

    // The board before the drag being previewed, and the elements that preview last showed
    private var liveTransformBase: WhiteboardDocument? = null
    private var liveTransformElements: List<BoardElement>? = null

    private var internalClipboard: List<BoardElement> = emptyList()
    var historyVersion by mutableIntStateOf(0)
        private set

    val canUndo: Boolean get() {
        historyVersion
        return !isReadOnly && history.canUndo
    }
    val canRedo: Boolean get() {
        historyVersion
        return !isReadOnly && history.canRedo
    }

    private var hasInitializedCamera = initialDocument.camera.zoom != 1f ||
        initialDocument.camera.panX != 0f ||
        initialDocument.camera.panY != 0f

    fun syncExternalDocument(nextDoc: WhiteboardDocument) {
        if (nextDoc == document) return
        document = nextDoc
        val validIds = nextDoc.elements.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in validIds }
        if (editingTextElementId != null && editingTextElementId !in validIds) {
            editingTextElementId = null
        }
    }

    fun ensureInitialViewportFit(size: Size) {
        viewportSize = size
        if (hasInitializedCamera || size.width <= 1f || size.height <= 1f) return
        hasInitializedCamera = true
        val bounds = WhiteboardGeometry.contentBoundsOf(document.elements)
        val cam = if (bounds != null) {
            cameraToFitBounds(bounds, size.width, size.height, paddingPx = 56f, minZoom = 0.25f, maxZoom = 1.25f)
        } else {
            BoardCamera(panX = size.width * 0.5f, panY = size.height * 0.5f, zoom = 1f)
        }
        document = document.copy(camera = cam)
    }

    fun selectTool(tool: WhiteboardTool) {
        if (isReadOnly && tool != WhiteboardTool.HAND && tool != WhiteboardTool.LASER) return
        commitInlineTextEditIfAny()
        activeTool = tool
        when (tool) {
            WhiteboardTool.RECT, WhiteboardTool.ROUNDED_RECT, WhiteboardTool.DIAMOND,
            WhiteboardTool.ELLIPSE, WhiteboardTool.PILL,
            -> lastShapeTool = tool
            WhiteboardTool.ARROW, WhiteboardTool.LINE -> lastConnectorTool = tool
            else -> Unit
        }
        if (tool != WhiteboardTool.SELECT) {
            selectedIds = emptySet()
        }
        eraserCursorWorld = null
    }

    fun updateCamera(camera: BoardCamera, commit: Boolean = false) {
        val clamped = camera.copy(zoom = camera.zoom.coerceIn(0.15f, 4.0f))
        document = document.copy(camera = clamped)
        if (commit) onCommitDocument(document)
    }

    fun panBy(deltaScreen: Offset) {
        val cam = document.camera
        updateCamera(cam.copy(panX = cam.panX + deltaScreen.x, panY = cam.panY + deltaScreen.y))
    }

    fun zoomAround(screenFocus: Offset, factor: Float, commit: Boolean = false) {
        val cam = document.camera
        val newZoom = (cam.zoom * factor).coerceIn(0.15f, 4.0f)
        if (abs(newZoom - cam.zoom) < 0.0001f) return
        val worldX = (screenFocus.x - cam.panX) / cam.zoom
        val worldY = (screenFocus.y - cam.panY) / cam.zoom
        val newPanX = screenFocus.x - worldX * newZoom
        val newPanY = screenFocus.y - worldY * newZoom
        updateCamera(BoardCamera(panX = newPanX, panY = newPanY, zoom = newZoom), commit = commit)
    }

    fun resetZoom() {
        val center = Offset(viewportSize.width * 0.5f, viewportSize.height * 0.5f)
        val cam = document.camera
        val worldCenter = screenToWorld(center, cam)
        updateCamera(
            BoardCamera(
                panX = center.x - worldCenter.x,
                panY = center.y - worldCenter.y,
                zoom = 1f,
            ),
            commit = true,
        )
    }

    fun fitToContent() {
        if (viewportSize.width <= 1f || viewportSize.height <= 1f) return
        val bounds = WhiteboardGeometry.contentBoundsOf(document.elements)
        val cam = if (bounds != null) {
            cameraToFitBounds(bounds, viewportSize.width, viewportSize.height, paddingPx = 64f, minZoom = 0.15f, maxZoom = 1.6f)
        } else {
            BoardCamera(panX = viewportSize.width * 0.5f, panY = viewportSize.height * 0.5f, zoom = 1f)
        }
        updateCamera(cam, commit = true)
    }

    fun focusElement(elementId: String) {
        val byId = document.elements.associateBy { it.id }
        val target = byId[elementId]
            ?: elementId.removePrefix("note:").takeIf { elementId.startsWith("note:") }?.let { uuid ->
                document.elements.firstOrNull { it is BoardElement.NoteCard && it.noteUuid.equals(uuid, ignoreCase = true) }
            }
            ?: return
        val bounds = WhiteboardGeometry.boundsOf(target, byId)
        highlightedSearchElementId = target.id
        if (viewportSize.width > 1f && viewportSize.height > 1f) {
            val cam = cameraToFitBounds(bounds, viewportSize.width, viewportSize.height, paddingPx = 96f, minZoom = 0.5f, maxZoom = 1.35f)
            updateCamera(cam, commit = false)
        }
    }

    fun cycleBackdrop() {
        if (isReadOnly) return
        val next = when (document.backdrop) {
            BoardBackdrop.DOTS -> BoardBackdrop.GRID
            BoardBackdrop.GRID -> BoardBackdrop.BLANK
            BoardBackdrop.BLANK -> BoardBackdrop.DOTS
        }
        applyChange(pushHistory = true) { it.copy(backdrop = next) }
    }

    fun toggleSnapToGrid() {
        if (isReadOnly) return
        applyChange(pushHistory = false) { it.copy(snapToGrid = !it.snapToGrid) }
    }

    fun applyChange(pushHistory: Boolean = true, transform: (WhiteboardDocument) -> WhiteboardDocument) {
        if (isReadOnly) return
        val prev = document
        val next = transform(prev)
        if (next == prev) return
        if (pushHistory) {
            history.pushUndo(prev)
            historyVersion++
        }
        document = next
        onCommitDocument(next)
    }

    fun previewLiveTransform(nextDoc: WhiteboardDocument) {
        if (liveTransformBase == null || document.elements !== liveTransformElements) liveTransformBase = document
        document = nextDoc
        // Read back: an equal board leaves the state with the list it already held
        liveTransformElements = document.elements
    }

    fun commitLiveTransform(baselineDoc: WhiteboardDocument) {
        liveTransformBase = null
        liveTransformElements = null
        if (isReadOnly || document == baselineDoc) return
        history.pushUndo(baselineDoc)
        historyVersion++
        // The eraser end of a stylus erases with the select tool too, so what it erased may be selected
        val valid = document.elements.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in valid }
        onCommitDocument(document)
    }

    // Drops what the pointer was doing: nothing is stored and no undo step is added. The board goes
    // back only if it still shows the preview: one that came from elsewhere meanwhile stays
    fun cancelGesture(selectionBefore: Set<String>) {
        val base = liveTransformBase
        if (base != null && document.elements === liveTransformElements) {
            document = base.copy(camera = document.camera)
        }
        liveTransformBase = null
        liveTransformElements = null
        previewElement = null
        marqueeWorldRect = null
        snapAnchorPoint = null
        activeGuides = emptyList()
        eraserCursorWorld = null
        isActivelyInteracting = false
        val valid = document.elements.mapTo(HashSet()) { it.id }
        selectedIds = selectionBefore.filterTo(HashSet()) { it in valid }
    }

    fun undo() {
        if (isReadOnly) return
        commitInlineTextEditIfAny()
        val prev = history.undo(document) ?: return
        historyVersion++
        document = prev
        val valid = prev.elements.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in valid }
        onCommitDocument(prev)
    }

    fun redo() {
        if (isReadOnly) return
        commitInlineTextEditIfAny()
        val next = history.redo(document) ?: return
        historyVersion++
        document = next
        val valid = next.elements.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in valid }
        onCommitDocument(next)
    }

    fun deleteSelection() {
        if (isReadOnly || selectedIds.isEmpty()) return
        val targets = WhiteboardOperations.expandSelectionWithGroupsAndFrames(document, selectedIds, includeFrameChildren = false)
        applyChange(pushHistory = true) { WhiteboardOperations.deleteElements(it, targets) }
        val valid = document.elements.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in valid }
    }

    fun duplicateSelection() {
        if (isReadOnly || selectedIds.isEmpty()) return
        val targets = WhiteboardOperations.expandSelectionWithGroupsAndFrames(document, selectedIds, includeFrameChildren = true)
        val toClone = document.elements.filter { it.id in targets }
        if (toClone.isEmpty()) return
        val prev = document
        val (nextDoc, newIds) = WhiteboardOperations.duplicateElements(prev, toClone, dx = 28f, dy = 28f)
        history.pushUndo(prev)
        historyVersion++
        document = nextDoc
        selectedIds = newIds
        onCommitDocument(nextDoc)
    }

    fun copySelection() {
        if (selectedIds.isEmpty()) return
        val targets = WhiteboardOperations.expandSelectionWithGroupsAndFrames(document, selectedIds, includeFrameChildren = true)
        internalClipboard = document.elements.filter { it.id in targets }
    }

    fun cutSelection() {
        if (isReadOnly || selectedIds.isEmpty()) return
        copySelection()
        deleteSelection()
    }

    fun pasteInternal(atWorldCenter: BoardPoint? = null) {
        if (isReadOnly || internalClipboard.isEmpty()) return
        val prev = document
        val (dx, dy) = if (atWorldCenter != null) {
            val cb = WhiteboardGeometry.contentBoundsOf(internalClipboard)
            if (cb != null) (atWorldCenter.x - cb.centerX) to (atWorldCenter.y - cb.centerY) else 28f to 28f
        } else 28f to 28f
        val (nextDoc, newIds) = WhiteboardOperations.duplicateElements(prev, internalClipboard, dx = dx, dy = dy)
        history.pushUndo(prev)
        historyVersion++
        document = nextDoc
        selectedIds = newIds
        internalClipboard = nextDoc.elements.filter { it.id in newIds }
        onCommitDocument(nextDoc)
    }

    fun selectAll() {
        selectedIds = document.elements.mapTo(HashSet()) { it.id }
    }

    fun groupSelection() {
        if (isReadOnly || selectedIds.size < 2) return
        applyChange { WhiteboardOperations.groupElements(it, selectedIds) }
    }

    fun ungroupSelection() {
        if (isReadOnly || selectedIds.isEmpty()) return
        applyChange { WhiteboardOperations.ungroupElements(it, selectedIds) }
    }

    fun toggleLockSelection() {
        if (isReadOnly || selectedIds.isEmpty()) return
        val selected = document.elements.filter { it.id in selectedIds }
        val shouldLock = selected.any { !it.locked }
        applyChange { WhiteboardOperations.setLocked(it, selectedIds, shouldLock) }
    }

    fun reorderSelection(op: BoardZOrderOp) {
        if (isReadOnly || selectedIds.isEmpty()) return
        applyChange { WhiteboardOperations.reorderElements(it, selectedIds, op) }
    }

    fun alignSelection(op: BoardAlignOp) {
        if (isReadOnly || selectedIds.size < 2) return
        applyChange { WhiteboardOperations.alignElements(it, selectedIds, op) }
    }

    fun distributeSelection(op: BoardDistributeOp) {
        if (isReadOnly || selectedIds.size < 3) return
        applyChange { WhiteboardOperations.distributeElements(it, selectedIds, op) }
    }

    fun addElement(element: BoardElement) {
        if (isReadOnly) return
        applyChange { WhiteboardOperations.addElement(it, element) }
        selectedIds = emptySet()
    }

    fun addElementAndSelect(element: BoardElement, switchToSelect: Boolean = true, editText: Boolean = false) {
        if (isReadOnly) return
        applyChange { WhiteboardOperations.addElement(it, element) }
        selectedIds = setOf(element.id)
        if (switchToSelect) activeTool = WhiteboardTool.SELECT
        if (editText) {
            editingTextElementId = element.id
        }
    }

    fun placeNoteCard(
        noteUuid: String,
        title: String,
        excerpt: String,
        worldPos: BoardPoint? = null,
    ) {
        if (isReadOnly) return
        val pos = worldPos ?: screenToWorld(Offset(viewportSize.width * 0.5f, viewportSize.height * 0.5f), document.camera)
        val card = BoardElement.NoteCard(
            id = "el_${randomUUID.take(8)}",
            x = pos.x - 130f,
            y = pos.y - 76f,
            noteUuid = noteUuid.lowercase(),
            cachedTitle = title,
            cachedExcerpt = excerpt,
        )
        addElementAndSelect(card, switchToSelect = true)
    }

    fun placeImageElement(
        storedName: String,
        caption: String,
        pixelWidth: Int,
        pixelHeight: Int,
        worldPos: BoardPoint? = null,
    ) {
        if (isReadOnly) return
        val pos = worldPos ?: screenToWorld(Offset(viewportSize.width * 0.5f, viewportSize.height * 0.5f), document.camera)
        val aspect = if (pixelHeight > 0 && pixelWidth > 0) pixelWidth.toFloat() / pixelHeight.toFloat() else 1.4f
        val targetW = 320f
        val targetH = (targetW / aspect.coerceIn(0.25f, 4f)).coerceIn(80f, 480f)
        val el = BoardElement.ImageElement(
            id = "el_${randomUUID.take(8)}",
            x = pos.x - targetW * 0.5f,
            y = pos.y - targetH * 0.5f,
            width = targetW,
            height = targetH,
            storedName = storedName,
            caption = caption,
        )
        addElementAndSelect(el, switchToSelect = true)
    }

    fun startEditingText(elementId: String) {
        if (isReadOnly) return
        val el = document.elements.firstOrNull { it.id == elementId } ?: return
        if (el.locked) return
        val isEditableText = el is BoardElement.Shape ||
            el is BoardElement.TextBlock ||
            el is BoardElement.StickyNote ||
            el is BoardElement.Frame ||
            el is BoardElement.Connector
        if (!isEditableText) return
        editingTextElementId = elementId
        selectedIds = setOf(elementId)
        pendingTextInitialDraft = when (el) {
            is BoardElement.Shape -> el.text
            is BoardElement.TextBlock -> el.text
            is BoardElement.StickyNote -> el.text
            is BoardElement.Frame -> el.title
            is BoardElement.Connector -> el.label
            else -> ""
        }
    }

    fun commitTextEdit(elementId: String, newText: String) {
        val current = document.elements.firstOrNull { it.id == elementId }
        editingTextElementId = null
        pendingTextInitialDraft = null
        if (current == null || isReadOnly) return
        val trimmedText = newText.trimEnd()
        // Delete empty standalone text block on exit
        if (current is BoardElement.TextBlock && trimmedText.isBlank()) {
            applyChange { WhiteboardOperations.deleteElements(it, setOf(elementId)) }
            selectedIds = selectedIds - elementId
            return
        }
        val updated = when (current) {
            is BoardElement.Shape -> if (current.text == newText) null else current.copy(text = newText)
            is BoardElement.TextBlock -> if (current.text == newText) null else current.copy(text = newText)
            is BoardElement.StickyNote -> if (current.text == newText) null else current.copy(text = newText)
            is BoardElement.Frame -> if (current.title == trimmedText) null else current.copy(title = trimmedText)
            is BoardElement.Connector -> if (current.label == trimmedText) null else current.copy(label = trimmedText)
            else -> null
        }
        if (updated != null) {
            applyChange { WhiteboardOperations.updateElement(it, updated) }
        }
    }

    fun commitInlineTextEditIfAny() {
        val id = editingTextElementId ?: return
        val draft = pendingTextInitialDraft
        editingTextElementId = null
        pendingTextInitialDraft = null
        if (draft != null) commitTextEdit(id, draft)
    }

    fun applyStyleToSelection(transform: (BoardElement) -> BoardElement) {
        if (isReadOnly || selectedIds.isEmpty()) return
        applyChange { doc ->
            doc.copy(elements = doc.elements.map { el ->
                if (el.id in selectedIds && !el.locked) transform(el) else el
            })
        }
    }

    fun createNewShape(kind: BoardShapeKind, left: Float, top: Float, width: Float, height: Float): BoardElement.Shape =
        BoardElement.Shape(
            id = "el_${randomUUID.take(8)}",
            kind = kind,
            x = left,
            y = top,
            width = max(24f, width),
            height = max(24f, height),
            strokeColor = defaultStrokeColor,
            fillColor = defaultFillColor,
            fillStyle = defaultFillStyle,
            strokeStyle = defaultStrokeStyle,
            strokeWidth = defaultStrokeWidth,
            textSize = defaultTextSize,
            textAlign = defaultTextAlign,
            fontStyle = defaultFontStyle,
            opacity = defaultOpacity,
        )

    fun createNewConnector(
        isArrow: Boolean,
        start: BoardPoint,
        end: BoardPoint,
        startBinding: BoardConnectorBinding?,
        endBinding: BoardConnectorBinding?,
    ): BoardElement.Connector = BoardElement.Connector(
        id = "el_${randomUUID.take(8)}",
        routing = defaultRouting,
        start = start,
        end = end,
        startBinding = startBinding,
        endBinding = endBinding,
        startHead = if (isArrow) defaultStartHead else BoardArrowHead.NONE,
        endHead = if (isArrow) defaultEndHead else BoardArrowHead.NONE,
        strokeColor = defaultStrokeColor,
        strokeStyle = defaultStrokeStyle,
        strokeWidth = defaultStrokeWidth,
        opacity = defaultOpacity,
    )

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (editingTextElementId != null) return false
        if (event.key == Key.Spacebar) {
            when (event.type) {
                KeyEventType.KeyDown -> {
                    isSpacePanHeld = true
                    return true
                }
                KeyEventType.KeyUp -> {
                    isSpacePanHeld = false
                    return true
                }
                else -> Unit
            }
        }
        if (event.type != KeyEventType.KeyDown) return false

        val platformOs = getPlatform().platformOs
        val hasCmdKey = platformOs == PlatformOs.MAC || platformOs == PlatformOs.IOS
        val cmdMod = if (hasCmdKey) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed && !event.isMetaPressed

        if (cmdMod && !event.isAltPressed) {
            when (event.key) {
                Key.Z -> {
                    if (event.isShiftPressed) redo() else undo()
                    return true
                }
                Key.Y -> {
                    redo()
                    return true
                }
                Key.C -> {
                    copySelection()
                    return true
                }
                Key.X -> {
                    cutSelection()
                    return true
                }
                Key.V -> {
                    pasteInternal()
                    return true
                }
                Key.D -> {
                    duplicateSelection()
                    return true
                }
                Key.A -> {
                    selectAll()
                    return true
                }
                Key.G -> {
                    if (event.isShiftPressed) ungroupSelection() else groupSelection()
                    return true
                }
                Key.L -> {
                    toggleLockSelection()
                    return true
                }
                Key.Zero -> {
                    resetZoom()
                    return true
                }
                Key.One -> {
                    fitToContent()
                    return true
                }
                Key.Equals, Key.NumPadAdd -> {
                    zoomAround(Offset(viewportSize.width * 0.5f, viewportSize.height * 0.5f), 1.15f, commit = true)
                    return true
                }
                Key.Minus, Key.NumPadSubtract -> {
                    zoomAround(Offset(viewportSize.width * 0.5f, viewportSize.height * 0.5f), 1f / 1.15f, commit = true)
                    return true
                }
                else -> Unit
            }
        }

        if (!cmdMod && !event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed) {
            when (event.key) {
                Key.Escape -> {
                    when {
                        contextMenuScreenPos != null -> contextMenuScreenPos = null
                        selectedIds.isNotEmpty() -> selectedIds = emptySet()
                        activeTool != WhiteboardTool.SELECT -> selectTool(WhiteboardTool.SELECT)
                        else -> return false
                    }
                    return true
                }
                Key.Delete, Key.Backspace -> {
                    deleteSelection()
                    return true
                }
                Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> {
                    if (selectedIds.isEmpty() || isReadOnly) return false
                    val step = if (event.isShiftPressed) 10f else 1f
                    val dx = when (event.key) {
                        Key.DirectionLeft -> -step
                        Key.DirectionRight -> step
                        else -> 0f
                    }
                    val dy = when (event.key) {
                        Key.DirectionUp -> -step
                        Key.DirectionDown -> step
                        else -> 0f
                    }
                    applyChange { WhiteboardOperations.moveElements(it, selectedIds, dx, dy) }
                    return true
                }
                Key.V -> { selectTool(WhiteboardTool.SELECT); return true }
                Key.H -> { selectTool(WhiteboardTool.HAND); return true }
                Key.R -> { selectTool(WhiteboardTool.RECT); return true }
                Key.D -> { selectTool(WhiteboardTool.DIAMOND); return true }
                Key.O -> { selectTool(WhiteboardTool.ELLIPSE); return true }
                Key.A -> { selectTool(WhiteboardTool.ARROW); return true }
                Key.L -> { selectTool(WhiteboardTool.LINE); return true }
                Key.P -> { selectTool(WhiteboardTool.PEN); return true }
                Key.M -> { selectTool(WhiteboardTool.HIGHLIGHTER); return true }
                Key.E -> { selectTool(WhiteboardTool.ERASER); return true }
                Key.T -> { selectTool(WhiteboardTool.TEXT); return true }
                Key.S -> { selectTool(WhiteboardTool.STICKY); return true }
                Key.F -> { selectTool(WhiteboardTool.FRAME); return true }
                Key.K -> { selectTool(WhiteboardTool.NOTE_CARD); return true }
                else -> Unit
            }
        }
        return false
    }
}
