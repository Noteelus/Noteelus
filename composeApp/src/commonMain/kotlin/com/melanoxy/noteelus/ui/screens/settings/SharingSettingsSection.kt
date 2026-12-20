package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.drive.drivePublicShareUrl
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanRoomAnnouncement
import com.melanoxy.noteelus.data.lan.LanRoomStatus
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Box
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Link
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LinkPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Refresh
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Unlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.World
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import kotlin.time.Instant
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_shared_item_menu
import noteelus.composeapp.generated.resources.settings_search_clear_a11y
import noteelus.composeapp.generated.resources.settings_sharing_collab_revoke
import noteelus.composeapp.generated.resources.settings_sharing_collabs_count
import noteelus.composeapp.generated.resources.settings_sharing_collabs_empty
import noteelus.composeapp.generated.resources.settings_sharing_collabs_label
import noteelus.composeapp.generated.resources.settings_sharing_collabs_manage
import noteelus.composeapp.generated.resources.settings_sharing_empty_hint
import noteelus.composeapp.generated.resources.settings_sharing_files_count
import noteelus.composeapp.generated.resources.settings_sharing_filter_empty
import noteelus.composeapp.generated.resources.settings_sharing_filter_placeholder
import noteelus.composeapp.generated.resources.settings_sharing_group_incoming
import noteelus.composeapp.generated.resources.settings_sharing_group_lan_peers
import noteelus.composeapp.generated.resources.settings_sharing_group_lan_spaces
import noteelus.composeapp.generated.resources.settings_sharing_group_outgoing
import noteelus.composeapp.generated.resources.settings_sharing_item_missing
import noteelus.composeapp.generated.resources.settings_sharing_join_lan
import noteelus.composeapp.generated.resources.settings_sharing_lan_peers_connected
import noteelus.composeapp.generated.resources.settings_sharing_lan_waiting
import noteelus.composeapp.generated.resources.settings_sharing_leave_lan
import noteelus.composeapp.generated.resources.settings_sharing_mode_read
import noteelus.composeapp.generated.resources.settings_sharing_mode_web
import noteelus.composeapp.generated.resources.settings_sharing_mode_write
import noteelus.composeapp.generated.resources.settings_sharing_open
import noteelus.composeapp.generated.resources.settings_sharing_open_space
import noteelus.composeapp.generated.resources.settings_sharing_peer_available
import noteelus.composeapp.generated.resources.settings_sharing_refresh_all
import noteelus.composeapp.generated.resources.settings_sharing_summary_detected
import noteelus.composeapp.generated.resources.settings_sharing_summary_in
import noteelus.composeapp.generated.resources.settings_sharing_summary_lan
import noteelus.composeapp.generated.resources.settings_sharing_summary_out
import noteelus.composeapp.generated.resources.settings_sharing_tab_all
import noteelus.composeapp.generated.resources.settings_sharing_tab_incoming
import noteelus.composeapp.generated.resources.settings_sharing_tab_lan
import noteelus.composeapp.generated.resources.settings_sharing_tab_outgoing
import noteelus.composeapp.generated.resources.settings_subtitle_sharing_empty
import noteelus.composeapp.generated.resources.share_connect_link
import noteelus.composeapp.generated.resources.share_contrib_return_link_menu
import noteelus.composeapp.generated.resources.share_drive_add_collaborator
import noteelus.composeapp.generated.resources.share_drive_copy_link
import noteelus.composeapp.generated.resources.share_drive_enable_write
import noteelus.composeapp.generated.resources.share_drive_stop
import noteelus.composeapp.generated.resources.share_drive_switch_noteelus_ro
import noteelus.composeapp.generated.resources.share_drive_switch_noteelus_rw
import noteelus.composeapp.generated.resources.share_drive_switch_read_only
import noteelus.composeapp.generated.resources.share_drive_switch_universal
import noteelus.composeapp.generated.resources.shared_with_me_copy_to_space
import noteelus.composeapp.generated.resources.shared_with_me_disconnect
import noteelus.composeapp.generated.resources.shared_with_me_refresh
import noteelus.composeapp.generated.resources.shared_with_me_sync_error
import org.jetbrains.compose.resources.stringResource

