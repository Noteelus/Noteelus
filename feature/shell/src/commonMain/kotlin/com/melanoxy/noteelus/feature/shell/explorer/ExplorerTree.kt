package com.melanoxy.noteelus.feature.shell.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.common.explorerDateLabel
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.core.database.entities.note.noteIcon
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.designsystem.tree.BonsaiStyle
import com.melanoxy.noteelus.core.designsystem.tree.node.Branch
import com.melanoxy.noteelus.core.designsystem.tree.node.BranchNode
import com.melanoxy.noteelus.core.designsystem.tree.node.Leaf
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.core.designsystem.tree.tree.TreeScope
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.World
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Box
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LockOpen
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_item_shared_badge
import com.melanoxy.noteelus.core.resources.a11y_node_actions
import com.melanoxy.noteelus.core.resources.a11y_node_collapse
import com.melanoxy.noteelus.core.resources.a11y_node_expand
import com.melanoxy.noteelus.core.resources.a11y_node_favourite
import com.melanoxy.noteelus.core.resources.explorer_menu_new_note
import org.jetbrains.compose.resources.stringResource

// Studio C flat tree with direct large container icons, vertical container bars, clear 3-tier
// Container > Folder > Note hierarchy, Piste C neutral selection, and right-aligned favourites.
@Composable
fun ExplorerBonsaiStyle(
    showDates: Boolean = false,
    clipboard: ExplorerClipboard? = null,
    selection: Set<String> = emptySet(),
    isTouch: Boolean = false,
    openNoteId: Long? = null,
    onHoverNewNote: ((ExplorerElement) -> Unit)? = null,
    onHoverMenu: ((Node<ExplorerElement>) -> Unit)? = null,
    editingNoteId: Long? = null,
    editingDraftState: MutableState<TextFieldValue>? = null,
    onCommitInlineRename: ((noteId: Long, originalName: String, newName: String, allowEmptySnackbar: Boolean) -> Unit)? = null,
    onCancelInlineRename: (() -> Unit)? = null,
    sharingExplorerKey: String? = null,
    sharedOutMap: Map<Pair<String, String>, SharedOutEntity> = emptyMap(),
): BonsaiStyle<ExplorerElement> {
    val colors = Notee.colors
    val favourite = stringResource(Res.string.a11y_node_favourite)
    val sharedBadgeDesc = stringResource(Res.string.a11y_item_shared_badge)
    val expand = stringResource(Res.string.a11y_node_expand)
    val collapse = stringResource(Res.string.a11y_node_collapse)

    val fontFamily = NoteeFontFamily()
    val containerTextStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp)
    }
    val lockedContainerTextStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp)
    }
    val folderTextStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 12.8.sp, fontWeight = FontWeight.SemiBold)
    }
    val noteTextStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 12.sp, fontWeight = FontWeight.Normal)
    }
    val selectedNoteTextStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    val countTextStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
    val dateTextStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 11.sp, fontWeight = FontWeight.Normal)
    }

    // Cache every vector painter once so tree rows do not allocate painters on scroll/open.
    val togglePainter = rememberVectorPainter(Icons.AutoMirrored.Filled.KeyboardArrowRight)
    val boxPainter = rememberVectorPainter(ActionbarIconPack.Box)
    val shieldKeyPainter = rememberVectorPainter(KeychainIcons.ShieldKey)
    val lockPainter = rememberVectorPainter(ActionbarIconPack.Lock)
    val lockOpenPainter = rememberVectorPainter(ActionbarIconPack.LockOpen)
    val folderPainter = rememberVectorPainter(ActionbarIconPack.Folder)
    val folderOpenPainter = rememberVectorPainter(ActionbarIconPack.FolderOpen)
    val filePainter = rememberVectorPainter(ActionbarIconPack.FileDescription)
    val noteIconPainters = NoteIcon.entries.associateWith { rememberVectorPainter(noteIconVector(it)) }
    val bookmarkFilledPainter = rememberVectorPainter(ActionbarIconPack.BookmarkFilled)
    val worldPainter = rememberVectorPainter(ActionbarIconPack.World)

    val accent = colors.accent
    val isDark = colors.isDark
    val toggleFilter = remember(colors.textMuted) { ColorFilter.tint(colors.textMuted) }

    val latestDraftState by rememberUpdatedState(editingDraftState)
    val latestCommit by rememberUpdatedState(onCommitInlineRename)
    val latestCancel by rememberUpdatedState(onCancelInlineRename)

    return remember(
        showDates,
        clipboard,
        selection,
        isTouch,
        colors,
        favourite,
        expand,
        collapse,
        containerTextStyle,
        lockedContainerTextStyle,
        folderTextStyle,
        noteTextStyle,
        selectedNoteTextStyle,
        countTextStyle,
        dateTextStyle,
        openNoteId,
        onHoverNewNote,
        onHoverMenu,
        editingNoteId,
        sharingExplorerKey,
        sharedOutMap,
    ) {
        fun isVisuallyHighlighted(node: Node<ExplorerElement>): Boolean {
            val content = node.content as? NoteElement ?: return false
            return if (openNoteId != null) content.id == openNoteId else node.isSelected
        }

        fun selectionColorOf(node: Node<ExplorerElement>): Color =
            node.content.container?.let { containerSwatchOf(it.color) } ?: accent

        BonsaiStyle(
            toggleIcon = { togglePainter },
            toggleIconSize = 13.dp,
            toggleIconColorFilter = toggleFilter,
            toggleExpandDescription = expand,
            toggleCollapseDescription = collapse,
            useHorizontalScroll = false,
            fillRowWidth = true,
            nodeRowHeight = if (isTouch) 40.dp else 28.dp,
            nodeRowHeightFor = { node ->
                when (node.content) {
                    is ContainerElement -> if (isTouch) 46.dp else 34.dp
                    is FolderElement -> if (isTouch) 42.dp else 29.dp
                    is NoteElement -> if (isTouch) 38.dp else 27.dp
                }
            },
            nodePadding = PaddingValues(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
            nodeShape = RoundedCornerShape(6.dp),
            nodeNameStartPadding = 6.dp,
            nodeSelectedBackgroundColor = colors.menuLit,
            nodeSelectedAccentBarColor = accent,
            nodeSelectedAccentBarColorFor = { node -> selectionColorOf(node) },
            nodeHoverBackgroundColor = colors.menuLit,
            nodeHoverUsesFadeGradient = true,
            nodeHoverIconOffsetX = 2.dp,
            nodeHoverNameOffsetX = 0.dp,
            nodeHoverIconTint = { node ->
                when (val content = node.content) {
                    is ContainerElement -> null
                    else -> {
                        val container = content.container
                        if (container == null || container.color == ContainerColor.Grey) accent
                        else containerSwatchOf(container.color)
                    }
                }
            },
            nodeHoverNameColor = { node ->
                when (val content = node.content) {
                    is ContainerElement -> if (content.isLocked) colors.text.copy(alpha = 0.85f) else colors.text
                    else -> colors.text
                }
            },
            nodeIconSize = 15.dp,
            nodeIconSizeFor = { node ->
                when (node.content) {
                    is ContainerElement -> 20.dp
                    is FolderElement -> 16.5.dp
                    is NoteElement -> 15.5.dp
                }
            },
            nodeIconBadgeColor = { null },
            nodeCollapsedIcon = { node ->
                when (val content = node.content) {
                    is ContainerElement -> when {
                        content.isKeychain -> shieldKeyPainter
                        content.isLocked -> lockPainter
                        content.isEncrypted -> lockOpenPainter
                        else -> boxPainter
                    }
                    is FolderElement -> folderPainter
                    is NoteElement -> noteIconPainters[content.noteEntity.noteIcon] ?: filePainter
                }
            },
            nodeExpandedIcon = { node ->
                when (val content = node.content) {
                    is ContainerElement -> when {
                        content.isKeychain -> shieldKeyPainter
                        content.isLocked -> lockPainter
                        content.isEncrypted -> lockOpenPainter
                        else -> boxPainter
                    }
                    is FolderElement -> if (node is BranchNode) folderOpenPainter else folderPainter
                    is NoteElement -> noteIconPainters[content.noteEntity.noteIcon] ?: filePainter
                }
            },
            nodeIconDescription = { node -> node.name },
            nodeAlpha = { node -> if (clipboard.fades(node.content)) CUT_ROW_ALPHA else 1f },
            nodeIconTint = { node ->
                when (val content = node.content) {
                    is ContainerElement -> containerSwatchOf(content.containerEntity.color)
                    else -> if ((isVisuallyHighlighted(node) && selection.isEmpty()) || content.key in selection) {
                        selectionColorOf(node)
                    } else null
                }
            },
            nodeDefaultIconTint = { node ->
                when (val content = node.content) {
                    is ContainerElement -> null
                    is FolderElement -> colors.text.copy(alpha = if (isDark) 0.78f else 0.72f)
                    is NoteElement -> if (content.noteEntity.noteIcon != null) {
                        colors.text.copy(alpha = if (isDark) 0.72f else 0.68f)
                    } else {
                        colors.textMuted.copy(alpha = if (isDark) 0.82f else 0.76f)
                    }
                }
            },
            nodeSelectedAsRing = { node -> selection.isNotEmpty() && node.content.key !in selection },
            nodeIsHighlighted = { node -> isVisuallyHighlighted(node) },
            nodeShowsAccentBar = { true },
            nodeNameStyleFor = { node ->
                when (val content = node.content) {
                    is ContainerElement -> if (content.isLocked) lockedContainerTextStyle else containerTextStyle
                    is FolderElement -> folderTextStyle
                    is NoteElement -> if (isVisuallyHighlighted(node)) selectedNoteTextStyle else noteTextStyle
                }
            },
            nodeNameColor = { node ->
                when (val content = node.content) {
                    is ContainerElement -> if (content.isLocked) colors.textMuted else colors.text
                    is FolderElement -> colors.text.copy(alpha = 0.92f)
                    is NoteElement -> if (isVisuallyHighlighted(node)) colors.text else colors.text.copy(alpha = if (isDark) 0.76f else 0.78f)
                }
            },
            nodeBarColor = { node -> node.content.container?.let { containerSwatchOf(it.color) } },
            nodeShowsToggleSlot = { node -> node is BranchNode || node.content is ContainerElement },
            nodeStartPadding = { node ->
                val inContainer = node.content.container != null
                when {
                    node.depth == 0 -> 0.dp
                    inContainer && node.content is FolderElement -> 0.dp
                    inContainer && node.depth == 1 -> 10.dp
                    inContainer -> 32.dp
                    node.content is FolderElement -> 18.dp
                    node.depth == 1 -> 32.dp
                    else -> 46.dp
                }
            },
            nodeTopSpacing = { index, node ->
                when {
                    index == 0 -> 0.dp
                    node.depth == 0 && node.content is ContainerElement -> 10.dp
                    node.depth == 0 && node.content is FolderElement -> 6.dp
                    node.content is FolderElement -> 2.dp
                    else -> 0.dp
                }
            },
            nodeTrailing = { node, isHovered ->
                val content = node.content
                if (content.key == sharingExplorerKey) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(start = 4.dp, end = 2.dp).size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = accent,
                    )
                } else if (sharedOutMap[content.sharedOutKey()] != null) {
                    Icon(
                        painter = worldPainter,
                        contentDescription = sharedBadgeDesc,
                        tint = colors.textMuted,
                        modifier = Modifier.padding(start = 4.dp, end = 2.dp).size(12.dp),
                    )
                }
                if (content.isFavoriteNote()) {
                    Icon(
                        painter = bookmarkFilledPainter,
                        contentDescription = favourite,
                        tint = accent,
                        modifier = Modifier.padding(start = 4.dp, end = 2.dp).size(11.5.dp),
                    )
                }
                val showsHoverActions = !showDates && !isTouch && isHovered &&
                    (content is FolderElement || (content is ContainerElement && !content.isLocked)) &&
                    onHoverNewNote != null && onHoverMenu != null
                if (showsHoverActions) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.padding(start = 4.dp),
                    ) {
                        NoteeIconButton(
                            icon = ActionbarIconPack.Plus,
                            onClick = { onHoverNewNote(content) },
                            tooltip = Res.string.explorer_menu_new_note,
                            size = 20.dp,
                            iconSize = 12.dp,
                            tint = colors.textMuted,
                            canFocus = false,
                        )
                        NoteeIconButton(
                            icon = ActionbarIconPack.Dots,
                            onClick = { onHoverMenu(node) },
                            tooltip = Res.string.a11y_node_actions,
                            size = 20.dp,
                            iconSize = 12.dp,
                            tint = colors.textMuted,
                            canFocus = false,
                        )
                    }
                } else if (!showDates && content is ContainerElement && !content.isLocked) {
                    Text(
                        text = remember(content.children) { content.noteCount().toString() },
                        style = countTextStyle,
                        color = colors.textHint,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                    )
                }
                if (showDates) {
                    Text(
                        text = remember(content.created) { explorerDateLabel(content.created) },
                        style = dateStyle(dateTextStyle),
                        color = colors.textMuted,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 6.dp, end = 4.dp),
                    )
                }
            },
        isNodeEditing = { node -> editingNoteId != null && (node.content as? NoteElement)?.id == editingNoteId },
        nodeNameContent = if (editingNoteId != null) {
            { node ->
                val note = node.content as? NoteElement
                val draftState = latestDraftState
                if (note != null && draftState != null) {
                    ExplorerInlineNoteNameField(
                        noteId = note.id,
                        originalName = node.name,
                        draftState = draftState,
                        textStyle = selectedNoteTextStyle.copy(color = colors.text),
                        cardBg = colors.cardBg,
                        accent = colors.accent,
                        onCommit = { id, orig, updated, allowEmpty ->
                            latestCommit?.invoke(id, orig, updated, allowEmpty)
                        },
                        onCancel = { latestCancel?.invoke() },
                    )
                }
            }
        } else null,
    )
}
}

