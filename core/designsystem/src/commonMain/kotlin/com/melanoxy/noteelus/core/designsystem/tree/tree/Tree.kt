package com.melanoxy.noteelus.core.designsystem.tree.tree

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import com.melanoxy.noteelus.core.designsystem.tree.node.TreeApplier
import com.melanoxy.noteelus.core.designsystem.tree.tree.extension.ExpandableTree
import com.melanoxy.noteelus.core.designsystem.tree.tree.extension.ExpandableTreeHandler
import com.melanoxy.noteelus.core.designsystem.tree.tree.extension.SelectableTree
import com.melanoxy.noteelus.core.designsystem.tree.tree.extension.SelectableTreeHandler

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
    val latestContent by rememberUpdatedState(content)
    val compositionContext = rememberCompositionContext()
    // The tree is given its content once, when it is made: a new content reaches it as a state it
    // reads, and it recomposes by itself. Handing it its content at every pass ended the app when
    // the tree had already been recomposed in that frame and not applied yet, which happens to a
    // tablet's panel once it has moved from one composition to another (TreeMovedTest)
    return remember(compositionContext) {
        TreeComposition<T>(compositionContext) { TreeScope(depth = 0).latestContent() }
    }.tree
}

// A tree's own composition, ended with the tree: one left behind stays known to the recomposer
// for as long as the app runs
private class TreeComposition<T>(
    parent: CompositionContext,
    content: @Composable () -> Unit,
) : RememberObserver {
    private val applier = TreeApplier<T>()
    private val composition = Composition(applier, parent).apply { setContent(content) }
    val tree = Tree(applier.children)

    override fun onRemembered() = Unit

    override fun onForgotten() = composition.dispose()

    override fun onAbandoned() = composition.dispose()
}
