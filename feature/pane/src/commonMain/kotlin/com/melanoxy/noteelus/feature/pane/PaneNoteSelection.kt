package com.melanoxy.noteelus.feature.pane

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeClipboardMemory
import com.melanoxy.noteelus.core.notee.NoteeClipboardPayload
import com.melanoxy.noteelus.core.notee.NoteeRawSlices
import com.melanoxy.noteelus.core.notee.ensureNoteeHtmlForClipboard
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.resolvePastePayload
import com.melanoxy.noteelus.core.common.mapOffsetAcrossDiff
import com.melanoxy.noteelus.core.common.mapSelectionRangeAcrossDiff
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.isPaneSelectionKey
import com.melanoxy.noteelus.core.database.model.isSelectAllShortcut
import com.melanoxy.noteelus.core.database.model.toShortcut
import com.melanoxy.noteelus.feature.pane.items.noteeTable.MODIFIER_KEYS
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.menu.commandKeysName
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_delete
import com.melanoxy.noteelus.core.resources.menu_text_copy
import com.melanoxy.noteelus.core.resources.menu_text_cut
import com.melanoxy.noteelus.core.resources.menu_text_paste
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

// Thin facade over NoteeClipboardMemory preserving existing callers and vault-lock clearing.
object NoteeCopiedPaneSelection {
    val shownText: String? get() = NoteeClipboardMemory.latest()?.plain
    val rawSource: String? get() = NoteeClipboardMemory.latest()?.rawForBlock

    fun record(shown: String, raw: String) {
        NoteeClipboardMemory.record(NoteeClipboardPayload(plain = shown, inlineRaw = null, blockRaw = raw))
    }

    fun clear() {
        NoteeClipboardMemory.clear()
    }
}

// One endpoint (anchor or arrival) of a selection in the rendered pane.
internal data class PaneSelectionPoint(
    val sourceOffset: Int,
    val textKey: String? = null,
    val shownOffset: Int = 0,
)

// A multi-block or whole-note selection active in the rendered pane, or a single clicked widget.
internal data class PaneActiveSelection(
    val bufferId: Long,
    val noteText: String,
    val anchor: PaneSelectionPoint,
    val end: PaneSelectionPoint,
    val singleBlockKey: String? = null,
    val remoteRevision: Long = 0L,
) {
    val isForward: Boolean
        get() = anchor.sourceOffset < end.sourceOffset ||
            (anchor.sourceOffset == end.sourceOffset && anchor.shownOffset <= end.shownOffset)

    val firstPoint: PaneSelectionPoint get() = if (isForward) anchor else end
    val secondPoint: PaneSelectionPoint get() = if (isForward) end else anchor
    val minSource: Int get() = minOf(anchor.sourceOffset, end.sourceOffset)
    val maxSource: Int get() = maxOf(anchor.sourceOffset, end.sourceOffset)

    val hasSpan: Boolean
        get() = minSource < maxSource ||
            (anchor.textKey != null && anchor.textKey == end.textKey && anchor.shownOffset != end.shownOffset)
}

internal data class PaneHandleGeometry(
    val x: Float,
    val topY: Float,
    val bottomY: Float,
)

internal data class PaneHandleLayout(
    val startGeom: PaneHandleGeometry?,
    val endGeom: PaneHandleGeometry?,
    val startRect: androidx.compose.ui.geometry.Rect?,
    val endRect: androidx.compose.ui.geometry.Rect?,
    val startKnob: Offset?,
    val endKnob: Offset?,
)

// Finds a non-empty word/token range around offset in text for touch long-press selection.
internal fun wordRangeAt(text: CharSequence, offset: Int): TextRange {
    if (text.isEmpty()) return TextRange(0, 0)
    var idx = offset.coerceIn(0, text.lastIndex)
    if (offset >= text.length || (text[idx].isWhitespace() && idx > 0 && !text[idx - 1].isWhitespace())) {
        idx = (idx - 1).coerceAtLeast(0)
    }
    fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'
    val ch = text[idx]
    return when {
        isWordChar(ch) -> {
            var start = idx
            var end = idx + 1
            while (start > 0 && isWordChar(text[start - 1])) start--
            while (end < text.length && isWordChar(text[end])) end++
            TextRange(start, end)
        }
        !ch.isWhitespace() -> {
            var start = idx
            var end = idx + 1
            while (start > 0 && !text[start - 1].isWhitespace() && !isWordChar(text[start - 1])) start--
            while (end < text.length && !text[end].isWhitespace() && !isWordChar(text[end])) end++
            TextRange(start, end)
        }
        else -> TextRange(idx, idx + 1)
    }
}

internal class PaneTextTarget(
    val textKey: String,
    val coordinates: () -> LayoutCoordinates?,
    val layout: () -> TextLayoutResult?,
    val shownLength: () -> Int,
    val sourceOffsetOf: (shownOffset: Int) -> Int?,
    val selectSingle: (startShown: Int, endShown: Int) -> Unit,
    val menuKey: () -> String? = { null },
    val blockKey: () -> String? = { null },
    val shownOffsetOf: (sourceOffset: Int) -> Int? = { null },
)

// Coordinates whole-note and cross-block selection (Cmd/Ctrl+A, Shift+click, mouse drag across blocks)
// in CompositionScreen without adding recompositions during normal typing or scrolling.
internal class PaneNoteSelection {

    var active by mutableStateOf<PaneActiveSelection?>(null)
        private set

    val hasAnySelection: Boolean
        get() = active != null

    val hasMultiSelection: Boolean
        get() = active != null && active?.singleBlockKey == null

    val hasSingleBlockSelection: Boolean
        get() = active?.singleBlockKey != null

    // Keeps the pane's selection focus target focusable right after a selection is deleted or dismissed,
    // until another node (a paragraph, search bar, or editor) takes focus, so Undo/Redo/Paste/Type never drop keys.
    var keepsFocus by mutableStateOf(false)
    var isSelectionBoxFocused: Boolean = false

    val focusRequester = FocusRequester()

