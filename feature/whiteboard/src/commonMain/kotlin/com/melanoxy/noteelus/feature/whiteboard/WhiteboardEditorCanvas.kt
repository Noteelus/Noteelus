package com.melanoxy.noteelus.feature.whiteboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.melanoxy.noteelus.core.notee.whiteboard.BoardAlignOp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBounds
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorBinding
import com.melanoxy.noteelus.core.notee.whiteboard.BoardDistributeOp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFontStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardPoint
import com.melanoxy.noteelus.core.notee.whiteboard.BoardShapeKind
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextAlign
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextSize
import com.melanoxy.noteelus.core.notee.whiteboard.BoardZOrderOp
import com.melanoxy.noteelus.core.notee.whiteboard.ResizeHandle
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardOperations
import com.melanoxy.noteelus.core.filekit.drop.filesDropTarget
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement
import com.melanoxy.noteelus.feature.shell.explorer.LocalExplorerDrag
import com.melanoxy.noteelus.feature.shell.explorer.NoteElement
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.menu.commandKeysName
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.randomUUID
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_bottom
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_center_h
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_center_v
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_left
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_right
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_sub
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_top
import com.melanoxy.noteelus.core.resources.whiteboard_action_bring_forward
import com.melanoxy.noteelus.core.resources.whiteboard_action_bring_front
import com.melanoxy.noteelus.core.resources.whiteboard_action_copy
import com.melanoxy.noteelus.core.resources.whiteboard_action_delete
import com.melanoxy.noteelus.core.resources.whiteboard_action_distribute_h
import com.melanoxy.noteelus.core.resources.whiteboard_action_distribute_v
import com.melanoxy.noteelus.core.resources.whiteboard_action_duplicate
import com.melanoxy.noteelus.core.resources.whiteboard_action_group
import com.melanoxy.noteelus.core.resources.whiteboard_action_lock
import com.melanoxy.noteelus.core.resources.whiteboard_action_open_note
import com.melanoxy.noteelus.core.resources.whiteboard_action_order
import com.melanoxy.noteelus.core.resources.whiteboard_action_paste
import com.melanoxy.noteelus.core.resources.whiteboard_action_send_back
import com.melanoxy.noteelus.core.resources.whiteboard_action_send_backward
import com.melanoxy.noteelus.core.resources.whiteboard_action_ungroup
import com.melanoxy.noteelus.core.resources.whiteboard_action_unlock
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.TimeSource

@Composable
fun WhiteboardEditor(
    state: WhiteboardEditorState,
    title: String,
    pickableNotes: List<WhiteboardPickableNote>,
    assets: WhiteboardRenderAssets,
    modifier: Modifier = Modifier,
    onTitleChange: ((String) -> Unit)? = null,
    isLinkedSource: Boolean = false,
    onOpenSourceBoard: (() -> Unit)? = null,
    onOpenNoteCard: ((noteUuid: String) -> Unit)? = null,
    onPickImage: (atWorldPos: BoardPoint?) -> Unit = {},
    onDropFiles: ((files: List<PlatformFile>, atWorldPos: BoardPoint) -> Unit)? = null,
    hasSidePeek: Boolean = false,
    isSidePeekOpen: Boolean = false,
    onToggleSidePeek: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    forceShowChrome: Boolean = false,
) {
    val colors = Notee.colors
    var notePickerOpen by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WhiteboardPalette.canvasBackground(colors))
    ) {
        WhiteboardEditorCanvas(
            state = state,
            assets = assets,
            onOpenNoteCard = onOpenNoteCard,
            onPickImageAt = { pos -> onPickImage(pos) },
            onOpenNoteCardPickerAt = { pos ->
                state.noteCardPickerPendingWorldPos = pos
                notePickerOpen = true
            },
            onDropFiles = onDropFiles,
            onDropExplorerNotes = { elements, worldPos ->
                elements.filterIsInstance<NoteElement>()
                    .filter { it.container?.isKeychain != true }
                    .forEachIndexed { idx, noteEl ->
                        state.placeNoteCard(
                            noteUuid = noteEl.noteEntity.uuid,
                            title = noteEl.noteEntity.title,
                            excerpt = noteEl.noteEntity.content.lineSequence()
                                .map { it.trim() }
                                .firstOrNull { it.isNotBlank() && !it.startsWith("```") && !it.startsWith("::") }
                                .orEmpty()
                                .take(140),
                            worldPos = BoardPoint(worldPos.x + idx * 28f, worldPos.y + idx * 28f),
                        )
                    }
            },
        )

        WhiteboardZenChrome(
            state = state,
            title = title,
            onTitleChange = onTitleChange,
            isLinkedSource = isLinkedSource,
            onOpenSourceBoard = onOpenSourceBoard,
            onPickImage = { onPickImage(null) },
            onOpenNoteCardPicker = {
                state.noteCardPickerPendingWorldPos = null
                notePickerOpen = true
            },
            hasSidePeek = hasSidePeek,
            isSidePeekOpen = isSidePeekOpen,
            onToggleSidePeek = onToggleSidePeek,
            onClose = onClose,
            assets = assets,
            forceShowChrome = forceShowChrome,
        )

        if (notePickerOpen) {
            WhiteboardNotePickerDialog(
                boardsOnly = false,
                candidates = pickableNotes,
                onPick = { picked ->
                    notePickerOpen = false
                    val worldPos = state.noteCardPickerPendingWorldPos
                    state.noteCardPickerPendingWorldPos = null
                    state.placeNoteCard(
                        noteUuid = picked.noteUuid,
                        title = picked.title,
                        excerpt = picked.excerpt,
                        worldPos = worldPos,
                    )
                },
                onDismiss = {
                    notePickerOpen = false
                    state.noteCardPickerPendingWorldPos = null
                },
            )
        }
    }
}

