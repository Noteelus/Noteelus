package com.melanoxy.noteelus.ui.components.space

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanRoomAnnouncement
import com.melanoxy.noteelus.data.lan.LanRoomAuthRequired
import com.melanoxy.noteelus.data.lan.LanRoomStatus
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.displayDriveAccountEmail
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.platform.InstalledBrowser
import com.melanoxy.noteelus.core.platform.LinkBrowserChoice
import com.melanoxy.noteelus.core.platform.LinkBrowserScope
import com.melanoxy.noteelus.ui.components.items.menu.linkBrowserSubMenu
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerDrag
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonBox
import com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LockOpen
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Palette
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.HardDrive
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAccentDots
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_space_menu
import com.melanoxy.noteelus.core.resources.a11y_space_new
import com.melanoxy.noteelus.core.resources.a11y_space_new_with_lan
import com.melanoxy.noteelus.core.resources.a11y_space_switch
import com.melanoxy.noteelus.core.resources.a11y_space_switcher
import com.melanoxy.noteelus.core.resources.lan_space_badge
import com.melanoxy.noteelus.core.resources.lan_space_change_password
import com.melanoxy.noteelus.core.resources.lan_space_connected_count
import com.melanoxy.noteelus.core.resources.lan_space_create_generic
import com.melanoxy.noteelus.core.resources.lan_space_create_with_peer
import com.melanoxy.noteelus.core.resources.lan_space_enter_password
import com.melanoxy.noteelus.core.resources.lan_space_join_room
import com.melanoxy.noteelus.core.resources.lan_space_leave
import com.melanoxy.noteelus.core.resources.lan_space_password_required
import com.melanoxy.noteelus.core.resources.lan_space_set_password
import com.melanoxy.noteelus.core.resources.lan_space_waiting
import com.melanoxy.noteelus.core.resources.settings_accent_blue
import com.melanoxy.noteelus.core.resources.settings_accent_coral
import com.melanoxy.noteelus.core.resources.settings_accent_gold
import com.melanoxy.noteelus.core.resources.settings_accent_green
import com.melanoxy.noteelus.core.resources.settings_accent_violet
import com.melanoxy.noteelus.core.resources.space_accent_color
import com.melanoxy.noteelus.core.resources.space_accent_default
import com.melanoxy.noteelus.core.resources.space_delete
import com.melanoxy.noteelus.core.resources.space_download_zip
import com.melanoxy.noteelus.core.resources.space_drive_account
import com.melanoxy.noteelus.core.resources.space_drive_add_account
import com.melanoxy.noteelus.core.resources.space_drive_primary
import com.melanoxy.noteelus.core.resources.space_drive_primary_with_email
import com.melanoxy.noteelus.core.resources.space_name_hint
import com.melanoxy.noteelus.core.resources.space_new
import com.melanoxy.noteelus.core.resources.space_rename
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// Visual indicator matching Noteelus's subtle DA: 5.5.dp color dot + Inter numeral, no boxy fill.
@Composable
fun SpaceDotAndNumber(
    number: Int,
    color: Color,
    isActive: Boolean,
    textColor: Color = if (isActive) Notee.colors.text else Notee.colors.textMuted,
    dotSizeDp: Float = 5.5f,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(dotSizeDp.dp).clip(CircleShape).background(color))
        Text(
            text = number.toString(),
            style = NoteeStyle().copy(
                fontFamily = NoteeFontFamily(),
                fontSize = 12.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun accentSwatches(): List<Pair<Color, String>> = AccentColor.entries.map { color ->
    accentColorOf(color) to stringResource(
        when (color) {
            AccentColor.Coral -> Res.string.settings_accent_coral
            AccentColor.Blue -> Res.string.settings_accent_blue
            AccentColor.Green -> Res.string.settings_accent_green
            AccentColor.Violet -> Res.string.settings_accent_violet
            AccentColor.Gold -> Res.string.settings_accent_gold
            is AccentColor.Custom -> Res.string.settings_accent_coral
        }
    )
}

private val LanOnlineBlue = ElectricBlueColor

@Composable
fun spaceMenuEntries(
    space: SpaceEntity,
    canDelete: Boolean,
    primaryDriveEmail: String?,
    secondaryDriveEmails: List<String>,
    onRename: () -> Unit,
    onSetAccentColor: (AccentColor?) -> Unit,
    onSetDriveAccount: (String?) -> Unit,
    onAddSecondaryDriveAccount: () -> Unit,
    onDownloadZip: () -> Unit,
    onDelete: () -> Unit,
    onLeaveLanSpace: (() -> Unit)? = null,
    isLanProtected: Boolean = false,
    lanAuthRequired: Boolean = false,
    onManageLanPassword: (() -> Unit)? = null,
    onUnlockLanSpace: (() -> Unit)? = null,
    installedBrowsers: List<InstalledBrowser> = emptyList(),
    linkBrowserOverrides: Map<String, String> = emptyMap(),
    onSetLinkBrowser: ((LinkBrowserChoice) -> Unit)? = null,
): List<NoteeMenuEntry> {
    val swatches = accentSwatches()
    val defaultAccentLabel = stringResource(Res.string.space_accent_default) + if (space.accentColor == null) "  ✓" else ""
    val displayEmail = space.displayDriveAccountEmail
    val primaryLabel = (if (primaryDriveEmail != null) {
        stringResource(Res.string.space_drive_primary_with_email, primaryDriveEmail)
    } else {
        stringResource(Res.string.space_drive_primary)
    }) + if (displayEmail == null) "  ✓" else ""
    val driveEntries = buildList {
        add(NoteeMenuEntry.Action(label = primaryLabel, onClick = { onSetDriveAccount(null) }))
        secondaryDriveEmails.forEach { email ->
            val selected = displayEmail.equals(email, ignoreCase = true)
            add(NoteeMenuEntry.Action(label = email + if (selected) "  ✓" else "", onClick = { onSetDriveAccount(email) }))
        }
        add(NoteeMenuEntry.Divider)
        add(NoteeMenuEntry.Action(label = stringResource(Res.string.space_drive_add_account), icon = ActionbarIconPack.Plus, onClick = onAddSecondaryDriveAccount))
    }
    return buildList {
        add(NoteeMenuEntry.Action(stringResource(Res.string.space_rename), ActionbarIconPack.Pencil, onClick = onRename))
        add(
            NoteeMenuEntry.SubMenu(
                label = stringResource(Res.string.space_accent_color),
                icon = ActionbarIconPack.Palette,
                entries = listOf(
                    NoteeMenuEntry.Action(defaultAccentLabel, onClick = { onSetAccentColor(null) }),
                    NoteeMenuEntry.Swatches(
                        swatches = swatches,
                        selectedIndex = space.accentColor?.let { AccentColor.entries.indexOf(it) },
                        onSelect = { onSetAccentColor(AccentColor.entries[it]) },
                        selectedCustomHex = (space.accentColor as? AccentColor.Custom)?.hex,
                        onSelectCustomHex = { onSetAccentColor(AccentColor.Custom(it)) },
                    ),
                ),
            )
        )
        if (space.isLanSpace) {
            if (lanAuthRequired && onUnlockLanSpace != null) {
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.lan_space_enter_password),
                        icon = ActionbarIconPack.LockOpen,
                        onClick = onUnlockLanSpace,
                    )
                )
            }
            if (onManageLanPassword != null) {
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(
                            if (isLanProtected) Res.string.lan_space_change_password else Res.string.lan_space_set_password
                        ),
                        icon = ActionbarIconPack.Lock,
                        onClick = onManageLanPassword,
                    )
                )
            }
        } else {
            add(
                NoteeMenuEntry.SubMenu(
                    label = stringResource(Res.string.space_drive_account),
                    icon = NoteeIconPack.HardDrive,
                    entries = driveEntries,
                )
            )
        }
        if (onSetLinkBrowser != null) {
            linkBrowserSubMenu(
                scope = LinkBrowserScope.SPACE,
                nodeUuid = space.uuid,
                installedBrowsers = installedBrowsers,
                overrides = linkBrowserOverrides,
                onSelect = onSetLinkBrowser,
            )?.let { add(it) }
        }
        add(NoteeMenuEntry.Action(stringResource(Res.string.space_download_zip), ActionbarIconPack.Download, onClick = onDownloadZip))
        add(NoteeMenuEntry.Divider)
        add(
            NoteeMenuEntry.Action(
                label = stringResource(if (space.isLanSpace) Res.string.lan_space_leave else Res.string.space_delete),
                icon = ActionbarIconPack.Trash,
                isDestructive = true,
                isEnabled = canDelete,
                onClick = if (space.isLanSpace && onLeaveLanSpace != null) onLeaveLanSpace else onDelete,
            )
        )
    }
}