    // Current build of the pane
    var builtProvider: () -> PaneBuiltText? = { null }
    var blocksProvider: () -> PaneBlocks? = { null }
    var itemKeysProvider: () -> List<String> = { emptyList() }
    var clipboard: ClipboardManager? = null
    var systemClipboard: SystemClipboard? = null
    var onCopyText: (noteText: String, minSource: Int, maxSource: Int) -> String? = { _, _, _ -> null }
    var onCopyHtml: (noteText: String, minSource: Int, maxSource: Int) -> String? = { _, _, _ -> null }
    var onCopySlices: (noteText: String, minSource: Int, maxSource: Int) -> NoteeRawSlices? = { _, _, _ -> null }
    var onReplaceText: (
        expectedText: String,
        expectedRemoteRevision: Long,
        minSource: Int,
        maxSource: Int,
        replacement: String,
        isRawNotee: Boolean,
        focusRequest: NoteeFocusRequest?,
    ) -> Boolean = { _, _, _, _, _, _, _ -> false }
    var onPasteTextInPane: (text: String, isRawNotee: Boolean, afterBlockKey: String?) -> Boolean = { _, _, _ -> false }
    var onFormatSelection: ((noteText: String, minSource: Int, maxSource: Int, tool: PrettyFormatTool) -> Pair<String, Pair<Int, Int>>?)? = null
    var onDeleteBlock: ((itemKey: String) -> Unit)? = null
    var suppressSingleBlockPressUptime: Long = -1L
    var onPasteFiles: () -> Boolean = { false }
    var onUndo: () -> Unit = {}
    var onRedo: () -> Unit = {}

    // Live anchor of the caret/selection start in the note, preserved even when its block scrolls out of LazyColumn
    private var lastAnchorBufferId: Long = -1L
    private var lastAnchorNoteText: String = ""
    private var lastAnchorRemoteRevision: Long = 0L
    private var lastAnchor: PaneSelectionPoint? = null

    // Provider of the currently focused single-block editor's anchor point, if one has focus now
    private var focusedAnchorOwner: String? = null
    private var focusedAnchorProvider: (() -> PaneSelectionPoint?)? = null

    // Visible text targets mounted in the pane
    private val targets = LinkedHashMap<String, PaneTextTarget>()

    // Active mouse press that began on a pane text (for cross-block drag selection)
    var pressedPointerId: PointerId? = null
        private set
    private var pressStartPoint: PaneSelectionPoint? = null
    private var pressStartWindowPos: Offset = Offset.Zero
    var isDraggingSelection: Boolean = false
        private set

    // Active touch selection drag (initial long-press slide or teardrop handle drag)
    var isDraggingTouchHandle by mutableStateOf(false)
        private set
    var touchDragPointerId: PointerId? = null
        private set
    var touchDragListPos by mutableStateOf<Offset?>(null)
        private set
    var touchLayoutTick by mutableIntStateOf(0)
    var touchHandleLayout: PaneHandleLayout? = null
    private var touchDragFixedPoint: PaneSelectionPoint? = null
    private var touchInitialWordStart: PaneSelectionPoint? = null
    private var touchInitialWordEnd: PaneSelectionPoint? = null

    // Held keys typed immediately after replacing a multi-block selection before the new block mounts
    private var pendingHeld: NoteeFocusRequest? = null

    fun registerTarget(target: PaneTextTarget) {
        targets[target.textKey] = target
    }

    fun unregisterTarget(textKey: String, target: PaneTextTarget) {
        if (targets[textKey] === target) targets.remove(textKey)
    }

    fun setFocusedAnchorProvider(textKey: String, provider: (() -> PaneSelectionPoint?)?) {
        if (provider != null) {
            focusedAnchorOwner = textKey
            focusedAnchorProvider = provider
            provider()?.let { recordCaret(it) }
        } else if (focusedAnchorOwner == textKey) {
            focusedAnchorProvider?.invoke()?.let { recordCaret(it) }
            focusedAnchorOwner = null
            focusedAnchorProvider = null
        }
    }

    fun recordCaret(point: PaneSelectionPoint) {
        val built = builtProvider() ?: return
        lastAnchorBufferId = built.bufferId
        lastAnchorNoteText = built.text
        lastAnchorRemoteRevision = built.remoteRevision
        lastAnchor = point
    }

    fun clear() {
        if (active != null) active = null
        pressedPointerId = null
        pressStartPoint = null
        isDraggingSelection = false
        touchHandleLayout = null
        endTouchDrag()
    }

    // ---- TOUCH WORD SELECTION, HANDLES & CROSS-BLOCK DRAG ----

    fun beginTouchWordSelection(
        pointerId: PointerId,
        wordStart: PaneSelectionPoint,
        wordEnd: PaneSelectionPoint,
        listPos: Offset? = null,
    ): Boolean {
        val built = builtProvider() ?: return false
        pendingHeld = null
        val start = if (wordStart.sourceOffset <= wordEnd.sourceOffset) wordStart else wordEnd
        val end = if (wordStart.sourceOffset <= wordEnd.sourceOffset) wordEnd else wordStart
        active = PaneActiveSelection(
            bufferId = built.bufferId,
            noteText = built.text,
            anchor = start,
            end = end,
            singleBlockKey = null,
            remoteRevision = built.remoteRevision,
        )
        touchDragPointerId = pointerId
        touchInitialWordStart = start
        touchInitialWordEnd = end
        touchDragFixedPoint = null
        touchDragListPos = listPos
        isDraggingTouchHandle = true
        keepsFocus = true
        runCatching { focusRequester.requestFocus() }
        return true
    }

    fun updateInitialTouchDrag(
        pointerId: PointerId,
        windowPos: Offset,
        listPos: Offset?,
    ): Boolean {
        if (touchDragPointerId != pointerId) return false
        val current = active ?: return false
        val built = builtProvider() ?: return false
        val wordStart = touchInitialWordStart ?: return false
        val wordEnd = touchInitialWordEnd ?: return false
        touchDragListPos = listPos
        val pt = pointAtWindow(windowPos, built, anchorHint = wordStart) ?: return false
        val (newAnchor, newEnd) = when {
            pt.sourceOffset < wordStart.sourceOffset ||
                (pt.sourceOffset == wordStart.sourceOffset && pt.textKey != null && pt.textKey == wordStart.textKey && pt.shownOffset < wordStart.shownOffset) ->
                wordEnd to pt
            pt.sourceOffset > wordEnd.sourceOffset ||
                (pt.sourceOffset == wordEnd.sourceOffset && pt.textKey != null && pt.textKey == wordEnd.textKey && pt.shownOffset > wordEnd.shownOffset) ->
                wordStart to pt
            else -> wordStart to wordEnd
        }
        if (newAnchor == current.anchor && newEnd == current.end) return false
        active = current.copy(
            noteText = built.text,
            anchor = newAnchor,
            end = newEnd,
            singleBlockKey = null,
            remoteRevision = built.remoteRevision,
        )
        return true
    }