@Composable
fun WhiteboardEditorCanvas(
    state: WhiteboardEditorState,
    assets: WhiteboardRenderAssets,
    modifier: Modifier = Modifier,
    onOpenNoteCard: ((noteUuid: String) -> Unit)? = null,
    onPickImageAt: ((BoardPoint) -> Unit)? = null,
    onOpenNoteCardPickerAt: ((BoardPoint) -> Unit)? = null,
    onDropFiles: ((List<PlatformFile>, BoardPoint) -> Unit)? = null,
    onDropExplorerNotes: ((List<ExplorerElement>, BoardPoint) -> Unit)? = null,
) {
    val colors = Notee.colors
    // The board measures all its texts in the draw pass: the default cache of 8 would thrash
    val textMeasurer = rememberTextMeasurer(cacheSize = 256)
    val elementIndexCache = remember { WhiteboardElementIndexCache() }
    val sansFont = NoteeFontFamily()
    val canvasFocusRequester = remember { FocusRequester() }
    val latestOnOpenNoteCard by rememberUpdatedState(onOpenNoteCard)
    val latestOnPickImageAt by rememberUpdatedState(onPickImageAt)
    val latestOnOpenNoteCardPickerAt by rememberUpdatedState(onOpenNoteCardPickerAt)
    val latestOnDropFiles by rememberUpdatedState(onDropFiles)
    val latestOnDropExplorerNotes by rememberUpdatedState(onDropExplorerNotes)

    // Laser pointer monotonic clock + automatic fade cleanup
    val timeOrigin = remember { TimeSource.Monotonic.markNow() }
    LaunchedEffect(state.laserTrail.isNotEmpty()) {
        if (state.laserTrail.isEmpty()) return@LaunchedEffect
        while (state.laserTrail.isNotEmpty()) {
            val nowMs = timeOrigin.elapsedNow().inWholeMilliseconds
            state.laserClockMs = nowMs
            val pruned = state.laserTrail.filter { nowMs - it.timestampMs <= 980L }
            if (pruned.size != state.laserTrail.size) {
                state.laserTrail = pruned
            }
            delay(32)
        }
    }

    // Clear search highlight automatically after a moment
    LaunchedEffect(state.highlightedSearchElementId) {
        if (state.highlightedSearchElementId != null) {
            delay(3000)
            state.highlightedSearchElementId = null
        }
    }

    var isOsFileOver by remember { mutableStateOf(false) }
    val explorerDrag = LocalExplorerDrag.current
    DisposableEffect(explorerDrag) {
        onDispose {
            if (explorerDrag != null) {
                explorerDrag.externalCanvasCoords = null
                explorerDrag.onDropToExternalCanvas = null
            }
        }
    }

    val dropMod = if (platformIsDesktop() && !state.isReadOnly && latestOnDropFiles != null) {
        Modifier.filesDropTarget(
            canDrop = { !state.isReadOnly },
            onMove = { isOsFileOver = true },
            onExit = { isOsFileOver = false },
            onDrop = { files, at ->
                isOsFileOver = false
                latestOnDropFiles?.invoke(files, screenToWorld(at, state.document.camera))
            },
        )
    } else Modifier

    val isExplorerHovering = explorerDrag?.externalCanvasLocalDropPos != null
    val cursorIcon = when {
        state.isSpacePanHeld || state.activeTool == WhiteboardTool.HAND -> PointerIcon.Hand
        state.activeTool != WhiteboardTool.SELECT -> PointerIcon.Crosshair
        else -> PointerIcon.Default
    }

    var lastTapTimeMs by remember { mutableStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(dropMod)
            .onGloballyPositioned { coords ->
                if (explorerDrag != null && !state.isReadOnly && latestOnDropExplorerNotes != null) {
                    explorerDrag.externalCanvasCoords = coords
                    explorerDrag.onDropToExternalCanvas = { elements, localPos ->
                        latestOnDropExplorerNotes?.invoke(elements, screenToWorld(localPos, state.document.camera))
                    }
                }
            }
            .onSizeChanged { sz ->
                state.ensureInitialViewportFit(sz.toSize())
            }
            .focusRequester(canvasFocusRequester)
            .focusable()
            .onPreviewKeyEvent { state.handleKeyEvent(it) }
            .pointerHoverIcon(cursorIcon)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Scroll wheel / trackpad pan & Ctrl+wheel zoom
                .pointerInput(state) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.type.isPen }) state.isStylusSeen = true
                            if (event.type == PointerEventType.Scroll) {
                                val change = event.changes.firstOrNull() ?: continue
                                val delta = change.scrollDelta
                                if (delta == Offset.Zero) continue
                                change.consume()
                                val zoomMod = event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
                                if (zoomMod) {
                                    val factor = if (delta.y < 0f) 1.09f else 1f / 1.09f
                                    state.zoomAround(change.position, factor, commit = false)
                                } else {
                                    state.panBy(Offset(-delta.x * 32f, -delta.y * 32f))
                                }
                            } else if (event.type == PointerEventType.Move) {
                                val change = event.changes.firstOrNull { it.type.isPen } ?: event.changes.firstOrNull() ?: continue
                                if (isBoardMovedByTouch(change.type, event.changes.count { it.pressed }, state.isStylusSeen)) {
                                    state.hoveredElementId = null
                                    state.eraserCursorWorld = null
                                    continue
                                }
                                val world = screenToWorld(change.position, state.document.camera)
                                if (state.activeTool == WhiteboardTool.ERASER || change.type == PointerType.Eraser) {
                                    state.eraserCursorWorld = world
                                    state.hoveredElementId = null
                                } else {
                                    state.eraserCursorWorld = null
                                    state.hoveredElementId = WhiteboardGeometry.hitTest(
                                        world,
                                        state.document.elements,
                                        toleranceWorld = 8f / state.document.camera.zoom,
                                    )?.id
                                }
                            } else if (event.type == PointerEventType.Exit) {
                                state.hoveredElementId = null
                                state.eraserCursorWorld = null
                            }
                        }
                    }
                }
                // Unified press / drag / 2-finger touch gesture handler
                .pointerInput(state) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        var down: PointerInputChange? = currentEvent.changes.firstOrNull { it.type.isPen && it.pressed } ?: firstDown
                        // One turn for each pointer that takes the board. More than one only when a
                        // stylus comes down while fingers, or the palm, are still on the screen
                        while (down != null) {
                            val leader: PointerInputChange = down
                            handlePointerDown(
                                down = leader,
                                state = state,
                                timeOrigin = timeOrigin,
                                lastTapTimeMs = lastTapTimeMs,
                                lastTapPos = lastTapPos,
                                onUpdateLastTap = { t, p -> lastTapTimeMs = t; lastTapPos = p },
                                onFocusCanvas = { runCatching { canvasFocusRequester.requestFocus() } },
                                onOpenNoteCard = { uuid -> latestOnOpenNoteCard?.invoke(uuid) },
                                onOpenNoteCardPickerAt = { pos -> latestOnOpenNoteCardPickerAt?.invoke(pos) },
                                onPickImageAt = { pos -> latestOnPickImageAt?.invoke(pos) },
                            )
                            down = awaitPenDownOrAllUp(after = leader.id)
                        }
                    }
                }
        ) {
            drawWhiteboardDocument(
                doc = state.document,
                camera = state.document.camera,
                colors = colors,
                textMeasurer = textMeasurer,
                sansFontFamily = sansFont,
                monoFontFamily = FontFamily.Monospace,
                assets = assets,
                overlay = WhiteboardRenderOverlay(
                    selectedIds = state.selectedIds,
                    hoveredElementId = state.hoveredElementId,
                    editingTextElementId = state.editingTextElementId,
                    activeGuides = state.activeGuides,
                    marqueeWorldRect = state.marqueeWorldRect,
                    previewElement = state.previewElement,
                    snapAnchorPoint = state.snapAnchorPoint,
                    eraserCursorWorld = state.eraserCursorWorld,
                    eraserRadiusWorld = 14f / state.document.camera.zoom,
                    laserTrail = state.laserTrail,
                    laserNowMs = state.laserClockMs,
                    highlightedSearchElementId = state.highlightedSearchElementId,
                    showBackdrop = true,
                    isPdfExport = false,
                ),
                indexCache = elementIndexCache,
            )
        }

        if (isOsFileOver || isExplorerHovering) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.5.dp, colors.accent, RoundedCornerShape(4.dp))
            )
        }

        // Inline floating text editor overlay when double-clicking / creating text
        val editId = state.editingTextElementId
        if (editId != null) {
            val editEl = state.document.elements.firstOrNull { it.id == editId }
            if (editEl != null) {
                InlineElementTextEditor(
                    element = editEl,
                    state = state,
                )
            }
        }

        // Right-click native NoteeMenu
        val menuPos = state.contextMenuScreenPos
        if (menuPos != null) {
            WhiteboardContextMenu(
                state = state,
                at = menuPos,
                onDismiss = { state.contextMenuScreenPos = null },
                onOpenNoteCard = onOpenNoteCard,
            )
        }
    }
}

