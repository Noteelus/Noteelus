package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.fileTree.node.Branch
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.node.Leaf
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.fileTree.tree.TreeScope
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SteelBlueColor

@Composable
fun ExplorerBonsaiStyle(): BonsaiStyle<ExplorerElement> = BonsaiStyle(
    nodeNameStartPadding = 4.dp,
    /* nodeNameTextStyle = BonsaiStyle.DefaultNodeTextStyle.copy(
         fontFamily = FontFamily.Monospace
     )*/
    nodeSelectedBackgroundColor = SteelBlueColor.copy(alpha = 0.8f),
    nodeIconSize = SmallIconSize,
    // A favourite note shows the filled ribbon in place of the note icon
    nodeCollapsedIcon = { node -> rememberVectorPainter(explorerIconOf(node, expanded = false)) },
    nodeExpandedIcon = { node -> rememberVectorPainter(explorerIconOf(node, expanded = true)) },
    nodeIconDescription = { node -> if (node.content.isFavoriteNote()) "Bookmark" else node.name },
)

private fun ExplorerElement.isFavoriteNote(): Boolean = (this as? NoteElement)?.isFavorite == true

private fun explorerIconOf(node: Node<ExplorerElement>, expanded: Boolean): ImageVector = when {
    node.content is FolderElement -> if (expanded && node is BranchNode) ActionbarIconPack.FolderOpen else ActionbarIconPack.Folder
    node.content.isFavoriteNote() -> ActionbarIconPack.BookmarkFilled
    else -> ActionbarIconPack.FileDescription
}

@Composable
fun ExplorerTree(
    folderList: List<FolderElement>,
): Tree<ExplorerElement> = Tree {
    folderList.forEach { folder ->
        key(folder.id) {  // Add a key for stable identity
            BranchNode(folder)
        }
    }
}

@Composable
private fun TreeScope.BranchNode(
    explorerElement: ExplorerElement
) {
    val children = explorerElement.children
    if (children?.isNotEmpty() == true) {
        key(explorerElement.id) {  // Add a key for stable identity
            Branch(
                content = explorerElement,
                name = explorerElement.name,
            ) {
                children.forEach { child ->
                    key(child.id) {  // Add a key for stable identity
                        BranchNode(child)
                    }
                }
            }
        }
    } else {
        LeafNode(explorerElement)
    }
}

@Composable
private fun TreeScope.LeafNode(
    explorerElement: ExplorerElement
) {
    key(explorerElement.id) {  // Add a key for stable identity
        Leaf(
            content = explorerElement,
            name = explorerElement.name,
        )
    }
}