    fun beginTouchHandleDrag(isStart: Boolean): Boolean {
        val current = active ?: return false
        touchDragPointerId = null
        touchInitialWordStart = null
        touchInitialWordEnd = null
        touchDragFixedPoint = if (isStart) current.secondPoint else current.firstPoint
        isDraggingTouchHandle = true
        return true
    }

    fun updateTouchHandleDrag(windowPos: Offset, listPos: Offset?): Boolean {
        val current = active ?: return false
        val fixed = touchDragFixedPoint ?: return false
        val built = builtProvider() ?: return false
        touchDragListPos = listPos
        val pt = pointAtWindow(windowPos, built, anchorHint = fixed) ?: return false
        val samePoint = pt.sourceOffset == fixed.sourceOffset &&
            (pt.textKey == fixed.textKey && pt.shownOffset == fixed.shownOffset || pt.textKey == null && fixed.textKey == null)
        if (samePoint) return false
        if (fixed == current.anchor && pt == current.end) return false
        active = current.copy(
            noteText = built.text,
            anchor = fixed,
            end = pt,
            singleBlockKey = null,
            remoteRevision = built.remoteRevision,
        )
        return true
    }

    fun endTouchDrag() {
        touchDragPointerId = null
        touchDragFixedPoint = null
        touchInitialWordStart = null
        touchInitialWordEnd = null
        touchDragListPos = null
        isDraggingTouchHandle = false
    }

    fun endpointGeometryIn(
        isStart: Boolean,
        containerCoords: LayoutCoordinates,
        fallbackHeightPx: Float,
    ): PaneHandleGeometry? {
        if (!containerCoords.isAttached) return null
        val sel = active ?: return null
        val built = builtProvider()?.takeIf { it.bufferId == sel.bufferId } ?: return null
        val pt = if (isStart) sel.firstPoint else sel.secondPoint

        fun geomFromTarget(target: PaneTextTarget, shownOffset: Int): PaneHandleGeometry? {
            val coords = target.coordinates()?.takeIf { it.isAttached } ?: return null
            val layout = target.layout() ?: return null
            val textLen = layout.layoutInput.text.length
            val clamped = shownOffset.coerceIn(0, textLen)
            val (localX, localTop, localBottom) = if (!isStart && clamped > 0 && textLen > 0 &&
                layout.getLineStart(layout.getLineForOffset(clamped)) == clamped
            ) {
                val prev = layout.getBoundingBox(clamped - 1)
                Triple(prev.right, prev.top, prev.bottom)
            } else {
                val r = layout.getCursorRect(clamped)
                Triple(r.left, r.top, r.bottom)
            }
            val topInOverlay = containerCoords.localPositionOf(coords, Offset(localX, localTop))
            val bottomInOverlay = containerCoords.localPositionOf(coords, Offset(localX, localBottom))
            if (bottomInOverlay.y < -fallbackHeightPx || topInOverlay.y > containerCoords.size.height + fallbackHeightPx) {
                return null
            }
            return PaneHandleGeometry(topInOverlay.x, topInOverlay.y, bottomInOverlay.y)
        }

        // 1. Direct textKey match
        if (pt.textKey != null) {
            val target = targets[pt.textKey]
            if (target != null) {
                geomFromTarget(target, pt.shownOffset)?.let { return it }
            }
        }

        // 2. Search mounted text targets covering pt.sourceOffset (preferring interior overlap)
        var bestFallback: PaneHandleGeometry? = null
        for (target in targets.values) {
            val shown = target.shownOffsetOf(pt.sourceOffset) ?: continue
            val geom = geomFromTarget(target, shown) ?: continue
            val tStart = target.sourceOffsetOf(0)
            val tEnd = target.sourceOffsetOf(target.shownLength())
            val overlapsInterior = tStart != null && tEnd != null && tEnd > sel.minSource && tStart < sel.maxSource
            if (overlapsInterior) return geom
            if (bestFallback == null) bestFallback = geom
        }
        if (bestFallback != null) return bestFallback

        // 3. Non-text block fallback (PDF cards, images, dividers, tables)
        val blocks = blocksProvider()
        val listCoords = blocks?.listCoordinates?.takeIf { it.isAttached }
        if (blocks != null && listCoords != null) {
            var matchedRect: androidx.compose.ui.geometry.Rect? = null
            for ((itemKey, rect) in blocks.bounds) {
                val range = built.itemRangeOf(itemKey) ?: continue
                val matches = if (isStart) {
                    range.first == pt.sourceOffset || pt.sourceOffset in range
                } else {
                    range.last + 1 == pt.sourceOffset || pt.sourceOffset in range
                }
                if (matches) {
                    matchedRect = rect
                    break
                }
            }
            matchedRect?.let { rect ->
                val x = if (isStart) rect.left else rect.right
                val top = if (isStart) rect.top else (rect.bottom - fallbackHeightPx).coerceAtLeast(rect.top)
                val bottom = if (isStart) (rect.top + fallbackHeightPx).coerceAtMost(rect.bottom) else rect.bottom
                val topInOverlay = containerCoords.localPositionOf(listCoords, Offset(x, top))
                val bottomInOverlay = containerCoords.localPositionOf(listCoords, Offset(x, bottom))
                if (bottomInOverlay.y >= -fallbackHeightPx && topInOverlay.y <= containerCoords.size.height + fallbackHeightPx) {
                    return PaneHandleGeometry(topInOverlay.x, topInOverlay.y, bottomInOverlay.y)
                }
            }
        }
        return null
    }

