package com.melanoxy.noteelus.ui.components.fileTree.tree

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.fileTree.node.TreeApplier
import com.melanoxy.noteelus.ui.components.fileTree.tree.extension.ExpandableTree
import com.melanoxy.noteelus.ui.components.fileTree.tree.extension.ExpandableTreeHandler
import com.melanoxy.noteelus.ui.components.fileTree.tree.extension.SelectableTree
import com.melanoxy.noteelus.ui.components.fileTree.tree.extension.SelectableTreeHandler

@DslMarker
private annotation class TreeMarker

@Immutable
@TreeMarker
@ConsistentCopyVisibility
data class TreeScope internal constructor(
    val depth: Int,
    internal val isExpanded: Boolean = false,
    internal val expandMaxDepth: Int = 0
)

@Stable
class Tree<T> internal constructor(
    val nodes: List<Node<T>>
) : ExpandableTree<T> by ExpandableTreeHandler(nodes),
    SelectableTree<T> by SelectableTreeHandler(nodes)

@Composable
fun <T> Tree(
    content: @Composable TreeScope.() -> Unit
): Tree<T> {
    val applier = remember { TreeApplier<T>() }
    val compositionContext = rememberCompositionContext()
    val composition = remember(applier, compositionContext) { Composition(applier, compositionContext) }
    composition.setContent { TreeScope(depth = 0).content() }
    return remember(applier) { Tree(applier.children) }
}
