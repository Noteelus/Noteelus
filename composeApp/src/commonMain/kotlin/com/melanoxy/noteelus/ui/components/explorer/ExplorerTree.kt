package com.melanoxy.noteelus.ui.components.explorer

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.explorer.node.Branch
import com.melanoxy.noteelus.ui.components.explorer.node.BranchNode
import com.melanoxy.noteelus.ui.components.explorer.node.Leaf
import com.melanoxy.noteelus.ui.components.explorer.tree.Tree
import com.melanoxy.noteelus.ui.components.explorer.tree.TreeScope
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Anchor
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
            when (node.content) {
                is FolderElement -> ActionbarIconPack.Folder
                is NoteElement -> ActionbarIconPack.FileDescription
                else -> ToolbarIconPack.Anchor
            }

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
        key(folder.name) {  // Add a key for stable identity
            BranchNode(folder)
        }
    }
}

@Composable
private fun TreeScope.BranchNode(
    explorerElement: ExplorerElement
) {
    when (explorerElement) {
        is FolderElement, is NoteElement -> if (explorerElement.children?.isNotEmpty() == true) {
            key(explorerElement.name) {  // Add a key for stable identity
                Branch(
                    content = explorerElement,
                    name = explorerElement.name,
                ) {
                    explorerElement.children!!.forEach { child ->
                        key(child.name) {  // Add a key for stable identity
                            BranchNode(child)
                        }
                    }
                }
            }
        } else {
            LeafNode(explorerElement)
        }
        is HookElement -> LeafNode(explorerElement)
    }
}

@Composable
private fun TreeScope.LeafNode(
    explorerElement: ExplorerElement
) {
    key(explorerElement.name) {  // Add a key for stable identity
        Leaf(
            content = explorerElement,
            name = explorerElement.name
        )
    }
}