    fun blockMenuTargetForActiveSelection(): Pair<String, String>? {
        val sel = active ?: return null
        val first = sel.firstPoint
        if (first.textKey != null) {
            val target = targets[first.textKey]
            val mKey = target?.menuKey()
            val bKey = target?.blockKey() ?: mKey
            if (!mKey.isNullOrEmpty() && !bKey.isNullOrEmpty()) return mKey to bKey
        }
        sel.singleBlockKey?.let { return it to it }
        val built = builtProvider()?.takeIf { it.bufferId == sel.bufferId } ?: return null
        val key = itemKeysProvider().firstOrNull { itemKey ->
            built.itemRangeOf(itemKey)?.let { sel.minSource in it } == true
        } ?: return null
        return key to key
    }

    fun selectBlock(itemKey: String): Boolean {
        val built = builtProvider() ?: return false
        val range = built.itemRangeOf(itemKey) ?: return false
        val start = range.first.coerceIn(0, built.text.length)
        val end = (range.last + 1).coerceIn(start, built.text.length)
        if (start >= end) return false
        pendingHeld = null
        active = PaneActiveSelection(
            bufferId = built.bufferId,
            noteText = built.text,
            anchor = PaneSelectionPoint(start),
            end = PaneSelectionPoint(end),
            singleBlockKey = itemKey,
            remoteRevision = built.remoteRevision,
        )
        keepsFocus = true
        runCatching { focusRequester.requestFocus() }
        return true
    }

    fun clearSingleBlock(itemKey: String? = null) {
        val key = active?.singleBlockKey ?: return
        if (itemKey == null || key == itemKey) active = null
    }

    fun syncWithBuild(built: PaneBuiltText?) {
        if (built != null && lastAnchor != null && lastAnchorBufferId == built.bufferId &&
            lastAnchorNoteText != built.text && built.remoteRevision > lastAnchorRemoteRevision
        ) {
            val mapped = mapOffsetAcrossDiff(lastAnchorNoteText, built.text, lastAnchor!!.sourceOffset)
            lastAnchorNoteText = built.text
            lastAnchorRemoteRevision = built.remoteRevision
            lastAnchor = PaneSelectionPoint(mapped)
        }
        val current = active ?: return
        val blockKey = current.singleBlockKey
        if (blockKey != null && isSelectionBoxFocused && built != null && built.bufferId == current.bufferId) {
            if (built.text == current.noteText) return
            val range = built.itemRangeOf(blockKey)
            if (range != null) {
                val start = range.first.coerceIn(0, built.text.length)
                val end = (range.last + 1).coerceIn(start, built.text.length)
                if (start < end) {
                    active = current.copy(
                        noteText = built.text,
                        anchor = PaneSelectionPoint(start),
                        end = PaneSelectionPoint(end),
                        remoteRevision = built.remoteRevision,
                    )
                    return
                }
            }
            active = null
            endTouchDrag()
            return
        }
        if (built != null && built.bufferId == current.bufferId && built.text == current.noteText) return
        if (built != null && built.bufferId == current.bufferId &&
            (built.remoteRevision > current.remoteRevision || isDraggingTouchHandle || touchDragPointerId != null)
        ) {
            val (mappedMin, mappedMax) = mapSelectionRangeAcrossDiff(current.noteText, built.text, current.minSource, current.maxSource)
            if (mappedMin < mappedMax) {
                val nextAnchor = if (current.isForward) mappedMin else mappedMax
                val nextEnd = if (current.isForward) mappedMax else mappedMin
                active = current.copy(
                    noteText = built.text,
                    anchor = PaneSelectionPoint(nextAnchor),
                    end = PaneSelectionPoint(nextEnd),
                    remoteRevision = built.remoteRevision,
                )
                return
            }
        }
        active = null
        endTouchDrag()
    }

    fun currentAnchor(built: PaneBuiltText): PaneSelectionPoint {
        active?.takeIf { it.bufferId == built.bufferId && it.noteText == built.text }?.let { return it.anchor }
        focusedAnchorProvider?.invoke()?.let {
            lastAnchorBufferId = built.bufferId
            lastAnchorNoteText = built.text
            lastAnchorRemoteRevision = built.remoteRevision
            lastAnchor = it
            return it
        }
        lastAnchor?.takeIf { lastAnchorBufferId == built.bufferId && lastAnchorNoteText == built.text }?.let { return it }
        return PaneSelectionPoint(sourceOffset = 0)
    }

    // Cmd+A / Ctrl+A: selects the entire note
    fun selectAll(): Boolean {
        val built = builtProvider() ?: return false
        if (built.text.isEmpty()) return false
        pendingHeld = null
        active = PaneActiveSelection(
            bufferId = built.bufferId,
            noteText = built.text,
            anchor = PaneSelectionPoint(0),
            end = PaneSelectionPoint(built.text.length),
            remoteRevision = built.remoteRevision,
        )
        keepsFocus = true
        if (isSelectionBoxFocused) runCatching { focusRequester.requestFocus() }
        return true
    }

    // Shift+click (or Shift+drag) to arrivalPoint, preserving the original anchor (point de départ)
    fun extendTo(arrivalPoint: PaneSelectionPoint): Boolean {
        val built = builtProvider() ?: return false
        if (built.text.isEmpty()) return false
        pendingHeld = null
        val start = currentAnchor(built)
        return applySpan(built, start, arrivalPoint, collapseSameBlockToField = true)
    }

    private fun applySpan(
        built: PaneBuiltText,
        start: PaneSelectionPoint,
        arrival: PaneSelectionPoint,
        collapseSameBlockToField: Boolean,
    ): Boolean {
        lastAnchorBufferId = built.bufferId
        lastAnchorNoteText = built.text
        lastAnchorRemoteRevision = built.remoteRevision
        lastAnchor = start

        if (collapseSameBlockToField && start.textKey != null && start.textKey == arrival.textKey) {
            val target = targets[start.textKey]
            if (target != null) {
                active = null
                target.selectSingle(start.shownOffset, arrival.shownOffset)
                return true
            }
        }
        val next = PaneActiveSelection(
            bufferId = built.bufferId,
            noteText = built.text,
            anchor = start,
            end = arrival,
            remoteRevision = built.remoteRevision,
        )
        if (!next.hasSpan && start.textKey != null) {
            val target = targets[start.textKey]
            if (target != null) {
                active = null
                target.selectSingle(start.shownOffset, start.shownOffset)
                return true
            }
        }
        active = next
        keepsFocus = true
        if (isSelectionBoxFocused) runCatching { focusRequester.requestFocus() }
        return true
    }

