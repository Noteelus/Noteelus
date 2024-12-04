package com.melanoxy.noteelus.ui.components.tree

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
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
import com.melanoxy.noteelus.ui.components.scroller.DefaultMaterialScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.DefaultSpaceExploreScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.VerticalScrollbar
import com.melanoxy.noteelus.ui.components.scroller.rememberScrollbarAdapter
import com.melanoxy.noteelus.ui.components.tree.node.Node
import com.melanoxy.noteelus.ui.components.tree.tree.Tree
import com.melanoxy.noteelus.ui.components.tree.tree.extension.ExpandableTree
import com.melanoxy.noteelus.ui.components.tree.tree.extension.SelectableTree
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

public typealias OnNodeClick<T> = ((Node<T>) -> Unit)?
public typealias NodeIcon<T> = @Composable (Node<T>) -> Painter?

@Immutable
public data class BonsaiScope<T> internal constructor(
    internal val expandableManager: ExpandableTree<T>,
    internal val selectableManager: SelectableTree<T>,
    internal val style: BonsaiStyle<T>,
    internal val onClick: OnNodeClick<T>,
    internal val onLongClick: OnNodeClick<T>,
    internal val onDoubleClick: OnNodeClick<T>,
)

public data class BonsaiStyle<T>(
    public val toggleIcon: NodeIcon<T> = { rememberVectorPainter(Icons.AutoMirrored.Filled.KeyboardArrowRight) },
    public val toggleIconSize: Dp = 16.dp,
    public val toggleIconColorFilter: ColorFilter? = null,
    public val toggleShape: Shape = CircleShape,
    public val toggleIconRotationDegrees: Float = 90f,
    public val nodeIconSize: Dp = 24.dp,
    public val nodePadding: PaddingValues = PaddingValues(all = 4.dp),
    public val nodeShape: Shape = RoundedCornerShape(size = 4.dp),
    public val nodeSelectedBackgroundColor: Color = Color.LightGray.copy(alpha = .8f),
    public val nodeCollapsedIcon: NodeIcon<T> = { null },
    public val nodeCollapsedIconColorFilter: ColorFilter? = null,
    public val nodeExpandedIcon: NodeIcon<T> = nodeCollapsedIcon,
    public val nodeExpandedIconColorFilter: ColorFilter? = nodeCollapsedIconColorFilter,
    public val nodeNameStartPadding: Dp = 0.dp,
    public val nodeNameTextStyle: TextStyle = DefaultNodeTextStyle,
    public val useHorizontalScroll : Boolean = true
) {

    public companion object {
        public val DefaultNodeTextStyle: TextStyle = TextStyle(
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp
        )
    }
}

@Composable
public fun <T> Bonsai(
    tree: Tree<T>,
    modifier: Modifier = Modifier,
    onClick: OnNodeClick<T> = tree::onNodeClick,
    onDoubleClick: OnNodeClick<T> = tree::onNodeClick,
    onLongClick: OnNodeClick<T> = tree::toggleSelection,
    style: BonsaiStyle<T> = BonsaiStyle(),
    listState: LazyListState = rememberLazyListState(),
) {

    //val state = rememberLazyListState()
    val enablePressToScroll by remember { mutableStateOf(false) }
    var isScrollInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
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



    val scope = remember(tree) {
        BonsaiScope(
            expandableManager = tree,
            selectableManager = tree,
            style = style,
            onClick = onClick,
            onLongClick = onLongClick,
            onDoubleClick = onDoubleClick,
        )
    }

    with(scope) {

        Box(
            modifier = Modifier.fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            modifier = modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .run {
                    if (style.useHorizontalScroll)
                        horizontalScroll(rememberScrollState())
                    else
                        this
                }
        ) {
            items(tree.nodes, { it.key }) { node ->
                Node(node)
            }
        }

        VerticalScrollbar(
            modifier = Modifier
                .padding(vertical = SmallPadding)
                .align(Alignment.TopEnd)
                .fillMaxHeight(),
            adapter = rememberScrollbarAdapter(
                scrollState = listState
            ),
            interactionSource = interactionSource,
            style = DefaultSpaceExploreScrollbarStyle(),
            enablePressToScroll = enablePressToScroll,
        )

    }
    }
}

private fun <T> Tree<T>.onNodeClick(node: Node<T>) {
    clearSelection()
    toggleExpansion(node)
}
