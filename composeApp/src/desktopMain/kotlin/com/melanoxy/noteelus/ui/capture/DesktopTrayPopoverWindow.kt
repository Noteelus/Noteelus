package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Crop
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.actionbariconpack.VideoFrame
import com.melanoxy.noteelus.ui.theme.EditorStyle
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

    val popoverW = 392.dp
    val popoverH = 472.dp
    val computedPos = remember(anchorRect, visible) {
        computePopoverPosition(anchorRect, widthPx = 392, heightPx = 472)
    }
    val windowState = rememberWindowState(
        position = computedPos,
        size = DpSize(popoverW, popoverH),
    )
    var activeTab by remember(visible, initialTab) { mutableIntStateOf(initialTab) }
    var clipQuery by remember(visible) { mutableStateOf("") }
    var clipSelectedIdx by remember(visible) { mutableIntStateOf(0) }
    val allEntries by clipboardStore.entriesFlow.collectAsState()
    val filteredEntries = remember(allEntries, clipQuery) { clipboardStore.search(clipQuery, allEntries) }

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
            val shape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .shadow(14.dp, shape)
                    .clip(shape)
                    .background(Notee.colors.cardBg)
                    .border(1.dp, Notee.colors.borderSoft, shape)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                            onDismiss()
                            true
                        } else false
                    }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header: Brand + Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Noteelus",
                        style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBg)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        PopoverTabPill("Captures", selected = activeTab == 0) { activeTab = 0 }
                        PopoverTabPill("Presse-papiers", selected = activeTab == 1) { activeTab = 1 }
                    }
                }

                if (isRecording) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFEB3B34).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFFEB3B34).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFEB3B34)))
                            Text(
                                text = "Enregistrement %02d:%02d".format(recordingSeconds / 60, recordingSeconds % 60),
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                            )
                        }
                        SmallActionChip(label = "Arrêter", isActive = true) {
                            onDismiss()
                            onStopRecording()
                        }
                    }
                }

                if (activeTab == 0) {
                    // Quick destination selector
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Destination",
                            style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textFaded),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DestinationChip("Inbox", settingsSnapshot.defaultDestinationKind == CaptureDestinationKind.INBOX) {
                                onSelectDestination(CaptureDestinationKind.INBOX)
                            }
                            DestinationChip("Note active", settingsSnapshot.defaultDestinationKind == CaptureDestinationKind.ACTIVE_NOTE) {
                                onSelectDestination(CaptureDestinationKind.ACTIVE_NOTE)
                            }
                            DestinationChip("Nouvelle", settingsSnapshot.defaultDestinationKind == CaptureDestinationKind.NEW_NOTE) {
                                onSelectDestination(CaptureDestinationKind.NEW_NOTE)
                            }
                        }
                    }

                    // Capture mode tiles (2x3 grid)
                    val shortcutsByAction = settingsSnapshot.shortcuts.associateBy { it.action }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CaptureActionTile(
                                title = "Texte rapide",
                                subtitle = shortcutsByAction[CaptureShortcutAction.TEXT_CAPTURE]?.displayLabel.orEmpty(),
                                icon = ActionbarIconPack.Pencil,
                                modifier = Modifier.weight(1f),
                            ) {
                                onDismiss()
                                onTriggerAction(CaptureShortcutAction.TEXT_CAPTURE)
                            }
                            CaptureActionTile(
                                title = "OCR écran",
                                subtitle = "Extraire le texte",
                                icon = ActionbarIconPack.FileDescription,
                                modifier = Modifier.weight(1f),
                            ) {
                                onDismiss()
                                onTriggerOcr()
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CaptureActionTile(
                                title = "Screenshot",
                                subtitle = shortcutsByAction[CaptureShortcutAction.SCREENSHOT_AREA]?.displayLabel.orEmpty(),
                                icon = ActionbarIconPack.Crop,
                                modifier = Modifier.weight(1f),
                            ) {
                                onDismiss()
                                onTriggerAction(CaptureShortcutAction.SCREENSHOT_AREA)
                            }
                            CaptureActionTile(
                                title = "Scroll manuel",
                                subtitle = shortcutsByAction[CaptureShortcutAction.SCROLL_SCREENSHOT]?.displayLabel.orEmpty(),
                                icon = ActionbarIconPack.ClipboardPaste,
                                modifier = Modifier.weight(1f),
                            ) {
                                onDismiss()
                                onTriggerAction(CaptureShortcutAction.SCROLL_SCREENSHOT)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CaptureActionTile(
                                title = "Vidéo + Audio",
                                subtitle = shortcutsByAction[CaptureShortcutAction.VIDEO_CAPTURE]?.displayLabel.orEmpty(),
                                icon = ActionbarIconPack.VideoFrame,
                                modifier = Modifier.weight(1f),
                            ) {
                                onDismiss()
                                onTriggerAction(CaptureShortcutAction.VIDEO_CAPTURE)
                            }
                            CaptureActionTile(
                                title = "Webclip / Easel",
                                subtitle = shortcutsByAction[CaptureShortcutAction.WEBCLIP]?.displayLabel.orEmpty(),
                                icon = ActionbarIconPack.FileSymlink,
                                modifier = Modifier.weight(1f),
                            ) {
                                onDismiss()
                                onTriggerAction(CaptureShortcutAction.WEBCLIP)
                            }
                        }
                    }
                } else {
                    if (isLockedHidden) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Historique masqué (app verrouillée)",
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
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
                            autoFocusSearch = false,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }

                HorizontalDivider(color = Notee.colors.borderSoft)

                // Footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallActionChip(label = "Ouvrir Noteelus", isActive = false) {
                        onDismiss()
                        onOpenMainWindow()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Notee.colors.insetBg)
                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(6.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenSettings()
                                }
                                .pointerHoverIcon(PointerIcon.Hand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.Settings,
                                contentDescription = null,
                                tint = Notee.colors.text,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        SmallActionChip(label = "Quitter", isActive = false) {
                            onDismiss()
                            onQuitApp()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopoverTabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Notee.colors.cardBg else Color.Transparent)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = EditorStyle().copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Notee.colors.text else Notee.colors.textFaded,
            ),
        )
    }
}

@Composable
private fun DestinationChip(label: String, selected: Boolean, onClick: () -> Unit) {
    SmallActionChip(label = label, isActive = selected, onClick = onClick)
}

@Composable
private fun CaptureActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .height(74.dp)
            .clip(shape)
            .background(Notee.colors.insetBgSoft)
            .border(1.dp, Notee.colors.borderSoft, shape)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = title,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = subtitle,
            style = EditorStyle().copy(fontSize = 10.sp, color = Notee.colors.textFaded),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
