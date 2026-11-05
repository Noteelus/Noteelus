package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.fileTree.node.Branch
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.node.DefaultNodeName
import com.melanoxy.noteelus.ui.components.fileTree.node.Leaf
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.fileTree.tree.TreeScope
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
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
    nodeCollapsedIcon = { node ->
        rememberVectorPainter(
            if (node.content is FolderElement) ActionbarIconPack.Folder else ActionbarIconPack.FileDescription
        )
    },
    nodeExpandedIcon = { node ->
        rememberVectorPainter(
            if (node is BranchNode && node.content is FolderElement) ActionbarIconPack.FolderOpen else ActionbarIconPack.FileDescription
        )
    })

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
            customName = { node ->
                DefaultNodeName(node)
                val note = node.content as? NoteElement
                if (note?.isFavorite == true) {
                    Icon(
                        imageVector = ActionbarIconPack.Bookmark,
                        contentDescription = "Bookmark",
                        modifier = Modifier
                            .size(12.dp)
                            .padding(start = 2.dp)
                    )
                }
            }
        )
    }
}
