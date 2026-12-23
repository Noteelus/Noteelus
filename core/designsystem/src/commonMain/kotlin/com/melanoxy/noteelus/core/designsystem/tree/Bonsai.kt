package com.melanoxy.noteelus.core.designsystem.tree

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultSpaceExploreScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.VerticalScrollbar
import com.melanoxy.noteelus.core.designsystem.scroller.rememberAutoHideScrollbarAlpha
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.core.designsystem.tree.tree.extension.ExpandableTree
import com.melanoxy.noteelus.core.designsystem.tree.tree.extension.SelectableTree
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding

typealias OnNodeClick<T> = ((Node<T>) -> Unit)?
typealias NodeIcon<T> = @Composable (Node<T>) -> Painter?

@Immutable
@ConsistentCopyVisibility
data class BonsaiScope<T> internal constructor(
    internal val expandableManager: ExpandableTree<T>,
    internal val selectableManager: SelectableTree<T>,
    val style: BonsaiStyle<T>,
    internal val onClick: OnNodeClick<T>,
    internal val onLongClick: OnNodeClick<T>,
    internal val onDoubleClick: OnNodeClick<T>,
    // A right click on a row, where the pointer was in the row
    internal val onContextMenu: ((Node<T>, Offset) -> Unit)? = null,
    // Drawn over each row, for the row's own menu
    internal val nodeMenu: (@Composable (Node<T>) -> Unit)? = null,
    // Added to each row, as for the explorer's drag
    internal val rowModifier: (@Composable (Node<T>) -> Modifier)? = null,
)

data class BonsaiStyle<T>(
    val toggleIcon: NodeIcon<T> = { rememberVectorPainter(Icons.AutoMirrored.Filled.KeyboardArrowRight) },
    val toggleIconSize: Dp = 16.dp,
    val toggleIconColorFilter: ColorFilter? = null,
    val toggleShape: Shape = CircleShape,
    val toggleIconRotationDegrees: Float = 90f,
    // What a screen reader says of the caret, read once for the whole tree: a row does not read a
    // resource of its own
    val toggleExpandDescription: String = "",
    val toggleCollapseDescription: String = "",
    val nodeIconSize: Dp = 24.dp,
    val nodePadding: PaddingValues = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
    val nodeShape: Shape = RoundedCornerShape(size = 6.dp),
    val nodeSelectedBackgroundColor: Color = Color.LightGray.copy(alpha = .8f),
    val nodeCollapsedIcon: NodeIcon<T> = { null },
    val nodeCollapsedIconColorFilter: ColorFilter? = null, // todo replace to color
    val nodeExpandedIcon: NodeIcon<T> = nodeCollapsedIcon,
    val nodeExpandedIconColorFilter: ColorFilter? = nodeCollapsedIconColorFilter, // todo replace to color
    val nodeNameStartPadding: Dp = 0.dp,
    val nodeNameTextStyle: TextStyle = DefaultNodeTextStyle,
    val useHorizontalScroll: Boolean = true,
    // Each row takes the width of the list, for what lines up at its right end
    val fillRowWidth: Boolean = false,
    // What a screen reader says for the row's icon
    val nodeIconDescription: (Node<T>) -> String = { it.name },
    // Below 1, the row shows faded
    val nodeAlpha: (Node<T>) -> Float = { 1f },
    // The row's icon in a colour of its own; null keeps the content colour
    val nodeIconTint: (Node<T>) -> Color? = { null },
    val nodeDefaultIconTint: (Node<T>) -> Color? = { null },
    // A row whose name stands out, as a container's
    val nodeNameFontWeight: (Node<T>) -> FontWeight? = { null },
    // A thin bar of this colour down the row's left, as down all a container holds
    val nodeBarColor: (Node<T>) -> Color? = { null },
    // The highlighted row drawn as a ring of its colour instead of filled, as the open note left
    // out of a selection of several rows
    val nodeSelectedAsRing: (Node<T>) -> Boolean = { false },
    val nodeIsHighlighted: (Node<T>) -> Boolean = { it.isSelected },
    val nodeShowsAccentBar: (Node<T>) -> Boolean = { true },
    val nodeRowHeight: Dp = 30.dp,
    val nodeRowHeightFor: (Node<T>) -> Dp = { nodeRowHeight },
    val nodeSelectedAccentBarColor: Color? = null,
    val nodeSelectedAccentBarColorFor: (Node<T>) -> Color? = { nodeSelectedAccentBarColor },
    val nodeHoverBackgroundColor: Color = Color.Transparent,
    val nodeHoverIconTint: (Node<T>) -> Color? = { null },
    val nodeHoverNameColor: (Node<T>) -> Color? = { null },
    val nodeHoverUsesFadeGradient: Boolean = false,
    val nodeHoverIconOffsetX: Dp = 0.dp,
    val nodeHoverNameOffsetX: Dp = 0.dp,
    val nodeIconBadgeColor: (Node<T>) -> Color? = { null },
    val nodeIconSizeFor: (Node<T>) -> Dp = { nodeIconSize },
    val nodeNameStyleFor: ((Node<T>) -> TextStyle)? = null,
    val nodeNameColor: (Node<T>) -> Color? = { null },
    val nodeStartPadding: (Node<T>) -> Dp? = { null },
    val nodeTopSpacing: (index: Int, node: Node<T>) -> Dp = { _, _ -> 0.dp },
    val nodeShowsToggleSlot: (Node<T>) -> Boolean = { true },
    val nodeTrailing: (@Composable RowScope.(Node<T>, isHovered: Boolean) -> Unit)? = null,
    val isNodeEditing: (Node<T>) -> Boolean = { false },
    val nodeNameContent: (@Composable (Node<T>) -> Unit)? = null,
) {

    fun nameStyleOf(node: Node<T>): TextStyle =
        nodeNameStyleFor?.invoke(node)
            ?: nodeNameFontWeight(node)?.let { nodeNameTextStyle.copy(fontWeight = it) }
            ?: nodeNameTextStyle

    companion object {
        val DefaultNodeTextStyle: TextStyle = TextStyle(
            fontWeight = FontWeight.Medium, fontSize = 12.sp
        )
    }
}

