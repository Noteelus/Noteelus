package com.melanoxy.noteelus.feature.pane

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneCursorPlacement
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

// Réglages' « Défilement synchronisé »: while the editor and the rendered pane both show, the one
// under the user's hand leads and the other follows it to the same block, at the same share of the
// way through it. The follower never leads back: only a hand in a view makes it the leader, never
// a scroll the sync gives it. Nothing is parsed or laid out for it: the editor's own text layout
// and the pane's own build say where each block is.

enum class SyncSide { Editor, Pane }

// What the hand last did in the view it leads: a wheel or a drag scrolls, a press or a key moves
// the caret, and the other view follows each in its own way
enum class HandKind { Wheel, Drag, Press, Key }

// The text the pane was built from, and the range of the note each of its items shows, by index.
// Consecutive items of one range are the parts of one block, as the text and pictures of a paragraph
class PaneSources(val bufferId: Long, val text: String, ranges: List<IntRange?>) {

    val itemCount: Int = ranges.size

    // A block of the note in the pane: its items, and where it starts and ends in the text
    class Block(val first: Int, val last: Int, val start: Int, val end: Int)

    val blocks: List<Block> = buildList {
        var index = 0
        while (index < ranges.size) {
            val range = ranges[index]
            if (range == null) {
                index++
                continue
            }
            var last = index
            // An item the note has no range for, as the paragraph opened below the last block, goes with the one before
            while (last + 1 < ranges.size && (ranges[last + 1] == range || ranges[last + 1] == null)) last++
            add(Block(index, last, range.first, max(range.first, range.last + 1)))
            index = last + 1
        }
    }

    // The block that holds this offset, or the next one when it falls between two, or the last
    fun blockAt(offset: Int): Block? = blocks.firstOrNull { it.end > offset || it.start >= offset } ?: blocks.lastOrNull()

    fun blockOfItem(index: Int): Block? = blocks.firstOrNull { index in it.first..it.last }
}

// Where a view is, as the other one reads it: a block, and the share of the way through it
internal class SyncPoint(val block: PaneSources.Block, val share: Float)

// Where a view was when it left the screen: the block of the text at its top, and the share of the
// way through it, for the other view to open there
internal class ScrollAnchor(val bufferId: Long, val text: String, val start: Int, val end: Int, val share: Float)

class ScrollSync {

    var isOn by mutableStateOf(true)

    // The editor, as it last composed. Kept once it leaves the screen, so that the view coming in
    // on a phone opens where the editor was
    internal var editorScroll by mutableStateOf<ScrollState?>(null)
    // The text the editor shows, its tables lined up: offsets of the note go through it
    internal var editorLayout: EditorLayout? = null
    internal var hasEditorLayout by mutableStateOf(false)
    internal var editorBufferId by mutableStateOf(-1L)
    internal var editorText = ""
    internal var editorTextVersion by mutableIntStateOf(0)
    internal var editorCaret by mutableIntStateOf(0)
    internal var editorLayoutVersion by mutableIntStateOf(0)
    internal var isEditorComposed by mutableStateOf(false)

    // The pane, the same way
    internal var paneList by mutableStateOf<LazyListState?>(null)
    internal var paneSources by mutableStateOf<PaneSources?>(null)
    internal var isPaneComposed by mutableStateOf(false)

    // Where each view was as it left the screen
    internal var editorAnchor: ScrollAnchor? = null
    internal var paneAnchor: ScrollAnchor? = null

    // The note offset last edited or focused in each view, for switching views to land on that line
    internal var editorEditedBufferId = -1L
    internal var editorEditedOffset: Int? = null
    internal var paneEditedBufferId = -1L
    internal var paneEditedOffset: Int? = null
    internal var paneEditVersion by mutableIntStateOf(0)
    internal var editorCaretPressVersion by mutableIntStateOf(0)
    internal var paneCursorOffset by mutableStateOf<Int?>(null)
    internal var paneCursorVersion by mutableIntStateOf(0)
    internal var lastSeenPaneCursorSequence: Long? = null
    internal var pendingOpen: SyncSide? = null
    internal var paneRevealOffset: ((Int) -> Boolean)? = null
    internal var onPaneScrolledVisibleRange: ((Long, IntRange) -> Unit)? = null

    // The view the user's hand was last in, what it did there, and the caret and the text before
    // its last press or key
    internal var hand by mutableStateOf<SyncSide?>(null)
    internal var handKind by mutableStateOf<HandKind?>(null)
    internal var caretAtHand = 0
    internal var textVersionAtHand = 0
    internal var editorScrollAtHand: Int? = null
    internal var paneFirstIndexAtHand: Int? = null
    internal var paneFirstOffsetAtHand: Int? = null

