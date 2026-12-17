package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lan.LanRoomAuthRequired
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.displayDriveAccountEmail
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.services.InstalledBrowser
import com.melanoxy.noteelus.data.services.LinkBrowserScope
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.space.spaceMenuEntries
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.WhiteboardIcons
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BoxPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeFontFamily
import com.melanoxy.noteelus.ui.theme.accentColorOf
import com.melanoxy.noteelus.utils.platformIsDesktop
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_search_clear
import noteelus.composeapp.generated.resources.a11y_space_menu
import noteelus.composeapp.generated.resources.action_item_new_note
import noteelus.composeapp.generated.resources.explorer_favourites_only
import noteelus.composeapp.generated.resources.explorer_menu_create
import noteelus.composeapp.generated.resources.explorer_sort_by_date
import noteelus.composeapp.generated.resources.explorer_sort_by_name
import noteelus.composeapp.generated.resources.explorer_tool_collapse_all
import noteelus.composeapp.generated.resources.explorer_tool_expand_all
import noteelus.composeapp.generated.resources.explorer_tool_new_container
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.explorer_tool_show_open_note
import noteelus.composeapp.generated.resources.searchbar_search_hint
import noteelus.composeapp.generated.resources.whiteboard_insert_inline
import org.jetbrains.compose.resources.stringResource