private enum class SharingTab { All, Outgoing, Incoming, Lan }

data class ResolvedSharedOutInfo(
    val title: String,
    val spaceId: Long?,
    val noteId: Long?,
    val isMissingLocally: Boolean,
)

data class SharingSettingsCallbacks(
    val onCopyShareUrl: (String) -> Unit = {},
    val onOpenLocalNote: (spaceId: Long, noteId: Long) -> Unit = { _, _ -> },
    val onOpenSpace: (spaceId: Long) -> Unit = {},
    val onSetPublicShareMode: (SharedOutEntity, String) -> Unit = { _, _ -> },
    val onOpenAddCollaborator: (SharedOutEntity) -> Unit = {},
    val onRemoveCollaborator: (SharedOutEntity, String) -> Unit = { _, _ -> },
    val onStopPublicSharing: (SharedOutEntity) -> Unit = {},
    val onSyncSharedLink: (Long) -> Unit = {},
    val onCopyCollaboratorReturnLink: (Long) -> Unit = {},
    val onDuplicateSharedLink: (Long) -> Unit = {},
    val onDisconnectSharedLink: (Long) -> Unit = {},
    val onOpenConnectSharedLink: () -> Unit = {},
    val onRefreshAll: () -> Unit = {},
    val onLeaveLanSpace: (Long) -> Unit = {},
    val onJoinLanRoom: (LanRoomAnnouncement, LanPeer) -> Unit = { _, _ -> },
)

fun resolveSharedOutTargets(spacesTree: SpacesTree): Map<Pair<String, String>, ResolvedSharedOutInfo> {
    val result = mutableMapOf<Pair<String, String>, ResolvedSharedOutInfo>()
    for (spaceBranch in spacesTree.spaces) {
        val spaceId = spaceBranch.space.id
        for (containerBranch in spaceBranch.tree.containers) {
            val container = containerBranch.container
            result[SHARED_KIND_CONTAINER to container.uuid] = ResolvedSharedOutInfo(
                title = container.name,
                spaceId = spaceId,
                noteId = null,
                isMissingLocally = false,
            )
            for (note in containerBranch.notes) {
                result[SHARED_KIND_NOTE to note.uuid] = ResolvedSharedOutInfo(
                    title = note.title.ifBlank { note.uuid.take(8) },
                    spaceId = spaceId,
                    noteId = note.id,
                    isMissingLocally = false,
                )
            }
            for (folderBranch in containerBranch.folders) {
                val folder = folderBranch.folder
                result[SHARED_KIND_FOLDER to folder.uuid] = ResolvedSharedOutInfo(
                    title = folder.name,
                    spaceId = spaceId,
                    noteId = null,
                    isMissingLocally = false,
                )
                for (note in folderBranch.notes) {
                    result[SHARED_KIND_NOTE to note.uuid] = ResolvedSharedOutInfo(
                        title = note.title.ifBlank { note.uuid.take(8) },
                        spaceId = spaceId,
                        noteId = note.id,
                        isMissingLocally = false,
                    )
                }
            }
        }
        for (folderBranch in spaceBranch.tree.folders) {
            val folder = folderBranch.folder
            result[SHARED_KIND_FOLDER to folder.uuid] = ResolvedSharedOutInfo(
                title = folder.name,
                spaceId = spaceId,
                noteId = null,
                isMissingLocally = false,
            )
            for (note in folderBranch.notes) {
                result[SHARED_KIND_NOTE to note.uuid] = ResolvedSharedOutInfo(
                    title = note.title.ifBlank { note.uuid.take(8) },
                    spaceId = spaceId,
                    noteId = note.id,
                    isMissingLocally = false,
                )
            }
        }
    }
    return result
}

private fun parseCsvIds(csv: String): List<String> =
    csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }

private fun kindIconFor(kind: String): ImageVector = when (kind) {
    SHARED_KIND_FOLDER -> ActionbarIconPack.Folder
    SHARED_KIND_CONTAINER -> ActionbarIconPack.Box
    else -> ActionbarIconPack.FileDescription
}