    fun openEditorAtOffset(bufferId: Long, offset: Int) {
        paneEditedBufferId = bufferId
        paneEditedOffset = offset
        editorEditedBufferId = bufferId
        editorEditedOffset = offset
        pendingOpen = SyncSide.Editor
        hand = SyncSide.Pane
        paneEditVersion++
    }

    fun onEditorTextPress() {
        onHand(SyncSide.Editor, HandKind.Press, isAStart = true)
        editorCaretPressVersion++
    }

    internal fun onHand(side: SyncSide, kind: HandKind, isAStart: Boolean = true) {
        if (pendingOpen == side && isAStart) {
            pendingOpen = null
        }
        if (side == SyncSide.Pane) {
            editorEditedOffset = null
        }
        if (hand != side) {
            editorScrollAtHand = editorScroll?.value
            paneFirstIndexAtHand = paneList?.firstVisibleItemIndex
            paneFirstOffsetAtHand = paneList?.firstVisibleItemScrollOffset
        }
        if (isAStart && (kind == HandKind.Press || kind == HandKind.Key)) {
            caretAtHand = editorCaret
            textVersionAtHand = editorTextVersion
        }
        hand = side
        handKind = kind
    }

    // The split taken away for the pane alone: when it comes back, the editor and the pane are each
    // where the user left them, and neither opens where the other is
    fun forgetTheHand() {
        hand = null
        handKind = null
        pendingOpen = null
        editorEditedOffset = null
        paneEditedOffset = null
    }

    fun onEditorLayout(result: EditorLayout) {
        val prev = editorLayout
        editorLayout = result
        if (!hasEditorLayout) hasEditorLayout = true
        if (prev == null ||
            prev.noteLength != result.noteLength ||
            prev.layout.lineCount != result.layout.lineCount ||
            prev.layout.size.height != result.layout.size.height
        ) {
            editorLayoutVersion++
        }
    }
}

@Composable
fun rememberScrollSync(isOn: Boolean): ScrollSync {
    val sync = remember { ScrollSync() }
    SideEffect { sync.isOn = isOn }
    return sync
}

// What the sync knows of the editor: its scroller, its note and its caret
@Composable
fun SyncedEditor(sync: ScrollSync, scrollState: ScrollState, bufferId: Long, value: TextFieldValue) {
    SideEffect {
        sync.editorScroll = scrollState
        if (bufferId != sync.editorBufferId) {
            sync.editorBufferId = bufferId
            sync.editorText = value.text
            sync.editorCaret = value.selection.end
            if (sync.editorEditedBufferId != bufferId) {
                sync.editorEditedBufferId = -1L
                sync.editorEditedOffset = null
            }
            if (sync.paneEditedBufferId != bufferId) {
                sync.paneEditedBufferId = -1L
                sync.paneEditedOffset = null
            }
            if (sync.editorAnchor?.bufferId != bufferId) sync.editorAnchor = null
            if (sync.paneAnchor?.bufferId != bufferId) sync.paneAnchor = null
            if (sync.pendingOpen != null &&
                sync.paneEditedBufferId != bufferId &&
                sync.editorEditedBufferId != bufferId &&
                sync.paneAnchor?.bufferId != bufferId &&
                sync.editorAnchor?.bufferId != bufferId
            ) {
                sync.pendingOpen = null
            }
        } else {
            if (value.text != sync.editorText) {
                sync.editorText = value.text
                sync.editorTextVersion++
                if (sync.hand == SyncSide.Editor || (sync.isEditorComposed && !sync.isPaneComposed)) {
                    sync.editorEditedBufferId = bufferId
                    sync.editorEditedOffset = value.selection.end
                    sync.hand = SyncSide.Editor
                }
            }
            if (value.selection.end != sync.editorCaret) {
                sync.editorCaret = value.selection.end
                if (sync.hand == SyncSide.Editor || (sync.isEditorComposed && !sync.isPaneComposed)) {
                    sync.editorEditedBufferId = bufferId
                    sync.editorEditedOffset = value.selection.end
                    sync.hand = SyncSide.Editor
                }
            }
        }
    }
    DisposableEffect(sync, scrollState) {
        sync.isEditorComposed = true
        onDispose {
            sync.editorAnchor = sync.editorAnchorNow()
            sync.isEditorComposed = false
        }
    }
}