    // Mouse press on a pane text: records the starting point for a potential drag across text/blocks
    fun beginMousePress(pointerId: PointerId, windowPos: Offset, point: PaneSelectionPoint, isShift: Boolean) {
        pressedPointerId = pointerId
        pressStartWindowPos = windowPos
        if (isShift) {
            val built = builtProvider()
            pressStartPoint = if (built != null) currentAnchor(built) else point
            isDraggingSelection = true
            extendTo(point)
        } else {
            pressStartPoint = point
            isDraggingSelection = false
        }
    }

    fun updateMouseDrag(pointerId: PointerId, windowPos: Offset, slopPx: Float): Boolean {
        if (pressedPointerId != pointerId) return false
        val start = pressStartPoint ?: return false
        val built = builtProvider() ?: return false
        if (!isDraggingSelection) {
            if ((windowPos - pressStartWindowPos).getDistance() <= slopPx) return false
            // If still inside the starting field while it is already mounted as a BasicTextField, let
            // BasicTextField handle its own intra-field drag unless the pointer leaves its vertical bounds.
            if (start.textKey != null && focusedAnchorOwner == start.textKey && isWindowInsideTarget(start.textKey, windowPos)) {
                return false
            }
            isDraggingSelection = true
        }
        val arrival = pointAtWindow(windowPos, built, start) ?: return true
        // During an active drag, keep active cross-block state unless releasing inside a single block
        val sameField = start.textKey != null && start.textKey == arrival.textKey
        if (sameField && active == null) {
            val target = targets[start.textKey]
            if (target != null) {
                lastAnchorBufferId = built.bufferId
                lastAnchorNoteText = built.text
                lastAnchorRemoteRevision = built.remoteRevision
                lastAnchor = start
                target.selectSingle(start.shownOffset, arrival.shownOffset)
                return true
            }
        }
        active = PaneActiveSelection(
            bufferId = built.bufferId,
            noteText = built.text,
            anchor = start,
            end = arrival,
            remoteRevision = built.remoteRevision,
        )
        runCatching { focusRequester.requestFocus() }
        return true
    }

    fun endMousePress(pointerId: PointerId): Boolean {
        if (pressedPointerId != pointerId) return false
        val wasDragging = isDraggingSelection
        pressedPointerId = null
        pressStartPoint = null
        isDraggingSelection = false
        val current = active
        if (wasDragging && current != null && current.anchor.textKey != null && current.anchor.textKey == current.end.textKey) {
            val target = targets[current.anchor.textKey]
            if (target != null) {
                active = null
                target.selectSingle(current.anchor.shownOffset, current.end.shownOffset)
            }
        }
        return wasDragging
    }

    private fun isWindowInsideTarget(textKey: String, windowPos: Offset): Boolean {
        val coords = targets[textKey]?.coordinates()?.takeIf { it.isAttached } ?: return false
        val local = coords.windowToLocal(windowPos)
        return local.y >= -2f && local.y <= coords.size.height + 2f
    }

    // Resolves any window coordinate to the nearest PaneSelectionPoint among visible texts and blocks
    fun pointAtWindow(windowPos: Offset, built: PaneBuiltText? = builtProvider(), anchorHint: PaneSelectionPoint? = null): PaneSelectionPoint? {
        val currentBuilt = built ?: return null
        // 1. Check direct hit on a visible text target
        var nearestTarget: PaneTextTarget? = null
        var nearestDy = Float.MAX_VALUE
        for (target in targets.values) {
            val coords = target.coordinates()?.takeIf { it.isAttached } ?: continue
            val layout = target.layout() ?: continue
            val local = coords.windowToLocal(windowPos)
            if (local.y >= 0f && local.y <= coords.size.height) {
                return pointInTarget(target, layout, coords, local)
            }
            val dy = when {
                local.y < 0f -> -local.y
                local.y > coords.size.height -> local.y - coords.size.height
                else -> 0f
            }
            if (dy < nearestDy) {
                nearestDy = dy
                nearestTarget = target
            }
        }

        // 2. Check if windowPos falls inside a non-text block (Attachment, Table, Divider, Graph, Variable, etc.)
        val blocks = blocksProvider()
        val listCoords = blocks?.listCoordinates?.takeIf { it.isAttached }
        val anchorOffset = anchorHint?.sourceOffset ?: currentAnchor(currentBuilt).sourceOffset
        fun offsetForBlock(range: IntRange, rect: androidx.compose.ui.geometry.Rect, inListY: Float): Int = when {
            range.first >= anchorOffset -> (range.last + 1).coerceAtMost(currentBuilt.text.length)
            range.last < anchorOffset -> range.first.coerceAtLeast(0)
            inListY > rect.center.y -> (range.last + 1).coerceAtMost(currentBuilt.text.length)
            else -> range.first.coerceAtLeast(0)
        }
        var nearestBlockRange: IntRange? = null
        var nearestBlockRect: androidx.compose.ui.geometry.Rect? = null
        var nearestBlockDy = Float.MAX_VALUE
        var inListY = 0f
        if (blocks != null && listCoords != null) {
            val inList = listCoords.windowToLocal(windowPos)
            inListY = inList.y
            val targetSpans = targets.values.mapNotNull { target ->
                val coords = target.coordinates()?.takeIf { it.isAttached } ?: return@mapNotNull null
                val topY = listCoords.localPositionOf(coords, Offset.Zero).y
                val botY = listCoords.localPositionOf(coords, Offset(0f, coords.size.height.toFloat())).y
                topY to botY
            }
            fun isContainerBounds(itemKey: String, rect: androidx.compose.ui.geometry.Rect): Boolean {
                val enclosesOtherBlock = blocks.bounds.any { (otherKey, otherRect) ->
                    otherKey != itemKey &&
                        otherRect.top >= rect.top - 1f &&
                        otherRect.bottom <= rect.bottom + 1f &&
                        otherRect.height < rect.height - 2f
                }
                if (enclosesOtherBlock) return true
                return targetSpans.any { (topY, botY) ->
                    topY >= rect.top - 1f &&
                        botY <= rect.bottom + 1f &&
                        (botY - topY) < rect.height - 2f
                }
            }
            for ((itemKey, rect) in blocks.bounds) {
                val range = currentBuilt.itemRangeOf(itemKey) ?: continue
                if (isContainerBounds(itemKey, rect)) continue
                if (inList.y in rect.top..rect.bottom) {
                    return PaneSelectionPoint(offsetForBlock(range, rect, inList.y))
                }
                val dy = when {
                    inList.y < rect.top -> rect.top - inList.y
                    inList.y > rect.bottom -> inList.y - rect.bottom
                    else -> 0f
                }
                if (dy < nearestBlockDy) {
                    nearestBlockDy = dy
                    nearestBlockRange = range
                    nearestBlockRect = rect
                }
            }
        }

        // 3. Fall back to the vertically nearest visible text target or non-text block
        if (nearestBlockRange != null && nearestBlockRect != null && nearestBlockDy < nearestDy) {
            return PaneSelectionPoint(offsetForBlock(nearestBlockRange, nearestBlockRect, inListY))
        }
        val fallback = nearestTarget ?: return null
        val coords = fallback.coordinates()?.takeIf { it.isAttached } ?: return null
        val layout = fallback.layout() ?: return null
        val local = coords.windowToLocal(windowPos)
        val clamped = Offset(
            local.x.coerceIn(0f, coords.size.width.toFloat().coerceAtLeast(0f)),
            local.y.coerceIn(0f, (coords.size.height - 1).coerceAtLeast(0).toFloat()),
        )
        return pointInTarget(fallback, layout, coords, clamped)
    }

