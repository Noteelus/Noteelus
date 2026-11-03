package com.melanoxy.noteelus.ui.components.fileTree.node

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.ui.components.fileTree.BonsaiScope
import com.melanoxy.noteelus.ui.components.fileTree.node.extension.ExpandableNode
import com.melanoxy.noteelus.ui.components.fileTree.node.extension.ExpandableNodeHandler
import com.melanoxy.noteelus.ui.components.fileTree.node.extension.SelectableNode
import com.melanoxy.noteelus.ui.components.fileTree.node.extension.SelectableNodeHandler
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
    content: T,
    override val depth: Int,
    override val key: String = randomUUID,
    name: String = content.toString(),
    override val iconComponent: NodeComponent<T> = { DefaultNodeIcon(it) },
    override val nameComponent: NodeComponent<T> = { DefaultNodeName(it) }
) : Node<T>,
    SelectableNode by SelectableNodeHandler() {

    override var content: T by mutableStateOf(content)
        internal set

    override var name: String by mutableStateOf(name)
        internal set
}

class BranchNode<T> internal constructor(
    content: T,
    override val depth: Int,
    override val key: String = randomUUID,
    name: String = content.toString(),
    override val iconComponent: NodeComponent<T> = { DefaultNodeIcon(it) },
    override val nameComponent: NodeComponent<T> = { DefaultNodeName(it) }
) : Node<T>,
    SelectableNode by SelectableNodeHandler(),
    ExpandableNode by ExpandableNodeHandler() {

    override var content: T by mutableStateOf(content)
        internal set

    override var name: String by mutableStateOf(name)
        internal set
}
