package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.capture.CaptureAudioSource
import com.melanoxy.noteelus.data.capture.CaptureDestinationKind
import com.melanoxy.noteelus.data.capture.CaptureShortcutAction
import com.melanoxy.noteelus.data.capture.CaptureVideoFormat
import com.melanoxy.noteelus.data.capture.DesktopCaptureBridge
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.utils.platformIsDesktop
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.capture_settings_audio_both
import noteelus.composeapp.generated.resources.capture_settings_audio_mic
import noteelus.composeapp.generated.resources.capture_settings_audio_none
import noteelus.composeapp.generated.resources.capture_settings_audio_system
import noteelus.composeapp.generated.resources.capture_settings_clipboard_clear
import noteelus.composeapp.generated.resources.capture_settings_clipboard_enabled
import noteelus.composeapp.generated.resources.capture_settings_clipboard_enabled_desc
import noteelus.composeapp.generated.resources.capture_settings_clipboard_excluded_apps
import noteelus.composeapp.generated.resources.capture_settings_clipboard_hide_locked
import noteelus.composeapp.generated.resources.capture_settings_clipboard_max
import noteelus.composeapp.generated.resources.capture_settings_clipboard_open
import noteelus.composeapp.generated.resources.capture_settings_close_to_tray
import noteelus.composeapp.generated.resources.capture_settings_close_to_tray_desc
import noteelus.composeapp.generated.resources.capture_settings_dest_active
import noteelus.composeapp.generated.resources.capture_settings_dest_inbox
import noteelus.composeapp.generated.resources.capture_settings_dest_new
import noteelus.composeapp.generated.resources.capture_settings_dest_specific
import noteelus.composeapp.generated.resources.capture_settings_destination
import noteelus.composeapp.generated.resources.capture_settings_linked_note
import noteelus.composeapp.generated.resources.capture_settings_linked_note_bottom
import noteelus.composeapp.generated.resources.capture_settings_linked_note_desc
import noteelus.composeapp.generated.resources.capture_settings_linked_note_images
import noteelus.composeapp.generated.resources.capture_settings_linked_note_none
import noteelus.composeapp.generated.resources.capture_settings_linked_note_order
import noteelus.composeapp.generated.resources.capture_settings_linked_note_source
import noteelus.composeapp.generated.resources.capture_settings_linked_note_target
import noteelus.composeapp.generated.resources.capture_settings_linked_note_top
import noteelus.composeapp.generated.resources.capture_settings_shortcuts_reset
import noteelus.composeapp.generated.resources.capture_settings_shortcuts_title
import noteelus.composeapp.generated.resources.capture_settings_silent_save
import noteelus.composeapp.generated.resources.capture_settings_silent_save_desc
import noteelus.composeapp.generated.resources.capture_settings_tray_enabled
import noteelus.composeapp.generated.resources.capture_settings_tray_enabled_desc
import noteelus.composeapp.generated.resources.capture_settings_video_audio
import noteelus.composeapp.generated.resources.capture_settings_video_format
import noteelus.composeapp.generated.resources.capture_shortcut_clipboard
import noteelus.composeapp.generated.resources.capture_shortcut_screenshot
import noteelus.composeapp.generated.resources.capture_shortcut_scroll
import noteelus.composeapp.generated.resources.capture_shortcut_text
import noteelus.composeapp.generated.resources.capture_shortcut_video
import noteelus.composeapp.generated.resources.capture_shortcut_webclip
import noteelus.composeapp.generated.resources.settings_section_capture
import org.jetbrains.compose.resources.stringResource

private val CLIPBOARD_LIMIT_OPTIONS = listOf(50, 200, 500, 1000)