@Composable
fun ExplorerSpaceHeader(
    space: SpaceEntity,
    spaceIndex: Int,
    defaultAccent: AccentColor,
    canDelete: Boolean,
    primaryDriveEmail: String?,
    secondaryDriveEmails: List<String>,
    onRename: () -> Unit,
    onSetAccentColor: (AccentColor?) -> Unit,
    onSetDriveAccount: (String?) -> Unit,
    onAddSecondaryDriveAccount: () -> Unit,
    onDownloadZip: () -> Unit,
    onDelete: () -> Unit,
    lanStatus: LanRoomStatus? = null,
    onLeaveLanSpace: (() -> Unit)? = null,
    isLanProtected: Boolean = false,
    lanAuthRequired: LanRoomAuthRequired? = null,
    onManageLanPassword: (() -> Unit)? = null,
    onUnlockLanSpace: (() -> Unit)? = null,
    installedBrowsers: List<InstalledBrowser> = emptyList(),
    linkBrowserOverrides: Map<String, String> = emptyMap(),
    onSetLinkBrowser: ((LinkBrowserChoice) -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val resolvedColor = accentColorOf(space.accentColor ?: defaultAccent)
    val pillInteraction = remember { MutableInteractionSource() }
    val pillHovered by pillInteraction.collectIsHoveredAsState()
    val pillShape = RoundedCornerShape(6.dp)
    val fontFamily = NoteeFontFamily()

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                            onClick = {
                                if (lanAuthRequired != null && onUnlockLanSpace != null) {
                                    onUnlockLanSpace()
                                } else {
                                    menuOpen = true
                                }
                            },
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpaceDotAndNumber(number = spaceIndex + 1, color = resolvedColor, isActive = true)
                    Spacer(Modifier.width(7.dp))
                    val displayEmail = space.displayDriveAccountEmail
                    Text(
                        text = space.name,
                        style = NoteeStyle().copy(
                            fontFamily = fontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.text,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (displayEmail == null || space.isLanSpace) Modifier.weight(1f, fill = false) else Modifier,
                    )
                    if (space.isLanSpace) {
                        val peerCount = lanStatus?.connectedCount ?: 0
                        val lanLabel = stringResource(Res.string.lan_space_badge)
                        val needsAuth = lanAuthRequired != null
                        val statusText = when {
                            needsAuth -> stringResource(Res.string.lan_space_password_required)
                            peerCount > 0 -> stringResource(Res.string.lan_space_connected_count, peerCount)
                            else -> stringResource(Res.string.lan_space_waiting)
                        }
                        if (isLanProtected || needsAuth) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = ActionbarIconPack.Lock,
                                contentDescription = null,
                                tint = if (needsAuth) Notee.colors.accent else Notee.colors.textMuted,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Box(
                            Modifier
                                .size(5.5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        needsAuth -> Notee.colors.accent
                                        peerCount > 0 -> LanOnlineBlue
                                        else -> Notee.colors.textMuted.copy(alpha = 0.5f)
                                    }
                                )
                        )
                        Text(
                            text = " $lanLabel · $statusText",
                            style = NoteeStyle().copy(
                                fontFamily = fontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (needsAuth) FontWeight.Medium else FontWeight.Normal,
                                color = if (needsAuth) Notee.colors.accent else Notee.colors.textMuted,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    } else displayEmail?.let { email ->
                        Text(
                            text = " · $email",
                            style = NoteeStyle().copy(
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
            Box {
                NoteeIconButton(
                    icon = ActionbarIconPack.Dots,
                    onClick = { menuOpen = true },
                    tooltip = Res.string.a11y_space_menu,
                    size = 24.dp,
                    iconSize = 14.dp,
                    tint = Notee.colors.icon,
                )
                NoteeMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    entries = spaceMenuEntries(
                        space = space,
                        canDelete = canDelete,
                        primaryDriveEmail = primaryDriveEmail,
                        secondaryDriveEmails = secondaryDriveEmails,
                        onRename = onRename,
                        onSetAccentColor = onSetAccentColor,
                        onSetDriveAccount = onSetDriveAccount,
                        onAddSecondaryDriveAccount = onAddSecondaryDriveAccount,
                        onDownloadZip = onDownloadZip,
                        onDelete = onDelete,
                        onLeaveLanSpace = onLeaveLanSpace,
                        isLanProtected = isLanProtected,
                        lanAuthRequired = lanAuthRequired != null,
                        onManageLanPassword = onManageLanPassword,
                        onUnlockLanSpace = onUnlockLanSpace,
                        installedBrowsers = installedBrowsers,
                        linkBrowserOverrides = linkBrowserOverrides,
                        onSetLinkBrowser = onSetLinkBrowser,
                    ),
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExplorerSpaceStrip(
    spaces: List<SpaceEntity>,
    activeSpaceId: Long?,
    defaultAccent: AccentColor,
    matchingSpaceIds: Set<Long> = emptySet(),
    isFiltered: Boolean = false,
    isTouch: Boolean = false,
    explorerDrag: ExplorerDrag? = null,
    primaryDriveEmail: String? = null,
    secondaryDriveEmails: List<String> = emptyList(),
    onSelectSpace: (Long) -> Unit,
    onCreateSpace: () -> Unit,
    onReorderSpaces: (List<Long>) -> Unit,
    onRenameSpace: (Long) -> Unit,
    onSetAccentColor: (Long, AccentColor?) -> Unit,
    onSetDriveAccount: (Long, String?) -> Unit,
    onAddSecondaryDriveAccount: (Long) -> Unit,
    onDownloadSpaceZip: (Long) -> Unit,
    onDeleteSpace: (Long) -> Unit,
    lanPeers: List<LanPeer> = emptyList(),
    lanRoomStatusByUuid: Map<String, LanRoomStatus> = emptyMap(),
    lanProtectedRoomUuids: Set<String> = emptySet(),
    lanRoomAuthRequiredByUuid: Map<String, LanRoomAuthRequired> = emptyMap(),
    onCreateLanSpace: (LanPeer?) -> Unit = {},
    onJoinLanRoom: (LanRoomAnnouncement, LanPeer) -> Unit = { _, _ -> },
    onLeaveLanSpace: (Long) -> Unit = {},
    onManageLanPassword: (Long) -> Unit = {},
    onUnlockLanSpace: (Long) -> Unit = {},
    installedBrowsers: List<InstalledBrowser> = emptyList(),
    linkBrowserOverrides: Map<String, String> = emptyMap(),
    onSetSpaceLinkBrowser: ((String, LinkBrowserChoice) -> Unit)? = null,
) {
    val pillBounds = remember { mutableStateMapOf<Long, Rect>() }
    val latestSpaces by rememberUpdatedState(spaces)
    var draggingSpaceId by remember { mutableStateOf<Long?>(null) }
    var dragDeltaX by remember { mutableFloatStateOf(0f) }
    var menuForSpaceId by remember { mutableStateOf<Long?>(null) }
    var menuOffset by remember { mutableStateOf<Offset?>(null) }

    val pillHeight = if (isTouch) 38.dp else 24.dp
    val pillCorner = if (isTouch) 9.dp else 7.dp
    val pillShape = RoundedCornerShape(pillCorner)
    val dockShape = RoundedCornerShape(if (isTouch) 12.dp else 10.dp)
    val dockPadding = if (isTouch) 4.dp else 3.dp
    val pillFontSize = if (isTouch) 13.5.sp else 11.5.sp

    val density = LocalDensity.current
    val pillLocalRects = remember { mutableStateMapOf<Long, Pair<Float, Float>>() }
    val indicatorX = remember { Animatable(0f) }
    val indicatorWidth = remember { Animatable(0f) }
    var indicatorInitialized by remember { mutableStateOf(false) }

    val targetIndicatorRect = activeSpaceId?.let { pillLocalRects[it] }
    LaunchedEffect(activeSpaceId, targetIndicatorRect) {
        val (targetX, targetW) = targetIndicatorRect ?: return@LaunchedEffect
        if (!indicatorInitialized) {
            indicatorX.snapTo(targetX)
            indicatorWidth.snapTo(targetW)
            indicatorInitialized = true
        } else {
            val animSpec = spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 520f,
                visibilityThreshold = 0.5f,
            )
            coroutineScope {
                launch { indicatorX.animateTo(targetX, animSpec) }
                launch { indicatorWidth.animateTo(targetW, animSpec) }
            }
        }
    }

    // Centered floating Arc-style dock (Piste B) inside the bottom foot of the Space card.
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .clip(dockShape)
                    .background(Notee.colors.insetBg, dockShape)
                    .horizontalScroll(rememberScrollState())
                    .padding(dockPadding),
            ) {
                if (indicatorInitialized && indicatorWidth.value > 0f && draggingSpaceId == null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(indicatorX.value.roundToInt(), 0) }
                            .width(with(density) { indicatorWidth.value.toDp() })
                            .height(pillHeight)
                            .background(Notee.colors.cardBg, pillShape)
                            .border(1.dp, Notee.colors.cardBorder, pillShape),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isTouch) 6.dp else 4.dp),
                ) {
                    spaces.forEachIndexed { index, space ->
                        val isActive = space.id == activeSpaceId
                        val isDropTarget = explorerDrag?.targetSpaceId == space.id
                        val hasFilterMatch = isFiltered && space.id in matchingSpaceIds
                        val resolvedColor = accentColorOf(space.accentColor ?: defaultAccent)
                        val interactionSource = remember { MutableInteractionSource() }
                        val hovered by interactionSource.collectIsHoveredAsState()
                        val showInlineCard = isActive && (draggingSpaceId != null || !indicatorInitialized)
                        val bg by animateColorAsState(
                            targetValue = when {
                                showInlineCard -> Notee.colors.cardBg
                                isDropTarget -> resolvedColor.copy(alpha = if (Notee.colors.isDark) 0.26f else 0.20f)
                                hovered && !isActive -> Notee.colors.menuLit
                                else -> Color.Transparent
                            },
                            animationSpec = tween(110),
                        )
                        val switchLabel = stringResource(Res.string.a11y_space_switch, space.name)

                        DisposableEffect(space.id, explorerDrag) {
                            onDispose {
                                pillBounds.remove(space.id)
                                pillLocalRects.remove(space.id)
                                explorerDrag?.spacePills?.remove(space.id)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .onPlaced { coords ->
                                    pillLocalRects[space.id] = coords.positionInParent().x to coords.size.width.toFloat()
                                }
                                .offset {
                                    if (draggingSpaceId == space.id) IntOffset(dragDeltaX.roundToInt(), 0) else IntOffset.Zero
                                }
                                .onGloballyPositioned { coords ->
                                    pillBounds[space.id] = coords.boundsInRoot()
                                    explorerDrag?.spacePills?.set(space.id, coords)
                                }
                                .height(pillHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(pillHeight)
                                    .clip(pillShape)
                                    .background(bg, pillShape)
                                    .then(
                                        when {
                                            isDropTarget -> Modifier.border(1.dp, resolvedColor, pillShape)
                                            showInlineCard -> Modifier.border(1.dp, Notee.colors.cardBorder, pillShape)
                                            else -> Modifier
                                        }
                                    )
                            .hoverable(interactionSource)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics {
                                contentDescription = switchLabel
                                selected = isActive
                                role = Role.Tab
                            }
                            .pointerInput(space.id) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            val change = event.changes.firstOrNull()
                                            menuOffset = change?.position
                                            menuForSpaceId = space.id
                                        }
                                    }
                                }
                            }
                            .then(
                                if (spaces.size >= 2) {
                                    Modifier.pointerInput(space.id) {
                                        detectHorizontalDragGestures(
                                            onDragStart = {
                                                draggingSpaceId = space.id
                                                dragDeltaX = 0f
                                            },
                                            onDragEnd = {
                                                val current = latestSpaces
                                                val fromIdx = current.indexOfFirst { it.id == space.id }
                                                val draggedBounds = pillBounds[space.id]
                                                if (fromIdx >= 0 && draggedBounds != null) {
                                                    val center = draggedBounds.center.x + dragDeltaX
                                                    val targetIdx = current.indexOfFirst { candidate ->
                                                        val b = pillBounds[candidate.id]
                                                        b != null && center in b.left..b.right
                                                    }
                                                    if (targetIdx >= 0 && targetIdx != fromIdx) {
                                                        val reordered = current.toMutableList()
                                                        val item = reordered.removeAt(fromIdx)
                                                        reordered.add(targetIdx, item)
                                                        onReorderSpaces(reordered.map { it.id })
                                                    }
                                                }
                                                draggingSpaceId = null
                                                dragDeltaX = 0f
                                            },
                                            onDragCancel = {
                                                draggingSpaceId = null
                                                dragDeltaX = 0f
                                            },
                                            onHorizontalDrag = { change, dragAmount ->
                                                change.consume()
                                                dragDeltaX += dragAmount
                                            },
                                        )
                                    }
                                } else Modifier
                            )
                            .combinedClickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelectSpace(space.id) },
                                onLongClick = {
                                    menuOffset = null
                                    menuForSpaceId = space.id
                                },
                            )
                            .padding(horizontal = if (isTouch) 11.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val dotColor by animateColorAsState(
                            targetValue = if (isActive) resolvedColor else resolvedColor.copy(alpha = 0.72f),
                            animationSpec = tween(160),
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isActive) Notee.colors.text else Notee.colors.textMuted,
                            animationSpec = tween(160),
                        )
                        Box(
                            Modifier
                                .size(if (isTouch) 7.dp else 6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = (index + 1).toString(),
                            style = NoteeStyle().copy(
                                fontFamily = NoteeFontFamily(),
                                fontSize = pillFontSize,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                color = textColor,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (space.isLanSpace) {
                            val connected = (lanRoomStatusByUuid[space.uuid]?.connectedCount ?: 0) > 0
                            val needsAuth = space.uuid in lanRoomAuthRequiredByUuid
                            val isProtected = space.uuid in lanProtectedRoomUuids
                            Box(
                                Modifier
                                    .size(if (isTouch) 5.5.dp else 4.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            needsAuth -> Notee.colors.accent
                                            connected -> LanOnlineBlue
                                            else -> Notee.colors.textMuted.copy(alpha = 0.45f)
                                        }
                                    )
                            )
                            if (isProtected || needsAuth) {
                                Icon(
                                    imageVector = ActionbarIconPack.Lock,
                                    contentDescription = null,
                                    tint = if (needsAuth) Notee.colors.accent else Notee.colors.textMuted,
                                    modifier = Modifier.size(if (isTouch) 11.dp else 9.5.dp),
                                )
                            }
                            Text(
                                text = stringResource(Res.string.lan_space_badge),
                                style = NoteeStyle().copy(
                                    fontFamily = NoteeFontFamily(),
                                    fontSize = if (isTouch) 10.sp else 9.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Notee.colors.textMuted,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    if (hasFilterMatch && !isActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 1.dp, y = (-1).dp)
                                .size(5.5.dp)
                                .clip(CircleShape)
                                .background(resolvedColor)
                                .border(1.dp, Notee.colors.cardBg, CircleShape),
                        )
                    }

                    NoteeMenu(
                        expanded = menuForSpaceId == space.id,
                        onDismissRequest = { menuForSpaceId = null },
                        entries = spaceMenuEntries(
                            space = space,
                            canDelete = spaces.size > 1,
                            primaryDriveEmail = primaryDriveEmail,
                            secondaryDriveEmails = secondaryDriveEmails,
                            onRename = { onRenameSpace(space.id) },
                            onSetAccentColor = { onSetAccentColor(space.id, it) },
                            onSetDriveAccount = { onSetDriveAccount(space.id, it) },
                            onAddSecondaryDriveAccount = { onAddSecondaryDriveAccount(space.id) },
                            onDownloadZip = { onDownloadSpaceZip(space.id) },
                            onDelete = { onDeleteSpace(space.id) },
                            onLeaveLanSpace = { onLeaveLanSpace(space.id) },
                            isLanProtected = space.uuid in lanProtectedRoomUuids,
                            lanAuthRequired = space.uuid in lanRoomAuthRequiredByUuid,
                            onManageLanPassword = { onManageLanPassword(space.id) },
                            onUnlockLanSpace = { onUnlockLanSpace(space.id) },
                            installedBrowsers = installedBrowsers,
                            linkBrowserOverrides = linkBrowserOverrides,
                            onSetLinkBrowser = onSetSpaceLinkBrowser?.let { cb -> { choice -> cb(space.uuid, choice) } },
                        ),
                        at = menuOffset,
                    )
                }
            }

            // Borderless '+' button inside the dock; when LAN peers are detected, opens a quick
            // chooser to create a standard Space, join an open LAN Space, or start one with a peer.
            val addInteraction = remember { MutableInteractionSource() }
            val addHovered by addInteraction.collectIsHoveredAsState()
            val addBg by animateColorAsState(
                targetValue = if (addHovered) Notee.colors.menuLit else Color.Transparent,
                animationSpec = tween(110),
            )
            var addMenuOpen by remember { mutableStateOf(false) }
            val hasLanPeers = lanPeers.isNotEmpty()
            val addLabel = stringResource(if (hasLanPeers) Res.string.a11y_space_new_with_lan else Res.string.a11y_space_new)
            Box(
                modifier = Modifier
                    .size(pillHeight)
                    .clip(pillShape)
                    .background(addBg, pillShape)
                    .hoverable(addInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = addInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            if (hasLanPeers) addMenuOpen = true else onCreateSpace()
                        },
                    )
                    .semantics { contentDescription = addLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Plus,
                    contentDescription = null,
                    modifier = Modifier.size(if (isTouch) 17.dp else 13.dp),
                    tint = Notee.colors.textMuted,
                )
                if (hasLanPeers) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-3).dp, y = 3.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(LanOnlineBlue)
                            .border(1.dp, Notee.colors.insetBg, CircleShape),
                    )
                }
                val joinedRoomUuids = remember(spaces) { spaces.mapTo(HashSet()) { it.uuid } }
                val remoteRooms = remember(lanPeers, joinedRoomUuids) {
                    val bestByRoom = LinkedHashMap<String, Pair<LanRoomAnnouncement, LanPeer>>()
                    lanPeers.forEach { peer ->
                        peer.activeRooms
                            .filter { it.roomUuid !in joinedRoomUuids }
                            .forEach { room ->
                                val prev = bestByRoom[room.roomUuid]
                                if (prev == null || room.roomMetaUpdatedAtMillis > prev.first.roomMetaUpdatedAtMillis) {
                                    bestByRoom[room.roomUuid] = room to peer
                                }
                            }
                    }
                    bestByRoom.values.toList()
                }
                val newSpaceLabel = stringResource(Res.string.space_new)
                val lanEntries = if (!hasLanPeers) {
                    emptyList()
                } else {
                    buildList {
                        add(
                            NoteeMenuEntry.Action(
                                label = newSpaceLabel,
                                icon = ActionbarIconPack.Plus,
                                onClick = onCreateSpace,
                            )
                        )
                        add(NoteeMenuEntry.Divider)
                        remoteRooms.forEach { (room, peer) ->
                            add(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.lan_space_join_room, room.roomName, peer.deviceName),
                                    icon = if (room.requiresPassword) ActionbarIconPack.Lock else ActionbarIconPack.LanWifi,
                                    onClick = { onJoinLanRoom(room, peer) },
                                )
                            )
                        }
                        lanPeers.forEach { peer ->
                            add(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.lan_space_create_with_peer, peer.deviceName),
                                    icon = ActionbarIconPack.LanWifi,
                                    onClick = { onCreateLanSpace(peer) },
                                )
                            )
                        }
                        add(
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.lan_space_create_generic),
                                icon = ActionbarIconPack.LanWifi,
                                onClick = { onCreateLanSpace(null) },
                            )
                        )
                    }
                }
                NoteeMenu(
                    expanded = addMenuOpen && hasLanPeers,
                    onDismissRequest = { addMenuOpen = false },
                    entries = lanEntries,
                )
            }
                }
            }
        }
    }
}