// One pointer from its press to the end of what it does: the menu, a move of the board, or the tool
private suspend fun AwaitPointerEventScope.handlePointerDown(
    down: PointerInputChange,
    state: WhiteboardEditorState,
    timeOrigin: TimeSource.Monotonic.ValueTimeMark,
    lastTapTimeMs: Long,
    lastTapPos: Offset,
    onUpdateLastTap: (Long, Offset) -> Unit,
    onFocusCanvas: () -> Unit,
    onOpenNoteCard: (String) -> Unit,
    onOpenNoteCardPickerAt: (BoardPoint) -> Unit,
    onPickImageAt: (BoardPoint) -> Unit,
) {
    if (down.type.isPen) state.isStylusSeen = true
    onFocusCanvas()
    state.commitInlineTextEditIfAny()

    val startScreen = down.position
    val initialEvent = currentEvent
    val isEraserEnd = down.type == PointerType.Eraser
    val shiftHeld = initialEvent.keyboardModifiers.isShiftPressed

    // Right-click opens native NoteeMenu. Some pens report their eraser end as a button too
    if (initialEvent.buttons.isSecondaryPressed && !isEraserEnd) {
        down.consume()
        val world = screenToWorld(startScreen, state.document.camera)
        val hit = WhiteboardGeometry.hitTest(world, state.document.elements, 8f / state.document.camera.zoom)
        if (hit != null && hit.id !in state.selectedIds) {
            state.selectedIds = setOf(hit.id)
        }
        state.contextMenuScreenPos = startScreen
        return
    }
    state.contextMenuScreenPos = null

    val act = boardPointerActOf(
        type = down.type,
        tool = state.activeTool,
        isStylusSeen = state.isStylusSeen,
        isReadOnly = state.isReadOnly,
        isPanAsked = state.isSpacePanHeld || (initialEvent.buttons.isTertiaryPressed && !isEraserEnd),
    )
    if (act == BoardPointerAct.PAN) {
        down.consume()
        handlePanAndZoom(down.type, startId = down.id, startPosition = startScreen, state = state)
        return
    }

    val selectionBefore = state.selectedIds
    val startWorld = screenToWorld(startScreen, state.document.camera)
    val isDone = if (act == BoardPointerAct.ERASE) {
        handleEraserGesture(down, startWorld, state)
    } else {
        handleToolGesture(
            down = down,
            startWorld = startWorld,
            shiftHeld = shiftHeld,
            state = state,
            timeOrigin = timeOrigin,
            lastTapTimeMs = lastTapTimeMs,
            lastTapPos = lastTapPos,
            onUpdateLastTap = onUpdateLastTap,
            onOpenNoteCard = onOpenNoteCard,
            onOpenNoteCardPickerAt = onOpenNoteCardPickerAt,
            onPickImageAt = onPickImageAt,
        )
    }
    if (isDone) return

    state.cancelGesture(selectionBefore)
    // The stylus takes over from the finger, or a second finger came and both move the board, or the
    // system cancelled the touch and nothing is down any more
    val stillDown = currentEvent.changes.filter { it.pressed }
    if (stillDown.isNotEmpty() && stillDown.none { it.type.isPen }) {
        currentEvent.changes.forEach { it.consume() }
        handlePanAndZoom(down.type, startId = null, startPosition = startScreen, state = state)
    }
}