@Composable
private fun ExplorerInlineNoteNameField(
    noteId: Long,
    originalName: String,
    draftState: MutableState<TextFieldValue>,
    textStyle: TextStyle,
    cardBg: Color,
    accent: Color,
    onCommit: ((noteId: Long, originalName: String, newName: String, allowEmptySnackbar: Boolean) -> Unit)?,
    onCancel: (() -> Unit)?,
) {
    val focusRequester = remember(noteId) { FocusRequester() }
    var hadFocus by remember(noteId) { mutableStateOf(false) }
    var finished by remember(noteId) { mutableStateOf(false) }
    LaunchedEffect(noteId) {
        runCatching { focusRequester.requestFocus() }
        withFrameNanos {}
        if (!hadFocus) runCatching { focusRequester.requestFocus() }
    }
    BasicTextField(
        value = draftState.value,
        onValueChange = { draftState.value = it },
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(accent),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp)
            .background(cardBg, RoundedCornerShape(4.dp))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .focusRequester(focusRequester)
            .semantics { testTag = "explorer_note_rename_field" }
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    hadFocus = true
                } else if (hadFocus && !finished) {
                    finished = true
                    onCommit?.invoke(noteId, originalName, draftState.value.text, false)
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        if (!finished) {
                            finished = true
                            onCommit?.invoke(noteId, originalName, draftState.value.text, true)
                        }
                        true
                    }
                    Key.Escape -> {
                        if (!finished) {
                            finished = true
                            onCancel?.invoke()
                        }
                        true
                    }
                    else -> false
                }
            },
    )
}

private fun dateStyle(base: TextStyle): TextStyle = base

private fun ExplorerElement.isFavoriteNote(): Boolean = (this as? NoteElement)?.isFavorite == true

@Composable
fun ExplorerTree(
    elements: List<ExplorerElement>,
    @Suppress("UNUSED_PARAMETER") showDates: Boolean = false,
): Tree<ExplorerElement> = Tree {
    elements.forEach { element ->
        key(element.key) { // the kind and the id: ids of different kinds can be equal
            BranchNode(element)
        }
    }
}

@Composable
private fun TreeScope.BranchNode(
    explorerElement: ExplorerElement,
) {
    val children = explorerElement.children
    if (children?.isNotEmpty() == true) {
        key(explorerElement.key) {
            Branch(
                content = explorerElement,
                name = explorerElement.name,
            ) {
                children.forEach { child ->
                    key(child.key) { // a container holds folders and notes, whose ids can be equal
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
    explorerElement: ExplorerElement,
) {
    key(explorerElement.key) {
        Leaf(
            content = explorerElement,
            name = explorerElement.name,
        )
    }
}
