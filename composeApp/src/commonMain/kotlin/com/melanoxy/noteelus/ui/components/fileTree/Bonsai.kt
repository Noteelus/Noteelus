package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.scroller.DefaultSpaceExploreScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.VerticalScrollbar
import com.melanoxy.noteelus.ui.components.scroller.rememberScrollbarAdapter
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.fileTree.tree.extension.ExpandableTree
import com.melanoxy.noteelus.ui.components.fileTree.tree.extension.SelectableTree
import com.melanoxy.noteelus.ui.theme.SmallPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

typealias OnNodeClick<T> = ((Node<T>) -> Unit)?
typealias NodeIcon<T> = @Composable (Node<T>) -> Painter?

@Immutable
@ConsistentCopyVisibility
data class BonsaiScope<T> internal constructor(
    internal val expandableManager: ExpandableTree<T>,
    internal val selectableManager: SelectableTree<T>,
    internal val style: BonsaiStyle<T>,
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
    val nodePadding: PaddingValues = PaddingValues(all = 4.dp),
    val nodeShape: Shape = RoundedCornerShape(size = 4.dp),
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
    // A row whose name stands out, as a container's
    val nodeNameFontWeight: (Node<T>) -> FontWeight? = { null },
    // A thin bar of this colour down the row's left, as down all a container holds
    val nodeBarColor: (Node<T>) -> Color? = { null },
    // The highlighted row drawn as a ring of its colour instead of filled, as the open note left
    // out of a selection of several rows
    val nodeSelectedAsRing: (Node<T>) -> Boolean = { false },
) {

    fun nameStyleOf(node: Node<T>): TextStyle =
        nodeNameFontWeight(node)?.let { nodeNameTextStyle.copy(fontWeight = it) } ?: nodeNameTextStyle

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

    //val state = rememberLazyListState()
    val enablePressToScroll by remember { mutableStateOf(false) }
    var isScrollInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.distinctUntilChanged()
            .collect { isScrollInProgress = it }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isDragging by interactionSource.collectIsDraggedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val indicatorAlpha by animateFloatAsState(if (isDragging || isHovered) 1f else 0f)
    val scrollbarAlpha = remember { Animatable(0f) }
    LaunchedEffect(isDragging, isHovered, isScrollInProgress) {
        launch {
            if (isDragging || isHovered || isScrollInProgress) {
                scrollbarAlpha.animateTo(1f)
            } else {
                delay(1000L)
                scrollbarAlpha.animateTo(0f)
            }
        }
    }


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
                items(tree.nodes, { it.key }) { node ->
                    Node(node)
                }
            }

            VerticalScrollbar(
                modifier = Modifier.padding(vertical = SmallPadding).align(Alignment.TopEnd)
                    .fillMaxHeight(),
                adapter = rememberScrollbarAdapter(
                    scrollState = listState
                ),
                interactionSource = interactionSource,
                style = DefaultSpaceExploreScrollbarStyle(),
                enablePressToScroll = enablePressToScroll,
            )

            overlay?.invoke(this, scope)

        }
    }
}

private fun <T> Tree<T>.onNodeClick(node: Node<T>) {
    clearSelection()
    toggleExpansion(node)
}