// Shown on Desktop collapsed ActionBar rail right above Fichiers ONLY when >= 2 Spaces exist.
@Composable
fun CollapsedRailSpaceCard(
    spaces: List<SpaceEntity>,
    activeSpaceId: Long?,
    defaultAccent: AccentColor,
    onSelectSpace: (Long) -> Unit,
    onCreateSpace: () -> Unit,
) {
    if (spaces.size < 2) return
    val activeIndex = spaces.indexOfFirst { it.id == activeSpaceId }.takeIf { it >= 0 } ?: 0
    val activeSpace = spaces[activeIndex]
    val activeDotColor = accentColorOf(activeSpace.accentColor ?: defaultAccent)
    var switcherOpen by remember { mutableStateOf(false) }
    val card = RoundedCornerShape(9.dp)
    val label = stringResource(Res.string.a11y_space_switcher)

    Column(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .background(Notee.colors.cardBg, card)
            .border(0.5.dp, Notee.colors.border, card)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            NoteeIconButtonBox(
                onClick = { switcherOpen = true },
                size = 30.dp,
                label = label,
                tooltip = Res.string.a11y_space_switcher,
            ) {
                SpaceDotAndNumber(
                    number = activeIndex + 1,
                    color = activeDotColor,
                    isActive = true,
                    dotSizeDp = 5f,
                )
            }
            NoteeMenu(
                expanded = switcherOpen,
                onDismissRequest = { switcherOpen = false },
                entries = buildList {
                    spaces.forEachIndexed { idx, space ->
                        val isCurrent = space.id == activeSpace.id
                        val dotColor = accentColorOf(space.accentColor ?: defaultAccent)
                        val suffix = buildString {
                            if (space.isLanSpace) append(" · LAN")
                            else space.displayDriveAccountEmail?.let { append(" · ").append(it) }
                            if (isCurrent) append("  ✓")
                        }
                        add(
                            NoteeMenuEntry.Action(
                                label = "${idx + 1}  ${space.name}$suffix",
                                dotColor = dotColor,
                                onClick = { onSelectSpace(space.id) },
                            )
                        )
                    }
                    add(NoteeMenuEntry.Divider)
                    add(
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.space_new),
                            icon = ActionbarIconPack.Plus,
                            onClick = onCreateSpace,
                        )
                    )
                },
            )
        }
    }
}