@Composable
internal fun CaptureSettingsSection() {
    if (!platformIsDesktop()) return
    val state by DesktopCaptureBridge.settingsFlow.collectAsState()
    val controller = DesktopCaptureBridge.controller ?: return
    if (!state.isAvailable) return

    var excludedAppsText by remember(state.clipboardExcludedApps) { mutableStateOf(state.clipboardExcludedApps) }
    var showDestNoteMenu by remember { mutableStateOf(false) }
    var showLinkedNoteMenu by remember { mutableStateOf(false) }
    var recordingAction by remember { mutableStateOf<CaptureShortcutAction?>(null) }

    Spacer(Modifier.height(8.dp))
    SettingsSectionHeader(stringResource(Res.string.settings_section_capture))

    val destKinds = CaptureDestinationKind.entries
    val destLabels = listOf(
        stringResource(Res.string.capture_settings_dest_inbox),
        stringResource(Res.string.capture_settings_dest_active),
        stringResource(Res.string.capture_settings_dest_specific),
        stringResource(Res.string.capture_settings_dest_new),
    )

    val audioSources = CaptureAudioSource.entries
    val audioLabels = listOf(
        stringResource(Res.string.capture_settings_audio_none),
        stringResource(Res.string.capture_settings_audio_mic),
        stringResource(Res.string.capture_settings_audio_system),
        stringResource(Res.string.capture_settings_audio_both),
    )

    SettingsCard(
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_tray_enabled),
                description = stringResource(Res.string.capture_settings_tray_enabled_desc),
                checked = state.trayEnabled,
                onCheckedChange = controller::setTrayEnabled,
            )
        },
        if (state.trayEnabled) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.capture_settings_close_to_tray),
                    description = stringResource(Res.string.capture_settings_close_to_tray_desc),
                    checked = state.closeToTray,
                    onCheckedChange = controller::setCloseToTray,
                )
            }
        } else null,
        {
            SettingsRow(
                label = stringResource(Res.string.capture_settings_destination),
                below = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsSegmented(
                            options = destLabels,
                            selectedIndex = destKinds.indexOf(state.defaultDestinationKind).coerceAtLeast(0),
                            onSelect = { idx ->
                                val kind = destKinds[idx]
                                val noteId = state.defaultDestinationNoteId ?: state.availableNotes.firstOrNull()?.noteId
                                controller.setDefaultDestination(kind, noteId)
                            },
                        )
                        if (state.defaultDestinationKind == CaptureDestinationKind.SPECIFIC_NOTE) {
                            val selectedTitle = state.availableNotes.firstOrNull { it.noteId == state.defaultDestinationNoteId }?.title
                                ?: stringResource(Res.string.capture_settings_linked_note_none)
                            Box {
                                SettingsAction(text = selectedTitle) { showDestNoteMenu = true }
                                DropdownMenu(expanded = showDestNoteMenu, onDismissRequest = { showDestNoteMenu = false }) {
                                    state.availableNotes.take(40).forEach { note ->
                                        DropdownMenuItem(
                                            text = { Text(note.title) },
                                            onClick = {
                                                controller.setDefaultDestination(CaptureDestinationKind.SPECIFIC_NOTE, note.noteId)
                                                showDestNoteMenu = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            )
        },
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_silent_save),
                description = stringResource(Res.string.capture_settings_silent_save_desc),
                checked = state.directSilentSave,
                onCheckedChange = controller::setDirectSilentSave,
            )
        },
        {
            SettingsRow(
                label = stringResource(Res.string.capture_settings_video_format),
                below = {
                    SettingsSegmented(
                        options = listOf("MP4 (H.264)", "GIF"),
                        selectedIndex = CaptureVideoFormat.entries.indexOf(state.videoFormat).coerceAtLeast(0),
                        onSelect = { idx -> controller.setVideoFormat(CaptureVideoFormat.entries[idx]) },
                    )
                },
            )
        },
        {
            SettingsRow(
                label = stringResource(Res.string.capture_settings_video_audio),
                below = {
                    SettingsSegmented(
                        options = audioLabels,
                        selectedIndex = audioSources.indexOf(state.videoAudioSource).coerceAtLeast(0),
                        onSelect = { idx -> controller.setVideoAudioSource(audioSources[idx]) },
                    )
                },
            )
        },
        // Maccy Clipboard History
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_clipboard_enabled),
                description = stringResource(Res.string.capture_settings_clipboard_enabled_desc),
                checked = state.clipboardEnabled,
                onCheckedChange = controller::setClipboardEnabled,
            )
        },
        if (state.clipboardEnabled) {
            {
                SettingsRow(
                    label = stringResource(Res.string.capture_settings_clipboard_max),
                    below = {
                        SettingsSegmented(
                            options = CLIPBOARD_LIMIT_OPTIONS.map { it.toString() },
                            selectedIndex = CLIPBOARD_LIMIT_OPTIONS.indexOf(state.clipboardMaxItems).coerceAtLeast(1),
                            onSelect = { idx -> controller.setClipboardMaxItems(CLIPBOARD_LIMIT_OPTIONS[idx]) },
                        )
                    },
                )
            }
        } else null,
        if (state.clipboardEnabled) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.capture_settings_clipboard_hide_locked),
                    checked = state.clipboardHideWhenLocked,
                    onCheckedChange = controller::setClipboardHideWhenLocked,
                )
            }
        } else null,
        if (state.clipboardEnabled) {
            {
                SettingsRow(
                    label = stringResource(Res.string.capture_settings_clipboard_excluded_apps),
                    below = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Notee.colors.insetBg)
                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            BasicTextField(
                                value = excludedAppsText,
                                onValueChange = {
                                    excludedAppsText = it
                                    controller.setClipboardExcludedApps(it)
                                },
                                singleLine = true,
                                textStyle = EditorStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                                cursorBrush = SolidColor(Notee.colors.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                )
            }
        } else null,
        if (state.clipboardEnabled) {
            {
                SettingsRow(
                    label = "${state.clipboardCount}",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsAction(stringResource(Res.string.capture_settings_clipboard_open)) {
                                controller.openClipboardPalette()
                            }
                            SettingsAction(stringResource(Res.string.capture_settings_clipboard_clear)) {
                                controller.clearClipboardHistory()
                            }
                        }
                    },
                )
            }
        } else null,
        // Linked Note option for Maccy clipboard
        if (state.clipboardEnabled) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.capture_settings_linked_note),
                    description = stringResource(Res.string.capture_settings_linked_note_desc),
                    checked = state.linkedNoteEnabled,
                    onCheckedChange = controller::setLinkedNoteEnabled,
                )
            }
        } else null,
        if (state.clipboardEnabled && state.linkedNoteEnabled) {
            {
                val currentTitle = state.linkedNoteTitle
                    ?: stringResource(Res.string.capture_settings_linked_note_none)
                SettingsRow(
                    label = stringResource(Res.string.capture_settings_linked_note_target),
                    trailing = {
                        Box {
                            SettingsAction(text = currentTitle) { showLinkedNoteMenu = true }
                            DropdownMenu(expanded = showLinkedNoteMenu, onDismissRequest = { showLinkedNoteMenu = false }) {
                                state.availableNotes.take(40).forEach { note ->
                                    DropdownMenuItem(
                                        text = { Text(note.title) },
                                        onClick = {
                                            controller.setLinkedNoteId(note.noteId)
                                            showLinkedNoteMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        } else null,
        if (state.clipboardEnabled && state.linkedNoteEnabled) {
            {
                SettingsRow(
                    label = stringResource(Res.string.capture_settings_linked_note_order),
                    below = {
                        SettingsSegmented(
                            options = listOf(
                                stringResource(Res.string.capture_settings_linked_note_top),
                                stringResource(Res.string.capture_settings_linked_note_bottom),
                            ),
                            selectedIndex = if (state.linkedNoteNewestFirst) 0 else 1,
                            onSelect = { idx -> controller.setLinkedNoteNewestFirst(idx == 0) },
                        )
                    },
                )
            }
        } else null,
        if (state.clipboardEnabled && state.linkedNoteEnabled) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.capture_settings_linked_note_source),
                    checked = state.linkedNoteIncludeSourceApp,
                    onCheckedChange = controller::setLinkedNoteIncludeSourceApp,
                )
            }
        } else null,
        if (state.clipboardEnabled && state.linkedNoteEnabled) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.capture_settings_linked_note_images),
                    checked = state.linkedNoteIncludeImages,
                    onCheckedChange = controller::setLinkedNoteIncludeImages,
                )
            }
        } else null,
        // Global shortcuts
        {
            SettingsRow(
                label = stringResource(Res.string.capture_settings_shortcuts_title),
                trailing = {
                    SettingsAction(stringResource(Res.string.capture_settings_shortcuts_reset)) {
                        recordingAction = null
                        controller.resetShortcutsToDefaults()
                    }
                },
                below = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.shortcuts.forEach { sc ->
                            val label = shortcutDisplayName(sc.action)
                            val isRecording = recordingAction == sc.action
                            val focusReq = remember(sc.action) { FocusRequester() }
                            LaunchedEffect(isRecording) {
                                if (isRecording) runCatching { focusReq.requestFocus() }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.text),
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .focusRequester(focusReq)
                                            .focusable()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isRecording) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.insetBg)
                                            .border(
                                                1.dp,
                                                if (isRecording) Notee.colors.accent else Notee.colors.borderSoft,
                                                RoundedCornerShape(6.dp),
                                            )
                                            .clickable { recordingAction = if (isRecording) null else sc.action }
                                            .onPreviewKeyEvent { ev ->
                                                if (!isRecording || ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                if (ev.key == Key.Escape) {
                                                    recordingAction = null
                                                    return@onPreviewKeyEvent true
                                                }
                                                val primary = if (KeychainPlatformActions.isMacOs) ev.isMetaPressed else ev.isCtrlPressed
                                                val jvmCode = mapComposeKeyToJvm(ev.key)
                                                if (jvmCode != null && (primary || ev.isShiftPressed || ev.isAltPressed)) {
                                                    var mods = 0
                                                    if (primary) mods = mods or CaptureShortcutAction.MOD_PRIMARY
                                                    if (ev.isShiftPressed) mods = mods or CaptureShortcutAction.MOD_SHIFT
                                                    if (ev.isAltPressed) mods = mods or CaptureShortcutAction.MOD_ALT
                                                    controller.setShortcut(sc.action, sc.enabled, jvmCode, mods)
                                                    recordingAction = null
                                                    return@onPreviewKeyEvent true
                                                }
                                                false
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = if (isRecording) "Touche…" else sc.displayLabel,
                                            style = EditorStyle().copy(
                                                fontSize = 11.sp,
                                                color = if (isRecording) Notee.colors.accent else Notee.colors.text,
                                            ),
                                        )
                                    }
                                    Switch(
                                        checked = sc.enabled,
                                        onCheckedChange = { enabled ->
                                            controller.setShortcut(sc.action, enabled, sc.keyCode, sc.modifiersMask)
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    )
}

@Composable
private fun shortcutDisplayName(action: CaptureShortcutAction): String = when (action) {
    CaptureShortcutAction.CLIPBOARD_HISTORY -> stringResource(Res.string.capture_shortcut_clipboard)
    CaptureShortcutAction.TEXT_CAPTURE -> stringResource(Res.string.capture_shortcut_text)
    CaptureShortcutAction.SCREENSHOT_AREA -> stringResource(Res.string.capture_shortcut_screenshot)
    CaptureShortcutAction.SCROLL_SCREENSHOT -> stringResource(Res.string.capture_shortcut_scroll)
    CaptureShortcutAction.VIDEO_CAPTURE -> stringResource(Res.string.capture_shortcut_video)
    CaptureShortcutAction.WEBCLIP -> stringResource(Res.string.capture_shortcut_webclip)
}

private fun mapComposeKeyToJvm(key: Key): Int? = when (key) {
    Key.A -> 0x41
    Key.B -> 0x42
    Key.C -> 0x43
    Key.D -> 0x44
    Key.E -> 0x45
    Key.F -> 0x46
    Key.G -> 0x47
    Key.H -> 0x48
    Key.I -> 0x49
    Key.J -> 0x4A
    Key.K -> 0x4B
    Key.L -> 0x4C
    Key.M -> 0x4D
    Key.N -> 0x4E
    Key.O -> 0x4F
    Key.P -> 0x50
    Key.Q -> 0x51
    Key.R -> 0x52
    Key.S -> 0x53
    Key.T -> 0x54
    Key.U -> 0x55
    Key.V -> 0x56
    Key.W -> 0x57
    Key.X -> 0x58
    Key.Y -> 0x59
    Key.Z -> 0x5A
    Key.Zero -> 0x30
    Key.One -> 0x31
    Key.Two -> 0x32
    Key.Three -> 0x33
    Key.Four -> 0x34
    Key.Five -> 0x35
    Key.Six -> 0x36
    Key.Seven -> 0x37
    Key.Eight -> 0x38
    Key.Nine -> 0x39
    else -> null
}
