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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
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
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import kotlin.time.Instant
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_shared_item_menu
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
import org.jetbrains.compose.resources.StringResource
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
    fun addInfo(kind: String, uuid: String, title: String, spaceId: Long, noteId: Long? = null) {
        result[kind to uuid] = ResolvedSharedOutInfo(
            title = title,
            spaceId = spaceId,
            noteId = noteId,
            isMissingLocally = false,
        )
    }
    fun addFolder(spaceId: Long, folderBranch: FolderBranch) {
        val folder = folderBranch.folder
        addInfo(SHARED_KIND_FOLDER, folder.uuid, folder.name, spaceId)
        for (note in folderBranch.notes) {
            addInfo(SHARED_KIND_NOTE, note.uuid, note.title.ifBlank { note.uuid.take(8) }, spaceId, note.id)
        }
    }
    for (spaceBranch in spacesTree.spaces) {
        val spaceId = spaceBranch.space.id
        for (containerBranch in spaceBranch.tree.containers) {
            val container = containerBranch.container
            addInfo(SHARED_KIND_CONTAINER, container.uuid, container.name, spaceId)
            for (note in containerBranch.notes) {
                addInfo(SHARED_KIND_NOTE, note.uuid, note.title.ifBlank { note.uuid.take(8) }, spaceId, note.id)
            }
            for (folderBranch in containerBranch.folders) addFolder(spaceId, folderBranch)
        }
        for (folderBranch in spaceBranch.tree.folders) addFolder(spaceId, folderBranch)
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
    val insetGroupColors = rememberSettingsInsetGroupColors()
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
            SettingsFilterInput(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = stringResource(Res.string.settings_sharing_filter_placeholder),
                inputTestTag = "sharing_filter_input",
            )
        }

        val showOut = (activeTab == SharingTab.All || activeTab == SharingTab.Outgoing) && filteredOut.isNotEmpty()
        val showIn = (activeTab == SharingTab.All || activeTab == SharingTab.Incoming) && filteredIn.isNotEmpty()
        val showLanSpaces = (activeTab == SharingTab.All || activeTab == SharingTab.Lan) && filteredLanSpaces.isNotEmpty()
        val showLanPeers = (activeTab == SharingTab.All || activeTab == SharingTab.Lan) && filteredLanPeers.isNotEmpty()

        if (!showOut && !showIn && !showLanSpaces && !showLanPeers) {
            SettingsEmptyNoticeCard(text = stringResource(Res.string.settings_sharing_filter_empty))
        }

        if (showOut) {
            SharingGroupListCard(
                title = stringResource(Res.string.settings_sharing_group_outgoing),
                items = filteredOut,
                colors = insetGroupColors,
            ) { out ->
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

        if (showIn) {
            SharingGroupListCard(
                title = stringResource(Res.string.settings_sharing_group_incoming),
                items = filteredIn,
                colors = insetGroupColors,
            ) { link ->
                IncomingShareRow(link = link, greenColor = greenColor, callbacks = callbacks)
            }
        }

        if (showLanSpaces) {
            SharingGroupListCard(
                title = stringResource(Res.string.settings_sharing_group_lan_spaces),
                items = filteredLanSpaces,
                colors = insetGroupColors,
            ) { space ->
                LanSpaceRow(
                    space = space,
                    status = lanRoomStatuses[space.uuid],
                    isProtected = space.uuid in lanProtectedRoomUuids,
                    greenColor = greenColor,
                    callbacks = callbacks,
                )
            }
        }

        if (showLanPeers) {
            SharingGroupListCard(
                title = stringResource(Res.string.settings_sharing_group_lan_peers),
                items = filteredLanPeers,
                colors = insetGroupColors,
                dividerStartPadding = 25.dp,
            ) { peer ->
                DetectedLanPeerRow(
                    peer = peer,
                    joinedLanRoomUuids = joinedLanRoomUuids,
                    greenColor = greenColor,
                    onJoinRoom = callbacks.onJoinLanRoom,
                )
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
private fun <T> SharingGroupListCard(
    title: String,
    items: List<T>,
    colors: SettingsInsetGroupColors,
    dividerStartPadding: Dp = 31.dp,
    rowContent: @Composable (T) -> Unit,
) {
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
            SettingsStatusPill(
                text = items.size.toString(),
                textColor = Notee.colors.textMuted,
                backgroundColor = colors.badgeBg,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(colors.bg)
                .border(0.75.dp, colors.border, RoundedCornerShape(9.dp)),
        ) {
            items.forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.divider,
                        modifier = Modifier.padding(start = dividerStartPadding),
                    )
                }
                rowContent(item)
            }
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
    SettingsStatusPill(
        text = stringResource(labelRes),
        textColor = tint,
        backgroundColor = tint.copy(alpha = 0.14f),
        fontSize = 10.sp,
        softWrap = false,
    )
}

@Composable
private fun SharingItemRowShell(
    leadingIcon: ImageVector,
    leadingTint: Color = Notee.colors.textMuted,
    primaryActionIcon: ImageVector,
    primaryActionTooltip: StringResource,
    primaryActionTint: Color = Notee.colors.textMuted,
    primaryActionTestTag: String? = null,
    onPrimaryAction: () -> Unit,
    menuTestTag: String? = null,
    menuEntries: @Composable (closeMenu: () -> Unit) -> List<NoteeMenuEntry>,
    titleContent: @Composable () -> Unit,
    subtitleContent: @Composable () -> Unit,
    drawerContent: (@Composable () -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val row: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = leadingTint,
                modifier = Modifier.size(14.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                titleContent()
                subtitleContent()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                NoteeIconButton(
                    icon = primaryActionIcon,
                    onClick = onPrimaryAction,
                    tooltip = primaryActionTooltip,
                    size = 26.dp,
                    iconSize = 14.dp,
                    tint = primaryActionTint,
                    modifier = primaryActionTestTag?.let { Modifier.testTag(it) } ?: Modifier,
                )
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Dots,
                        onClick = { menuOpen = true },
                        tooltip = Res.string.a11y_shared_item_menu,
                        size = 26.dp,
                        iconSize = 14.dp,
                        tint = Notee.colors.textMuted,
                        modifier = menuTestTag?.let { Modifier.testTag(it) } ?: Modifier,
                    )
                    if (menuOpen) {
                        NoteeMenu(
                            expanded = true,
                            onDismissRequest = { menuOpen = false },
                            entries = menuEntries { menuOpen = false },
                        )
                    }
                }
            }
        }
    }
    if (drawerContent != null) {
        Column(modifier = Modifier.fillMaxWidth()) {
            row()
            drawerContent()
        }
    } else {
        row()
    }
}

