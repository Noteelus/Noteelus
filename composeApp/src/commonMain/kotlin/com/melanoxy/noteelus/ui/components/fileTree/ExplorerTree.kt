package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.ui.graphics.Color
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
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Box
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOpen
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_node_collapse
import noteelus.composeapp.generated.resources.a11y_node_expand
import noteelus.composeapp.generated.resources.a11y_node_favourite
import org.jetbrains.compose.resources.stringResource

// showDates: sorted by Date, the rows take the list's width so the dates make a column.
// clipboard: what Couper remembered shows faded. selection: the rows selected together, whose icons
// take the accent as a menu's lit entry's; the open note left out of them keeps its mark as a ring
@Composable
fun ExplorerBonsaiStyle(
    showDates: Boolean = false,
    clipboard: ExplorerClipboard? = null,
    selection: Set<String> = emptySet(),
): BonsaiStyle<ExplorerElement> = explorerBonsaiStyle(showDates, clipboard, selection, Notee.colors.accent)

@Composable
private fun explorerBonsaiStyle(
    showDates: Boolean,
    clipboard: ExplorerClipboard?,
    selection: Set<String>,
    accent: Color,
    // What a screen reader says of a favourite note's icon, in the language of the app
    favourite: String = stringResource(Res.string.a11y_node_favourite),
    expand: String = stringResource(Res.string.a11y_node_expand),
    collapse: String = stringResource(Res.string.a11y_node_collapse),
): BonsaiStyle<ExplorerElement> = BonsaiStyle(
    toggleExpandDescription = expand,
    toggleCollapseDescription = collapse,
    // No sideways scroll: a long name is cut by an ellipsis at the explorer's edge
    useHorizontalScroll = false,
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
    nodeIconDescription = { node -> if (node.content.isFavoriteNote()) favourite else node.name },
    nodeAlpha = { node -> if (clipboard.fades(node.content)) CUT_ROW_ALPHA else 1f },
    // A container: its box in its colour, its name a little bolder, its colour down all it holds
    nodeIconTint = { node ->
        (node.content as? ContainerElement)?.let { containerSwatchOf(it.containerEntity.color) }
            ?: accent.takeIf { node.content.key in selection && !node.isSelected }
    },
    nodeSelectedAsRing = { node -> selection.isNotEmpty() && node.content.key !in selection },
    nodeNameFontWeight = { node -> if (node.content is ContainerElement) FontWeight.SemiBold else null },
    nodeBarColor = { node -> node.content.container?.let { containerSwatchOf(it.color) } },
)

private fun ExplorerElement.isFavoriteNote(): Boolean = (this as? NoteElement)?.isFavorite == true

// An encrypted container shows a padlock in the place of its box, closed while it is locked, open
// once its password is typed (the owner, 12 November)
private fun explorerIconOf(node: Node<ExplorerElement>, expanded: Boolean): ImageVector = when (val content = node.content) {
    is ContainerElement -> when {
        content.isLocked -> ActionbarIconPack.Lock
        content.isEncrypted -> ActionbarIconPack.LockOpen
        else -> ActionbarIconPack.Box
    }
    else -> explorerIconOfRow(node, expanded)
}

private fun explorerIconOfRow(node: Node<ExplorerElement>, expanded: Boolean): ImageVector = when {
    node.content is FolderElement -> if (expanded && node is BranchNode) ActionbarIconPack.FolderOpen else ActionbarIconPack.Folder
    node.content.isFavoriteNote() -> ActionbarIconPack.BookmarkFilled
    else -> ActionbarIconPack.FileDescription
}

// showDates: the explorer is sorted by Date, and each row says when it was made
@Composable
fun ExplorerTree(
    elements: List<ExplorerElement>,
    showDates: Boolean = false,
): Tree<ExplorerElement> {
    // The date column is as wide as the widest date, so every row's line sits at the same place
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val dateWidth = remember(showDates, elements, density) {
        if (!showDates) 0.dp else with(density) {
            elements.flatMap { it.withAllItHolds() }.map { it.created }
                .maxOfOrNull { measurer.measure(explorerDateLabel(it), ExplorerDateStyle).size.width }
                ?.toDp()?.plus(1.dp) ?: 0.dp
        }
    }
    // Kept between frames, so the rows change only when the dates do
    val name: NodeComponent<ExplorerElement>? = remember(showDates, dateWidth) {
        if (showDates) { node -> NameWithDate(node, dateWidth) } else null
    }
    return Tree {
        elements.forEach { element ->
            key(element.key) {  // the kind and the id: ids of different kinds can be equal
                BranchNode(element, name)
            }
        }
    }
}

private val ExplorerDateStyle = BonsaiStyle.DefaultNodeTextStyle.copy(fontWeight = FontWeight.Normal, fontSize = 11.sp)

private fun ExplorerElement.withAllItHolds(): List<ExplorerElement> =
    listOf(this) + children.orEmpty().flatMap { it.withAllItHolds() }

// The name, cut short if it must, then the owner's line style and the date, right-aligned in its
// column. The end padding keeps the date clear of the scrollbar
@Composable
private fun BonsaiScope<ExplorerElement>.NameWithDate(node: Node<ExplorerElement>, dateWidth: Dp) {
    val created = node.content.created
    Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = node.name,
            style = style.nameStyleOf(node),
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
        key(explorerElement.key) {
            Branch(
                content = explorerElement,
                customName = name,
                name = explorerElement.name,
            ) {
                children.forEach { child ->
                    key(child.key) {  // a container holds folders and notes, whose ids can be equal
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
    key(explorerElement.key) {
        Leaf(
            content = explorerElement,
            customName = name,
            name = explorerElement.name,
        )
    }
}
