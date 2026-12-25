package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView

@Stable
internal class PaneTouchCaretTracker {
    var listCoordinates: LayoutCoordinates? = null
    var lastCaretBottomInViewportPx: Float? = null
        private set
    private var liveCaretBottomProvider: (() -> Float?)? = null
    var hasFocusedField: Boolean = false
        private set

    fun recordCaret(bottomInViewportPx: Float, liveProvider: (() -> Float?)? = null) {
        lastCaretBottomInViewportPx = bottomInViewportPx
        if (liveProvider != null) {
            liveCaretBottomProvider = liveProvider
        }
        hasFocusedField = true
    }

    fun recordFallbackCaret(bottomInViewportPx: Float) {
        lastCaretBottomInViewportPx = bottomInViewportPx
        hasFocusedField = true
    }

    fun currentCaretBottomInViewportPx(): Float? =
        liveCaretBottomProvider?.invoke() ?: lastCaretBottomInViewportPx

    fun clear() {
        lastCaretBottomInViewportPx = null
        liveCaretBottomProvider = null
        hasFocusedField = false
    }
}

internal val LocalPaneTouchCaretTracker = staticCompositionLocalOf<PaneTouchCaretTracker?> { null }

/**
 * When a mobile soft keyboard or docked bar shrinks the [LazyColumn] viewport, scrolls the list
 * synchronously by the deficit so a focused paragraph/cell below the new fold stays composed and
 * keeps [marginPx] breathing room above the bottom edge.
 */
@Composable
internal fun KeepsPaneCaretOverKeyboard(
    scrollState: LazyListState,
    tracker: PaneTouchCaretTracker,
    isTouch: Boolean,
    marginPx: Float,
) {
    LaunchedEffect(scrollState, tracker, isTouch, marginPx) {
        if (!isTouch) return@LaunchedEffect
        var viewportBefore = scrollState.layoutInfo.viewportSize.height
        snapshotFlow { scrollState.layoutInfo.viewportSize.height }.collect { viewport ->
            val before = viewportBefore
            viewportBefore = viewport
            if (viewport <= 0 || viewport >= before || !tracker.hasFocusedField) return@collect
            val caretBottom = tracker.currentCaretBottomInViewportPx() ?: return@collect
            val needed = caretBottom - (viewport - marginPx)
            if (needed > 0f) {
                val consumed = scrollState.dispatchRawDelta(needed)
                tracker.recordFallbackCaret((caretBottom - consumed).coerceAtLeast(0f))
            }
        }
    }
}

/**
 * Expands vertical [bringIntoView] requests for carets and short selections so mobile selection
 * handles, system selection popups, and the docked bar leave breathing room around the edited line.
 */
internal fun Modifier.paneTouchBringIntoViewMargin(
    topMarginPx: Float,
    bottomMarginPx: Float,
    maxTargetHeightPx: Float,
): Modifier = this then PaneTouchBringIntoViewMarginElement(
    topMarginPx = topMarginPx,
    bottomMarginPx = bottomMarginPx,
    maxTargetHeightPx = maxTargetHeightPx,
)

private class PaneTouchBringIntoViewMarginElement(
    val topMarginPx: Float,
    val bottomMarginPx: Float,
    val maxTargetHeightPx: Float,
) : ModifierNodeElement<PaneTouchBringIntoViewMarginNode>() {
    override fun create() = PaneTouchBringIntoViewMarginNode(topMarginPx, bottomMarginPx, maxTargetHeightPx)

    override fun update(node: PaneTouchBringIntoViewMarginNode) {
        node.topMarginPx = topMarginPx
        node.bottomMarginPx = bottomMarginPx
        node.maxTargetHeightPx = maxTargetHeightPx
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "paneTouchBringIntoViewMargin"
    }

    override fun equals(other: Any?): Boolean = this === other || (
        other is PaneTouchBringIntoViewMarginElement &&
            topMarginPx == other.topMarginPx &&
            bottomMarginPx == other.bottomMarginPx &&
            maxTargetHeightPx == other.maxTargetHeightPx
        )

    override fun hashCode(): Int {
        var result = topMarginPx.hashCode()
        result = 31 * result + bottomMarginPx.hashCode()
        result = 31 * result + maxTargetHeightPx.hashCode()
        return result
    }
}

private class PaneTouchBringIntoViewMarginNode(
    var topMarginPx: Float,
    var bottomMarginPx: Float,
    var maxTargetHeightPx: Float,
) : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) {
        bringIntoView {
            if (!isAttached) return@bringIntoView null
            val asked = boundsProvider() ?: return@bringIntoView null
            val own = requireLayoutCoordinates()
            val inOwn = if (childCoordinates.isAttached && own.isAttached) {
                Rect(
                    own.localPositionOf(childCoordinates, asked.topLeft),
                    own.localPositionOf(childCoordinates, asked.bottomRight),
                )
            } else {
                asked
            }
            if (inOwn.height <= maxTargetHeightPx) {
                Rect(
                    left = inOwn.left,
                    top = inOwn.top - topMarginPx,
                    right = inOwn.right,
                    bottom = inOwn.bottom + bottomMarginPx,
                )
            } else {
                inOwn
            }
        }
    }
}