// The active tool under one pointer. False when a second finger, the stylus or the system cancelled
// it, before anything was stored
private suspend fun AwaitPointerEventScope.handleToolGesture(
    down: PointerInputChange,
    startWorld: BoardPoint,
    shiftHeld: Boolean,
    state: WhiteboardEditorState,
    timeOrigin: TimeSource.Monotonic.ValueTimeMark,
    lastTapTimeMs: Long,
    lastTapPos: Offset,
    onUpdateLastTap: (Long, Offset) -> Unit,
    onOpenNoteCard: (String) -> Unit,
    onOpenNoteCardPickerAt: (BoardPoint) -> Unit,
    onPickImageAt: (BoardPoint) -> Unit,
): Boolean {
    val tool = state.activeTool
    when (tool) {
        WhiteboardTool.SELECT -> return handleSelectGesture(
            leader = down,
            startWorld = startWorld,
            tolWorld = 10f / state.document.camera.zoom,
            shiftHeld = shiftHeld,
            state = state,
            timeOrigin = timeOrigin,
            lastTapTimeMs = lastTapTimeMs,
            lastTapPos = lastTapPos,
            onUpdateLastTap = onUpdateLastTap,
            onOpenNoteCard = onOpenNoteCard,
        )
        WhiteboardTool.RECT, WhiteboardTool.ROUNDED_RECT, WhiteboardTool.DIAMOND,
        WhiteboardTool.ELLIPSE, WhiteboardTool.PILL, WhiteboardTool.FRAME,
        -> return handleBoxCreationGesture(tool, down, startWorld, state)
        WhiteboardTool.ARROW, WhiteboardTool.LINE ->
            return handleConnectorCreationGesture(isArrow = tool == WhiteboardTool.ARROW, down, startWorld, state)
        WhiteboardTool.PEN, WhiteboardTool.HIGHLIGHTER -> {
            down.consume()
            return handleFreehandGesture(isHighlighter = tool == WhiteboardTool.HIGHLIGHTER, down, startWorld, state)
        }
        WhiteboardTool.ERASER -> return handleEraserGesture(down, startWorld, state)
        WhiteboardTool.LASER -> {
            down.consume()
            return handleLaserGesture(down, startWorld, state, timeOrigin)
        }
        WhiteboardTool.HAND -> return true
        WhiteboardTool.TEXT, WhiteboardTool.STICKY, WhiteboardTool.NOTE_CARD, WhiteboardTool.IMAGE -> Unit
    }

    // The tools that place something where the pointer came down. A finger places it when it lifts, so
    // that the first finger of a pinch places nothing
    down.consume()
    if (down.type == PointerType.Touch) {
        while (true) {
            when (val move = awaitLeader(down)) {
                is LeaderMove.Moved -> move.change.consume()
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
        }
    }
    when (tool) {
        WhiteboardTool.TEXT -> {
            val el = BoardElement.TextBlock(
                id = "el_${randomUUID.take(8)}",
                x = startWorld.x,
                y = startWorld.y - 14f,
                width = 240f,
                height = 44f,
                text = "",
                color = state.defaultStrokeColor,
                textSize = BoardTextSize.L,
                textAlign = BoardTextAlign.START,
                fontStyle = state.defaultFontStyle,
            )
            state.addElementAndSelect(el, switchToSelect = true, editText = true)
            state.pendingTextInitialDraft = ""
        }
        WhiteboardTool.STICKY -> {
            val el = BoardElement.StickyNote(
                id = "el_${randomUUID.take(8)}",
                x = startWorld.x - 105f,
                y = startWorld.y - 95f,
                color = state.defaultStickyColor,
                textSize = state.defaultTextSize,
            )
            state.addElementAndSelect(el, switchToSelect = true, editText = true)
            state.pendingTextInitialDraft = ""
        }
        WhiteboardTool.NOTE_CARD -> onOpenNoteCardPickerAt(startWorld)
        WhiteboardTool.IMAGE -> onPickImageAt(startWorld)
        else -> Unit
    }
    return true
}

private sealed interface LeaderMove {
    class Moved(val change: PointerInputChange) : LeaderMove
    data object Lifted : LeaderMove
    data object Cancelled : LeaderMove
}

// The next event, seen from the pointer that began the gesture
private suspend fun AwaitPointerEventScope.awaitLeader(leader: PointerInputChange): LeaderMove {
    val changes = awaitPointerEvent().changes
    val own = changes.firstOrNull { it.id == leader.id }
    val step = leaderStepOf(
        leaderType = leader.type,
        isLeaderDown = own?.pressed == true,
        isLeaderUpConsumed = own != null && !own.pressed && own.isConsumed,
        othersDown = changes.filter { it.id != leader.id && it.pressed }.map { it.type },
    )
    return when (step) {
        LeaderStep.LIFTED -> LeaderMove.Lifted
        LeaderStep.CANCELLED -> LeaderMove.Cancelled
        LeaderStep.FOLLOW -> if (own != null) LeaderMove.Moved(own) else LeaderMove.Lifted
    }
}

// The stylus coming down while other pointers stay on the screen, or null once all are up
private suspend fun AwaitPointerEventScope.awaitPenDownOrAllUp(after: PointerId): PointerInputChange? {
    currentEvent.changes.firstOrNull { it.id != after && it.pressed && it.type.isPen }?.let { return it }
    while (currentEvent.changes.any { it.pressed }) {
        val changes = awaitPointerEvent().changes
        changes.firstOrNull { it.pressed && !it.previousPressed && it.type.isPen }?.let { return it }
    }
    return null
}

// One pointer moves the board, two fingers move and zoom it, until all are up or the stylus comes
// down. A stylus moves it alone, whatever the palm does
private suspend fun AwaitPointerEventScope.handlePanAndZoom(
    leaderType: PointerType,
    startId: PointerId?,
    startPosition: Offset,
    state: WhiteboardEditorState,
) {
    // Once a stylus was seen, this touch may be the palm landing just before it: the board goes back
    // to where it was if the stylus then comes down
    val cameraBeforePalm = state.document.camera.takeIf { leaderType == PointerType.Touch && state.isStylusSeen }
    state.isActivelyInteracting = true
    var activePointerId = startId
    var prevPos = startPosition
    try {
        while (true) {
            val down = awaitPointerEvent().changes.filter { it.pressed }
            if (!leaderType.isPen && down.any { it.type.isPen }) {
                cameraBeforePalm?.let { state.updateCamera(it) }
                break
            }
            val pressed = if (leaderType.isPen) down.filter { it.id == startId } else down
            if (pressed.isEmpty()) break
            if (pressed.size >= 2) {
                activePointerId = null
                handlePinchZoomPan(pressed, state)
            } else {
                val c = pressed.first()
                if (c.id == activePointerId) {
                    state.panBy(c.position - prevPos)
                }
                activePointerId = c.id
                prevPos = c.position
                c.consume()
            }
        }
    } finally {
        state.isActivelyInteracting = false
    }
}

private suspend fun AwaitPointerEventScope.handleLaserGesture(
    leader: PointerInputChange,
    startWorld: BoardPoint,
    state: WhiteboardEditorState,
    timeOrigin: TimeSource.Monotonic.ValueTimeMark,
): Boolean {
    state.isActivelyInteracting = true
    try {
        state.laserTrail = state.laserTrail + LaserSample(startWorld, timeOrigin.elapsedNow().inWholeMilliseconds)
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> {
                    state.laserTrail = emptyList()
                    return false
                }
            }
            c.consume()
            val w = screenToWorld(c.position, state.document.camera)
            val nowMs = timeOrigin.elapsedNow().inWholeMilliseconds
            state.laserClockMs = nowMs
            state.laserTrail = (state.laserTrail + LaserSample(w, nowMs)).takeLast(120)
        }
    } finally {
        state.isActivelyInteracting = false
    }
    return true
}

private fun handlePinchZoomPan(
    pressed: List<PointerInputChange>,
    state: WhiteboardEditorState,
) {
    val c0 = pressed[0]
    val c1 = pressed[1]
    c0.consume()
    c1.consume()
    if (!c0.previousPressed || !c1.previousPressed) return
    val prevCentroid = (c0.previousPosition + c1.previousPosition) * 0.5f
    val currCentroid = (c0.position + c1.position) * 0.5f
    val prevDist = (c0.previousPosition - c1.previousPosition).getDistance()
    val currDist = (c0.position - c1.position).getDistance()
    state.panBy(currCentroid - prevCentroid)
    if (prevDist > 4f && currDist > 4f) {
        state.zoomAround(currCentroid, currDist / prevDist, commit = false)
    }
}