@Composable
fun sharingSectionSubtitle(
    outCount: Int,
    inCount: Int,
    lanSpacesCount: Int,
    detectedPeersCount: Int,
): String {
    val parts = buildList {
        if (outCount > 0) add(stringResource(Res.string.settings_sharing_summary_out, outCount))
        if (inCount > 0) add(stringResource(Res.string.settings_sharing_summary_in, inCount))
        if (lanSpacesCount > 0) add(stringResource(Res.string.settings_sharing_summary_lan, lanSpacesCount))
        if (detectedPeersCount > 0) add(stringResource(Res.string.settings_sharing_summary_detected, detectedPeersCount))
    }
    return if (parts.isEmpty()) stringResource(Res.string.settings_subtitle_sharing_empty) else parts.joinToString(" · ")
}

@Composable
fun SharingSettingsPanel(
    sharedOutItems: List<SharedOutEntity>,
    sharedLinks: List<SharedLinkEntity>,
    lanSpaces: List<SpaceEntity>,
    lanRoomStatuses: Map<String, LanRoomStatus>,
    lanProtectedRoomUuids: Set<String>,
    discoveredLanPeers: List<LanPeer>,
    spacesTree: SpacesTree,
    isSyncing: Boolean = false,
    callbacks: SharingSettingsCallbacks,
    modifier: Modifier = Modifier,
) {
    val isDark = Notee.colors.isDark
    val groupBg = if (isDark) {
        Notee.colors.windowBg.copy(alpha = 0.78f).compositeOver(Notee.colors.cardBg)
    } else {
        Color(0xFFE7EAEE)
    }
    val groupBorder = if (isDark) Notee.colors.cardBorder else Color(0xFFD5DAE2)
    val groupDivider = if (isDark) Notee.colors.divider else Color(0xFFD9DDE4)
    val greenColor = if (isDark) ForestGreenColor else Color(0xFF3C8D42)

    val resolvedOut = remember(spacesTree) { resolveSharedOutTargets(spacesTree) }
    val joinedLanRoomUuids = remember(lanSpaces) { lanSpaces.map { it.uuid }.toSet() }

    var activeTab by remember { mutableStateOf(SharingTab.All) }
    var filterQuery by remember { mutableStateOf("") }
    var expandedCollabsKey by remember { mutableStateOf<String?>(null) }

    val lanTotal = lanSpaces.size + discoveredLanPeers.size
    val totalAll = sharedOutItems.size + sharedLinks.size + lanTotal

    if (totalAll == 0) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(9.dp))
                .border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(9.dp))
                .padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(Res.string.settings_subtitle_sharing_empty),
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
            Text(
                text = stringResource(Res.string.settings_sharing_empty_hint),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = callbacks.onOpenConnectSharedLink)
                    .testTag("sharing_connect_link_empty")
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "+ ${stringResource(Res.string.share_connect_link)}",
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                )
            }
        }
        return
    }

    val normalizedQuery = filterQuery.trim().lowercase()
    val filteredOut = remember(sharedOutItems, resolvedOut, normalizedQuery) {
        if (normalizedQuery.isEmpty()) sharedOutItems
        else sharedOutItems.filter { out ->
            val title = resolvedOut[out.itemKind to out.itemUuid]?.title ?: out.itemUuid
            title.lowercase().contains(normalizedQuery) || out.itemKind.lowercase().contains(normalizedQuery)
        }
    }
    val filteredIn = remember(sharedLinks, normalizedQuery) {
        if (normalizedQuery.isEmpty()) sharedLinks
        else sharedLinks.filter { link ->
            link.title.lowercase().contains(normalizedQuery) ||
                link.ownerEmail.orEmpty().lowercase().contains(normalizedQuery)
        }
    }
    val filteredLanSpaces = remember(lanSpaces, normalizedQuery) {
        if (normalizedQuery.isEmpty()) lanSpaces
        else lanSpaces.filter { it.name.lowercase().contains(normalizedQuery) }
    }
    val filteredLanPeers = remember(discoveredLanPeers, normalizedQuery) {
        if (normalizedQuery.isEmpty()) discoveredLanPeers
        else discoveredLanPeers.filter { peer ->
            peer.deviceName.lowercase().contains(normalizedQuery) ||
                peer.host.lowercase().contains(normalizedQuery) ||
                peer.activeRooms.any { it.roomName.lowercase().contains(normalizedQuery) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Underline filter tabs
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SharingUnderlineTab(
                    label = stringResource(Res.string.settings_sharing_tab_all),
                    count = totalAll,
                    selected = activeTab == SharingTab.All,
                    onClick = { activeTab = SharingTab.All },
                    testTag = "sharing_tab_all",
                )
                SharingUnderlineTab(
                    label = stringResource(Res.string.settings_sharing_tab_outgoing),
                    count = sharedOutItems.size,
                    selected = activeTab == SharingTab.Outgoing,
                    onClick = { activeTab = SharingTab.Outgoing },
                    testTag = "sharing_tab_outgoing",
                )
                SharingUnderlineTab(
                    label = stringResource(Res.string.settings_sharing_tab_incoming),
                    count = sharedLinks.size,
                    selected = activeTab == SharingTab.Incoming,
                    onClick = { activeTab = SharingTab.Incoming },
                    testTag = "sharing_tab_incoming",
                )
                SharingUnderlineTab(
                    label = stringResource(Res.string.settings_sharing_tab_lan),
                    count = lanTotal,
                    selected = activeTab == SharingTab.Lan,
                    onClick = { activeTab = SharingTab.Lan },
                    testTag = "sharing_tab_lan",
                )
            }
            HorizontalDivider(thickness = 0.75.dp, color = Notee.colors.divider)
        }

        // Quick search filter (auto-shown for 4+ total items or while filtering)
        if (totalAll >= 4 || filterQuery.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = NoteeIconPack.Search,
                    contentDescription = null,
                    tint = Notee.colors.textHint,
                    modifier = Modifier.size(13.5.dp),
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (filterQuery.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.settings_sharing_filter_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                        )
                    }
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier.fillMaxWidth().testTag("sharing_filter_input"),
                    )
                }
                if (filterQuery.isNotEmpty()) {
                    NoteeIconButton(
                        icon = NoteeIconPack.X,
                        onClick = { filterQuery = "" },
                        tooltip = Res.string.settings_search_clear_a11y,
                        size = 18.dp,
                        iconSize = 12.dp,
                        tint = Notee.colors.textMuted,
                    )
                }
            }
        }

        val showOut = (activeTab == SharingTab.All || activeTab == SharingTab.Outgoing) && filteredOut.isNotEmpty()
        val showIn = (activeTab == SharingTab.All || activeTab == SharingTab.Incoming) && filteredIn.isNotEmpty()
        val showLanSpaces = (activeTab == SharingTab.All || activeTab == SharingTab.Lan) && filteredLanSpaces.isNotEmpty()
        val showLanPeers = (activeTab == SharingTab.All || activeTab == SharingTab.Lan) && filteredLanPeers.isNotEmpty()

        if (!showOut && !showIn && !showLanSpaces && !showLanPeers) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(9.dp))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.settings_sharing_filter_empty),
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                )
            }
        }

        if (showOut) {
            SharingGroupCard(
                title = stringResource(Res.string.settings_sharing_group_outgoing),
                count = filteredOut.size,
                groupBg = groupBg,
                groupBorder = groupBorder,
            ) {
                filteredOut.forEachIndexed { idx, out ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 0.5.dp, color = groupDivider, modifier = Modifier.padding(start = 31.dp))
                    }
                    val rowKey = "${out.accountKey}|${out.itemKind}|${out.itemUuid}"
                    val info = resolvedOut[out.itemKind to out.itemUuid] ?: ResolvedSharedOutInfo(
                        title = out.itemUuid.take(8),
                        spaceId = null,
                        noteId = null,
                        isMissingLocally = true,
                    )
                    OutgoingShareRow(
                        out = out,
                        info = info,
                        collabsExpanded = expandedCollabsKey == rowKey,
                        onToggleCollabs = {
                            expandedCollabsKey = if (expandedCollabsKey == rowKey) null else rowKey
                        },
                        greenColor = greenColor,
                        callbacks = callbacks,
                    )
                }
            }
        }

        if (showIn) {
            SharingGroupCard(
                title = stringResource(Res.string.settings_sharing_group_incoming),
                count = filteredIn.size,
                groupBg = groupBg,
                groupBorder = groupBorder,
            ) {
                filteredIn.forEachIndexed { idx, link ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 0.5.dp, color = groupDivider, modifier = Modifier.padding(start = 31.dp))
                    }
                    IncomingShareRow(
                        link = link,
                        greenColor = greenColor,
                        callbacks = callbacks,
                    )
                }
            }
        }

        if (showLanSpaces) {
            SharingGroupCard(
                title = stringResource(Res.string.settings_sharing_group_lan_spaces),
                count = filteredLanSpaces.size,
                groupBg = groupBg,
                groupBorder = groupBorder,
            ) {
                filteredLanSpaces.forEachIndexed { idx, space ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 0.5.dp, color = groupDivider, modifier = Modifier.padding(start = 31.dp))
                    }
                    LanSpaceRow(
                        space = space,
                        status = lanRoomStatuses[space.uuid],
                        isProtected = space.uuid in lanProtectedRoomUuids,
                        greenColor = greenColor,
                        callbacks = callbacks,
                    )
                }
            }
        }

        if (showLanPeers) {
            SharingGroupCard(
                title = stringResource(Res.string.settings_sharing_group_lan_peers),
                count = filteredLanPeers.size,
                groupBg = groupBg,
                groupBorder = groupBorder,
            ) {
                filteredLanPeers.forEachIndexed { idx, peer ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 0.5.dp, color = groupDivider, modifier = Modifier.padding(start = 25.dp))
                    }
                    DetectedLanPeerRow(
                        peer = peer,
                        joinedLanRoomUuids = joinedLanRoomUuids,
                        greenColor = greenColor,
                        onJoinRoom = callbacks.onJoinLanRoom,
                    )
                }
            }
        }

        // Footer quick actions
        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "+ ${stringResource(Res.string.share_connect_link)}",
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = callbacks.onOpenConnectSharedLink)
                    .padding(horizontal = 4.dp, vertical = 3.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(enabled = !isSyncing, role = Role.Button, onClick = callbacks.onRefreshAll)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Refresh,
                    contentDescription = null,
                    tint = if (isSyncing) Notee.colors.accent else Notee.colors.textMuted,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(Res.string.settings_sharing_refresh_all),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isSyncing) Notee.colors.accent else Notee.colors.textMuted,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SharingUnderlineTab(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .pointerHoverIcon(PointerIcon.Hand)
            .testTag(testTag)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Notee.colors.text else Notee.colors.textMuted,
                ),
            )
            Text(
                text = count.toString(),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        selected -> Notee.colors.accent
                        count > 0 -> Notee.colors.textMuted
                        else -> Notee.colors.textHint
                    },
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (selected) Notee.colors.accent else Color.Transparent),
        )
    }
}

