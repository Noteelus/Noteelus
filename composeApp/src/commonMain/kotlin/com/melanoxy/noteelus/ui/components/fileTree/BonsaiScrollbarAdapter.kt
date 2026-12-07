package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.scroller.DraggableScrollbarAdapter
import com.melanoxy.noteelus.ui.components.scroller.ScrollbarAdapter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Exact, drag-stable [ScrollbarAdapter] for [Bonsai]'s heterogeneous [androidx.compose.foundation.lazy.LazyColumn].
 *
 * Compose's default `LazyListScrollbarAdapter` estimates total content height as
 * `averageVisibleItemSize * totalItemsCount`, which drifts whenever taller containers leave the top
 * of the viewport while shorter note rows remain visible. This adapter sums per-node deterministic
 * heights from [BonsaiStyle] (refined with live/cached measurements matching the same expected
 * height) and freezes the height table during active thumb drags.
 */
@Composable
internal fun <T> rememberBonsaiScrollbarAdapter(
    scrollState: LazyListState,
    nodes: List<Node<T>>,
    style: BonsaiStyle<T>,
): ScrollbarAdapter {
    val density = LocalDensity.current.density
    val adapter = remember(scrollState) { BonsaiScrollbarAdapter<T>(scrollState) }
    SideEffect {
        adapter.update(nodes = nodes, style = style, density = density)
    }
    LaunchedEffect(adapter, scrollState) {
        snapshotFlow { scrollState.layoutInfo.visibleItemsInfo }
            .collect { visible -> adapter.recordMeasured(visible) }
    }
    return adapter
}

internal fun <T> bonsaiExpectedRowHeightDp(style: BonsaiStyle<T>, index: Int, node: Node<T>): Dp =
    style.nodeRowHeightFor(node) + style.nodeTopSpacing(index, node) + 2.dp

internal fun computeBonsaiContentSize(
    heights: IntArray,
    spacing: Int,
    beforePadding: Int,
    afterPadding: Int,
    viewport: Double,
    scrollable: Boolean,
): Double {
    if (viewport <= 0.0) return 0.0
    if (!scrollable) return viewport
    val count = heights.size
    if (count <= 0) return viewport
    var total = beforePadding.toDouble() + afterPadding.toDouble()
    if (count > 1) total += spacing.toDouble() * (count - 1)
    for (i in 0 until count) {
        total += heights[i].toDouble()
    }
    return total.coerceAtLeast(viewport + 1.0)
}

internal fun computeBonsaiScrollOffset(
    heights: IntArray,
    spacing: Int,
    firstVisibleIndex: Int,
    firstVisibleOffset: Int,
    viewport: Double,
    contentSize: Double,
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
): Double {
    val maxOffset = (contentSize - viewport).coerceAtLeast(0.0)
    if (maxOffset <= 0.0 || !canScrollBackward) return 0.0
    if (!canScrollForward) return maxOffset
    val limit = firstVisibleIndex.coerceIn(0, heights.size)
    var beforeFirst = 0.0
    for (i in 0 until limit) {
        beforeFirst += heights[i].toDouble() + spacing.toDouble()
    }
    return (beforeFirst - firstVisibleOffset.toDouble()).coerceIn(0.0, maxOffset)
}

internal fun findBonsaiTargetItem(prefixSum: IntArray, count: Int, targetPx: Int): Pair<Int, Int> {
    if (count <= 0) return 0 to 0
    val clampedTarget = targetPx.coerceAtLeast(0)
    var lo = 0
    var hi = count - 1
    while (lo < hi) {
        val mid = (lo + hi + 1) ushr 1
        if (prefixSum[mid] <= clampedTarget) lo = mid else hi = mid - 1
    }
    val itemOffset = (clampedTarget - prefixSum[lo]).coerceAtLeast(0)
    return lo to itemOffset
}

private data class MeasuredRow(
    val expectedPx: Int,
    val actualPx: Int,
)

private class BonsaiDragHeightSnapshot(
    val prefixSum: IntArray,
    val spacing: Int,
    val viewportSize: Double,
    val contentSize: Double,
) {
    val count: Int get() = prefixSum.size - 1
}

internal class BonsaiScrollbarAdapter<T>(
    private val scrollState: LazyListState,
) : ScrollbarAdapter, DraggableScrollbarAdapter {

    private var nodes: List<Node<T>> = emptyList()
    private var style: BonsaiStyle<T>? = null
    private var density: Float = 1f
    private var lastDensity: Float = -1f

    private val measuredHeights = HashMap<String, MeasuredRow>()
    private var heightCacheVersion by mutableIntStateOf(0)
    private var dragSnapshot: BonsaiDragHeightSnapshot? = null

    fun update(nodes: List<Node<T>>, style: BonsaiStyle<T>, density: Float) {
        this.nodes = nodes
        this.style = style
        this.density = density

        if (lastDensity > 0f && abs(density - lastDensity) > 0.001f) {
            measuredHeights.clear()
            heightCacheVersion++
        } else if (measuredHeights.size > nodes.size * 2 + 32) {
            val activeKeys = HashSet<String>(nodes.size)
            for (i in nodes.indices) activeKeys.add(nodes[i].key)
            if (measuredHeights.keys.retainAll(activeKeys)) {
                heightCacheVersion++
            }
        }
        lastDensity = density
    }

    fun recordMeasured(visible: List<LazyListItemInfo>) {
        if (dragSnapshot != null) return
        var changed = false
        for (i in visible.indices) {
            val info = visible[i]
            val index = info.index
            val node = nodes.getOrNull(index) ?: continue
            val expectedPx = expectedRowHeightPx(index, node)
            val size = info.size
            if (size > 0) {
                val prev = measuredHeights[node.key]
                if (prev == null || prev.expectedPx != expectedPx || prev.actualPx != size) {
                    measuredHeights[node.key] = MeasuredRow(expectedPx = expectedPx, actualPx = size)
                    changed = true
                }
            }
        }
        if (changed) {
            heightCacheVersion++
        }
    }

    override fun onDragStarted() {
        val info = scrollState.layoutInfo
        val count = info.totalItemsCount.coerceAtMost(nodes.size)
        val viewport = info.viewportSize.height.toDouble()
        if (count <= 0 || viewport <= 0.0) {
            dragSnapshot = null
            return
        }
        val visible = info.visibleItemsInfo
        val spacing = info.mainAxisItemSpacing
        val heights = IntArray(count)
        val prefixSum = IntArray(count + 1)
        var sum = 0
        for (i in 0 until count) {
            prefixSum[i] = sum
            val h = itemHeightPx(i, visible)
            heights[i] = h
            sum += h + if (i < count - 1) spacing else 0
        }
        prefixSum[count] = sum
        val scrollable = scrollState.canScrollBackward || scrollState.canScrollForward
        val content = computeBonsaiContentSize(
            heights = heights,
            spacing = spacing,
            beforePadding = info.beforeContentPadding,
            afterPadding = info.afterContentPadding,
            viewport = viewport,
            scrollable = scrollable,
        )
        dragSnapshot = BonsaiDragHeightSnapshot(
            prefixSum = prefixSum,
            spacing = spacing,
            viewportSize = viewport,
            contentSize = content,
        )
    }

    override fun onDragEnded() {
        dragSnapshot = null
        recordMeasured(scrollState.layoutInfo.visibleItemsInfo)
    }

    override val viewportSize: Double
        get() = dragSnapshot?.viewportSize ?: scrollState.layoutInfo.viewportSize.height.toDouble()

    override val contentSize: Double
        get() {
            dragSnapshot?.let { return it.contentSize }
            @Suppress("UNUSED_VARIABLE")
            val version = heightCacheVersion
            val info = scrollState.layoutInfo
            val viewport = info.viewportSize.height.toDouble()
            if (viewport <= 0.0) return 0.0
            val scrollable = scrollState.canScrollBackward || scrollState.canScrollForward
            if (!scrollable) return viewport

            val count = info.totalItemsCount.coerceAtMost(nodes.size)
            if (count <= 0) return viewport

            val visible = info.visibleItemsInfo
            val heights = IntArray(count)
            for (i in 0 until count) {
                heights[i] = itemHeightPx(i, visible)
            }
            return computeBonsaiContentSize(
                heights = heights,
                spacing = info.mainAxisItemSpacing,
                beforePadding = info.beforeContentPadding,
                afterPadding = info.afterContentPadding,
                viewport = viewport,
                scrollable = true,
            )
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
            if (snap != null) {
                val idx = first.index.coerceIn(0, snap.count)
                val beforeFirst = snap.prefixSum[idx].toDouble()
                return (beforeFirst - first.offset.toDouble()).coerceIn(0.0, maxOffset)
            }
            val count = info.totalItemsCount.coerceAtMost(nodes.size)
            val heights = IntArray(count)
            for (i in 0 until count) {
                heights[i] = itemHeightPx(i, visible)
            }
            return computeBonsaiScrollOffset(
                heights = heights,
                spacing = info.mainAxisItemSpacing,
                firstVisibleIndex = first.index,
                firstVisibleOffset = first.offset,
                viewport = viewport,
                contentSize = content,
                canScrollBackward = scrollState.canScrollBackward,
                canScrollForward = scrollState.canScrollForward,
            )
        }

    override suspend fun scrollTo(scrollOffset: Double) {
        val snap = dragSnapshot
        val info = scrollState.layoutInfo
        val count = snap?.count ?: info.totalItemsCount.coerceAtMost(nodes.size)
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

        if (snap == null) {
            val current = this.scrollOffset
            val delta = clamped - current
            if (abs(delta) <= viewport * 1.05) {
                scrollState.scrollBy(delta.toFloat())
                return
            }
        }

        if (snap != null) {
            val (targetIdx, itemOffset) = findBonsaiTargetItem(snap.prefixSum, snap.count, clamped.roundToInt())
            scrollState.scrollToItem(targetIdx, itemOffset)
        } else {
            val visible = info.visibleItemsInfo
            val spacing = info.mainAxisItemSpacing
            val prefixSum = IntArray(count + 1)
            var acc = 0
            for (i in 0 until count) {
                prefixSum[i] = acc
                val h = itemHeightPx(i, visible)
                acc += h + if (i < count - 1) spacing else 0
            }
            prefixSum[count] = acc
            val (targetIdx, itemOffset) = findBonsaiTargetItem(prefixSum, count, clamped.roundToInt())
            scrollState.scrollToItem(targetIdx, itemOffset)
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

    private fun expectedRowHeightPx(index: Int, node: Node<T>): Int {
        val currentStyle = style ?: return (28f * density).roundToInt().coerceAtLeast(1)
        val dp = bonsaiExpectedRowHeightDp(currentStyle, index, node).value
        return (dp * density).roundToInt().coerceAtLeast(1)
    }

    private fun itemHeightPx(index: Int, visible: List<LazyListItemInfo>): Int {
        visibleHeightAt(visible, index)?.let { return it }
        val node = nodes.getOrNull(index) ?: return (28f * density).roundToInt().coerceAtLeast(1)
        val expectedPx = expectedRowHeightPx(index, node)
        val cached = measuredHeights[node.key]
        if (cached != null && cached.expectedPx == expectedPx) {
            return cached.actualPx
        }
        return expectedPx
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