private suspend fun AwaitPointerEventScope.handleSelectGesture(
    leader: PointerInputChange,
    startWorld: BoardPoint,
    tolWorld: Float,
    shiftHeld: Boolean,
    state: WhiteboardEditorState,
    timeOrigin: TimeSource.Monotonic.ValueTimeMark,
    lastTapTimeMs: Long,
    lastTapPos: Offset,
    onUpdateLastTap: (Long, Offset) -> Unit,
    onOpenNoteCard: (String) -> Unit,
): Boolean {
    val doc = state.document
    val byId = doc.elements.associateBy { it.id }

    // 1. Check handles of single selected unlocked element
    if (!state.isReadOnly && state.selectedIds.size == 1) {
        val sel = byId[state.selectedIds.first()]
        if (sel != null && !sel.locked) {
            val rawBox = WhiteboardGeometry.rawBoxOf(sel)
            val rot = WhiteboardGeometry.rotationOf(sel)
            if (rawBox != null) {
                if (sel !is BoardElement.Frame && sel !is BoardElement.NoteCard) {
                    val rotHandle = WhiteboardGeometry.rotationHandlePosition(rawBox, rot, 24f / doc.camera.zoom)
                    if (hypot(startWorld.x - rotHandle.x, startWorld.y - rotHandle.y) <= tolWorld * 1.2f) {
                        return handleRotateElement(leader, sel, rawBox, state)
                    }
                }
                val handle = WhiteboardGeometry.hitTestHandle(startWorld, rawBox, rot, tolWorld * 1.15f)
                if (handle != null) {
                    return handleResizeElement(sel, rawBox, handle, leader, state)
                }
            } else if (sel is BoardElement.Connector) {
                val resolved = WhiteboardGeometry.resolveConnectorPath(sel, byId)
                val sPt = resolved.points.first()
                val ePt = resolved.points.last()
                val hitStart = hypot(startWorld.x - sPt.x, startWorld.y - sPt.y) <= tolWorld * 1.3f
                val hitEnd = hypot(startWorld.x - ePt.x, startWorld.y - ePt.y) <= tolWorld * 1.3f
                if (hitStart || hitEnd) {
                    return handleDragConnectorEndpoint(leader, sel, draggingStart = hitStart, state = state)
                }
            }
        }
    }

    val hit = WhiteboardGeometry.hitTest(startWorld, doc.elements, tolWorld)
    if (hit == null) {
        if (!shiftHeld) state.selectedIds = emptySet()
        // Marquee selection
        state.isActivelyInteracting = true
        try {
            var moved = false
            while (true) {
                val c = when (val move = awaitLeader(leader)) {
                    is LeaderMove.Moved -> move.change
                    LeaderMove.Lifted -> break
                    LeaderMove.Cancelled -> return false
                }
                c.consume()
                if ((c.position - leader.position).getDistance() > 4f) moved = true
                if (moved) {
                    val curW = screenToWorld(c.position, state.document.camera)
                    val rect = BoardBounds(
                        min(startWorld.x, curW.x),
                        min(startWorld.y, curW.y),
                        max(startWorld.x, curW.x),
                        max(startWorld.y, curW.y),
                    )
                    state.marqueeWorldRect = rect
                    val hitIds = state.document.elements
                        .filter { it !is BoardElement.Frame && WhiteboardGeometry.boundsOf(it, byId).intersects(rect) }
                        .mapTo(HashSet()) { it.id }
                    state.selectedIds = if (shiftHeld) state.selectedIds + hitIds else hitIds
                }
            }
        } finally {
            state.marqueeWorldRect = null
            state.isActivelyInteracting = false
        }
        return true
    }

    // Selection update
    val groupTargets = WhiteboardOperations.expandSelectionWithGroupsAndFrames(doc, setOf(hit.id), includeFrameChildren = false)
    if (shiftHeld) {
        state.selectedIds = if (hit.id in state.selectedIds) state.selectedIds - groupTargets else state.selectedIds + groupTargets
    } else if (hit.id !in state.selectedIds) {
        state.selectedIds = groupTargets
    }

    if (state.isReadOnly) {
        if (hit is BoardElement.NoteCard) onOpenNoteCard(hit.noteUuid)
        return true
    }

    // Drag to move selected elements
    val baselineDoc = state.document
    val moveTargets = WhiteboardOperations.expandSelectionWithGroupsAndFrames(baselineDoc, state.selectedIds, includeFrameChildren = true)
    val movingElements = baselineDoc.elements.filter { it.id in moveTargets && !it.locked }
    val staticElements = baselineDoc.elements.filter { it.id !in moveTargets && it !is BoardElement.Frame }
    val baselineById = baselineDoc.elements.associateBy { it.id }
    val movingBounds = WhiteboardGeometry.contentBoundsOf(movingElements)

    var didDrag = false
    state.isActivelyInteracting = true
    try {
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            val dist = (c.position - leader.position).getDistance()
            if (!didDrag && dist < 4f) continue
            didDrag = true
            if (movingElements.isEmpty()) continue

            val curW = screenToWorld(c.position, baselineDoc.camera)
            var dx = curW.x - startWorld.x
            var dy = curW.y - startWorld.y

            if (baselineDoc.snapToGrid) {
                val baseLeft = movingBounds?.left ?: 0f
                val baseTop = movingBounds?.top ?: 0f
                dx = WhiteboardGeometry.snapValue(baseLeft + dx, baselineDoc.gridSize) - baseLeft
                dy = WhiteboardGeometry.snapValue(baseTop + dy, baselineDoc.gridSize) - baseTop
                state.activeGuides = emptyList()
            } else if (movingBounds != null) {
                val shifted = BoardBounds(
                    movingBounds.left + dx,
                    movingBounds.top + dy,
                    movingBounds.right + dx,
                    movingBounds.bottom + dy,
                )
                val (snapDx, snapDy, guides) = WhiteboardGeometry.computeSmartGuides(
                    shifted,
                    staticElements,
                    baselineById,
                    threshold = 6f / baselineDoc.camera.zoom,
                )
                dx += snapDx
                dy += snapDy
                state.activeGuides = guides
            }

            state.previewLiveTransform(
                WhiteboardOperations.moveElements(baselineDoc, state.selectedIds, dx, dy, includeFrameChildren = true)
            )
        }
    } finally {
        state.activeGuides = emptyList()
        state.isActivelyInteracting = false
    }

    if (didDrag) {
        state.commitLiveTransform(baselineDoc)
        return true
    }

    // Tap without drag
    val nowMs = timeOrigin.elapsedNow().inWholeMilliseconds
    val isDoubleTap = (nowMs - lastTapTimeMs) <= 340L && (leader.position - lastTapPos).getDistance() <= 14f
    onUpdateLastTap(nowMs, leader.position)

    if (hit is BoardElement.NoteCard) {
        onOpenNoteCard(hit.noteUuid)
    } else if (isDoubleTap) {
        state.startEditingText(hit.id)
    }
    return true
}

private suspend fun AwaitPointerEventScope.handleResizeElement(
    element: BoardElement,
    rawBox: BoardBounds,
    handle: ResizeHandle,
    leader: PointerInputChange,
    state: WhiteboardEditorState,
): Boolean {
    val baselineDoc = state.document
    val startWorld = screenToWorld(leader.position, baselineDoc.camera)
    val rot = WhiteboardGeometry.rotationOf(element)
    val preserveAspect = element is BoardElement.ImageElement
    state.isActivelyInteracting = true
    try {
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            val curW = screenToWorld(c.position, baselineDoc.camera)
            val deltaLocal = if (abs(rot) > 0.01f) {
                val unrotStart = WhiteboardGeometry.unrotatePoint(startWorld, 0f, 0f, rot)
                val unrotCur = WhiteboardGeometry.unrotatePoint(curW, 0f, 0f, rot)
                BoardPoint(unrotCur.x - unrotStart.x, unrotCur.y - unrotStart.y)
            } else {
                BoardPoint(curW.x - startWorld.x, curW.y - startWorld.y)
            }
            val resized = WhiteboardGeometry.resizeBox(
                rawBox,
                handle,
                deltaLocal.x,
                deltaLocal.y,
                minSize = 28f,
                preserveAspectRatio = preserveAspect,
            )
            val updated = when (element) {
                is BoardElement.Shape -> element.copy(x = resized.left, y = resized.top, width = resized.width, height = resized.height)
                is BoardElement.TextBlock -> element.copy(x = resized.left, y = resized.top, width = resized.width, height = resized.height)
                is BoardElement.StickyNote -> element.copy(x = resized.left, y = resized.top, width = resized.width, height = resized.height)
                is BoardElement.Frame -> element.copy(x = resized.left, y = resized.top, width = resized.width, height = resized.height)
                is BoardElement.ImageElement -> element.copy(x = resized.left, y = resized.top, width = resized.width, height = resized.height)
                is BoardElement.NoteCard -> element.copy(x = resized.left, y = resized.top, width = resized.width, height = resized.height)
                else -> element
            }
            state.previewLiveTransform(WhiteboardOperations.updateElement(baselineDoc, updated))
        }
    } finally {
        state.isActivelyInteracting = false
    }
    state.commitLiveTransform(baselineDoc)
    return true
}