// What the sync knows of the pane: its list, and the build its items come from
@Composable
fun SyncedPane(
    sync: ScrollSync,
    listState: LazyListState,
    sources: PaneSources?,
    paneCursor: PaneCursorPlacement? = null,
    onRevealOffset: ((Int) -> Boolean)? = null,
    onPaneScrolledVisibleRange: ((Long, IntRange) -> Unit)? = null,
) {
    SideEffect {
        sync.paneList = listState
        sync.paneSources = sources
        sync.paneRevealOffset = onRevealOffset
        sync.onPaneScrolledVisibleRange = onPaneScrolledVisibleRange
        val seq = paneCursor?.sequence ?: 0L
        val last = sync.lastSeenPaneCursorSequence
        if (last == null) {
            sync.lastSeenPaneCursorSequence = seq
        } else if (paneCursor != null && seq != last) {
            sync.lastSeenPaneCursorSequence = seq
            if (paneCursor.bufferId == sync.editorBufferId) {
                sync.paneCursorOffset = paneCursor.offset
                sync.paneCursorVersion++
                sync.hand = SyncSide.Pane
                sync.handKind = HandKind.Press
            }
        }
    }
    DisposableEffect(sync, listState) {
        sync.isPaneComposed = true
        onDispose {
            sync.paneAnchor = sync.paneAnchorNow()
            sync.isPaneComposed = false
            if (sync.paneRevealOffset === onRevealOffset) sync.paneRevealOffset = null
            if (sync.onPaneScrolledVisibleRange === onPaneScrolledVisibleRange) sync.onPaneScrolledVisibleRange = null
        }
    }
}

// The view this is put on leads once the hand is in it: a wheel, a press, a drag or a key there.
// It only watches: every event goes on to the view as before
fun Modifier.leadsTheScroll(sync: ScrollSync?, side: SyncSide): Modifier = if (sync == null) this else this
    .onPreviewKeyEvent { event ->
        // A key is let go of once its letter is in the text: the text before it is the one to keep
        sync.onHand(side, HandKind.Key, isAStart = event.type != KeyEventType.KeyUp)
        false
    }
    .pointerInput(sync, side) {
        awaitPointerEventScope {
            var pressedAt: Offset? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val position = event.changes.firstOrNull()?.position ?: continue
                when (event.type) {
                    PointerEventType.Scroll -> sync.onHand(side, HandKind.Wheel)
                    PointerEventType.Press -> {
                        pressedAt = position
                        sync.onHand(side, HandKind.Press)
                    }
                    PointerEventType.Move -> {
                        val from = pressedAt
                        if (from != null && event.changes.any { it.pressed }) {
                            val dx = abs(position.x - from.x)
                            val dy = abs(position.y - from.y)
                            if (dy > viewConfiguration.touchSlop && dy >= dx) {
                                pressedAt = null
                                sync.onHand(side, HandKind.Drag)
                            }
                        }
                    }
                    PointerEventType.Release -> pressedAt = null
                }
            }
        }
    }

// Marks a press or drag on a view's scrollbar as a scroll gesture so the other view follows it
fun Modifier.leadsTheScrollbar(sync: ScrollSync?, side: SyncSide): Modifier = if (sync == null) this else this
    .pointerInput(sync, side) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press || event.type == PointerEventType.Move && event.changes.any { it.pressed }) {
                    sync.onHand(side, HandKind.Drag)
                }
            }
        }
    }

// What the follow looks at. Only the leader's place is in it: the follower moving under the sync
// changes nothing here, so it can neither start a follow nor stop the one that moves it
private data class SyncStep(
    val isOn: Boolean,
    val isEditorReady: Boolean,
    val isPaneReady: Boolean,
    val hand: SyncSide?,
    val handKind: HandKind?,
    val bufferId: Long,
    val textVersion: Int,
    val caret: Int,
    val editorLayoutVersion: Int,
    val sources: PaneSources?,
    val paneTotalItems: Int,
    val paneEditVersion: Int,
    val editorCaretPressVersion: Int,
    val paneCursorOffset: Int?,
    val paneCursorVersion: Int,
    val editorScroll: Int?,
    val paneFirstIndex: Int?,
    val paneFirstOffset: Int?,
)

private const val FOLLOW_MILLIS = 220

private fun <T> followSpec() = tween<T>(durationMillis = FOLLOW_MILLIS, easing = FastOutSlowInEasing)

// The job that moves the follower, for as long as the split is on the screen
@Composable
fun ScrollSyncEffect(sync: ScrollSync) {
    LaunchedEffect(sync) {
        var before: SyncStep? = null
        snapshotFlow { sync.step() }.collect { now ->
            val previous = before
            before = now
            try {
                sync.follow(previous, now)
            } catch (e: CancellationException) {
                // The hand took the follower over in the middle of its move: the follow goes on
                currentCoroutineContext().ensureActive()
            } catch (e: IllegalStateException) {
                // A scroller that left the screen while it moved
            }
        }
    }
}

