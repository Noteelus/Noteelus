package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.ui.theme.Notee
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.fileTree.node.NodeComponent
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

// showDates: sorted by Date, the rows take the list's width so the dates make a column.
// clipboard: what Couper remembered shows faded
@Composable
fun ExplorerBonsaiStyle(showDates: Boolean = false, clipboard: ExplorerClipboard? = null): BonsaiStyle<ExplorerElement> = BonsaiStyle(
    useHorizontalScroll = !showDates,
    fillRowWidth = showDates,
    nodeNameStartPadding = 4.dp,
    /* nodeNameTextStyle = BonsaiStyle.DefaultNodeTextStyle.copy(
         fontFamily = FontFamily.Monospace
     )*/
    nodeSelectedBackgroundColor = Notee.colors.selectionRowBg,
    nodeIconSize = SmallIconSize,
    // The caret is an image with no tint of its own: black in light, as before
    toggleIconColorFilter = ColorFilter.tint(Notee.colors.textDefault),
    // A favourite note shows the filled ribbon in place of the note icon
    nodeCollapsedIcon = { node -> rememberVectorPainter(explorerIconOf(node, expanded = false)) },
    nodeExpandedIcon = { node -> rememberVectorPainter(explorerIconOf(node, expanded = true)) },
    nodeIconDescription = { node -> if (node.content.isFavoriteNote()) "Bookmark" else node.name },
    nodeAlpha = { node -> if (clipboard.fades(node.content)) CUT_ROW_ALPHA else 1f },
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
    // The date column is as wide as the widest date, so every row's line sits at the same place
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val dateWidth = remember(showDates, folderList, density) {
        if (!showDates) 0.dp else with(density) {
            folderList.flatMap { folder -> listOf(createdOf(folder)) + folder.children.map(::createdOf) }
                .maxOfOrNull { measurer.measure(explorerDateLabel(it), ExplorerDateStyle).size.width }
                ?.toDp()?.plus(1.dp) ?: 0.dp
        }
    }
    // Kept between frames, so the rows change only when the dates do
    val name: NodeComponent<ExplorerElement>? = remember(showDates, dateWidth) {
        if (showDates) { node -> NameWithDate(node, dateWidth) } else null
    }
    return Tree {
        folderList.forEach { folder ->
            key(folder.id) {  // Add a key for stable identity
                BranchNode(folder, name)
            }
        }
    }
}

private val ExplorerDateStyle = BonsaiStyle.DefaultNodeTextStyle.copy(fontWeight = FontWeight.Normal, fontSize = 11.sp)

private fun createdOf(element: ExplorerElement) =
    if (element is NoteElement) element.noteEntity.creationInstant else element.folderEntity.creationInstant

// The name, cut short if it must, then the owner's line style and the date, right-aligned in its
// column. The end padding keeps the date clear of the scrollbar
@Composable
private fun BonsaiScope<ExplorerElement>.NameWithDate(node: Node<ExplorerElement>, dateWidth: Dp) {
    val created = createdOf(node.content)
    Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = node.name,
            style = style.nodeNameTextStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = style.nodeNameStartPadding),
        )
        Box(
            Modifier.padding(horizontal = 8.dp).width(2.dp).height(12.dp)
                .background(Notee.colors.divider)
        )
        Text(
            text = remember(created) { explorerDateLabel(created) },
            style = ExplorerDateStyle,
            color = Notee.colors.icon.copy(alpha = 0.7f),
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(dateWidth),
        )
    }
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
