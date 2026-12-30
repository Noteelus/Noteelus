package com.melanoxy.noteelus.feature.shell.twoPaneLayout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.data.update.advertisedUpdate
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonBox
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.shell.actionBar.AgendaEntryIcon
import com.melanoxy.noteelus.feature.shell.actionBar.ExportMenuRow
import com.melanoxy.noteelus.feature.shell.actionBar.FilesEntryIcon
import com.melanoxy.noteelus.feature.shell.actionBar.MobileDrawerHeaderButtonSize
import com.melanoxy.noteelus.feature.shell.actionBar.MobileDrawerHeaderIconSize
import com.melanoxy.noteelus.feature.shell.actionBar.ComicLibraryEntryIcon
import com.melanoxy.noteelus.feature.shell.actionBar.NotesMapEntryIcon
import com.melanoxy.noteelus.feature.shell.actionBar.PanelCell
import com.melanoxy.noteelus.feature.shell.actionBar.buildPanelCells
import com.melanoxy.noteelus.feature.shell.drive.shareButtonMenuEntries
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BoxPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectAll
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Stack2
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.feature.shell.update.AppUpdateBadgeDot
import com.melanoxy.noteelus.feature.shell.update.LocalAppUpdater
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_export
import com.melanoxy.noteelus.core.resources.action_item_new_note
import com.melanoxy.noteelus.core.resources.action_bar_drawer
import com.melanoxy.noteelus.core.resources.drawer_button_close
import com.melanoxy.noteelus.core.resources.drawer_button_settings
import com.melanoxy.noteelus.core.resources.explorer_menu_create
import com.melanoxy.noteelus.core.resources.explorer_menu_select
import com.melanoxy.noteelus.core.resources.explorer_menu_tree_view
import com.melanoxy.noteelus.core.resources.explorer_tool_collapse_all
import com.melanoxy.noteelus.core.resources.explorer_tool_expand_all
import com.melanoxy.noteelus.core.resources.explorer_tool_move_down
import com.melanoxy.noteelus.core.resources.explorer_tool_move_up
import com.melanoxy.noteelus.core.resources.explorer_tool_new_container
import com.melanoxy.noteelus.core.resources.explorer_tool_new_folder
import com.melanoxy.noteelus.core.resources.explorer_tool_show_open_note
import com.melanoxy.noteelus.core.resources.whiteboard_insert_inline
import org.jetbrains.compose.resources.stringResource

// Also what a tablet's panel over its panes carries on behind the system's bars
val MobileRailWidth = 56.dp
private val MobileRailActionButtonSize = 34.dp
private val MobileRailActionIconSize = 18.dp
private val MobileRailCapsuleShape = RoundedCornerShape(50)
private val MobileRailCreateShape = RoundedCornerShape(10.dp)

/**
 * Full-height left tool rail for the mobile drawer (D·2a layout):
 * close, accent quick-create menu, note-active pill (using BookmarkPlus to distinguish it from
 * the top-right Favorites filter), compact explorer controls, places pill (Agenda / Files /
 * Notes Map), and pinned system footer (optional Lock + Settings).
 */
