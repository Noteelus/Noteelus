package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.CaptureDestinationKind
import com.melanoxy.noteelus.data.capture.CaptureShortcutAction
import com.melanoxy.noteelus.data.capture.DesktopCaptureSettingsSnapshot
import com.melanoxy.noteelus.data.capture.TrayAnchorRect
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.components.items.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener

@Composable
internal fun DesktopTrayPopoverWindow(
    visible: Boolean,
    initialTab: Int,
    anchorRect: TrayAnchorRect?,
    isRecording: Boolean,
    recordingSeconds: Int,
    isLockedHidden: Boolean,
    settingsSnapshot: DesktopCaptureSettingsSnapshot,
    clipboardStore: ClipboardHistoryStore,
    appearance: UserPreferencesEntity,
    onDismiss: () -> Unit,
    onOpenMainWindow: () -> Unit,
    onOpenSettings: () -> Unit,
    onQuitApp: () -> Unit,
    onSelectDestination: (CaptureDestinationKind) -> Unit,
    onTriggerAction: (CaptureShortcutAction) -> Unit,
    onTriggerOcr: () -> Unit,
    onStopRecording: () -> Unit,
    onPasteClipboard: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onSendClipboardToNoteelus: (ClipboardEntry) -> Unit,
    onToggleClipboardPaused: () -> Unit,
) {
    if (!visible) return

    var activeTab by remember(visible, initialTab) { mutableIntStateOf(initialTab) }
    var destMenuOpen by remember(visible, activeTab) { mutableStateOf(false) }
    var clipQuery by remember(visible) { mutableStateOf("") }
    var clipSelectedIdx by remember(visible) { mutableIntStateOf(0) }
    val allEntries by clipboardStore.entriesFlow.collectAsState()
    val filteredEntries = remember(allEntries, clipQuery) { clipboardStore.search(clipQuery, allEntries) }

    val popoverW = 304.dp
    val popoverH = when {
        activeTab == 0 && isRecording -> 424.dp
        activeTab == 0 -> 382.dp
        isRecording -> 458.dp
        else -> 416.dp
    }
    val computedPos = remember(anchorRect, visible) {
        computePopoverPosition(anchorRect, widthPx = 304, heightPx = popoverH.value.toInt())
    }
    val windowState = rememberWindowState(
        position = computedPos,
        size = DpSize(popoverW, popoverH),
    )
    LaunchedEffect(popoverH) {
        windowState.size = DpSize(popoverW, popoverH)
    }

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus Tray",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        state = windowState,
    ) {
        LaunchedEffect(window) {
            window.addWindowFocusListener(object : WindowFocusListener {
                override fun windowGainedFocus(e: WindowEvent?) = Unit
                override fun windowLostFocus(e: WindowEvent?) {
                    onDismiss()
                }
            })
        }

        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(12.dp)
            val shortcutsByAction = remember(settingsSnapshot.shortcuts) {
                settingsSnapshot.shortcuts.associateBy { it.action }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .shadow(12.dp, shape)
                    .clip(shape)
                    .background(Notee.colors.menuBg)
                    .border(0.5.dp, Notee.colors.menuBorder, shape)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                            if (destMenuOpen) {
                                destMenuOpen = false
                            } else {
                                onDismiss()
                            }
                            true
                        } else false
                    }
                    .padding(8.dp),
            ) {
                // Top segmented tabs (no redundant app title header)
                val segTrackBg = if (Notee.colors.isDark) {
                    Notee.colors.windowBg.copy(alpha = 0.7f)
                } else {
                    Notee.colors.windowBg
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(segTrackBg)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PopoverSegmentTab(
                        label = "Captures",
                        selected = activeTab == 0,
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = 0 },
                    )
                    PopoverSegmentTab(
                        label = "Presse-papiers",
                        selected = activeTab == 1,
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = 1 },
                    )
                }

                Spacer(Modifier.height(6.dp))

                if (isRecording) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFFEB3B34).copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFEB3B34)))
                            Text(
                                text = "Enregistrement %02d:%02d".format(recordingSeconds / 60, recordingSeconds % 60),
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                            )
                        }
                        TrayFooterTextButton(
                            label = "Arrêter",
                            textColor = Color(0xFFEB3B34),
                            hoverTextColor = Color(0xFFEB3B34),
                            fontWeight = FontWeight.SemiBold,
                            onClick = {
                                onDismiss()
                                onStopRecording()
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }

                if (activeTab == 0) {
                    TraySectionHeader("ÉCRAN")
                    TrayMenuRow(
                        label = "Capture d’écran",
                        shortcut = shortcutsByAction[CaptureShortcutAction.SCREENSHOT_AREA]?.displayLabel,
                        icon = CapturePopoverIcons.ScreenshotArea,
                    ) {
                        onDismiss()
                        onTriggerAction(CaptureShortcutAction.SCREENSHOT_AREA)
                    }
                    TrayMenuRow(
                        label = "Capture défilante",
                        shortcut = shortcutsByAction[CaptureShortcutAction.SCROLL_SCREENSHOT]?.displayLabel,
                        icon = CapturePopoverIcons.ScrollCapture,
                    ) {
                        onDismiss()
                        onTriggerAction(CaptureShortcutAction.SCROLL_SCREENSHOT)
                    }
                    TrayMenuRow(
                        label = "Enregistrer la vidéo",
                        shortcut = shortcutsByAction[CaptureShortcutAction.VIDEO_CAPTURE]?.displayLabel,
                        iconContent = { tint ->
                            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = CapturePopoverIcons.VideoRecordRing,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Box(Modifier.size(5.dp).clip(CircleShape).background(Notee.colors.accent))
                            }
                        },
                    ) {
                        onDismiss()
                        onTriggerAction(CaptureShortcutAction.VIDEO_CAPTURE)
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 0.5.dp,
                        color = Notee.colors.menuBorder,
                    )

                    TraySectionHeader("CONTENU")
                    TrayMenuRow(
                        label = "Note rapide",
                        shortcut = shortcutsByAction[CaptureShortcutAction.TEXT_CAPTURE]?.displayLabel,
                        icon = CapturePopoverIcons.QuickNote,
                    ) {
                        onDismiss()
                        onTriggerAction(CaptureShortcutAction.TEXT_CAPTURE)
                    }
                    TrayMenuRow(
                        label = "Extraire le texte (OCR)",
                        shortcut = null,
                        icon = CapturePopoverIcons.OcrScan,
                    ) {
                        onDismiss()
                        onTriggerOcr()
                    }
                    TrayMenuRow(
                        label = "Webclip · Arc Easel",
                        shortcut = shortcutsByAction[CaptureShortcutAction.WEBCLIP]?.displayLabel,
                        icon = CapturePopoverIcons.WebClipCard,
                    ) {
                        onDismiss()
                        onTriggerAction(CaptureShortcutAction.WEBCLIP)
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 0.5.dp,
                        color = Notee.colors.menuBorder,
                    )

                    val specificNoteTitle = remember(settingsSnapshot.defaultDestinationNoteId, settingsSnapshot.availableNotes) {
                        settingsSnapshot.defaultDestinationNoteId?.let { id ->
                            settingsSnapshot.availableNotes.firstOrNull { it.noteId == id }?.title?.takeIf { it.isNotBlank() }
                        }
                    }
                    DestinationSelectorRow(
                        label = destinationLabel(settingsSnapshot),
                        currentKind = settingsSnapshot.defaultDestinationKind,
                        specificNoteTitle = specificNoteTitle,
                        expanded = destMenuOpen,
                        onExpandedChange = { destMenuOpen = it },
                        onSelect = { kind -> onSelectDestination(kind) },
                    )
                    Spacer(Modifier.weight(1f))
                } else {
                    if (isLockedHidden) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Historique masqué (app verrouillée)",
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                            )
                        }
                    } else {
                        ClipboardHistoryListContent(
                            entries = filteredEntries,
                            query = clipQuery,
                            onQueryChange = { clipQuery = it; clipSelectedIdx = 0 },
                            selectedIndex = clipSelectedIdx,
                            onSelectIndex = { clipSelectedIdx = it },
                            isPaused = settingsSnapshot.clipboardPaused,
                            linkedNoteTitle = if (settingsSnapshot.linkedNoteEnabled) settingsSnapshot.linkedNoteTitle else null,
                            imageFileOf = clipboardStore::imageFileOf,
                            onPasteEntry = { entry, plain ->
                                onDismiss()
                                onPasteClipboard(entry, plain)
                            },
                            onSendToNoteelus = { entry ->
                                onDismiss()
                                onSendClipboardToNoteelus(entry)
                            },
                            onTogglePin = { clipboardStore.togglePin(it.id) },
                            onDeleteEntry = { clipboardStore.delete(it.id) },
                            onTogglePaused = onToggleClipboardPaused,
                            onClearUnpinned = clipboardStore::clearUnpinned,
                            autoFocusSearch = true,
                            compact = true,
                            shortcutHint = shortcutsByAction[CaptureShortcutAction.CLIPBOARD_HISTORY]?.displayLabel,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    thickness = 0.5.dp,
                    color = Notee.colors.menuBorder,
                )

                // Flat native footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrayFooterTextButton(
                        label = "Ouvrir Noteelus",
                        textColor = Notee.colors.text,
                        hoverTextColor = Notee.colors.text,
                        fontWeight = FontWeight.Medium,
                        onClick = {
                            onDismiss()
                            onOpenMainWindow()
                        },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        TraySettingsIconButton {
                            onDismiss()
                            onOpenSettings()
                        }
                        TrayFooterTextButton(
                            label = "Quitter",
                            textColor = Notee.colors.textMuted,
                            hoverTextColor = Notee.colors.text,
                            fontWeight = FontWeight.Normal,
                            onClick = {
                                onDismiss()
                                onQuitApp()
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun destinationLabel(snapshot: DesktopCaptureSettingsSnapshot): String =
    when (snapshot.defaultDestinationKind) {
        CaptureDestinationKind.INBOX -> "Captures (Inbox)"
        CaptureDestinationKind.ACTIVE_NOTE -> "Note active"
        CaptureDestinationKind.NEW_NOTE -> "Nouvelle note"
        CaptureDestinationKind.CLIPBOARD -> "Presse-papiers"
        CaptureDestinationKind.SPECIFIC_NOTE -> {
            snapshot.availableNotes.firstOrNull { it.noteId == snapshot.defaultDestinationNoteId }?.title
                ?: "Note choisie"
        }
    }

@Composable
private fun PopoverSegmentTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        selected -> Notee.colors.selectedBg
        hovered -> Notee.colors.menuLit
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            textAlign = TextAlign.Center,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) Notee.colors.text else Notee.colors.textMuted,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TraySectionHeader(title: String) {
    Text(
        text = title,
        style = NoteeStyle().copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            color = Notee.colors.textHint,
        ),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun TrayMenuRow(
    label: String,
    shortcut: String?,
    icon: ImageVector? = null,
    iconContent: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val tint = if (hovered) Notee.colors.text else Notee.colors.icon
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        when {
            iconContent != null -> iconContent(tint)
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!shortcut.isNullOrBlank()) {
            Text(
                text = shortcut,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    color = Notee.colors.textHint,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DestinationSelectorRow(
    label: String,
    currentKind: CaptureDestinationKind,
    specificNoteTitle: String?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (CaptureDestinationKind) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pillBg = when {
        expanded || hovered -> Notee.colors.menuLit
        Notee.colors.isDark -> Notee.colors.windowBg.copy(alpha = 0.65f)
        else -> Notee.colors.windowBg
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Enregistrer dans",
            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
        )
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(pillBg)
                    .hoverable(interaction)
                    .clickable { onExpandedChange(!expanded) }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = label,
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.text,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "▾",
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                )
            }

            NoteeDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                properties = PopupProperties(focusable = false),
                modifier = Modifier.widthIn(min = 176.dp, max = 216.dp),
            ) {
                DestinationDropdownOption(
                    label = "Captures (Inbox)",
                    selected = currentKind == CaptureDestinationKind.INBOX,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.INBOX)
                    },
                )
                DestinationDropdownOption(
                    label = "Note active",
                    selected = currentKind == CaptureDestinationKind.ACTIVE_NOTE,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.ACTIVE_NOTE)
                    },
                )
                DestinationDropdownOption(
                    label = "Nouvelle note",
                    selected = currentKind == CaptureDestinationKind.NEW_NOTE,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.NEW_NOTE)
                    },
                )
                DestinationDropdownOption(
                    label = "Presse-papiers",
                    selected = currentKind == CaptureDestinationKind.CLIPBOARD,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.CLIPBOARD)
                    },
                )
                if (!specificNoteTitle.isNullOrBlank()) {
                    DestinationDropdownOption(
                        label = specificNoteTitle,
                        selected = currentKind == CaptureDestinationKind.SPECIFIC_NOTE,
                        onClick = {
                            onExpandedChange(false)
                            onSelect(CaptureDestinationKind.SPECIFIC_NOTE)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DestinationDropdownOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = Notee.colors.text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = Notee.colors.text,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun TrayFooterTextButton(
    label: String,
    textColor: Color,
    hoverTextColor: Color,
    fontWeight: FontWeight,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = fontWeight,
                color = if (hovered) hoverTextColor else textColor,
            ),
        )
    }
}