private suspend fun AwaitPointerEventScope.handleRotateElement(
    leader: PointerInputChange,
    element: BoardElement,
    rawBox: BoardBounds,
    state: WhiteboardEditorState,
): Boolean {
    val baselineDoc = state.document
    val cx = rawBox.centerX
    val cy = rawBox.centerY
    state.isActivelyInteracting = true
    try {
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            val curW = screenToWorld(c.position, baselineDoc.camera)
            val rawAngle = (atan2(curW.y - cy, curW.x - cx) * (180.0 / PI)).toFloat() + 90f
            val angle = if (currentEvent.keyboardModifiers.isShiftPressed) {
                (rawAngle / 15f).roundToInt() * 15f
            } else rawAngle
            val norm = WhiteboardGeometry.normalizeAngleDeg(angle)
            val updated = when (element) {
                is BoardElement.Shape -> element.copy(rotationDeg = norm)
                is BoardElement.TextBlock -> element.copy(rotationDeg = norm)
                is BoardElement.StickyNote -> element.copy(rotationDeg = norm)
                is BoardElement.ImageElement -> element.copy(rotationDeg = norm)
                else -> element
            }
            state.previewLiveTransform(WhiteboardOperations.updateElement(baselineDoc, updated))
        }
    } finally {
        state.isActivelyInteracting = false
    }
    state.commitLiveTransform(baselineDoc)
    return true
}

private suspend fun AwaitPointerEventScope.handleDragConnectorEndpoint(
    leader: PointerInputChange,
    connector: BoardElement.Connector,
    draggingStart: Boolean,
    state: WhiteboardEditorState,
): Boolean {
    val baselineDoc = state.document
    val snapRadius = 22f / baselineDoc.camera.zoom
    state.isActivelyInteracting = true
    try {
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            val w = screenToWorld(c.position, baselineDoc.camera)
            val anchor = WhiteboardGeometry.findNearestAnchor(w, baselineDoc.elements, setOf(connector.id), snapRadius)
            state.snapAnchorPoint = anchor?.point
            val pt = anchor?.point ?: w
            val binding: BoardConnectorBinding? = anchor?.binding
            val updated = if (draggingStart) {
                connector.copy(start = pt, startBinding = binding)
            } else {
                connector.copy(end = pt, endBinding = binding)
            }
            state.previewLiveTransform(WhiteboardOperations.updateElement(baselineDoc, updated))
        }
    } finally {
        state.snapAnchorPoint = null
        state.isActivelyInteracting = false
    }
    state.commitLiveTransform(baselineDoc)
    return true
}

private suspend fun AwaitPointerEventScope.handleBoxCreationGesture(
    tool: WhiteboardTool,
    leader: PointerInputChange,
    startWorld: BoardPoint,
    state: WhiteboardEditorState,
): Boolean {
    val cam = state.document.camera
    val sx = if (state.document.snapToGrid) WhiteboardGeometry.snapValue(startWorld.x, state.document.gridSize) else startWorld.x
    val sy = if (state.document.snapToGrid) WhiteboardGeometry.snapValue(startWorld.y, state.document.gridSize) else startWorld.y

    fun buildBox(left: Float, top: Float, w: Float, h: Float): BoardElement = when (tool) {
        WhiteboardTool.FRAME -> BoardElement.Frame(
            id = "el_${randomUUID.take(8)}",
            x = left,
            y = top,
            width = max(120f, w),
            height = max(80f, h),
            tintColor = state.defaultStrokeColor,
        )
        else -> {
            val kind = when (tool) {
                WhiteboardTool.RECT -> BoardShapeKind.RECTANGLE
                WhiteboardTool.DIAMOND -> BoardShapeKind.DIAMOND
                WhiteboardTool.ELLIPSE -> BoardShapeKind.ELLIPSE
                WhiteboardTool.PILL -> BoardShapeKind.PILL
                else -> BoardShapeKind.ROUNDED_RECT
            }
            state.createNewShape(kind, left, top, w, h)
        }
    }

    var dragged = false
    var lastWorld = startWorld
    state.isActivelyInteracting = true
    try {
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            if ((c.position - leader.position).getDistance() > 5f) dragged = true
            val curW = screenToWorld(c.position, cam)
            val ex = if (state.document.snapToGrid) WhiteboardGeometry.snapValue(curW.x, state.document.gridSize) else curW.x
            val ey = if (state.document.snapToGrid) WhiteboardGeometry.snapValue(curW.y, state.document.gridSize) else curW.y
            lastWorld = BoardPoint(ex, ey)
            if (dragged) {
                var left = min(sx, ex)
                var top = min(sy, ey)
                var w = abs(ex - sx)
                var h = abs(ey - sy)
                if (currentEvent.keyboardModifiers.isShiftPressed) {
                    val side = max(w, h)
                    w = side; h = side
                    if (ex < sx) left = sx - side
                    if (ey < sy) top = sy - side
                }
                state.previewElement = buildBox(left, top, max(24f, w), max(24f, h))
            }
        }
    } finally {
        state.isActivelyInteracting = false
    }

    val finalEl = state.previewElement ?: run {
        if (tool == WhiteboardTool.FRAME) {
            buildBox(sx - 220f, sy - 140f, 440f, 280f)
        } else {
            buildBox(sx - 80f, sy - 46f, 160f, 92f)
        }
    }
    state.previewElement = null
    state.addElementAndSelect(finalEl, switchToSelect = true)
    if (!dragged && tool == WhiteboardTool.FRAME) {
        state.startEditingText(finalEl.id)
    }
    return true
}

private suspend fun AwaitPointerEventScope.handleConnectorCreationGesture(
    isArrow: Boolean,
    leader: PointerInputChange,
    startWorld: BoardPoint,
    state: WhiteboardEditorState,
): Boolean {
    val cam = state.document.camera
    val snapRadius = 22f / cam.zoom
    val startAnchor = WhiteboardGeometry.findNearestAnchor(startWorld, state.document.elements, emptySet(), snapRadius)
    val sPt = startAnchor?.point ?: startWorld
    var dragged = false
    state.isActivelyInteracting = true
    try {
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            if ((c.position - leader.position).getDistance() > 5f) dragged = true
            val w = screenToWorld(c.position, cam)
            val endAnchor = WhiteboardGeometry.findNearestAnchor(w, state.document.elements, emptySet(), snapRadius)
            state.snapAnchorPoint = endAnchor?.point
            val ePt = endAnchor?.point ?: w
            state.previewElement = state.createNewConnector(
                isArrow = isArrow,
                start = sPt,
                end = ePt,
                startBinding = startAnchor?.binding,
                endBinding = endAnchor?.binding,
            )
        }
    } finally {
        state.snapAnchorPoint = null
        state.isActivelyInteracting = false
    }

    val created = if (dragged) {
        state.previewElement as? BoardElement.Connector
    } else {
        state.createNewConnector(
            isArrow = isArrow,
            start = sPt,
            end = BoardPoint(sPt.x + 140f, sPt.y),
            startBinding = startAnchor?.binding,
            endBinding = null,
        )
    }
    state.previewElement = null
    if (created != null) {
        state.addElementAndSelect(created, switchToSelect = true)
    }
    return true
}

