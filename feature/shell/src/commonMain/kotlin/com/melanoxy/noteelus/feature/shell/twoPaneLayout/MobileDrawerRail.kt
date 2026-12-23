package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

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
import androidx.compose.material.DrawerState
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
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.actionBar.AgendaEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.ExportMenuRow
import com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.MobileDrawerHeaderButtonSize
import com.melanoxy.noteelus.ui.components.items.actionBar.MobileDrawerHeaderIconSize
import com.melanoxy.noteelus.ui.components.items.actionBar.NotesMapEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.PanelCell
import com.melanoxy.noteelus.ui.components.items.actionBar.buildPanelCells
import com.melanoxy.noteelus.ui.components.items.drive.shareButtonMenuEntries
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
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectAll
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Stack2
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.settings.AppUpdateBadgeDot
import com.melanoxy.noteelus.ui.screens.settings.LocalAppUpdater
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_export
import com.melanoxy.noteelus.core.resources.action_item_new_note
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

private val MobileRailWidth = 56.dp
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
internal fun MobileDrawerRail(
    actionBarUiState: ActionBarUiState,
    drawerState: DrawerState,
    scope: CoroutineScope,
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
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
            // 1. Close button (clean, no coral underline)
            NoteeIconButton(
                icon = NoteeIconPack.X,
                onClick = { scope.launch { drawerState.close() } },
                tooltip = Res.string.drawer_button_close,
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
                    .padding(vertical = 5.dp, horizontal = 3.dp),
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
                        onClick = { onAction(ActionBarAction.SetExplorerPicking(!isPicking)) },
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
                                NoteeMenuEntry.Divider,
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.explorer_tool_move_up),
                                    icon = ActionbarIconPack.ArrowMoveUp,
                                    onClick = { onAction(ActionBarAction.MoveExplorerSelectedItemUp) },
                                ),
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.explorer_tool_move_down),
                                    icon = ActionbarIconPack.ArrowMoveDown,
                                    onClick = { onAction(ActionBarAction.MoveExplorerSelectedItemDown) },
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
                    .padding(vertical = 5.dp, horizontal = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                AgendaEntryIcon(
                    actionStateItems = actionBarUiState.actionStateItems,
                    unselectedTint = accentColorOf(AccentColor.Coral),
                )
                FilesEntryIcon(
                    actionStateItems = actionBarUiState.actionStateItems,
                    unselectedTint = accentColorOf(AccentColor.Blue),
                )
                NotesMapEntryIcon(
                    actionStateItems = actionBarUiState.actionStateItems,
                    unselectedTint = accentColorOf(AccentColor.Violet),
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