@Composable
private fun TraySettingsIconButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ActionbarIconPack.Settings,
            contentDescription = null,
            tint = if (hovered) Notee.colors.text else Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
    }
}

private fun computePopoverPosition(anchor: TrayAnchorRect?, widthPx: Int, heightPx: Int): WindowPosition {
    val ge = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment() }.getOrNull()
    val screen = ge?.defaultScreenDevice?.defaultConfiguration
    val bounds = screen?.bounds ?: java.awt.Rectangle(0, 0, 1440, 900)
    val insets = runCatching {
        if (screen != null) Toolkit.getDefaultToolkit().getScreenInsets(screen) else null
    }.getOrNull()
    if (anchor == null) {
        val x = (bounds.x + bounds.width - widthPx - 16).coerceAtLeast(bounds.x + 8)
        val y = if (KeychainPlatformActions.isMacOs) {
            bounds.y + (insets?.top ?: 28) + 6
        } else {
            (bounds.y + bounds.height - heightPx - (insets?.bottom ?: 48) - 8).coerceAtLeast(bounds.y + 8)
        }
        return WindowPosition(x.dp, y.dp)
    }
    val centeredX = (anchor.x + anchor.width / 2.0 - widthPx / 2.0).toInt()
    val maxX = bounds.x + bounds.width - widthPx - 8
    val x = centeredX.coerceIn(bounds.x + 8, maxX.coerceAtLeast(bounds.x + 8))
    val y = if (KeychainPlatformActions.isMacOs) {
        (anchor.y + anchor.height + 6).toInt().coerceAtLeast(bounds.y + 24)
    } else {
        (anchor.y - heightPx - 8).toInt().coerceAtLeast(bounds.y + 8)
    }
    return WindowPosition(x.dp, y.dp)
}