private fun ScrollSync.isEditorReady(): Boolean {
    val scroll = editorScroll ?: return false
    return isEditorComposed && scroll.viewportSize > 0 && hasEditorLayout
}

// The editor's layout, once it is that of the text the editor holds: a letter is in the text a
// moment before it is laid out
private fun ScrollSync.currentLayout(): EditorLayout? =
    editorLayout?.takeIf { it.noteLength == editorText.length }

private fun ScrollSync.isPaneReady(): Boolean {
    val info = paneList?.layoutInfo ?: return false
    // The pane of the Mac's minimalist mode is there, but no wider than nothing
    return isPaneComposed && paneSources != null && info.viewportSize.width > 0 && info.totalItemsCount > 0
}

private fun ScrollSync.step(): SyncStep {
    val leader = hand
    return SyncStep(
        isOn = isOn,
        isEditorReady = isEditorReady(),
        isPaneReady = isPaneReady(),
        hand = leader,
        handKind = handKind,
        bufferId = editorBufferId,
        textVersion = editorTextVersion,
        caret = editorCaret,
        editorLayoutVersion = editorLayoutVersion,
        sources = paneSources,
        paneTotalItems = paneList?.layoutInfo?.totalItemsCount ?: 0,
        paneEditVersion = paneEditVersion,
        editorCaretPressVersion = editorCaretPressVersion,
        paneCursorOffset = paneCursorOffset,
        paneCursorVersion = paneCursorVersion,
        editorScroll = editorScroll?.value?.takeIf { leader == SyncSide.Editor },
        paneFirstIndex = paneList?.firstVisibleItemIndex?.takeIf { leader == SyncSide.Pane },
        paneFirstOffset = paneList?.firstVisibleItemScrollOffset?.takeIf { leader == SyncSide.Pane },
    )
}

private suspend fun ScrollSync.follow(before: SyncStep?, now: SyncStep) {
    if (!now.isOn || before == null) return

    // A view that comes on the screen, as on a phone, opens at the edited line or block the other showed
    if (now.isPaneReady && !before.isPaneReady) {
        if (hand == SyncSide.Editor ||
            (editorEditedOffset != null && editorEditedBufferId == now.bufferId) ||
            (hand == SyncSide.Pane && paneAnchor?.bufferId == now.bufferId)
        ) {
            pendingOpen = SyncSide.Pane
        }
    }
    if (now.isEditorReady && !before.isEditorReady) {
        if ((paneEditedOffset != null && paneEditedBufferId == now.bufferId) ||
            hand == SyncSide.Pane ||
            (hand == SyncSide.Editor && ((editorEditedOffset != null && editorEditedBufferId == now.bufferId) || editorAnchor?.bufferId == now.bufferId))
        ) {
            pendingOpen = SyncSide.Editor
        }
    }

    if (pendingOpen == SyncSide.Pane && now.isPaneReady) {
        if (paneOpensAtTheEditor()) pendingOpen = null
        return
    }
    if (pendingOpen == SyncSide.Editor && now.isEditorReady) {
        if (editorOpensAtThePane()) pendingOpen = null
        return
    }

    // Clear stale edit offset when the user actively scrolls away from it (even when alone)
    if (now.isEditorReady && now.hand == SyncSide.Editor && (now.handKind == HandKind.Wheel || now.handKind == HandKind.Drag)) {
        val previousScroll = if (before.hand == SyncSide.Editor) before.editorScroll else editorScrollAtHand
        if (now.editorScroll != previousScroll) {
            val edited = editorEditedOffset?.takeIf { editorEditedBufferId == now.bufferId }
            val scroll = editorScroll
            val layout = currentLayout()
            if (edited != null && scroll != null && layout != null) {
                val top = layout.topOf(edited)
                val bottom = layout.bottomOf(edited, edited)
                if (bottom < scroll.value || top > scroll.value + scroll.viewportSize) {
                    editorEditedOffset = null
                }
            }
        }
    }
    if (now.isPaneReady && now.hand == SyncSide.Pane && (now.handKind == HandKind.Wheel || now.handKind == HandKind.Drag)) {
        val previousFirstIndex = if (before.hand == SyncSide.Pane) before.paneFirstIndex else paneFirstIndexAtHand
        val previousFirstOffset = if (before.hand == SyncSide.Pane) before.paneFirstOffset else paneFirstOffsetAtHand
        if (now.paneFirstIndex != previousFirstIndex || now.paneFirstOffset != previousFirstOffset) {
            val list = paneList
            val sources = paneSources
            if (list != null && sources != null) {
                var minStart = Int.MAX_VALUE
                var maxEnd = Int.MIN_VALUE
                for (item in list.layoutInfo.visibleItemsInfo) {
                    val block = sources.blockOfItem(item.index) ?: continue
                    if (block.start < minStart) minStart = block.start
                    if (block.end > maxEnd) maxEnd = block.end
                }
                if (minStart <= maxEnd) {
                    onPaneScrolledVisibleRange?.invoke(sources.bufferId, minStart..maxEnd)
                }
            }
        }
    }

    if (!now.isEditorReady || !now.isPaneReady || !before.isEditorReady || !before.isPaneReady) return

    // Split view scrolls independently in both panes; only placing the cursor jumps the other view
    val isPaneCursorPlaced = now.paneCursorVersion != before.paneCursorVersion && now.paneCursorOffset != null
    if (isPaneCursorPlaced) {
        paneCursorIntoEditor(now.paneCursorOffset!!)
        return
    }

    if (now.hand == SyncSide.Editor) {
        val isBuilt = now.sources !== before.sources
        val isCaretMoved = now.caret != before.caret || now.textVersion != before.textVersion
        val isCaretPressed = now.editorCaretPressVersion != before.editorCaretPressVersion
        val isCaretLed = now.handKind == HandKind.Key ||
            (now.handKind == HandKind.Press && (isCaretPressed || now.caret != caretAtHand || now.textVersion != textVersionAtHand))
        if (isCaretLed && (isCaretMoved || isCaretPressed || (isBuilt && (now.textVersion != textVersionAtHand || now.caret != caretAtHand)))) {
            if (isCaretPressed && !isCaretMoved) {
                // Let BasicTextField apply the pointer press to its selection before jumping
                withFrameNanos { }
            }
            caretIntoPane()
        }
    }
}

