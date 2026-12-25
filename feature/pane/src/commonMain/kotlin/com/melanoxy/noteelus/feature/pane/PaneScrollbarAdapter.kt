package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.core.designsystem.scroller.DraggableScrollbarAdapter
import com.melanoxy.noteelus.core.designsystem.scroller.ScrollbarAdapter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Stable [ScrollbarAdapter] for the Pretty view's heterogeneous [LazyColumn].
 *
 * Compose's default `LazyListScrollbarAdapter` estimates total content height as
 * `averageVisibleItemSize * totalItemsCount`, which causes the thumb to grow, shrink, and jump
 * wildly whenever tall blocks (tables, graphs, maps, galleries) enter or leave a viewport full
 * of short paragraphs and empty lines.
 *
 * Instead, this adapter caches every item's real measured pixel height by [CompositionItem.key],
 * uses deterministic per-block estimates for not-yet-measured items, and freezes the height table
 * while the user is actively dragging the thumb so the thumb never changes size or fights the cursor.
 */
@Composable
internal fun rememberPaneScrollbarAdapter(
    scrollState: LazyListState,
    items: List<CompositionItem>,
    bufferId: Long?,
    lineSpacing: Float,
): ScrollbarAdapter {
    val density = LocalDensity.current.density
    val adapter = remember(scrollState) { PaneScrollbarAdapter(scrollState) }
    SideEffect {
        adapter.update(items = items, bufferId = bufferId, density = density, lineSpacing = lineSpacing)
    }
    LaunchedEffect(adapter, scrollState) {
        snapshotFlow {
            val info = scrollState.layoutInfo
            info.viewportSize.width to info.visibleItemsInfo
        }.collect { (width, visible) ->
            adapter.recordMeasured(visible, width)
        }
    }
    return adapter
}

private class DragHeightSnapshot(
    val prefixSum: IntArray,
    val heights: IntArray,
    val spacing: Int,
    val viewportSize: Double,
    val contentSize: Double,
) {
    val count: Int get() = heights.size
    val maxScrollOffset: Double get() = (contentSize - viewportSize).coerceAtLeast(0.0)
}

// The content's size and the heights before the first item shown, with all they were summed from.
// The thumb's size, its place and its range each ask for them, some ten times in a frame, and each
// sum is a pass over the items of the note: one layout of one note sums them once
private class KeptContentSize {
    private var info: LazyListLayoutInfo? = null
    private var items: List<CompositionItem>? = null
    private var version = -1
    private var isScrollable = false
    private var density = 0f
    private var lineSpacing = 0f
    private var viewportWidth = 0
    var contentSize = 0.0
        private set
    // Not a number until it is summed, and the first item it was summed up to
    var beforeFirst = Double.NaN
    var beforeFirstIndex = -1

    fun isOf(
        info: LazyListLayoutInfo, items: List<CompositionItem>, version: Int, isScrollable: Boolean,
        density: Float, lineSpacing: Float, viewportWidth: Int,
    ): Boolean = info === this.info && items === this.items && version == this.version &&
        isScrollable == this.isScrollable && density == this.density && lineSpacing == this.lineSpacing &&
        viewportWidth == this.viewportWidth

    fun keep(
        info: LazyListLayoutInfo, items: List<CompositionItem>, version: Int, isScrollable: Boolean,
        density: Float, lineSpacing: Float, viewportWidth: Int, contentSize: Double,
    ) {
        this.info = info
        this.items = items
        this.version = version
        this.isScrollable = isScrollable
        this.density = density
        this.lineSpacing = lineSpacing
        this.viewportWidth = viewportWidth
        this.contentSize = contentSize
        beforeFirst = Double.NaN
    }
}

internal class PaneScrollbarAdapter(
    private val scrollState: LazyListState,
) : ScrollbarAdapter, DraggableScrollbarAdapter {

    private var items: List<CompositionItem> = emptyList()
    private var density: Float = 1f
    private var lineSpacing: Float = 1f
    private var lastBufferId: Long? = null
    private var lastLineSpacing: Float = -1f
    private var lastViewportWidth: Int = 0

    private val measuredHeights = HashMap<String, Int>()
    private var heightCacheVersion by mutableIntStateOf(0)
    private var dragSnapshot: DragHeightSnapshot? = null
    private val kept = KeptContentSize()

    fun update(items: List<CompositionItem>, bufferId: Long?, density: Float, lineSpacing: Float) {
        this.items = items
        this.density = density
        this.lineSpacing = lineSpacing

        val resetNeeded = (bufferId != null && bufferId != lastBufferId) ||
            (lastLineSpacing > 0f && abs(lineSpacing - lastLineSpacing) > 0.001f)
        if (resetNeeded) {
            measuredHeights.clear()
            heightCacheVersion++
        } else if (measuredHeights.size > items.size * 2 + 32) {
            val activeKeys = HashSet<String>(items.size)
            for (i in items.indices) activeKeys.add(items[i].key)
            if (measuredHeights.keys.retainAll(activeKeys)) {
                heightCacheVersion++
            }
        }
        lastBufferId = bufferId
        lastLineSpacing = lineSpacing
    }

    fun recordMeasured(visible: List<LazyListItemInfo>, viewportWidth: Int) {
        if (dragSnapshot != null) return
        var changed = false
        if (viewportWidth > 0 && lastViewportWidth > 0 && abs(viewportWidth - lastViewportWidth) > 2) {
            measuredHeights.clear()
            changed = true
        }
        if (viewportWidth > 0) {
            lastViewportWidth = viewportWidth
        }
        for (i in visible.indices) {
            val info = visible[i]
            val key = info.key as? String ?: continue
            val size = info.size
            if (size > 0 && measuredHeights[key] != size) {
                measuredHeights[key] = size
                changed = true
            }
        }
        if (changed) {
            heightCacheVersion++
        }
    }

    override fun onDragStarted() {
        val info = scrollState.layoutInfo
        val count = info.totalItemsCount.coerceAtMost(items.size)
        val viewport = info.viewportSize.height.toDouble()
        if (count <= 0 || viewport <= 0.0) {
            dragSnapshot = null
            return
        }
        val visible = info.visibleItemsInfo
        val width = info.viewportSize.width.takeIf { it > 0 } ?: lastViewportWidth
        val spacing = info.mainAxisItemSpacing
        val heights = IntArray(count)
        val prefixSum = IntArray(count + 1)
        var sum = 0
        for (i in 0 until count) {
            prefixSum[i] = sum
            val h = itemHeightPx(i, visible, width)
            heights[i] = h
            sum += h + if (i < count - 1) spacing else 0
        }
        prefixSum[count] = sum
        val rawContent = info.beforeContentPadding.toDouble() + sum.toDouble() + info.afterContentPadding.toDouble()
        val scrollable = scrollState.canScrollBackward || scrollState.canScrollForward
        val content = if (scrollable) rawContent.coerceAtLeast(viewport + 1.0) else viewport
        dragSnapshot = DragHeightSnapshot(
            prefixSum = prefixSum,
            heights = heights,
            spacing = spacing,
            viewportSize = viewport,
            contentSize = content,
        )
    }

    override fun onDragEnded() {
        dragSnapshot = null
        val info = scrollState.layoutInfo
        recordMeasured(info.visibleItemsInfo, info.viewportSize.width)
    }

    override val viewportSize: Double
        get() = dragSnapshot?.viewportSize ?: scrollState.layoutInfo.viewportSize.height.toDouble()

    override val contentSize: Double
        get() {
            dragSnapshot?.let { return it.contentSize }
            // Read first, the kept height or not: what reads it hears of cached heights that
            // change outside a drag, of a new layout and of an end reached
            val version = heightCacheVersion
            val info = scrollState.layoutInfo
            val isScrollable = scrollState.canScrollBackward || scrollState.canScrollForward
            if (kept.isOf(info, items, version, isScrollable, density, lineSpacing, lastViewportWidth)) return kept.contentSize
            val content = contentSizeOf(info, isScrollable)
            kept.keep(info, items, version, isScrollable, density, lineSpacing, lastViewportWidth, content)
            return content
        }

    private fun contentSizeOf(info: LazyListLayoutInfo, isScrollable: Boolean): Double {
        val viewport = info.viewportSize.height.toDouble()
        if (viewport <= 0.0) return 0.0
        if (!isScrollable) return viewport

        val count = info.totalItemsCount.coerceAtMost(items.size)
        if (count <= 0) return viewport

        val visible = info.visibleItemsInfo
        val width = info.viewportSize.width.takeIf { it > 0 } ?: lastViewportWidth
        var total = info.beforeContentPadding.toDouble() + info.afterContentPadding.toDouble()
        if (count > 1) total += info.mainAxisItemSpacing.toDouble() * (count - 1)
        for (i in 0 until count) {
            total += itemHeightPx(i, visible, width).toDouble()
        }
        return total.coerceAtLeast(viewport + 1.0)
    }

    override val scrollOffset: Double
        get() {
            val snap = dragSnapshot
            val info = scrollState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return 0.0

            val viewport = snap?.viewportSize ?: info.viewportSize.height.toDouble()
            val content = snap?.contentSize ?: contentSize
            val maxOffset = (content - viewport).coerceAtLeast(0.0)
            if (maxOffset <= 0.0 || !scrollState.canScrollBackward) return 0.0
            if (!scrollState.canScrollForward) return maxOffset

            val first = visible[0]
            val beforeFirst = if (snap != null) {
                val idx = first.index.coerceIn(0, snap.count)
                snap.prefixSum[idx].toDouble()
            } else {
                // The content's size, asked just above, kept what this layout is: the heights
                // before its first item are summed once for it too
                if (kept.beforeFirst.isNaN() || kept.beforeFirstIndex != first.index) {
                    val count = info.totalItemsCount.coerceAtMost(items.size)
                    val width = info.viewportSize.width.takeIf { it > 0 } ?: lastViewportWidth
                    val spacing = info.mainAxisItemSpacing
                    var acc = 0.0
                    val limit = first.index.coerceAtMost(count)
                    for (i in 0 until limit) {
                        acc += itemHeightPx(i, visible, width).toDouble() + spacing.toDouble()
                    }
                    kept.beforeFirst = acc
                    kept.beforeFirstIndex = first.index
                }
                kept.beforeFirst
            }
            return (beforeFirst - first.offset.toDouble()).coerceIn(0.0, maxOffset)
        }

    override suspend fun scrollTo(scrollOffset: Double) {
        val snap = dragSnapshot
        val info = scrollState.layoutInfo
        val count = snap?.count ?: info.totalItemsCount.coerceAtMost(items.size)
        if (count <= 0) return

        val viewport = snap?.viewportSize ?: info.viewportSize.height.toDouble()
        val content = snap?.contentSize ?: contentSize
        val maxOffset = (content - viewport).coerceAtLeast(0.0)
        val clamped = scrollOffset.coerceIn(0.0, maxOffset)

        if (clamped <= 0.5) {
            scrollState.scrollToItem(0, 0)
            return
        }
        if (maxOffset > 0.0 && clamped >= maxOffset - 0.5) {
            scrollToTheVeryEnd(count)
            return
        }

        // For track-click page jumps (outside an active drag), scrolling by exact pixel delta keeps
        // viewport paging crisp regardless of unseen item estimates.
        if (snap == null) {
            val current = this.scrollOffset
            val delta = clamped - current
            if (abs(delta) <= viewport * 1.05) {
                scrollState.scrollBy(delta.toFloat())
                return
            }
        }

        if (snap != null) {
            val targetIdx = findIndex(snap.prefixSum, snap.count, clamped.roundToInt())
            val itemOffset = (clamped.roundToInt() - snap.prefixSum[targetIdx]).coerceAtLeast(0)
            scrollState.scrollToItem(targetIdx, itemOffset)
        } else {
            val visible = info.visibleItemsInfo
            val width = info.viewportSize.width.takeIf { it > 0 } ?: lastViewportWidth
            val spacing = info.mainAxisItemSpacing
            var acc = 0.0
            for (i in 0 until count) {
                val h = itemHeightPx(i, visible, width).toDouble()
                val step = h + if (i < count - 1) spacing.toDouble() else 0.0
                if (acc + step > clamped || i == count - 1) {
                    val itemOffset = (clamped - acc).roundToInt().coerceAtLeast(0)
                    scrollState.scrollToItem(i, itemOffset)
                    return
                }
                acc += step
            }
        }
    }

    private suspend fun scrollToTheVeryEnd(count: Int) {
        scrollState.scrollToItem(count - 1, 0)
        val info = scrollState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull { it.index == count - 1 } ?: return
        val remaining = (last.offset + last.size + info.afterContentPadding - info.viewportEndOffset).toFloat()
        if (remaining > 0.5f) {
            scrollState.scrollBy(remaining)
        }
    }

    private fun findIndex(prefixSum: IntArray, count: Int, targetPx: Int): Int {
        var lo = 0
        var hi = count - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (prefixSum[mid] <= targetPx) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun itemHeightPx(index: Int, visible: List<LazyListItemInfo>, viewportWidthPx: Int): Int {
        visibleHeightAt(visible, index)?.let { return it }
        val item = items.getOrNull(index) ?: return (32f * density).roundToInt().coerceAtLeast(1)
        measuredHeights[item.key]?.let { return it }
        return estimateItemHeightPx(item, viewportWidthPx, density, lineSpacing)
    }

    private fun visibleHeightAt(visible: List<LazyListItemInfo>, index: Int): Int? {
        if (visible.isEmpty()) return null
        val pos = index - visible[0].index
        if (pos in visible.indices && visible[pos].index == index) {
            return visible[pos].size
        }
        for (i in visible.indices) {
            if (visible[i].index == index) return visible[i].size
        }
        return null
    }
}

private fun estimateItemHeightPx(
    item: CompositionItem,
    viewportWidthPx: Int,
    density: Float,
    lineSpacing: Float,
): Int {
    val contentWidthDp = if (viewportWidthPx > 0 && density > 0f) {
        (viewportWidthPx / density - 32f).coerceAtLeast(160f)
    } else {
        480f
    }
    val dp = estimateItemHeightDp(item, contentWidthDp, lineSpacing)
    return (dp * density).roundToInt().coerceAtLeast(1)
}

private fun estimateItemHeightDp(
    item: CompositionItem,
    contentWidthDp: Float,
    lineSpacing: Float,
): Float {
    val charsPerLine = (contentWidthDp / 7.5f).coerceAtLeast(18f)
    val baseLineDp = 17f * lineSpacing
    return when (item) {
        is CompositionItem.Title -> {
            val fontSp = item.uiState.size.textSizeInSp.value
            val titleChars = (contentWidthDp / (fontSp * 0.56f)).coerceAtLeast(8f)
            val lines = estimateWrappedLines(item.uiState.title.text, titleChars)
            lines * fontSp * 1.32f + 8f
        }
        is CompositionItem.Text -> {
            if (item.isEmptyLine) baseLineDp
            else estimateWrappedLines(item.text.text, charsPerLine) * baseLineDp
        }
        is CompositionItem.Divider -> 18f
        is CompositionItem.Quote -> {
            estimateWrappedLines(item.quote.text, (charsPerLine - 4f).coerceAtLeast(14f)) * baseLineDp + 16f
        }
        is CompositionItem.Callout -> {
            val titleDp = if (item.title != null) 24f else 0f
            val bodyDp = estimateWrappedLines(item.text.text, (charsPerLine - 6f).coerceAtLeast(14f)) * baseLineDp
            titleDp + bodyDp + 28f
        }
        is CompositionItem.ItemList -> {
            var sum = 0f
            for (entry in item.uiState.items) {
                val entryChars = (charsPerLine - 4f - entry.level * 2.5f).coerceAtLeast(12f)
                sum += estimateWrappedLines(entry.text.text, entryChars) * (baseLineDp + 2f) + 4f
            }
            sum.coerceAtLeast(baseLineDp)
        }
        is CompositionItem.Table -> {
            val captionDp = if (item.uiState.caption != null) 24f else 0f
            val rowDp = if (item.uiState.cellImages.isNotEmpty()) 104f else 34f
            captionDp + (item.uiState.rows.size + 1) * rowDp + 16f
        }
        is CompositionItem.Code -> {
            val lines = item.code.text.count { it == '\n' } + 1
            lines * 18f + 32f
        }
        is CompositionItem.Graph -> 280f
        is CompositionItem.Map -> 320f
        is CompositionItem.Whiteboard -> item.uiState.heightDp.toFloat()
        is CompositionItem.Attachment -> when (item.uiState.kind) {
            NoteeAttachmentKind.Gallery, NoteeAttachmentKind.Video -> 260f
            NoteeAttachmentKind.OnlineOnly -> when {
                item.uiState.files.any { FileType.fromExtension(it.name.substringAfterLast('.', "")) == FileType.VIDEO } -> 260f
                item.uiState.files.any { FileType.fromExtension(it.name.substringAfterLast('.', "")) == FileType.AUDIO } -> 138f
                else -> 56f
            }
            NoteeAttachmentKind.Audio -> 148f
            NoteeAttachmentKind.Pdf, NoteeAttachmentKind.Comic -> 156f
            NoteeAttachmentKind.File, NoteeAttachmentKind.Missing, NoteeAttachmentKind.Importing -> 56f
        }
        is CompositionItem.Details -> {
            val header = 40f
            if (!item.isOpen) header
            else header + item.items.sumOf { (estimateItemHeightDp(it, contentWidthDp - 16f, lineSpacing) + 8f).toDouble() }.toFloat()
        }
        is CompositionItem.Frame -> {
            32f + item.items.sumOf { (estimateItemHeightDp(it, contentWidthDp - 16f, lineSpacing) + 8f).toDouble() }.toFloat()
        }
        is CompositionItem.WebClip -> {
            72f + item.items.sumOf { (estimateItemHeightDp(it, contentWidthDp - 16f, lineSpacing) + 8f).toDouble() }.toFloat()
        }
        is CompositionItem.Variable,
        is CompositionItem.NoteLink,
        is CompositionItem.Api,
        is CompositionItem.Banner,
        is CompositionItem.Unknown,
        is CompositionItem.Error -> 48f
    }
}

private fun estimateWrappedLines(text: String, charsPerLine: Float): Int {
    if (text.isEmpty()) return 1
    var lines = 0
    var start = 0
    while (start <= text.length) {
        val nl = text.indexOf('\n', start)
        val end = if (nl < 0) text.length else nl
        val len = end - start
        lines += if (len == 0) 1 else ceil(len / charsPerLine).toInt().coerceAtLeast(1)
        if (nl < 0) break
        start = nl + 1
    }
    return lines.coerceAtLeast(1)
}