@Composable
private fun sharingModeSwitchEntries(
    currentMode: String,
    onSelectMode: (String) -> Unit,
): List<NoteeMenuEntry> {
    val targets = when (currentMode) {
        SHARED_MODE_UNIVERSAL -> listOf(
            Triple(Res.string.share_drive_switch_noteelus_ro, ActionbarIconPack.Link, SHARED_MODE_READ_ONLY),
            Triple(Res.string.share_drive_switch_noteelus_rw, ActionbarIconPack.Pencil, SHARED_MODE_READ_WRITE),
        )
        SHARED_MODE_READ_WRITE -> listOf(
            Triple(Res.string.share_drive_switch_read_only, ActionbarIconPack.Link, SHARED_MODE_READ_ONLY),
            Triple(Res.string.share_drive_switch_universal, ActionbarIconPack.World, SHARED_MODE_UNIVERSAL),
        )
        else -> listOf(
            Triple(Res.string.share_drive_enable_write, ActionbarIconPack.Pencil, SHARED_MODE_READ_WRITE),
            Triple(Res.string.share_drive_switch_universal, ActionbarIconPack.World, SHARED_MODE_UNIVERSAL),
        )
    }
    return targets.map { (labelRes, icon, mode) ->
        NoteeMenuEntry.Action(
            label = stringResource(labelRes),
            icon = icon,
            onClick = { onSelectMode(mode) },
        )
    }
}