// The pane's build, if it is of the text the editor shows: offsets of an older text point elsewhere
private fun ScrollSync.currentSources(): PaneSources? =
    paneSources?.takeIf { it.bufferId == editorBufferId && it.text == editorText && it.blocks.isNotEmpty() }

private suspend fun ScrollSync.paneFollowsEditor(animate: Boolean) {
    val scroll = editorScroll ?: return
    val layout = currentLayout() ?: return
    val list = paneList ?: return
    val sources = currentSources() ?: return
    // An editor that shows its whole text is nowhere in it: it has no place to lead the pane to, which
    // stays where it is. A short text beside a long pane (a graph, pictures) sent the pane to its top
    if (scroll.maxValue == 0) return
    // At the end of the note in the editor, the pane shows the end too
    if (!scroll.canScrollForward && scroll.value > 0) return list.followToTheEnd(animate)
    val point = editorPoint(layout, scroll.value.toFloat(), sources)
    val (index, share) = point.itemAndShare()
    list.followTo(index, share, animate)
}

private suspend fun ScrollSync.editorFollowsPane(animate: Boolean) {
    val scroll = editorScroll ?: return
    val layout = currentLayout() ?: return
    val list = paneList ?: return
    val sources = currentSources() ?: return
    // The same for a pane that shows its whole note
    if (!list.canScrollForward && !list.canScrollBackward) return
    if (!list.canScrollForward && (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0)) {
        return scroll.followTo(scroll.maxValue, animate)
    }
    val point = panePoint(list, sources) ?: return
    val top = layout.topOf(point.block.start)
    val bottom = layout.bottomOf(point.block.end - 1, point.block.start)
    scroll.followTo((top + point.share * (bottom - top)).toInt(), animate)
}

private fun ScrollSync.editorAnchorNow(): ScrollAnchor? {
    val scroll = editorScroll ?: return null
    val layout = currentLayout() ?: return null
    val sources = currentSources()
    if (sources == null) {
        // No build of this text: the line at the top stands for its block
        val start = layout.lineStart(layout.layout.getLineForVerticalPosition(scroll.value.toFloat()))
        return ScrollAnchor(editorBufferId, editorText, start, start, 0f)
    }
    val point = editorPoint(layout, scroll.value.toFloat(), sources)
    return ScrollAnchor(editorBufferId, editorText, point.block.start, point.block.end, point.share)
}

private fun ScrollSync.paneAnchorNow(): ScrollAnchor? {
    val list = paneList ?: return null
    val sources = paneSources ?: return null
    val point = panePoint(list, sources) ?: return null
    return ScrollAnchor(sources.bufferId, sources.text, point.block.start, point.block.end, point.share)
}