// Slim Studio C header: active Space pill (with dot + name + optional secondary Drive email) on
// the left, '+' quick-create & tree menu and '···' Space options on the right.
@Composable
fun ExplorerStudioHeader(
    space: SpaceEntity?,
    defaultAccent: AccentColor,
    canDelete: Boolean,
    primaryDriveEmail: String?,
    secondaryDriveEmails: List<String>,
    isTouch: Boolean,
    onAction: (ActionBarAction) -> Unit,
    isLanProtected: Boolean = false,
    lanAuthRequired: LanRoomAuthRequired? = null,
    installedBrowsers: List<InstalledBrowser> = emptyList(),
    linkBrowserOverrides: Map<String, String> = emptyMap(),
) {
    var createMenuOpen by remember { mutableStateOf(false) }
    var spaceMenuOpen by remember { mutableStateOf(false) }
    val fontFamily = NoteeFontFamily()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 0.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (space != null) {
                val resolvedColor = accentColorOf(space.accentColor ?: defaultAccent)
                val pillInteraction = remember { MutableInteractionSource() }
                val pillHovered by pillInteraction.collectIsHoveredAsState()
                val pillShape = RoundedCornerShape(6.dp)
                Row(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(if (pillHovered) Notee.colors.menuLit else Color.Transparent)
                        .hoverable(pillInteraction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(
                            interactionSource = pillInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = { spaceMenuOpen = true },
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(resolvedColor))
                    Spacer(Modifier.width(6.dp))
                    val displayEmail = space.displayDriveAccountEmail
                    Text(
                        text = space.name,
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = if (isTouch) 14.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.text,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (displayEmail == null || space.isLanSpace) Modifier.weight(1f, fill = false) else Modifier,
                    )
                    if (space.isLanSpace) {
                        if (isLanProtected || lanAuthRequired != null) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = ActionbarIconPack.Lock,
                                contentDescription = null,
                                tint = if (lanAuthRequired != null) Notee.colors.accent else Notee.colors.textMuted,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                        Text(
                            text = " · LAN",
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = Notee.colors.textMuted,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    } else displayEmail?.let { email ->
                        Text(
                            text = " · $email",
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = Notee.colors.textMuted,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box {
                NoteeIconButton(
                    icon = ActionbarIconPack.Plus,
                    onClick = { createMenuOpen = true },
                    tooltip = Res.string.explorer_menu_create,
                    size = if (isTouch) 34.dp else 24.dp,
                    iconSize = if (isTouch) 18.dp else 14.5.dp,
                    tint = Notee.colors.text,
                )
                NoteeMenu(
                    expanded = createMenuOpen,
                    onDismissRequest = { createMenuOpen = false },
                    entries = listOf(
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.action_item_new_note),
                            icon = NoteeIconPack.FilePlus2,
                            onClick = { onAction(ActionBarAction.CreateNewNote) },
                        ),
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.whiteboard_insert_inline),
                            icon = WhiteboardIcons.Whiteboard,
                            onClick = { onAction(ActionBarAction.CreateNewWhiteboard) },
                        ),
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.explorer_tool_new_folder),
                            icon = ActionbarIconPack.FolderPlus,
                            onClick = { onAction(ActionBarAction.CreateNewFolder) },
                        ),
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.explorer_tool_new_container),
                            icon = ActionbarIconPack.BoxPlus,
                            onClick = { onAction(ActionBarAction.CreateNewContainer) },
                        ),
                        NoteeMenuEntry.Divider,
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.explorer_tool_show_open_note),
                            icon = ActionbarIconPack.Focus2,
                            onClick = { onAction(ActionBarAction.FocusSelectedExplorerElementOnExplorer) },
                        ),
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.explorer_tool_expand_all),
                            icon = ActionbarIconPack.Selector,
                            onClick = { onAction(ActionBarAction.ExpandAllExplorerItems) },
                        ),
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.explorer_tool_collapse_all),
                            icon = ActionbarIconPack.SelectorInverted,
                            onClick = { onAction(ActionBarAction.CollapseAllExplorerItems) },
                        ),
                    ),
                )
            }

            if (space != null) {
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Dots,
                        onClick = { spaceMenuOpen = true },
                        tooltip = Res.string.a11y_space_menu,
                        size = if (isTouch) 34.dp else 24.dp,
                        iconSize = if (isTouch) 18.dp else 14.dp,
                        tint = Notee.colors.textMuted,
                    )
                    NoteeMenu(
                        expanded = spaceMenuOpen,
                        onDismissRequest = { spaceMenuOpen = false },
                        entries = spaceMenuEntries(
                            space = space,
                            canDelete = canDelete,
                            primaryDriveEmail = primaryDriveEmail,
                            secondaryDriveEmails = secondaryDriveEmails,
                            onRename = { onAction(ActionBarAction.RenameSpace(space.id)) },
                            onSetAccentColor = { onAction(ActionBarAction.SetSpaceAccentColor(space.id, it)) },
                            onSetDriveAccount = { onAction(ActionBarAction.SetSpaceDriveAccount(space.id, it)) },
                            onAddSecondaryDriveAccount = { onAction(ActionBarAction.AddSecondaryDriveAccountForSpace(space.id)) },
                            onDownloadZip = { onAction(ActionBarAction.DownloadSpaceZip(space.id)) },
                            onDelete = { onAction(ActionBarAction.DeleteSpace(space.id)) },
                            onLeaveLanSpace = { onAction(ActionBarAction.LeaveLanSpace(space.id)) },
                            isLanProtected = isLanProtected,
                            lanAuthRequired = lanAuthRequired != null,
                            onManageLanPassword = { onAction(ActionBarAction.ManageLanSpacePassword(space.id)) },
                            onUnlockLanSpace = { onAction(ActionBarAction.UnlockLanSpace(space.id)) },
                            installedBrowsers = installedBrowsers,
                            linkBrowserOverrides = linkBrowserOverrides,
                            onSetLinkBrowser = { choice ->
                                onAction(ActionBarAction.SetLinkBrowser(LinkBrowserScope.SPACE, space.uuid, choice))
                            },
                        ),
                    )
                }
            }
        }
    }
}