@Composable
private fun SharingGroupCard(
    title: String,
    count: Int,
    groupBg: Color,
    groupBorder: Color,
    content: @Composable () -> Unit,
) {
    val badgeBg = if (Notee.colors.isDark) Notee.colors.insetBg else Color(0xFFE5E8ED)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 6.dp),
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.textMuted,
                ),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeBg)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = NoteeStyle().copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.textMuted,
                    ),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(groupBg)
                .border(0.75.dp, groupBorder, RoundedCornerShape(9.dp)),
        ) {
            content()
        }
    }
}

@Composable
private fun ShareModePill(mode: String, greenColor: Color) {
    val (labelRes, tint) = when (mode) {
        SHARED_MODE_UNIVERSAL -> Res.string.settings_sharing_mode_web to Notee.colors.accent
        SHARED_MODE_READ_WRITE -> Res.string.settings_sharing_mode_write to greenColor
        else -> Res.string.settings_sharing_mode_read to Notee.colors.link
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutgoingShareRow(
    out: SharedOutEntity,
    info: ResolvedSharedOutInfo,
    collabsExpanded: Boolean,
    onToggleCollabs: () -> Unit,
    greenColor: Color,
    callbacks: SharingSettingsCallbacks,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val collabs = remember(out.collaboratorManifestIdsCsv) { parseCsvIds(out.collaboratorManifestIdsCsv) }
    val attachmentCount = remember(out.sharedAttachmentIdsCsv) { parseCsvIds(out.sharedAttachmentIdsCsv).size }
    val dateLabel = remember(out.sharedAtMillis) {
        formatDriveDateTime(Instant.fromEpochMilliseconds(out.sharedAtMillis))
    }

    val metaParts = buildList {
        if (info.isMissingLocally) add(stringResource(Res.string.settings_sharing_item_missing))
        if (out.accessMode == SHARED_MODE_READ_WRITE && collabs.isNotEmpty()) {
            add(stringResource(Res.string.settings_sharing_collabs_count, collabs.size))
        }
        if (attachmentCount > 0) add(stringResource(Res.string.settings_sharing_files_count, attachmentCount))
        add(dateLabel)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = kindIconFor(out.itemKind),
                contentDescription = null,
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = info.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ShareModePill(mode = out.accessMode, greenColor = greenColor)
                    Text(
                        text = metaParts.joinToString(" · "),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                NoteeIconButton(
                    icon = ActionbarIconPack.Link,
                    onClick = { callbacks.onCopyShareUrl(out.shareUrl) },
                    tooltip = Res.string.share_drive_copy_link,
                    size = 26.dp,
                    iconSize = 14.dp,
                    tint = Notee.colors.link,
                    modifier = Modifier.testTag("sharing_copy_out_${out.itemUuid}"),
                )
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Dots,
                        onClick = { menuOpen = true },
                        tooltip = Res.string.a11y_shared_item_menu,
                        size = 26.dp,
                        iconSize = 14.dp,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.testTag("sharing_menu_out_${out.itemUuid}"),
                    )
                    if (menuOpen) {
                        NoteeMenu(
                            expanded = true,
                            onDismissRequest = { menuOpen = false },
                            entries = buildList {
                                val spaceId = info.spaceId
                                val noteId = info.noteId
                                if (!info.isMissingLocally && spaceId != null) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = stringResource(
                                                if (noteId != null) Res.string.settings_sharing_open else Res.string.settings_sharing_open_space,
                                            ),
                                            icon = ActionbarIconPack.FileSymlink,
                                            onClick = {
                                                menuOpen = false
                                                if (noteId != null) callbacks.onOpenLocalNote(spaceId, noteId)
                                                else callbacks.onOpenSpace(spaceId)
                                            },
                                        ),
                                    )
                                }
                                if (out.accessMode == SHARED_MODE_READ_WRITE) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = stringResource(Res.string.share_drive_add_collaborator),
                                            icon = ActionbarIconPack.LinkPlus,
                                            onClick = { menuOpen = false; callbacks.onOpenAddCollaborator(out) },
                                        ),
                                    )
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = stringResource(Res.string.settings_sharing_collabs_manage, collabs.size),
                                            onClick = { menuOpen = false; onToggleCollabs() },
                                        ),
                                    )
                                }
                                add(NoteeMenuEntry.Divider)
                                when (out.accessMode) {
                                    SHARED_MODE_UNIVERSAL -> {
                                        add(
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.share_drive_switch_noteelus_ro),
                                                icon = ActionbarIconPack.Link,
                                                onClick = { menuOpen = false; callbacks.onSetPublicShareMode(out, SHARED_MODE_READ_ONLY) },
                                            ),
                                        )
                                        add(
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.share_drive_switch_noteelus_rw),
                                                icon = ActionbarIconPack.Pencil,
                                                onClick = { menuOpen = false; callbacks.onSetPublicShareMode(out, SHARED_MODE_READ_WRITE) },
                                            ),
                                        )
                                    }
                                    SHARED_MODE_READ_WRITE -> {
                                        add(
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.share_drive_switch_read_only),
                                                icon = ActionbarIconPack.Link,
                                                onClick = { menuOpen = false; callbacks.onSetPublicShareMode(out, SHARED_MODE_READ_ONLY) },
                                            ),
                                        )
                                        add(
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.share_drive_switch_universal),
                                                icon = ActionbarIconPack.World,
                                                onClick = { menuOpen = false; callbacks.onSetPublicShareMode(out, SHARED_MODE_UNIVERSAL) },
                                            ),
                                        )
                                    }
                                    else -> {
                                        add(
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.share_drive_enable_write),
                                                icon = ActionbarIconPack.Pencil,
                                                onClick = { menuOpen = false; callbacks.onSetPublicShareMode(out, SHARED_MODE_READ_WRITE) },
                                            ),
                                        )
                                        add(
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.share_drive_switch_universal),
                                                icon = ActionbarIconPack.World,
                                                onClick = { menuOpen = false; callbacks.onSetPublicShareMode(out, SHARED_MODE_UNIVERSAL) },
                                            ),
                                        )
                                    }
                                }
                                add(NoteeMenuEntry.Divider)
                                add(
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.share_drive_stop),
                                        icon = ActionbarIconPack.Unlink,
                                        isDestructive = true,
                                        onClick = { menuOpen = false; callbacks.onStopPublicSharing(out) },
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
        if (collabsExpanded && out.accessMode == SHARED_MODE_READ_WRITE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, end = 10.dp, bottom = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = stringResource(Res.string.settings_sharing_collabs_label),
                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                )
                if (collabs.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.settings_sharing_collabs_empty),
                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        collabs.forEach { collabId ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Notee.colors.cardBg)
                                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(999.dp))
                                    .padding(start = 8.dp, end = 3.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "#${collabId.take(6)}",
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.text),
                                )
                                NoteeIconButton(
                                    icon = NoteeIconPack.X,
                                    onClick = { callbacks.onRemoveCollaborator(out, collabId) },
                                    tooltip = Res.string.settings_sharing_collab_revoke,
                                    size = 18.dp,
                                    iconSize = 11.dp,
                                    tint = Notee.colors.textMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomingShareRow(
    link: SharedLinkEntity,
    greenColor: Color,
    callbacks: SharingSettingsCallbacks,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val hasError = !link.lastError.isNullOrBlank()
    val syncLabel = if (hasError) {
        stringResource(Res.string.shared_with_me_sync_error)
    } else {
        link.lastSyncedAtMillis?.let { formatDriveDateTime(Instant.fromEpochMilliseconds(it)) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = kindIconFor(link.kind),
            contentDescription = null,
            tint = Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = link.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ShareModePill(mode = link.accessMode, greenColor = greenColor)
                link.ownerEmail?.takeIf { it.isNotBlank() }?.let { owner ->
                    Text(
                        text = owner,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                    )
                }
                if (syncLabel != null) {
                    if (hasError) {
                        Icon(
                            imageVector = ActionbarIconPack.AlertTriangle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    Text(
                        text = syncLabel,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 10.5.sp,
                            color = if (hasError) MaterialTheme.colorScheme.error else Notee.colors.textHint,
                        ),
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            NoteeIconButton(
                icon = ActionbarIconPack.Refresh,
                onClick = { callbacks.onSyncSharedLink(link.id) },
                tooltip = Res.string.shared_with_me_refresh,
                size = 26.dp,
                iconSize = 14.dp,
                tint = Notee.colors.textMuted,
            )
            Box {
                NoteeIconButton(
                    icon = ActionbarIconPack.Dots,
                    onClick = { menuOpen = true },
                    tooltip = Res.string.a11y_shared_item_menu,
                    size = 26.dp,
                    iconSize = 14.dp,
                    tint = Notee.colors.textMuted,
                )
                if (menuOpen) {
                    NoteeMenu(
                        expanded = true,
                        onDismissRequest = { menuOpen = false },
                        entries = buildList {
                            add(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.share_drive_copy_link),
                                    icon = ActionbarIconPack.Link,
                                    onClick = { menuOpen = false; callbacks.onCopyShareUrl(drivePublicShareUrl(link.manifestFileId)) },
                                ),
                            )
                            if (link.accessMode == SHARED_MODE_READ_WRITE) {
                                add(
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.share_contrib_return_link_menu),
                                        icon = ActionbarIconPack.LinkPlus,
                                        onClick = { menuOpen = false; callbacks.onCopyCollaboratorReturnLink(link.id) },
                                    ),
                                )
                            }
                            add(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.shared_with_me_copy_to_space),
                                    icon = ActionbarIconPack.Files,
                                    onClick = { menuOpen = false; callbacks.onDuplicateSharedLink(link.id) },
                                ),
                            )
                            add(NoteeMenuEntry.Divider)
                            add(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.shared_with_me_disconnect),
                                    icon = ActionbarIconPack.Unlink,
                                    isDestructive = true,
                                    onClick = { menuOpen = false; callbacks.onDisconnectSharedLink(link.id) },
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanSpaceRow(
    space: SpaceEntity,
    status: LanRoomStatus?,
    isProtected: Boolean,
    greenColor: Color,
    callbacks: SharingSettingsCallbacks,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val spaceTint = accentColorOf(space.accentColor ?: AccentColor.Coral)
    val connectedCount = status?.connectedCount ?: 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = ActionbarIconPack.LanWifi,
            contentDescription = null,
            tint = spaceTint,
            modifier = Modifier.size(14.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = space.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
                if (isProtected) {
                    Icon(
                        imageVector = ActionbarIconPack.Lock,
                        contentDescription = null,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (connectedCount > 0) greenColor else Notee.colors.textHint),
                )
                Text(
                    text = if (connectedCount > 0) {
                        stringResource(Res.string.settings_sharing_lan_peers_connected, connectedCount)
                    } else {
                        stringResource(Res.string.settings_sharing_lan_waiting)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            NoteeIconButton(
                icon = ActionbarIconPack.FileSymlink,
                onClick = { callbacks.onOpenSpace(space.id) },
                tooltip = Res.string.settings_sharing_open_space,
                size = 26.dp,
                iconSize = 14.dp,
                tint = Notee.colors.textMuted,
            )
            Box {
                NoteeIconButton(
                    icon = ActionbarIconPack.Dots,
                    onClick = { menuOpen = true },
                    tooltip = Res.string.a11y_shared_item_menu,
                    size = 26.dp,
                    iconSize = 14.dp,
                    tint = Notee.colors.textMuted,
                )
                if (menuOpen) {
                    NoteeMenu(
                        expanded = true,
                        onDismissRequest = { menuOpen = false },
                        entries = listOf(
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.settings_sharing_open_space),
                                icon = ActionbarIconPack.FileSymlink,
                                onClick = { menuOpen = false; callbacks.onOpenSpace(space.id) },
                            ),
                            NoteeMenuEntry.Divider,
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.settings_sharing_leave_lan),
                                icon = ActionbarIconPack.Unlink,
                                isDestructive = true,
                                onClick = { menuOpen = false; callbacks.onLeaveLanSpace(space.id) },
                            ),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetectedLanPeerRow(
    peer: LanPeer,
    joinedLanRoomUuids: Set<String>,
    greenColor: Color,
    onJoinRoom: (LanRoomAnnouncement, LanPeer) -> Unit,
) {
    val unjoinedRooms = remember(peer.activeRooms, joinedLanRoomUuids) {
        peer.activeRooms.filter { it.roomUuid !in joinedLanRoomUuids }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(greenColor),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = peer.deviceName.ifBlank { peer.host },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
                Text(
                    text = if (unjoinedRooms.isEmpty()) {
                        "${peer.host} · ${stringResource(Res.string.settings_sharing_peer_available)}"
                    } else {
                        peer.host
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                )
            }
        }
        if (unjoinedRooms.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 15.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                unjoinedRooms.forEach { room ->
                    val roomDotColor = parseAccentColorOrNull(room.accentColor)?.let(::accentColorOf) ?: Notee.colors.link
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(Notee.colors.cardBg)
                            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(7.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(roomDotColor),
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = room.roomName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                            )
                            if (room.requiresPassword) {
                                Icon(
                                    imageVector = ActionbarIconPack.Lock,
                                    contentDescription = null,
                                    tint = Notee.colors.textMuted,
                                    modifier = Modifier.size(10.5.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Notee.colors.link.copy(alpha = 0.14f))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { onJoinRoom(room, peer) }
                                .testTag("sharing_join_lan_${room.roomUuid}")
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.settings_sharing_join_lan),
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Notee.colors.link,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseAccentColorOrNull(name: String?): AccentColor? =
    name?.let { raw -> AccentColor.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } }
