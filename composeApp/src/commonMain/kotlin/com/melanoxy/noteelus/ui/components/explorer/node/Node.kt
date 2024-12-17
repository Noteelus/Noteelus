package com.melanoxy.noteelus.ui.components.explorer.node

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.ui.components.explorer.BonsaiScope
import com.melanoxy.noteelus.ui.components.explorer.node.extension.ExpandableNode
import com.melanoxy.noteelus.ui.components.explorer.node.extension.ExpandableNodeHandler
import com.melanoxy.noteelus.ui.components.explorer.node.extension.SelectableNode
import com.melanoxy.noteelus.ui.components.explorer.node.extension.SelectableNodeHandler
import com.melanoxy.noteelus.utils.randomUUID

typealias NodeComponent<T> = @Composable BonsaiScope<T>.(Node<T>) -> Unit

sealed interface Node<T> {

    val key: String

    val content: T

    val name: String

    val depth: Int

    val isSelected: Boolean

    val iconComponent: NodeComponent<T>

    val nameComponent: NodeComponent<T>
}

class LeafNode<T> internal constructor(
    override val content: T,
    override val depth: Int,
    override val key: String = randomUUID,
    override val name: String = content.toString(),
    override val iconComponent: NodeComponent<T> = { DefaultNodeIcon(it) },
    override val nameComponent: NodeComponent<T> = { DefaultNodeName(it) }
) : Node<T>,
    SelectableNode by SelectableNodeHandler()

class BranchNode<T> internal constructor(
    override val content: T,
    override val depth: Int,
    override val key: String = randomUUID,
    override val name: String = content.toString(),
    override val iconComponent: NodeComponent<T> = { DefaultNodeIcon(it) },
    override val nameComponent: NodeComponent<T> = { DefaultNodeName(it) }
) : Node<T>,
    SelectableNode by SelectableNodeHandler(),
    ExpandableNode by ExpandableNodeHandler()