private suspend fun AwaitPointerEventScope.handleFreehandGesture(
    isHighlighter: Boolean,
    leader: PointerInputChange,
    startWorld: BoardPoint,
    state: WhiteboardEditorState,
): Boolean {
    val cam = state.document.camera
    val points = mutableListOf(startWorld)
    val strokeColor = if (isHighlighter && state.defaultStrokeColor == BoardColor.DEFAULT) BoardColor.GOLD else state.defaultStrokeColor
    val tempId = "el_${randomUUID.take(8)}"
    state.selectedIds = emptySet()
    state.isActivelyInteracting = true
    try {
        state.previewElement = BoardElement.Freehand(
            id = tempId,
            isHighlighter = isHighlighter,
            points = points.toList(),
            strokeColor = strokeColor,
            strokeWidth = state.defaultStrokeWidth,
            opacity = state.defaultOpacity,
        )
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            val w = screenToWorld(c.position, cam)
            val last = points.last()
            if (hypot(w.x - last.x, w.y - last.y) >= 2.2f / cam.zoom) {
                points += w
                state.previewElement = BoardElement.Freehand(
                    id = tempId,
                    isHighlighter = isHighlighter,
                    points = points.toList(),
                    strokeColor = strokeColor,
                    strokeWidth = state.defaultStrokeWidth,
                    opacity = state.defaultOpacity,
                )
            }
        }
    } finally {
        state.isActivelyInteracting = false
    }

    state.previewElement = null
    val simplified = WhiteboardGeometry.simplifyStroke(points, epsilon = 1.6f / cam.zoom)
    val finalized = BoardElement.Freehand(
        id = tempId,
        isHighlighter = isHighlighter,
        points = simplified,
        strokeColor = strokeColor,
        strokeWidth = state.defaultStrokeWidth,
        opacity = state.defaultOpacity,
    )
    state.addElement(finalized)
    return true
}

private suspend fun AwaitPointerEventScope.handleEraserGesture(
    leader: PointerInputChange,
    startWorld: BoardPoint,
    state: WhiteboardEditorState,
): Boolean {
    val cam = state.document.camera
    val radius = 14f / cam.zoom
    val toErase = LinkedHashSet<String>()
    val baseline = state.document

    fun markHitsAt(p: BoardPoint) {
        val byId = state.document.elements.associateBy { it.id }
        for (el in state.document.elements) {
            if (el.locked || el.id in toErase) continue
            if (WhiteboardGeometry.hitTestElement(p, el, byId, radius)) {
                toErase += el.id
            }
        }
        if (toErase.isNotEmpty()) {
            state.previewLiveTransform(WhiteboardOperations.deleteElements(baseline, toErase))
        }
    }

    state.isActivelyInteracting = true
    state.eraserCursorWorld = startWorld
    try {
        markHitsAt(startWorld)
        while (true) {
            val c = when (val move = awaitLeader(leader)) {
                is LeaderMove.Moved -> move.change
                LeaderMove.Lifted -> break
                LeaderMove.Cancelled -> return false
            }
            c.consume()
            val w = screenToWorld(c.position, cam)
            state.eraserCursorWorld = w
            markHitsAt(w)
        }
    } finally {
        state.eraserCursorWorld = null
        state.isActivelyInteracting = false
    }
    if (toErase.isNotEmpty()) {
        state.commitLiveTransform(baseline)
    }
    return true
}

@Composable
private fun InlineElementTextEditor(
    element: BoardElement,
    state: WhiteboardEditorState,
) {
    val colors = Notee.colors
    val cam = state.document.camera
    val byId = remember(state.document.elements) { state.document.elements.associateBy { it.id } }
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }

    var draft by remember(element.id) {
        mutableStateOf(
            state.pendingTextInitialDraft ?: when (element) {
                is BoardElement.Shape -> element.text
                is BoardElement.TextBlock -> element.text
                is BoardElement.StickyNote -> element.text
                is BoardElement.Frame -> element.title
                is BoardElement.Connector -> element.label
                else -> ""
            }
        )
    }

    LaunchedEffect(element.id) {
        runCatching { focusRequester.requestFocus() }
    }

    val (worldRect, isSingleLine, fontSizeSp, fontStyle, textAlign, textColor, boxBg) = when (element) {
        is BoardElement.Shape -> {
            val bg = WhiteboardPalette.fillColor(element.fillColor, element.fillStyle, colors)
                .let { if (it == Color.Transparent) WhiteboardPalette.canvasBackground(colors) else it }
            Tuple7(
                BoardBounds(element.x + 8f, element.y + 8f, element.x + element.width - 8f, element.y + element.height - 8f),
                false,
                element.textSize.sp,
                element.fontStyle,
                element.textAlign,
                WhiteboardPalette.shapeTextColor(element.textColor, element.fillColor, element.fillStyle, colors),
                bg,
            )
        }
        is BoardElement.StickyNote -> Tuple7(
            BoardBounds(element.x + 12f, element.y + 12f, element.x + element.width - 12f, element.y + element.height - 12f),
            false,
            element.textSize.sp,
            BoardFontStyle.SANS,
            BoardTextAlign.START,
            WhiteboardPalette.stickyTextColor(colors),
            WhiteboardPalette.stickyBackground(element.color, colors),
        )
        is BoardElement.TextBlock -> Tuple7(
            BoardBounds(element.x, element.y, element.x + max(180f, element.width), element.y + max(36f, element.height)),
            false,
            element.textSize.sp,
            element.fontStyle,
            element.textAlign,
            WhiteboardPalette.strokeColor(if (element.color == BoardColor.NONE) BoardColor.DEFAULT else element.color, colors),
            WhiteboardPalette.canvasBackground(colors).copy(alpha = 0.92f),
        )
        is BoardElement.Frame -> Tuple7(
            BoardBounds(element.x, element.y - 30f, element.x + max(160f, min(element.width, 260f)), element.y - 4f),
            true,
            12f,
            BoardFontStyle.SANS,
            BoardTextAlign.START,
            colors.text,
            WhiteboardPalette.frameTitleBg(element.tintColor, colors),
        )
        is BoardElement.Connector -> {
            val resolved = WhiteboardGeometry.resolveConnectorPath(element, byId)
            val lp = resolved.labelPoint
            Tuple7(
                BoardBounds(lp.x - 90f, lp.y - 18f, lp.x + 90f, lp.y + 18f),
                true,
                element.textSize.sp,
                BoardFontStyle.SANS,
                BoardTextAlign.CENTER,
                colors.text,
                WhiteboardPalette.canvasBackground(colors),
            )
        }
        else -> return
    }

    val tl = worldToScreen(BoardPoint(worldRect.left, worldRect.top), cam)
    val br = worldToScreen(BoardPoint(worldRect.right, worldRect.bottom), cam)
    val widthDp = with(density) { (br.x - tl.x).coerceAtLeast(80f).toDp() }
    val heightDp = with(density) { (br.y - tl.y).coerceAtLeast(32f).toDp() }
    val fontFamily = if (fontStyle == BoardFontStyle.MONO) FontFamily.Monospace else NoteeFontFamily()

    Box(
        modifier = Modifier
            .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
            .size(width = widthDp, height = heightDp)
            .clip(RoundedCornerShape(8.dp))
            .background(boxBg)
            .border(1.5.dp, colors.accent, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = if (textAlign == BoardTextAlign.CENTER) Alignment.Center else Alignment.TopStart,
    ) {
        BasicTextField(
            value = draft,
            onValueChange = {
                draft = it
                state.pendingTextInitialDraft = it
            },
            singleLine = isSingleLine,
            textStyle = TextStyle(
                fontFamily = fontFamily,
                fontSize = (fontSizeSp * cam.zoom.coerceIn(0.6f, 1.5f)).sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
                textAlign = when (textAlign) {
                    BoardTextAlign.START -> TextAlign.Start
                    BoardTextAlign.CENTER -> TextAlign.Center
                    BoardTextAlign.END -> TextAlign.End
                },
            ),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when {
                        ev.key == Key.Escape -> {
                            state.commitTextEdit(element.id, draft)
                            true
                        }
                        isSingleLine && ev.key == Key.Enter -> {
                            state.commitTextEdit(element.id, draft)
                            true
                        }
                        !isSingleLine && ev.key == Key.Enter && ev.isShiftPressed -> false
                        else -> false
                    }
                },
        )
    }
}