// Minimalist Piste C search + sort row: recessed Inter search bar with subtle Cmd+F / Ctrl+F hint,
// followed by calm 'Nom · Date' chips and a standalone favourites bookmark toggle.
@Composable
fun ExplorerSearchAndSortRow(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    sortMode: SortMode,
    onSortModeChange: (SortMode) -> Unit,
    favouritesOnly: Boolean,
    onToggleFavouritesOnly: () -> Unit,
    isTouch: Boolean,
    modifier: Modifier = Modifier,
) {
    val fontFamily = NoteeFontFamily()
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val searchTextStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = if (isTouch) 14.sp else 12.5.sp,
        fontWeight = FontWeight.Normal,
        color = colors.text,
    )
    val searchShape = if (isTouch) RoundedCornerShape(8.dp) else CircleShape

    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(if (isTouch) 38.dp else 30.dp)
                .clip(searchShape)
                .background(if (isTouch) colors.insetBg else colors.cardBg, searchShape)
                .border(
                    width = if (isFocused || !isTouch) 1.dp else 0.75.dp,
                    color = when {
                        isFocused -> colors.accent.copy(alpha = 0.65f)
                        !isTouch -> colors.cardBorder
                        else -> colors.border
                    },
                    shape = searchShape,
                )
                .padding(start = 10.dp, end = if (isTouch) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = NoteeIconPack.Search,
                contentDescription = stringResource(Res.string.searchbar_search_hint),
                tint = colors.textMuted,
                modifier = Modifier.size(if (isTouch) 16.dp else 13.5.dp),
            )

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { keyEvent ->
                            if (platformIsDesktop() &&
                                keyEvent.type == KeyEventType.KeyDown &&
                                keyEvent.key == Key.Escape &&
                                searchQuery.isNotEmpty()
                            ) {
                                onSearchQueryChange("")
                                true
                            } else {
                                false
                            }
                        },
                    singleLine = true,
                    textStyle = searchTextStyle,
                    cursorBrush = SolidColor(colors.accent),
                    interactionSource = interactionSource,
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.searchbar_search_hint),
                                    color = colors.textHint,
                                    style = searchTextStyle,
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }

            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { onSearchQueryChange("") },
                    modifier = Modifier.size(20.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(Res.string.a11y_search_clear),
                        tint = colors.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else if (!isTouch) {
                val badgeShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = Modifier
                        .background(colors.cardBg, badgeShape)
                        .border(0.5.dp, colors.border, badgeShape)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = KeyShortcut.FIND.keysName(),
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textHint,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ExplorerSortChip(
                label = stringResource(Res.string.explorer_sort_by_name),
                isSelected = sortMode == SortMode.Name,
                isTouch = isTouch,
                onClick = { onSortModeChange(SortMode.Name) },
            )
            Text(
                text = "·",
                style = TextStyle(fontFamily = fontFamily, fontSize = 11.sp, color = colors.textHint),
            )
            ExplorerSortChip(
                label = stringResource(Res.string.explorer_sort_by_date),
                isSelected = sortMode == SortMode.Date,
                isTouch = isTouch,
                onClick = { onSortModeChange(SortMode.Date) },
            )

            val favLabel = stringResource(Res.string.explorer_favourites_only)
            val favInteraction = remember { MutableInteractionSource() }
            val favHovered by favInteraction.collectIsHoveredAsState()
            val favShape = RoundedCornerShape(6.dp)
            val favBg = when {
                favouritesOnly -> colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
                favHovered -> colors.menuLit
                else -> Color.Transparent
            }
            NoteeTooltip(labelResourceId = Res.string.explorer_favourites_only) {
                Box(
                    modifier = Modifier
                        .size(if (isTouch) 36.dp else 26.dp)
                        .clip(favShape)
                        .background(favBg)
                        .hoverable(favInteraction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics {
                            contentDescription = favLabel
                            selected = favouritesOnly
                            role = Role.Button
                        }
                        .clickable(
                            interactionSource = favInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onToggleFavouritesOnly,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (favouritesOnly) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
                        contentDescription = null,
                        tint = if (favouritesOnly) colors.accent else colors.textMuted,
                        modifier = Modifier.size(if (isTouch) 16.dp else 13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorerSortChip(
    label: String,
    isSelected: Boolean,
    isTouch: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val fontFamily = NoteeFontFamily()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(5.dp)
    val bg = when {
        isSelected -> colors.insetBg
        isHovered -> colors.menuLit
        else -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                selected = isSelected
                role = Role.Button
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (isTouch) 7.dp else 5.dp, vertical = if (isTouch) 6.dp else 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = if (isTouch) 13.sp else 11.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) colors.text else colors.textMuted,
            ),
            maxLines = 1,
        )
    }
}