@Composable
fun <T> Bonsai(
    tree: Tree<T>,
    modifier: Modifier = Modifier,
    onClick: OnNodeClick<T> = tree::onNodeClick,
    onDoubleClick: OnNodeClick<T> = tree::onNodeClick,
    onLongClick: OnNodeClick<T> = tree::toggleSelection,
    style: BonsaiStyle<T> = BonsaiStyle(),
    listState: LazyListState = rememberLazyListState(),
    onContextMenu: ((Node<T>, Offset) -> Unit)? = null,
    nodeMenu: (@Composable (Node<T>) -> Unit)? = null,
    rowModifier: (@Composable (Node<T>) -> Modifier)? = null,
    // Drawn over the list, as what a drag shows
    overlay: (@Composable BoxScope.(BonsaiScope<T>) -> Unit)? = null,
) {

    val interactionSource = remember { MutableInteractionSource() }

    // A new style, as a row cut in the explorer, reaches the rows
    val scope = remember(tree, style, nodeMenu, rowModifier) {
        BonsaiScope(
            expandableManager = tree,
            selectableManager = tree,
            style = style,
            onClick = onClick,
            onLongClick = onLongClick,
            onDoubleClick = onDoubleClick,
            onContextMenu = onContextMenu,
            nodeMenu = nodeMenu,
            rowModifier = rowModifier,
        )
    }

    with(scope) {

        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(state = listState, modifier = modifier.fillMaxWidth().fillMaxHeight().run {
                if (style.useHorizontalScroll) horizontalScroll(rememberScrollState())
                else this
            }) {
                itemsIndexed(tree.nodes, { _, node -> node.key }) { index, node ->
                    Node(node, index)
                }
            }

            val scrollbarAlpha = rememberAutoHideScrollbarAlpha(
                scrollPosition = { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset },
                isScrollInProgress = { listState.isScrollInProgress },
                interactionSource = interactionSource,
                resetKey = listState,
            )

            VerticalScrollbar(
                modifier = Modifier
                    .padding(top = SmallPadding, bottom = SmallPadding, end = 2.dp)
                    .align(Alignment.TopEnd)
                    .fillMaxHeight()
                    .graphicsLayer { alpha = scrollbarAlpha.value },
                adapter = rememberBonsaiScrollbarAdapter(
                    scrollState = listState,
                    nodes = tree.nodes,
                    style = style,
                ),
                interactionSource = interactionSource,
                style = DefaultSpaceExploreScrollbarStyle(),
                enablePressToScroll = true,
            )

            overlay?.invoke(this, scope)

        }
    }
}

private fun <T> Tree<T>.onNodeClick(node: Node<T>) {
    clearSelection()
    toggleExpansion(node)
}