private data class Tuple7<A, B, C, D, E, F, G>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
    val f: F,
    val g: G,
)

@Composable
private fun WhiteboardContextMenu(
    state: WhiteboardEditorState,
    at: Offset,
    onDismiss: () -> Unit,
    onOpenNoteCard: ((String) -> Unit)?,
) {
    val selected = state.document.elements.filter { it.id in state.selectedIds }
    val single = selected.singleOrNull()
    val entries = buildList {
        if (single is BoardElement.NoteCard && onOpenNoteCard != null) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.whiteboard_action_open_note),
                    icon = ActionbarIconPack.FileSymlink,
                    onClick = { onOpenNoteCard(single.noteUuid) },
                )
            )
            add(NoteeMenuEntry.Divider)
        }
        if (selected.isNotEmpty() && !state.isReadOnly) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.whiteboard_action_duplicate),
                    icon = WhiteboardIcons.Duplicate,
                    shortcut = commandKeysName('D'),
                    onClick = { state.duplicateSelection() },
                )
            )
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.whiteboard_action_copy),
                    icon = WhiteboardIcons.Duplicate,
                    shortcut = commandKeysName('C'),
                    onClick = { state.copySelection() },
                )
            )
        }
        if (!state.isReadOnly) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.whiteboard_action_paste),
                    icon = ActionbarIconPack.ClipboardPaste,
                    shortcut = commandKeysName('V'),
                    onClick = { state.pasteInternal(screenToWorld(at, state.document.camera)) },
                )
            )
        }
        if (selected.isNotEmpty() && !state.isReadOnly) {
            add(NoteeMenuEntry.Divider)
            if (selected.size >= 2) {
                val hasGroup = selected.any { it.groupId != null }
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(if (hasGroup) Res.string.whiteboard_action_ungroup else Res.string.whiteboard_action_group),
                        icon = if (hasGroup) WhiteboardIcons.Ungroup else WhiteboardIcons.Group,
                        onClick = { if (hasGroup) state.ungroupSelection() else state.groupSelection() },
                    )
                )
            }
            val anyLocked = selected.any { it.locked }
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(if (anyLocked) Res.string.whiteboard_action_unlock else Res.string.whiteboard_action_lock),
                    icon = if (anyLocked) WhiteboardIcons.UnlockElement else WhiteboardIcons.LockElement,
                    onClick = { state.toggleLockSelection() },
                )
            )
            add(
                NoteeMenuEntry.SubMenu(
                    label = stringResource(Res.string.whiteboard_action_order),
                    icon = WhiteboardIcons.BringFront,
                    entries = listOf(
                        NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_bring_front), WhiteboardIcons.BringFront) {
                            state.reorderSelection(BoardZOrderOp.BRING_TO_FRONT)
                        },
                        NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_bring_forward), WhiteboardIcons.BringFront) {
                            state.reorderSelection(BoardZOrderOp.BRING_FORWARD)
                        },
                        NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_send_backward), WhiteboardIcons.SendBack) {
                            state.reorderSelection(BoardZOrderOp.SEND_BACKWARD)
                        },
                        NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_send_back), WhiteboardIcons.SendBack) {
                            state.reorderSelection(BoardZOrderOp.SEND_TO_BACK)
                        },
                    ),
                )
            )
            if (selected.size >= 2) {
                add(
                    NoteeMenuEntry.SubMenu(
                        label = stringResource(Res.string.whiteboard_action_align_sub),
                        icon = WhiteboardIcons.AlignElementsCenterH,
                        entries = buildList {
                            add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_align_left), WhiteboardIcons.AlignElementsLeft) {
                                state.alignSelection(BoardAlignOp.LEFT)
                            })
                            add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_align_center_h), WhiteboardIcons.AlignElementsCenterH) {
                                state.alignSelection(BoardAlignOp.CENTER_H)
                            })
                            add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_align_right), WhiteboardIcons.AlignElementsRight) {
                                state.alignSelection(BoardAlignOp.RIGHT)
                            })
                            add(NoteeMenuEntry.Divider)
                            add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_align_top), WhiteboardIcons.AlignElementsTop) {
                                state.alignSelection(BoardAlignOp.TOP)
                            })
                            add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_align_center_v), WhiteboardIcons.AlignElementsCenterV) {
                                state.alignSelection(BoardAlignOp.CENTER_V)
                            })
                            add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_align_bottom), WhiteboardIcons.AlignElementsBottom) {
                                state.alignSelection(BoardAlignOp.BOTTOM)
                            })
                            if (selected.size >= 3) {
                                add(NoteeMenuEntry.Divider)
                                add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_distribute_h), WhiteboardIcons.DistributeH) {
                                    state.distributeSelection(BoardDistributeOp.HORIZONTAL)
                                })
                                add(NoteeMenuEntry.Action(stringResource(Res.string.whiteboard_action_distribute_v), WhiteboardIcons.DistributeV) {
                                    state.distributeSelection(BoardDistributeOp.VERTICAL)
                                })
                            }
                        },
                    )
                )
            }
            add(NoteeMenuEntry.Divider)
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.whiteboard_action_delete),
                    icon = ActionbarIconPack.Trash,
                    isDestructive = true,
                    onClick = { state.deleteSelection() },
                )
            )
        }
    }
    if (entries.isNotEmpty()) {
        NoteeMenu(
            expanded = true,
            onDismissRequest = onDismiss,
            entries = entries,
            at = at,
        )
    }
}
