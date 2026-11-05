package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.fileTree.node.DefaultNodeName
import com.melanoxy.noteelus.ui.components.fileTree.node.NodeComponent
import com.melanoxy.noteelus.ui.theme.StormGrayColor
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

// showDates: the explorer is sorted by Date, and each row says when it was made
@Composable
fun ExplorerTree(
    folderList: List<FolderElement>,
    showDates: Boolean = false,
): Tree<ExplorerElement> {
    // Kept between frames, so the rows change only when showDates does
    val name: NodeComponent<ExplorerElement>? = remember(showDates) {
        if (showDates) { node -> NameWithDate(node) } else null
    }
    return Tree {
        folderList.forEach { folder ->
            key(folder.id) {  // Add a key for stable identity
                BranchNode(folder, name)
            }
        }
    }
}

@Composable
private fun BonsaiScope<ExplorerElement>.NameWithDate(node: Node<ExplorerElement>) {
    DefaultNodeName(node)
    val element = node.content
    val created = if (element is NoteElement) element.noteEntity.creationInstant else element.folderEntity.creationInstant
    Text(
        text = remember(created) { explorerDateLabel(created) },
        style = BonsaiStyle.DefaultNodeTextStyle.copy(fontWeight = FontWeight.Normal, fontSize = 11.sp),
        color = StormGrayColor.copy(alpha = 0.7f),
        maxLines = 1,
        modifier = Modifier.padding(start = 8.dp),
    )
}

@Composable
private fun TreeScope.BranchNode(
    explorerElement: ExplorerElement,
    name: NodeComponent<ExplorerElement>?,
) {
    val children = explorerElement.children
    if (children?.isNotEmpty() == true) {
        key(explorerElement.id) {  // Add a key for stable identity
            Branch(
                content = explorerElement,
                customName = name,
                name = explorerElement.name,
            ) {
                children.forEach { child ->
                    key(child.id) {  // Add a key for stable identity
                        BranchNode(child, name)
                    }
                }
            }
        }
    } else {
        LeafNode(explorerElement, name)
    }
}

@Composable
private fun TreeScope.LeafNode(
    explorerElement: ExplorerElement,
    name: NodeComponent<ExplorerElement>?,
) {
    key(explorerElement.id) {  // Add a key for stable identity
        Leaf(
            content = explorerElement,
            customName = name,
            name = explorerElement.name,
        )
    }
}