@Composable
fun MobileDrawerRail(
    actionBarUiState: ActionBarUiState,
    // Closes what holds the panel: the drawer, or the panel itself beside a tablet's panes
    onClose: () -> Unit,
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
    // A tablet's rail stays at the window's edge while its list is closed: its first button then
    // opens the list, as the phone's bottom bar does, and a tool that acts on the list shows it
    isListOpen: Boolean = true,
    onMenu: () -> Unit = {},
    onShowList: () -> Unit = {},
) {
    val colors = Notee.colors
    val capsuleBg = if (colors.isDark) colors.headerBg else colors.cardBg
    val cells = remember(actionBarUiState.actionStateItems) {
        buildPanelCells(actionBarUiState.actionStateItems)
    }
    val isPicking by actionBarUiState.explorerPickingStateFlow.collectAsState()
    val isDriveConnected by actionBarUiState.isAnyDriveConnectedStateFlow.collectAsState()
    val canSharePublicly by actionBarUiState.canShareCurrentNotePubliclyStateFlow.collectAsState()
    val currentOutShare by actionBarUiState.currentNoteSharedOutStateFlow.collectAsState()
    val isSharingPublicly by actionBarUiState.isSharingPubliclyStateFlow.collectAsState()
    val hasUpdate = LocalAppUpdater.current?.state?.collectAsState()?.value?.advertisedUpdate != null

    val onAction = actionBarUiState.onActionClick
    // What acts on the list's rows: the list comes with it
    val onListAction: (ActionBarAction) -> Unit = { action ->
        if (!isListOpen) onShowList()
        onAction(action)
    }

    Column(
        modifier = Modifier
            .width(MobileRailWidth)
            .fillMaxHeight()
            .background(colors.windowBg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1. Close button (clean, no coral underline), or the way to the list while it is closed
            NoteeIconButton(
                icon = if (isListOpen) NoteeIconPack.X else ActionbarIconPack.Menu2,
                onClick = if (isListOpen) onClose else onMenu,
                tooltip = if (isListOpen) Res.string.drawer_button_close else Res.string.action_bar_drawer,
                size = MobileDrawerHeaderButtonSize,
                iconSize = MobileDrawerHeaderIconSize,
                tint = colors.icon,
            )

            // 2. Quick-create '+' button
            Box {
                var createMenuOpen by remember { mutableStateOf(false) }
                NoteeIconButtonBox(
                    onClick = { createMenuOpen = true },
                    modifier = Modifier
                        .clip(MobileRailCreateShape)
                        .background(colors.accent, MobileRailCreateShape),
                    size = MobileRailActionButtonSize,
                    cornerRadius = 10.dp,
                    label = stringResource(Res.string.explorer_menu_create),
                    tooltip = Res.string.explorer_menu_create,
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Plus,
                        contentDescription = null,
                        modifier = Modifier.size(MobileRailActionIconSize),
                        tint = colors.onAccent,
                    )
                }
                if (createMenuOpen) {
                    NoteeMenu(
                        expanded = true,
                        onDismissRequest = { createMenuOpen = false },
                        entries = listOf(
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.explorer_tool_new_container),
                                icon = ActionbarIconPack.BoxPlus,
                                onClick = { onListAction(ActionBarAction.CreateNewContainer) },
                            ),
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.explorer_tool_new_folder),
                                icon = ActionbarIconPack.FolderPlus,
                                onClick = { onListAction(ActionBarAction.CreateNewFolder) },
                            ),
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
                        ),
                    )
                }
            }

            // 3. Note Active Pill Capsule (BookmarkPlus distinguishes add-favorite from top-right filter)
            Column(
                modifier = Modifier
                    .clip(MobileRailCapsuleShape)
                    .background(capsuleBg, MobileRailCapsuleShape)
                    .border(1.dp, colors.cardBorder, MobileRailCapsuleShape)
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                cells.forEach { cell ->
                    when (cell) {
                        is PanelCell.Direct -> {
                            val isBookmarkOff = cell.item.imageVector == ActionbarIconPack.Bookmark
                            val isBookmarkOn = cell.item.imageVector == ActionbarIconPack.BookmarkFilled
                            val icon = if (isBookmarkOff) ActionbarIconPack.BookmarkPlus else cell.item.imageVector
                            val tint = when {
                                isBookmarkOn -> colors.accent
                                else -> cell.item.iconTint ?: colors.icon
                            }
                            NoteeIconButton(
                                icon = icon,
                                onClick = { cell.item.onClick?.invoke() },
                                tooltip = cell.item.labelResourceId,
                                size = MobileRailActionButtonSize,
                                cornerRadius = MobileRailActionButtonSize / 2,
                                iconSize = MobileRailActionIconSize,
                                tint = tint,
                            )
                        }
                        is PanelCell.ExportMenu -> {
                            var exportMenuOpen by remember { mutableStateOf(false) }
                            val entries = cell.entries.map { row ->
                                when (row) {
                                    ExportMenuRow.Divider -> NoteeMenuEntry.Divider
                                    is ExportMenuRow.Action -> NoteeMenuEntry.Action(
                                        label = row.item.labelResourceId?.let { stringResource(it) } ?: "",
                                        icon = row.item.imageVector,
                                        onClick = { row.item.onClick?.invoke() },
                                    )
                                }
                            }
                            Box {
                                NoteeIconButton(
                                    icon = cell.anchorItem.imageVector,
                                    onClick = { exportMenuOpen = true },
                                    tooltip = Res.string.action_item_export,
                                    size = MobileRailActionButtonSize,
                                    cornerRadius = MobileRailActionButtonSize / 2,
                                    iconSize = MobileRailActionIconSize,
                                    tint = colors.icon,
                                )
                                if (exportMenuOpen) {
                                    NoteeMenu(
                                        expanded = true,
                                        onDismissRequest = { exportMenuOpen = false },
                                        entries = entries,
                                    )
                                }
                            }
                        }
                        is PanelCell.Share -> {
                            var shareMenuOpen by remember { mutableStateOf(false) }
                            val isCurrentNoteShared = currentOutShare != null
                            Box {
                                NoteeIconButtonBox(
                                    onClick = { shareMenuOpen = true },
                                    size = MobileRailActionButtonSize,
                                    cornerRadius = MobileRailActionButtonSize / 2,
                                    label = cell.item.labelResourceId?.let { stringResource(it) },
                                    tooltip = cell.item.labelResourceId,
                                ) {
                                    if (isSharingPublicly) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(MobileRailActionIconSize - 2.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.accent,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = cell.item.imageVector,
                                            contentDescription = null,
                                            modifier = Modifier.size(MobileRailActionIconSize),
                                            tint = if (isCurrentNoteShared) colors.accent else colors.icon,
                                        )
                                    }
                                }
                                if (shareMenuOpen) {
                                    NoteeMenu(
                                        expanded = true,
                                        onDismissRequest = { shareMenuOpen = false },
                                        entries = shareButtonMenuEntries(
                                            isDriveConnected = isDriveConnected,
                                            canShareCurrentNote = canSharePublicly,
                                            currentNoteOutShare = currentOutShare,
                                            onAction = onAction,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Compact Explorer controls (Selection mode + Tree view)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val pickingBg = if (isPicking) {
                    Modifier.background(colors.accent.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
                Box(modifier = pickingBg) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.SelectAll,
                        // With the list closed, it opens the list on a selection: one left on stays
                        onClick = { onListAction(ActionBarAction.SetExplorerPicking(!isListOpen || !isPicking)) },
                        tooltip = Res.string.explorer_menu_select,
                        size = MobileRailActionButtonSize,
                        iconSize = MobileRailActionIconSize,
                        tint = if (isPicking) colors.accent else colors.textMuted,
                        isSelected = isPicking,
                    )
                }

                Box {
                    var treeMenuOpen by remember { mutableStateOf(false) }
                    NoteeIconButton(
                        icon = ActionbarIconPack.Stack2,
                        onClick = { treeMenuOpen = true },
                        tooltip = Res.string.explorer_menu_tree_view,
                        size = MobileRailActionButtonSize,
                        iconSize = MobileRailActionIconSize,
                        tint = colors.textMuted,
                    )
                    if (treeMenuOpen) {
                        NoteeMenu(
                            expanded = true,
                            onDismissRequest = { treeMenuOpen = false },
                            entries = listOf(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.explorer_tool_show_open_note),
                                    icon = ActionbarIconPack.Focus2,
                                    onClick = { onListAction(ActionBarAction.FocusSelectedExplorerElementOnExplorer) },
                                ),
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.explorer_tool_expand_all),
                                    icon = ActionbarIconPack.Selector,
                                    onClick = { onListAction(ActionBarAction.ExpandAllExplorerItems) },
                                ),
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.explorer_tool_collapse_all),
                                    icon = ActionbarIconPack.SelectorInverted,
                                    onClick = { onListAction(ActionBarAction.CollapseAllExplorerItems) },
                                ),
                                NoteeMenuEntry.Divider,
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.explorer_tool_move_up),
                                    icon = ActionbarIconPack.ArrowMoveUp,
                                    onClick = { onListAction(ActionBarAction.MoveExplorerSelectedItemUp) },
                                ),
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.explorer_tool_move_down),
                                    icon = ActionbarIconPack.ArrowMoveDown,
                                    onClick = { onListAction(ActionBarAction.MoveExplorerSelectedItemDown) },
                                ),
                            ),
                        )
                    }
                }
            }

            // 5. Subtle divider separating tools from places
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(1.dp)
                    .background(colors.cardBorder),
            )

            // 6. Optional Drive warning slot (Android)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                beforeFilesIcon()
            }

            // 7. Places Pill Capsule (Agenda / Files / Notes Map)
            Column(
                modifier = Modifier
                    .clip(MobileRailCapsuleShape)
                    .background(capsuleBg, MobileRailCapsuleShape)
                    .border(1.dp, colors.cardBorder, MobileRailCapsuleShape)
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AgendaEntryIcon(
                    actionStateItems = actionBarUiState.actionStateItems,
                    unselectedTint = accentColorOf(AccentColor.Coral),
                    buttonSize = MobileRailActionButtonSize,
                )
                FilesEntryIcon(
                    actionStateItems = actionBarUiState.actionStateItems,
                    unselectedTint = accentColorOf(AccentColor.Blue),
                    buttonSize = MobileRailActionButtonSize,
                )
                NotesMapEntryIcon(
                    actionStateItems = actionBarUiState.actionStateItems,
                    unselectedTint = accentColorOf(AccentColor.Violet),
                    buttonSize = MobileRailActionButtonSize,
                )
                ComicLibraryEntryIcon(
                    actionStateItems = actionBarUiState.actionStateItems,
                    unselectedTint = accentColorOf(AccentColor.Gold),
                    buttonSize = MobileRailActionButtonSize,
                )
            }
        }

        // Bottom pinned system controls (optional Lock + Settings)
        Column(
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                beforeSettingsIcon()
            }
            Box {
                NoteeIconButton(
                    icon = ActionbarIconPack.Settings,
                    onClick = { onAction(ActionBarAction.OpenNoteeSettings) },
                    tooltip = Res.string.drawer_button_settings,
                    size = MobileDrawerHeaderButtonSize,
                    iconSize = MobileDrawerHeaderIconSize,
                    tint = colors.icon.copy(alpha = 0.78f),
                )
                if (hasUpdate) {
                    AppUpdateBadgeDot(
                        ringColor = colors.windowBg,
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 2.dp),
                    )
                }
            }
        }
    }
}
