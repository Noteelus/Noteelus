package com.melanoxy.noteelus.ui.components.explorer.tree

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import com.melanoxy.noteelus.ui.components.explorer.node.Node
import com.melanoxy.noteelus.ui.components.explorer.node.TreeApplier
import com.melanoxy.noteelus.ui.components.explorer.tree.extension.ExpandableTree
import com.melanoxy.noteelus.ui.components.explorer.tree.extension.ExpandableTreeHandler
import com.melanoxy.noteelus.ui.components.explorer.tree.extension.SelectableTree
import com.melanoxy.noteelus.ui.components.explorer.tree.extension.SelectableTreeHandler

@DslMarker
private annotation class TreeMarker

@Immutable
@TreeMarker
public data class TreeScope internal constructor(
    val depth: Int,
    internal val isExpanded: Boolean = false,
    internal val expandMaxDepth: Int = 0
)

@Stable
public class Tree<T> internal constructor(
    public val nodes: List<Node<T>>
) : ExpandableTree<T> by ExpandableTreeHandler(nodes),
    SelectableTree<T> by SelectableTreeHandler(nodes)

@Composable
public fun <T> Tree(
    content: @Composable TreeScope.() -> Unit
): Tree<T> {
    val applier = remember { TreeApplier<T>() }
    val compositionContext = rememberCompositionContext()
    val composition = remember(applier, compositionContext) { Composition(applier, compositionContext) }
    composition.setContent { TreeScope(depth = 0).content() }
    return remember(applier) { Tree(applier.children) }
}