@Composable
fun SpaceNameAndColorFields(
    name: MutableStateFlow<String>,
    color: MutableStateFlow<AccentColor?>,
) {
    val chosen by color.collectAsState()
    val swatches = accentSwatches()
    val selectedIndex = chosen?.let { AccentColor.entries.indexOf(it) } ?: -1
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        NoteeOutlinedTextField(
            textFieldValueMutableStateFlow = name,
            labelResourceId = Res.string.space_name_hint,
        )
        Spacer(Modifier.height(MediumPadding))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val isDefault = chosen == null
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isDefault) Notee.colors.menuLit else Color.Transparent)
                    .border(0.5.dp, if (isDefault) Notee.colors.accent else Notee.colors.border, RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { color.value = null }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.space_accent_default),
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = if (isDefault) FontWeight.Medium else FontWeight.Normal,
                        color = if (isDefault) Notee.colors.text else Notee.colors.textMuted,
                    ),
                )
            }
            SettingsAccentDots(
                swatches = swatches,
                selectedIndex = selectedIndex,
                onSelect = { idx ->
                    val clicked = AccentColor.entries[idx]
                    color.value = if (chosen == clicked) null else clicked
                },
                selectedCustomHex = (chosen as? AccentColor.Custom)?.hex,
                onSelectCustomHex = { hex ->
                    val clicked = AccentColor.Custom(hex)
                    color.value = if (chosen == clicked) null else clicked
                },
            )
        }
    }
}