    private fun pointInTarget(
        target: PaneTextTarget,
        layout: TextLayoutResult,
        coords: LayoutCoordinates,
        localPos: Offset,
    ): PaneSelectionPoint? {
        val len = target.shownLength()
        val shownOffset = if (len == 0) 0 else layout.getOffsetForPosition(
            Offset(
                localPos.x.coerceIn(0f, coords.size.width.toFloat().coerceAtLeast(0f)),
                localPos.y.coerceIn(0f, (coords.size.height - 1).coerceAtLeast(0).toFloat()),
            )
        ).coerceIn(0, len)
        val sourceOffset = target.sourceOffsetOf(shownOffset) ?: return null
        return PaneSelectionPoint(sourceOffset = sourceOffset, textKey = target.textKey, shownOffset = shownOffset)
    }

    // Returns the selected shown TextRange for a text block during draw, or null when unselected.
    fun shownRangeFor(
        textKey: String,
        shownLength: Int,
        block: NoteePaneBlock?,
        toolbar: NoteeShownToolbar?,
    ): TextRange? {
        val sel = active ?: return null
        if (!sel.hasSpan) return null
        val first = sel.firstPoint
        val second = sel.secondPoint
        if (textKey.isNotEmpty()) {
            if (first.textKey == textKey && second.textKey == textKey) {
                return TextRange(
                    minOf(first.shownOffset, second.shownOffset).coerceIn(0, shownLength),
                    maxOf(first.shownOffset, second.shownOffset).coerceIn(0, shownLength),
                )
            }
            if (first.textKey == textKey) {
                return TextRange(first.shownOffset.coerceIn(0, shownLength), shownLength)
            }
            if (second.textKey == textKey) {
                return TextRange(0, second.shownOffset.coerceIn(0, shownLength))
            }
        }
        val expected = block ?: return null
        val tb = toolbar ?: return null
        if (tb.bufferId != sel.bufferId) return null
        if (sel.maxSource < expected.start || sel.minSource > expected.start + expected.text.length) return null
        if (expected.text.isNotEmpty() && sel.minSource <= expected.start && sel.maxSource >= expected.start + expected.text.length) {
            return TextRange(0, shownLength)
        }
        return tb.shownRangeOf(expected, sel.minSource, sel.maxSource)
    }

    // Whether a non-text block (Divider, Attachment, Table, Graph, Variable, NoteLink, Api, closed Details)
    // lies inside the active selection.
    fun isNonTextItemSelected(itemKey: String): Boolean {
        val sel = active ?: return false
        sel.singleBlockKey?.let { return it == itemKey }
        if (!sel.hasSpan || sel.minSource >= sel.maxSource) return false
        val built = builtProvider()?.takeIf { it.bufferId == sel.bufferId } ?: return false
        val range = built.itemRangeOf(itemKey) ?: return false
        val itemStart = range.first
        val itemEndExclusive = range.last + 1
        return itemEndExclusive > sel.minSource && itemStart < sel.maxSource
    }

    fun containsSourceOffset(offset: Int): Boolean {
        val sel = active ?: return false
        return offset in sel.minSource..sel.maxSource
    }

    // ---- TOUCH MULTI-BLOCK EXTENSION ----

    private fun orderedBlockRanges(built: PaneBuiltText): List<Pair<String, IntRange>> =
        itemKeysProvider().mapNotNull { key -> built.itemRangeOf(key)?.let { key to it } }

    fun canExtendByBlock(up: Boolean): Boolean {
        val sel = active ?: return false
        val built = builtProvider()?.takeIf { it.bufferId == sel.bufferId } ?: return false
        val ranges = orderedBlockRanges(built)
        return if (up) ranges.any { it.second.first < sel.minSource }
        else ranges.any { it.second.last + 1 > sel.maxSource }
    }

    fun extendByBlock(up: Boolean): Boolean {
        val sel = active ?: return false
        val built = builtProvider()?.takeIf { it.bufferId == sel.bufferId } ?: return false
        val ranges = orderedBlockRanges(built)
        val (newMin, newMax) = if (up) {
            val prev = ranges.lastOrNull { it.second.first < sel.minSource } ?: return false
            prev.second.first.coerceAtLeast(0) to sel.maxSource
        } else {
            val next = ranges.firstOrNull { it.second.last + 1 > sel.maxSource } ?: return false
            sel.minSource to (next.second.last + 1).coerceAtMost(built.text.length)
        }
        active = sel.copy(
            noteText = built.text,
            anchor = PaneSelectionPoint(newMin),
            end = PaneSelectionPoint(newMax),
            singleBlockKey = null,
            remoteRevision = built.remoteRevision,
        )
        return true
    }

    fun extendToBlock(itemKey: String): Boolean {
        val sel = active ?: return false
        val built = builtProvider()?.takeIf { it.bufferId == sel.bufferId } ?: return false
        val targetRange = built.itemRangeOf(itemKey) ?: return false
        val targetStart = targetRange.first.coerceIn(0, built.text.length)
        val targetEnd = (targetRange.last + 1).coerceIn(targetStart, built.text.length)
        val anchorStart = sel.anchor.sourceOffset.coerceIn(0, built.text.length)
        val anchorEnd = sel.end.sourceOffset.coerceIn(0, built.text.length)
        val newMin = minOf(anchorStart, anchorEnd, targetStart)
        val newMax = maxOf(anchorStart, anchorEnd, targetEnd)
        active = sel.copy(
            noteText = built.text,
            anchor = PaneSelectionPoint(newMin),
            end = PaneSelectionPoint(newMax),
            singleBlockKey = if (sel.singleBlockKey == itemKey) itemKey else null,
            remoteRevision = built.remoteRevision,
        )
        return true
    }

    fun blockKeyAtWindow(windowPos: Offset): String? {
        val blocks = blocksProvider() ?: return null
        val listCoords = blocks.listCoordinates?.takeIf { it.isAttached } ?: return null
        val inList = listCoords.windowToLocal(windowPos)
        val ordered = itemKeysProvider()
        for (key in ordered) {
            val rect = blocks.bounds[key] ?: continue
            if (inList.y in rect.top..rect.bottom) return key
        }
        return null
    }

    // ---- CLIPBOARD & EDIT OPERATIONS ----

    fun formatSelection(tool: PrettyFormatTool): Boolean {
        val current = active ?: return false
        if (!current.hasSpan || current.minSource >= current.maxSource) return false
        val formatter = onFormatSelection ?: return false
        val (newNote, newBounds) = formatter(current.noteText, current.minSource, current.maxSource, tool) ?: return false
        active = current.copy(
            noteText = newNote,
            anchor = PaneSelectionPoint(newBounds.first),
            end = PaneSelectionPoint(newBounds.second),
        )
        return true
    }

    fun collapseSingleTargetForLink(): Boolean {
        val current = active ?: return false
        val key = current.firstPoint.textKey ?: return false
        if (key != current.secondPoint.textKey) return false
        val target = targets[key] ?: return false
        val minShown = minOf(current.firstPoint.shownOffset, current.secondPoint.shownOffset)
        val maxShown = maxOf(current.firstPoint.shownOffset, current.secondPoint.shownOffset)
        if (minShown >= maxShown) return false
        active = null
        endTouchDrag()
        target.selectSingle(minShown, maxShown)
        return true
    }

    fun copySelection(): Boolean {
        val sel = active ?: return false
        if (sel.minSource >= sel.maxSource) return false
        val shown = onCopyText(sel.noteText, sel.minSource, sel.maxSource) ?: return false
        val html = onCopyHtml(sel.noteText, sel.minSource, sel.maxSource)
        val slices = onCopySlices(sel.noteText, sel.minSource, sel.maxSource)
        val fallbackRaw = sel.noteText.substring(
            sel.minSource.coerceIn(0, sel.noteText.length),
            sel.maxSource.coerceIn(0, sel.noteText.length),
        )
        val payload = NoteeClipboardPayload(
            plain = shown,
            inlineRaw = slices?.inlineRaw,
            blockRaw = slices?.blockRaw ?: fallbackRaw,
            html = html,
        )
        val richHtml = ensureNoteeHtmlForClipboard(shown, html, payload)
        NoteeClipboardMemory.record(payload)
        writeRichToClipboard(shown, richHtml, systemClipboard, clipboard)
        return true
    }

    fun replaceRangeWithRaw(minSource: Int, maxSource: Int, raw: String): Boolean {
        val built = builtProvider() ?: return false
        return onReplaceText(built.text, built.remoteRevision, minSource, maxSource, raw, true, NoteeFocusRequest(0))
    }

    fun deleteSelection(): Boolean {
        val sel = active ?: return false
        val blockKey = sel.singleBlockKey
        if (blockKey != null) {
            val delete = onDeleteBlock ?: return false
            active = null
            keepsFocus = true
            delete(blockKey)
            return true
        }
        return replaceSelectionWith(replacement = "", isRawNotee = false)
    }

    fun cutSelection(): Boolean {
        if (!copySelection()) return false
        return deleteSelection()
    }

    fun pasteOverSelection(): Boolean {
        val sel = active ?: return false
        if (onPasteFiles()) {
            clear()
            return true
        }
        val payload = resolvePastePayload(entry = null, systemClipboard = systemClipboard, clipboardManager = clipboard) ?: return false
        val singleTarget = sel.firstPoint.textKey != null && sel.firstPoint.textKey == sel.secondPoint.textKey
        val targetLen = if (singleTarget) targets[sel.firstPoint.textKey]?.shownLength() else null
        val isPartialSingleText = singleTarget && targetLen != null &&
            !(minOf(sel.firstPoint.shownOffset, sel.secondPoint.shownOffset) <= 0 &&
                maxOf(sel.firstPoint.shownOffset, sel.secondPoint.shownOffset) >= targetLen)
        val raw = if (isPartialSingleText) payload.rawForInline else payload.rawForBlock
        return if (payload.hasFormatting && raw != null) {
            replaceSelectionWith(replacement = raw, isRawNotee = true)
        } else {
            replaceSelectionWith(replacement = payload.plain, isRawNotee = false)
        }
    }

    fun replaceSelectionWith(replacement: String, isRawNotee: Boolean, holdFurtherKeys: Boolean = false): Boolean {
        val sel = active ?: return false
        if (sel.minSource >= sel.maxSource) return false
        val holdReq = if (holdFurtherKeys) NoteeFocusRequest(0) else null
        val didReplace = onReplaceText(sel.noteText, sel.remoteRevision, sel.minSource, sel.maxSource, replacement, isRawNotee, holdReq)
        if (didReplace) {
            active = null
            pendingHeld = holdReq
        }
        return didReplace
    }

    fun pasteTextFromClipboard(afterBlockKey: String? = null): Boolean {
        if (onPasteFiles()) return true
        val payload = resolvePastePayload(entry = null, systemClipboard = systemClipboard, clipboardManager = clipboard) ?: return false
        val raw = payload.rawForBlock
        return if (payload.hasFormatting && raw != null) {
            onPasteTextInPane(raw, true, afterBlockKey)
        } else {
            onPasteTextInPane(payload.plain, false, afterBlockKey)
        }
    }

    fun onKeyEvent(event: KeyEvent): Boolean {
        // Forward fast keystrokes typed before the target block after a selection replacement mounts
        val held = pendingHeld?.takeIf { !it.isTaken }
        if (held != null) {
            val ch = event.typedSelectionChar()
            if (ch != null) {
                held.held.append(ch)
                return true
            }
            if (event.type == KeyEventType.KeyDown && event.key !in MODIFIER_KEYS) {
                pendingHeld = null
            }
        }

        val sel = active
        if (sel == null) {
            if (!isSelectionBoxFocused || event.key in MODIFIER_KEYS) return false
            if (event.isSelectAllShortcut()) return selectAll()
            if (event.toShortcut() == KeyShortcut.UNDO) {
                onUndo()
                return true
            }
            if (event.toShortcut() == KeyShortcut.REDO) {
                onRedo()
                return true
            }
            if (event.isPaneSelectionKey(Key.V) && pasteTextFromClipboard()) {
                return true
            }
            val typed = event.typedSelectionChar()
            val built = builtProvider()
            if (typed != null && built != null && built.text.isEmpty()) {
                val holdReq = NoteeFocusRequest(0)
                if (onReplaceText("", built.remoteRevision, 0, 0, typed, false, holdReq)) {
                    pendingHeld = holdReq
                    return true
                }
            }
            return false
        }
        if (event.key in MODIFIER_KEYS) return false

        if (event.isSelectAllShortcut()) return selectAll()
        if (event.toShortcut() == KeyShortcut.UNDO) {
            clear()
            onUndo()
            return true
        }
        if (event.toShortcut() == KeyShortcut.REDO) {
            clear()
            onRedo()
            return true
        }
        if (event.key == Key.Escape) {
            if (event.type == KeyEventType.KeyDown) clear()
            return true
        }
        if (event.isPaneSelectionKey(Key.C)) {
            copySelection()
            return true
        }
        if (event.isPaneSelectionKey(Key.X)) {
            cutSelection()
            return true
        }
        if (sel.singleBlockKey != null) {
            if (event.isPaneSelectionKey(Key.V)) {
                if (pasteTextFromClipboard(afterBlockKey = sel.singleBlockKey)) {
                    clear()
                    return true
                }
                return false
            }
            val isPlain = !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed
            if ((event.key == Key.Backspace || event.key == Key.Delete) && isPlain) {
                if (event.type == KeyEventType.KeyDown) deleteSelection()
                return true
            }
            if (event.type == KeyEventType.KeyDown && isPlain && !event.isShiftPressed &&
                (event.key == Key.DirectionLeft || event.key == Key.DirectionRight || event.key == Key.DirectionUp || event.key == Key.DirectionDown)
            ) {
                clear()
                return true
            }
            return false
        }
        if (event.isPaneSelectionKey(Key.V)) {
            pasteOverSelection()
            return true
        }
        val isPlain = !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed
        if ((event.key == Key.Backspace || event.key == Key.Delete) && isPlain) {
            if (event.type == KeyEventType.KeyDown) deleteSelection()
            return true
        }
        if ((event.key == Key.Enter || event.key == Key.NumPadEnter) && isPlain) {
            if (event.type == KeyEventType.KeyDown) replaceSelectionWith("\n", isRawNotee = false, holdFurtherKeys = true)
            return true
        }
        val typed = event.typedSelectionChar()
        if (typed != null) {
            replaceSelectionWith(typed, isRawNotee = false, holdFurtherKeys = true)
            return true
        }
        // Plain navigation arrows collapse selection
        if (event.type == KeyEventType.KeyDown && isPlain && !event.isShiftPressed &&
            (event.key == Key.DirectionLeft || event.key == Key.DirectionRight || event.key == Key.DirectionUp || event.key == Key.DirectionDown)
        ) {
            val targetPoint = if (event.key == Key.DirectionLeft || event.key == Key.DirectionUp) sel.firstPoint else sel.secondPoint
            clear()
            if (targetPoint.textKey != null) {
                targets[targetPoint.textKey]?.selectSingle(targetPoint.shownOffset, targetPoint.shownOffset)
                return true
            }
        }
        return false
    }
}

private fun KeyEvent.typedSelectionChar(): String? {
    val acceptsType = if (platformIsDesktop()) type == KeyEventType.Unknown else (type == KeyEventType.Unknown || type == KeyEventType.KeyDown)
    if (!acceptsType) return null
    val code = utf16CodePoint
    if (code < 0x20 || code == 0x7F || isMetaPressed || isCtrlPressed || isAltPressed) return null
    return if (code < 0x10000) code.toChar().toString()
    else charArrayOf(Char(0xD800 + ((code - 0x10000) shr 10)), Char(0xDC00 + ((code - 0x10000) and 0x3FF))).concatToString()
}

@Composable
internal fun paneNoteSelectionMenuEntries(selection: PaneNoteSelection): List<NoteeMenuEntry> {
    if (!selection.hasMultiSelection) return emptyList()
    return listOf(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.menu_text_copy),
            icon = ActionbarIconPack.Files,
            shortcut = commandKeysName('C'),
            onClick = { selection.copySelection() },
        ),
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.menu_text_cut),
            icon = ActionbarIconPack.Cut,
            shortcut = commandKeysName('X'),
            onClick = { selection.cutSelection() },
        ),
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.menu_text_paste),
            icon = ActionbarIconPack.ClipboardPaste,
            shortcut = commandKeysName('V'),
            onClick = { selection.pasteOverSelection() },
        ),
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_menu_delete),
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            onClick = { selection.deleteSelection() },
        ),
    )
}

internal val LocalPaneSelection = staticCompositionLocalOf<PaneNoteSelection?> { null }

internal fun Modifier.suppressPaneBlockClick(selection: PaneNoteSelection?): Modifier =
    if (selection == null) this else pointerInput(selection) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) {
                    event.changes.firstOrNull { it.pressed }?.let {
                        selection.suppressSingleBlockPressUptime = it.uptimeMillis
                    }
                }
            }
        }
    }
