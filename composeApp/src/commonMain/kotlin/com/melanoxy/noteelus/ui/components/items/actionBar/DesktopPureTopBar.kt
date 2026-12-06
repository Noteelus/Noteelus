package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.ui.components.items.menu.commandKeysName
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.accentColorOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_gallery_clear_search
import noteelus.composeapp.generated.resources.a11y_icon_settings
import noteelus.composeapp.generated.resources.action_item_files
import noteelus.composeapp.generated.resources.action_item_import_note
import noteelus.composeapp.generated.resources.action_item_new_note
import noteelus.composeapp.generated.resources.top_bar_find_in_note
import noteelus.composeapp.generated.resources.top_bar_no_matching_notes
import noteelus.composeapp.generated.resources.top_bar_quick_actions
import noteelus.composeapp.generated.resources.top_bar_search_a11y
import noteelus.composeapp.generated.resources.top_bar_search_hint
import org.jetbrains.compose.resources.stringResource

@Stable
class DesktopTopBarSlot {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

val LocalDesktopTopBarSlot = compositionLocalOf<DesktopTopBarSlot?> { null }

private data class QuickSearchNoteItem(
    val noteId: Long,
    val title: String,
    val spaceId: Long?,
    val spaceName: String?,
    val spaceDotColor: Color?,
)

@Composable
fun DesktopPureTopBar(
    actionBarUiState: ActionBarUiState,
    onToggleFindInNote: () -> Unit,
    isPaletteOpen: Boolean,
    onPaletteOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    inTitleBar: Boolean = false,
    onSearchBarBoundsChanged: ((Rect) -> Unit)? = null,
) {
    val shortcutHint = commandKeysName('P')
    val barHeight = if (inTitleBar) 24.dp else 28.dp

    val spacesTree by actionBarUiState.spacesTreeStateFlow.collectAsState()
    val explorerTree by actionBarUiState.explorerTreeStateFlow.collectAsState()
    val defaultAccent by actionBarUiState.defaultAccentStateFlow.collectAsState()
    val isMacDesktop = getPlatform().platformOs == PlatformOs.MAC

    var query by remember { mutableStateOf("") }
    var selectedIndex by remember { mutableStateOf(0) }
    var hadFocus by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val allNotes = remember(spacesTree, explorerTree, defaultAccent) {
        if (spacesTree.spaces.isNotEmpty()) {
            spacesTree.spaces.flatMap { branch ->
                val dot = accentColorOf(branch.space.accentColor ?: defaultAccent)
                branch.tree.allNotes().map { note ->
                    QuickSearchNoteItem(
                        noteId = note.id,
                        title = note.title.ifBlank { "Untitled" },
                        spaceId = branch.space.id,
                        spaceName = branch.space.name,
                        spaceDotColor = dot,
                    )
                }
            }
        } else {
            explorerTree.allNotes().map { note ->
                QuickSearchNoteItem(
                    noteId = note.id,
                    title = note.title.ifBlank { "Untitled" },
                    spaceId = null,
                    spaceName = null,
                    spaceDotColor = null,
                )
            }
        }
    }

    val filteredNotes = remember(allNotes, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) allNotes.take(8)
        else allNotes.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                (it.spaceName?.contains(trimmed, ignoreCase = true) == true)
        }.take(10)
    }

    LaunchedEffect(isPaletteOpen) {
        query = ""
        selectedIndex = 0
        hadFocus = false
        if (isPaletteOpen) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun closePalette() {
        onPaletteOpenChange(false)
        focusManager.clearFocus()
    }

    fun openNote(item: QuickSearchNoteItem) {
        if (item.spaceId != null) {
            actionBarUiState.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(item.spaceId, item.noteId))
        } else {
            actionBarUiState.onActionClick(ActionBarAction.OpenSharedNote(item.noteId))
        }
        closePalette()
    }

    val searchShape = RoundedCornerShape(8.dp)
    val omnibarLabel = stringResource(Res.string.top_bar_search_a11y)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isDark = Notee.colors.isDark
    val idleBg = if (isDark) lerp(Notee.colors.windowBg, Notee.colors.cardBg, 0.55f) else Color(0xFFE7EAEF)
    val hoverBg = if (isDark) lerp(Notee.colors.windowBg, Notee.colors.cardBg, 0.80f) else Color(0xFFE1E5EC)
    val idleBorder = if (isDark) Notee.colors.cardBorder else Color(0xFFD9DEE7)
    val hoverBorder = if (isDark) Notee.colors.border else Color(0xFFCBD2DE)
    val openBorder = lerp(idleBorder, Notee.colors.accent, 0.65f)

    val surfaceBg by animateColorAsState(
        targetValue = when {
            isPaletteOpen -> Notee.colors.cardBg
            isHovered -> hoverBg
            else -> idleBg
        },
        animationSpec = tween(120),
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isPaletteOpen -> openBorder
            isHovered -> hoverBorder
            else -> idleBorder
        },
        animationSpec = tween(120),
    )
    val borderWidth = 1.dp
    val keycapBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val leadingIconTint = if (isPaletteOpen) Notee.colors.accent else Notee.colors.textMuted.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (inTitleBar) Modifier
                else Modifier.padding(top = 2.dp, bottom = 4.dp, start = 4.dp, end = 4.dp)
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box {
            Row(
                modifier = Modifier
                    .widthIn(max = if (inTitleBar) 300.dp else 320.dp)
                    .fillMaxWidth()
                    .height(barHeight)
                    .onGloballyPositioned { coordinates ->
                        onSearchBarBoundsChanged?.invoke(coordinates.boundsInRoot())
                    }
                    .clip(searchShape)
                    .background(surfaceBg, searchShape)
                    .border(
                        width = borderWidth,
                        color = borderColor,
                        shape = searchShape,
                    )
                    .then(
                        if (!isPaletteOpen) {
                            Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .focusProperties { canFocus = false }
                                .semantics { contentDescription = omnibarLabel }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = { onPaletteOpenChange(true) },
                                )
                        } else {
                            Modifier.semantics { contentDescription = omnibarLabel }
                        }
                    )
                    .padding(start = 9.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = NoteeIconPack.Search,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = leadingIconTint,
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (!isPaletteOpen || query.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.top_bar_search_hint),
                            color = Notee.colors.textMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isPaletteOpen) {
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                selectedIndex = 0
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Notee.colors.text,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            ),
                            cursorBrush = SolidColor(Notee.colors.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) hadFocus = true
                                    else if (hadFocus) onPaletteOpenChange(false)
                                }
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val isCmdMod = if (isMacDesktop) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed && !event.isMetaPressed
                                    when {
                                        event.key == Key.Escape -> {
                                            closePalette()
                                            true
                                        }
                                        isCmdMod && !event.isShiftPressed && !event.isAltPressed && event.key == Key.P -> {
                                            closePalette()
                                            true
                                        }
                                        event.key == Key.DirectionDown -> {
                                            if (filteredNotes.isNotEmpty()) {
                                                selectedIndex = (selectedIndex + 1) % filteredNotes.size
                                            }
                                            true
                                        }
                                        event.key == Key.DirectionUp -> {
                                            if (filteredNotes.isNotEmpty()) {
                                                selectedIndex = (selectedIndex - 1 + filteredNotes.size) % filteredNotes.size
                                            }
                                            true
                                        }
                                        event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                                            val target = filteredNotes.getOrNull(selectedIndex) ?: filteredNotes.firstOrNull()
                                            if (target != null) openNote(target)
                                            true
                                        }
                                        else -> false
                                    }
                                },
                        )
                    }
                }
                if (isPaletteOpen && query.isNotEmpty()) {
                    val clearLabel = stringResource(Res.string.a11y_gallery_clear_search)
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(keycapBg, RoundedCornerShape(5.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                query = ""
                                selectedIndex = 0
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = NoteeIconPack.X,
                            contentDescription = clearLabel,
                            modifier = Modifier.size(11.dp),
                            tint = Notee.colors.textMuted,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .height(17.dp)
                            .background(keycapBg, RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = shortcutHint,
                            color = Notee.colors.textMuted,
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            if (isPaletteOpen) {
                QuickCommandPaletteMenu(
                    expanded = true,
                    filteredNotes = filteredNotes,
                    selectedIndex = selectedIndex.coerceIn(0, (filteredNotes.size - 1).coerceAtLeast(0)),
                    hasQuery = query.isNotEmpty(),
                    onSelectNote = ::openNote,
                    onDismiss = ::closePalette,
                    onAction = { action ->
                        actionBarUiState.onActionClick(action)
                        closePalette()
                    },
                    onToggleFindInNote = {
                        onToggleFindInNote()
                        closePalette()
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickCommandPaletteMenu(
    expanded: Boolean,
    filteredNotes: List<QuickSearchNoteItem>,
    selectedIndex: Int,
    hasQuery: Boolean,
    onSelectNote: (QuickSearchNoteItem) -> Unit,
    onDismiss: () -> Unit,
    onAction: (ActionBarAction) -> Unit,
    onToggleFindInNote: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = DpOffset(0.dp, 4.dp),
        properties = PopupProperties(focusable = false),
        shape = RoundedCornerShape(12.dp),
        containerColor = Notee.colors.menuBg,
        border = BorderStroke(1.dp, Notee.colors.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 400.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (filteredNotes.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.top_bar_no_matching_notes),
                        color = Notee.colors.textMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                } else {
                    filteredNotes.forEachIndexed { idx, item ->
                        val isHighlighted = idx == selectedIndex && (hasQuery || selectedIndex > 0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (isHighlighted) Modifier.background(Notee.colors.accent.copy(alpha = 0.12f))
                                    else Modifier
                                )
                                .clickable { onSelectNote(item) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.FileDescription,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = Notee.colors.icon,
                            )
                            Text(
                                text = item.title,
                                color = Notee.colors.text,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (item.spaceName != null && item.spaceDotColor != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(item.spaceDotColor, CircleShape),
                                    )
                                    Text(
                                        text = item.spaceName,
                                        color = Notee.colors.textMuted,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = Notee.colors.cardBorder,
            )

            Text(
                text = stringResource(Res.string.top_bar_quick_actions),
                color = Notee.colors.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )

            QuickActionRow(
                label = stringResource(Res.string.top_bar_find_in_note),
                icon = NoteeIconPack.ManageSearch,
                shortcut = KeyShortcut.FIND.keysName(),
                onClick = onToggleFindInNote,
            )
            QuickActionRow(
                label = stringResource(Res.string.action_item_new_note),
                icon = NoteeIconPack.FilePlus2,
                onClick = { onAction(ActionBarAction.CreateNewNote) },
            )
            QuickActionRow(
                label = stringResource(Res.string.action_item_files),
                icon = FilesEntrySign,
                shortcut = KeyShortcut.FILES.keysName(),
                onClick = { onAction(ActionBarAction.OpenFilesLibrary) },
            )
            QuickActionRow(
                label = stringResource(Res.string.action_item_import_note),
                icon = ActionbarIconPack.FileSymlink,
                onClick = { onAction(ActionBarAction.ImportNote) },
            )
            QuickActionRow(
                label = stringResource(Res.string.a11y_icon_settings),
                icon = ActionbarIconPack.Settings,
                onClick = { onAction(ActionBarAction.OpenNoteeSettings) },
            )
        }
    }
}

@Composable
private fun QuickActionRow(
    label: String,
    icon: ImageVector,
    shortcut: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = Notee.colors.icon,
        )
        Text(
            text = label,
            color = Notee.colors.text,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        if (shortcut != null) {
            Text(
                text = shortcut,
                color = Notee.colors.textMuted,
                fontSize = 11.sp,
            )
        }
    }
}