@Composable
private fun RevocablePillChip(
    text: String,
    revokeTooltip: StringResource,
    onRevoke: () -> Unit,
) {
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
            text = text,
            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.text),
        )
        NoteeIconButton(
            icon = NoteeIconPack.X,
            onClick = onRevoke,
            tooltip = revokeTooltip,
            size = 18.dp,
            iconSize = 11.dp,
            tint = Notee.colors.textMuted,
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

    SharingItemRowShell(
        leadingIcon = kindIconFor(out.itemKind),
        primaryActionIcon = ActionbarIconPack.Link,
        primaryActionTooltip = Res.string.share_drive_copy_link,
        primaryActionTint = Notee.colors.link,
        primaryActionTestTag = "sharing_copy_out_${out.itemUuid}",
        onPrimaryAction = { callbacks.onCopyShareUrl(out.shareUrl) },
        menuTestTag = "sharing_menu_out_${out.itemUuid}",
        menuEntries = { closeMenu ->
            buildList {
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
                                closeMenu()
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
                            onClick = { closeMenu(); callbacks.onOpenAddCollaborator(out) },
                        ),
                    )
                    add(
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.settings_sharing_collabs_manage, collabs.size),
                            onClick = { closeMenu(); onToggleCollabs() },
                        ),
                    )
                }
                add(NoteeMenuEntry.Divider)
                addAll(
                    sharingModeSwitchEntries(out.accessMode) { targetMode ->
                        closeMenu()
                        callbacks.onSetPublicShareMode(out, targetMode)
                    },
                )
                add(NoteeMenuEntry.Divider)
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_stop),
                        icon = ActionbarIconPack.Unlink,
                        isDestructive = true,
                        onClick = { closeMenu(); callbacks.onStopPublicSharing(out) },
                    ),
                )
            }
        },
        titleContent = {
            Text(
                text = info.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
        },
        subtitleContent = {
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
        },
        drawerContent = if (collabsExpanded && out.accessMode == SHARED_MODE_READ_WRITE) {
            {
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
                                RevocablePillChip(
                                    text = "#${collabId.take(6)}",
                                    revokeTooltip = Res.string.settings_sharing_collab_revoke,
                                    onRevoke = { callbacks.onRemoveCollaborator(out, collabId) },
                                )
                            }
                        }
                    }
                }
            }
        } else null,
    )
}

@Composable
private fun IncomingShareRow(
    link: SharedLinkEntity,
    greenColor: Color,
    callbacks: SharingSettingsCallbacks,
) {
    val hasError = !link.lastError.isNullOrBlank()
    val syncLabel = if (hasError) {
        stringResource(Res.string.shared_with_me_sync_error)
    } else {
        link.lastSyncedAtMillis?.let { formatDriveDateTime(Instant.fromEpochMilliseconds(it)) }
    }

    SharingItemRowShell(
        leadingIcon = kindIconFor(link.kind),
        primaryActionIcon = ActionbarIconPack.Refresh,
        primaryActionTooltip = Res.string.shared_with_me_refresh,
        onPrimaryAction = { callbacks.onSyncSharedLink(link.id) },
        menuEntries = { closeMenu ->
            buildList {
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_copy_link),
                        icon = ActionbarIconPack.Link,
                        onClick = { closeMenu(); callbacks.onCopyShareUrl(drivePublicShareUrl(link.manifestFileId)) },
                    ),
                )
                if (link.accessMode == SHARED_MODE_READ_WRITE) {
                    add(
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.share_contrib_return_link_menu),
                            icon = ActionbarIconPack.LinkPlus,
                            onClick = { closeMenu(); callbacks.onCopyCollaboratorReturnLink(link.id) },
                        ),
                    )
                }
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.shared_with_me_copy_to_space),
                        icon = ActionbarIconPack.Files,
                        onClick = { closeMenu(); callbacks.onDuplicateSharedLink(link.id) },
                    ),
                )
                add(NoteeMenuEntry.Divider)
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.shared_with_me_disconnect),
                        icon = ActionbarIconPack.Unlink,
                        isDestructive = true,
                        onClick = { closeMenu(); callbacks.onDisconnectSharedLink(link.id) },
                    ),
                )
            }
        },
        titleContent = {
            Text(
                text = link.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
        },
        subtitleContent = {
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
        },
    )
}

@Composable
private fun LanSpaceRow(
    space: SpaceEntity,
    status: LanRoomStatus?,
    isProtected: Boolean,
    greenColor: Color,
    callbacks: SharingSettingsCallbacks,
) {
    val spaceTint = accentColorOf(space.accentColor ?: AccentColor.Coral)
    val connectedCount = status?.connectedCount ?: 0

    SharingItemRowShell(
        leadingIcon = ActionbarIconPack.LanWifi,
        leadingTint = spaceTint,
        primaryActionIcon = ActionbarIconPack.FileSymlink,
        primaryActionTooltip = Res.string.settings_sharing_open_space,
        onPrimaryAction = { callbacks.onOpenSpace(space.id) },
        menuEntries = { closeMenu ->
            listOf(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.settings_sharing_open_space),
                    icon = ActionbarIconPack.FileSymlink,
                    onClick = { closeMenu(); callbacks.onOpenSpace(space.id) },
                ),
                NoteeMenuEntry.Divider,
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.settings_sharing_leave_lan),
                    icon = ActionbarIconPack.Unlink,
                    isDestructive = true,
                    onClick = { closeMenu(); callbacks.onLeaveLanSpace(space.id) },
                ),
            )
        },
        titleContent = {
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
        },
        subtitleContent = {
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
        },
    )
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