// The pane comes on the screen: it opens at the editor's edited line or block, the editor still there or gone
private suspend fun ScrollSync.paneOpensAtTheEditor(): Boolean {
    val list = paneList ?: return false
    val sources = currentSources() ?: return false
    if (list.layoutInfo.totalItemsCount != sources.itemCount) return false
    // Let CompositionScreen's initial note-switch scrollToItem(0) settle on the first frame
    withFrameNanos { }
    if (currentSources() !== sources) return false

    val edited = editorEditedOffset?.takeIf { editorEditedBufferId == sources.bufferId }
    if (edited != null && hand != SyncSide.Pane) {
        if (paneRevealOffset?.invoke(edited) == true) {
            withFrameNanos { }
        }
        val block = sources.blockAt(edited) ?: return true
        val clamped = edited.coerceIn(block.start, block.end)
        val lineBefore = (block.start until clamped).count { sources.text[it] == '\n' }
        val blockEndTrimmed = if (block.end > block.start && sources.text[block.end - 1] == '\n') block.end - 1 else block.end
        val totalLines = (block.start until blockEndTrimmed).count { sources.text[it] == '\n' } + 1
        val share = if (totalLines <= 1) 0f else (lineBefore.toFloat() / totalLines).coerceIn(0f, 1f)
        val (index, itemShare) = SyncPoint(block, share).itemAndShare()
        if (block === sources.blocks.last() && lineBefore >= totalLines - 1) {
            list.followToTheEnd(animate = false)
        } else {
            list.followTo(index, itemShare, animate = false)
        }
        return true
    }

    if (hand == SyncSide.Pane) {
        val anchor = paneAnchor?.takeIf { it.bufferId == sources.bufferId } ?: return true
        val block = sources.blockAt(anchor.start.coerceIn(0, sources.text.length)) ?: return true
        val share = if (block.start == anchor.start && block.end == anchor.end) anchor.share else 0f
        val (index, itemShare) = SyncPoint(block, share).itemAndShare()
        list.followTo(index, itemShare, animate = false)
        return true
    }

    if (isEditorComposed) {
        paneFollowsEditor(animate = false)
        return true
    }
    val anchor = editorAnchor?.takeIf { it.bufferId == sources.bufferId } ?: return true
    val block = sources.blockAt(anchor.start.coerceIn(0, sources.text.length)) ?: return true
    val share = if (block.start == anchor.start && block.end == anchor.end) anchor.share else 0f
    val (index, itemShare) = SyncPoint(block, share).itemAndShare()
    list.followTo(index, itemShare, animate = false)
    return true
}

// The editor comes on the screen: it brings its caret into view by itself after each of its first
// layouts (its line numbers widen it once), then it opens at the pane's edited line or block
private suspend fun ScrollSync.editorOpensAtThePane(): Boolean {
    val scroll = editorScroll ?: return false
    var isSettled = false
    var tries = 0
    while (!isSettled && tries++ < 10) {
        val layoutVersion = editorLayoutVersion
        repeat(2) { withFrameNanos { } }
        snapshotFlow { scroll.isScrollInProgress }.first { !it }
        isSettled = editorLayoutVersion == layoutVersion
    }
    val layout = currentLayout() ?: return false

    val edited = paneEditedOffset?.takeIf { paneEditedBufferId == editorBufferId }
    if (edited != null) {
        paneEditedOffset = null
        scroll.followTo((layout.topOf(edited) - 50f).toInt().coerceAtLeast(0), animate = false)
        return true
    }

    if (hand == SyncSide.Editor) {
        val editorEdited = editorEditedOffset?.takeIf { editorEditedBufferId == editorBufferId }
        if (editorEdited != null) {
            scroll.followTo((layout.topOf(editorEdited) - 50f).toInt().coerceAtLeast(0), animate = false)
            return true
        }
        val anchor = editorAnchor?.takeIf { it.bufferId == editorBufferId } ?: return true
        val top = layout.topOf(anchor.start.coerceIn(0, layout.noteLength))
        val bottom = layout.bottomOf((anchor.end - 1).coerceIn(0, layout.noteLength), anchor.start.coerceIn(0, layout.noteLength))
        scroll.followTo((top + anchor.share * (bottom - top)).toInt(), animate = false)
        return true
    }

    if (isPaneComposed && currentSources() != null) {
        editorFollowsPane(animate = false)
        return true
    }
    val anchor = paneAnchor?.takeIf { it.bufferId == editorBufferId } ?: return true
    val top = layout.topOf(anchor.start.coerceIn(0, layout.noteLength))
    val bottom = layout.bottomOf((anchor.end - 1).coerceIn(0, layout.noteLength), anchor.start.coerceIn(0, layout.noteLength))
    scroll.followTo((top + anchor.share * (bottom - top)).toInt(), animate = false)
    return true
}

// Placing the cursor in the pane jumps the editor directly to that line if it is off-screen
private suspend fun ScrollSync.paneCursorIntoEditor(offset: Int) {
    val scroll = editorScroll ?: return
    val layout = currentLayout() ?: return
    if (scroll.maxValue == 0) return
    val top = layout.topOf(offset)
    val bottom = layout.bottomOf(offset, offset)
    val viewTop = scroll.value.toFloat()
    val viewBottom = viewTop + scroll.viewportSize.toFloat()
    if (top >= viewTop && bottom <= viewBottom) return
    val target = (top - scroll.viewportSize * 0.25f).toInt().coerceIn(0, scroll.maxValue)
    scroll.scrollTo(target)
}

// A click, an arrow key, a search or a letter typed: jump the pane directly to the caret's block
// or row inside a tall block. A letter typed at the end of the last block shows the end of the note
private suspend fun ScrollSync.caretIntoPane() {
    val list = paneList ?: return
    val sources = currentSources() ?: return
    if (paneRevealOffset?.invoke(editorCaret) == true) {
        withFrameNanos { }
    }
    val activeSources = currentSources() ?: sources
    val block = activeSources.blockAt(editorCaret) ?: return
    val clamped = editorCaret.coerceIn(block.start, block.end)
    val lineBefore = (block.start until clamped).count { activeSources.text[it] == '\n' }
    val blockEndTrimmed = if (block.end > block.start && activeSources.text[block.end - 1] == '\n') block.end - 1 else block.end
    val totalLines = (block.start until blockEndTrimmed).count { activeSources.text[it] == '\n' } + 1
    val isTyping = editorTextVersion != textVersionAtHand
    if (isTyping && block === activeSources.blocks.last() && lineBefore >= totalLines - 1) {
        return list.followToTheEnd(animate = false)
    }
    list.jumpToOffsetInPane(block, lineBefore, totalLines)
}

private suspend fun LazyListState.jumpToOffsetInPane(
    block: PaneSources.Block,
    lineBefore: Int,
    totalLines: Int,
) {
    val shareTop = if (totalLines <= 1) 0f else (lineBefore.toFloat() / totalLines).coerceIn(0f, 1f)
    val shareBottom = if (totalLines <= 1) 1f else ((lineBefore + 1).toFloat() / totalLines).coerceIn(0f, 1f)
    val (index, itemShare) = SyncPoint(block, shareTop).itemAndShare()
    val (_, itemShareBottom) = SyncPoint(block, shareBottom).itemAndShare()
    val info = layoutInfo
    val viewportBottom = (info.viewportEndOffset - info.afterContentPadding).coerceAtLeast(1)
    val shown = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (shown != null) {
        if (shown.size <= viewportBottom) {
            if (shown.offset >= 0 && shown.offset + shown.size <= viewportBottom) return
            scrollBy(shown.offset - viewportBottom * 0.2f)
        } else {
            val targetTop = shown.offset + itemShare * shown.size
            val targetBottom = shown.offset + maxOf(itemShareBottom, itemShare + 1f / totalLines) * shown.size
            if (targetTop >= 0f && targetBottom <= viewportBottom) return
            scrollBy(targetTop - viewportBottom * 0.25f)
        }
        return
    }
    // Off-screen: instant jump avoids composing every heavy intermediate item
    scrollToItem(index)
    val landed = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val nowViewportBottom = (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding).coerceAtLeast(1)
    if (landed.size > nowViewportBottom) {
        val targetTop = landed.offset + itemShare * landed.size
        scrollBy(targetTop - nowViewportBottom * 0.25f)
    } else {
        scrollBy(landed.offset - nowViewportBottom * 0.15f)
    }
}

internal suspend fun LazyListState.bringMatchIntoPane(sources: PaneSources, offset: Int) {
    val block = sources.blockAt(offset) ?: return
    val info = layoutInfo
    val viewportBottom = (info.viewportEndOffset - info.afterContentPadding).coerceAtLeast(1)
    val isBlockVisible = info.visibleItemsInfo.any { item ->
        item.index in block.first..block.last && item.offset >= 0 && item.offset + item.size <= viewportBottom
    }
    if (isBlockVisible) return

    val clamped = offset.coerceIn(block.start, block.end)
    val lineBefore = (block.start until clamped).count { sources.text[it] == '\n' }
    val blockEndTrimmed = if (block.end > block.start && sources.text[block.end - 1] == '\n') block.end - 1 else block.end
    val totalLines = (block.start until blockEndTrimmed).count { sources.text[it] == '\n' } + 1
    val shareTop = if (totalLines <= 1) 0f else lineBefore.toFloat() / totalLines
    val shareBottom = if (totalLines <= 1) 1f else (lineBefore + 1).toFloat() / totalLines
    val (index, itemShare) = SyncPoint(block, shareTop).itemAndShare()
    val (_, itemShareBottom) = SyncPoint(block, shareBottom).itemAndShare()

    var shown = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (shown == null) {
        animateScrollToItem(index)
        shown = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    }
    val nowViewportBottom = (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding).coerceAtLeast(1)
    if (shown.size <= nowViewportBottom) {
        if (shown.offset < 0 || shown.offset + shown.size > nowViewportBottom) {
            animateScrollToItem(index)
        }
        return
    }
    val matchTop = shown.offset + itemShare * shown.size
    val matchBottom = shown.offset + maxOf(itemShareBottom, itemShare + 1f / totalLines) * shown.size
    if (matchTop < 0f || matchBottom > nowViewportBottom) {
        moveBy(matchTop, animate = true)
    }
}

// The block at the top of the editor, and how far the editor is through it
internal fun editorPoint(layout: EditorLayout, y: Float, sources: PaneSources): SyncPoint {
    val line = layout.layout.getLineForVerticalPosition(y)
    val offset = layout.lineStart(line)
    val block = sources.blockAt(offset)!!
    val top = layout.topOf(block.start)
    val bottom = layout.bottomOf(block.end - 1, block.start)
    val share = if (bottom > top) ((y - top) / (bottom - top)).coerceIn(0f, 1f) else 0f
    return SyncPoint(block, share)
}

// The block at the top of the pane, and how far the pane is through it. Its parts each take an
// equal share: the pane knows the size of the items it shows only
internal fun panePoint(list: LazyListState, sources: PaneSources): SyncPoint? {
    val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.offset + it.size > 0 } ?: return null
    val block = sources.blockOfItem(item.index) ?: sources.blocks.lastOrNull { it.last < item.index } ?: return null
    val itemShare = if (item.size > 0) (-item.offset.toFloat() / item.size).coerceIn(0f, 1f) else 0f
    val parts = block.last - block.first + 1
    val share = ((item.index.coerceIn(block.first, block.last) - block.first) + itemShare) / parts
    return SyncPoint(block, share.coerceIn(0f, 1f))
}

// The item of the block at that share, and the share of the way through that item
internal fun SyncPoint.itemAndShare(): Pair<Int, Float> {
    val parts = block.last - block.first + 1
    val at = share * parts
    val part = floor(at).toInt().coerceIn(0, parts - 1)
    return block.first + part to (at - part).coerceIn(0f, 1f)
}

private fun EditorLayout.topOf(offset: Int): Float =
    layout.getLineTop(lineForOffset(offset.coerceIn(0, noteLength)))

private fun EditorLayout.bottomOf(offset: Int, atLeast: Int): Float =
    layout.getLineBottom(lineForOffset(max(offset, atLeast).coerceIn(0, noteLength)))

// A step a frame follows the leader as it goes; a jump of half the view or more is a short animation
private suspend fun LazyListState.followTo(index: Int, share: Float, animate: Boolean) {
    val shown = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (shown == null) {
        // Far away: there at once, then into it by its size, which the list knows only now
        scrollToItem(index)
        val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
        if (share * item.size >= 1f) scrollBy(share * item.size)
        return
    }
    moveBy(shown.offset + share * shown.size, animate)
}

private suspend fun LazyListState.followToTheEnd(animate: Boolean) {
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull()
    if (last == null || last.index != info.totalItemsCount - 1) return scrollToItem(info.totalItemsCount - 1)
    moveBy((last.offset + last.size + info.afterContentPadding - info.viewportEndOffset).toFloat(), animate)
}

private suspend fun LazyListState.moveBy(delta: Float, animate: Boolean) {
    if (abs(delta) < 1f) return
    if (animate && abs(delta) >= layoutInfo.viewportSize.height / 2f) animateScrollBy(delta, followSpec()) else scrollBy(delta)
}

private suspend fun ScrollState.followTo(target: Int, animate: Boolean) {
    val to = target.coerceIn(0, maxValue)
    if (abs(to - value) < 1) return
    if (animate && abs(to - value) >= viewportSize / 2) animateScrollTo(to, followSpec()) else scrollTo(to)
}
