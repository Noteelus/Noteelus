package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsDropdownRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitch
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.feature.capture.data.CaptureAudioSource
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteSummary
import com.melanoxy.noteelus.core.platform.CaptureShortcutAction
import com.melanoxy.noteelus.feature.capture.data.CaptureVideoFormat
import com.melanoxy.noteelus.feature.capture.data.CaptureVideoQuality
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureBridge
import com.melanoxy.noteelus.feature.capture.data.mapShortcutCharToJvm
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.capture_settings_audio_both
import com.melanoxy.noteelus.core.resources.capture_settings_audio_mic
import com.melanoxy.noteelus.core.resources.capture_settings_audio_none
import com.melanoxy.noteelus.core.resources.capture_settings_audio_system
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_clear
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_enabled
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_enabled_desc
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_excluded_apps
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_hide_locked
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_max
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_open
import com.melanoxy.noteelus.core.resources.capture_settings_close_to_tray
import com.melanoxy.noteelus.core.resources.capture_settings_close_to_tray_desc
import com.melanoxy.noteelus.core.resources.capture_settings_dest_active
import com.melanoxy.noteelus.core.resources.capture_settings_dest_clipboard
import com.melanoxy.noteelus.core.resources.capture_settings_dest_inbox
import com.melanoxy.noteelus.core.resources.capture_settings_dest_new
import com.melanoxy.noteelus.core.resources.capture_settings_dest_specific
import com.melanoxy.noteelus.core.resources.capture_settings_destination
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_bottom
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_desc
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_images
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_none
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_order
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_source
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_target
import com.melanoxy.noteelus.core.resources.capture_settings_linked_note_top
import com.melanoxy.noteelus.core.resources.capture_settings_shortcut_recording
import com.melanoxy.noteelus.core.resources.capture_settings_shortcuts_reset
import com.melanoxy.noteelus.core.resources.capture_settings_shortcuts_title
import com.melanoxy.noteelus.core.resources.capture_settings_show_crosshair
import com.melanoxy.noteelus.core.resources.capture_settings_show_crosshair_desc
import com.melanoxy.noteelus.core.resources.capture_settings_silent_save
import com.melanoxy.noteelus.core.resources.capture_settings_silent_save_desc
import com.melanoxy.noteelus.core.resources.capture_settings_tray_enabled
import com.melanoxy.noteelus.core.resources.capture_settings_tray_enabled_desc
import com.melanoxy.noteelus.core.resources.capture_settings_video_audio
import com.melanoxy.noteelus.core.resources.capture_settings_video_capture_clicks
import com.melanoxy.noteelus.core.resources.capture_settings_video_capture_clicks_desc
import com.melanoxy.noteelus.core.resources.capture_settings_video_capture_keystrokes
import com.melanoxy.noteelus.core.resources.capture_settings_video_capture_keystrokes_access
import com.melanoxy.noteelus.core.resources.capture_settings_video_capture_keystrokes_desc
import com.melanoxy.noteelus.core.resources.capture_settings_video_format
import com.melanoxy.noteelus.core.resources.capture_settings_video_fps
import com.melanoxy.noteelus.core.resources.capture_settings_video_quality
import com.melanoxy.noteelus.core.resources.capture_settings_video_quality_desc
import com.melanoxy.noteelus.core.resources.capture_settings_video_quality_high
import com.melanoxy.noteelus.core.resources.capture_settings_video_quality_low
import com.melanoxy.noteelus.core.resources.capture_settings_video_quality_medium
import com.melanoxy.noteelus.core.resources.capture_settings_video_record_camera
import com.melanoxy.noteelus.core.resources.capture_settings_video_record_camera_desc
import com.melanoxy.noteelus.core.resources.keychain_settings_mac_accessibility_allow
import com.melanoxy.noteelus.core.resources.capture_shortcut_clipboard
import com.melanoxy.noteelus.core.resources.capture_shortcut_ocr
import com.melanoxy.noteelus.core.resources.capture_shortcut_screenshot
import com.melanoxy.noteelus.core.resources.capture_shortcut_scroll
import com.melanoxy.noteelus.core.resources.capture_shortcut_text
import com.melanoxy.noteelus.core.resources.capture_shortcut_video
import com.melanoxy.noteelus.core.resources.capture_shortcut_webclip
import com.melanoxy.noteelus.core.resources.settings_section_capture
import org.jetbrains.compose.resources.stringResource

private val CLIPBOARD_LIMIT_OPTIONS = listOf(50, 200, 500, 1000)
private val VIDEO_FPS_OPTIONS = listOf(15, 24, 30, 60)

@Composable
internal fun CaptureSettingsSection(showHeader: Boolean = true) {
    if (!platformIsDesktop()) return
    val state by DesktopCaptureBridge.settingsFlow.collectAsState()
    val controller = DesktopCaptureBridge.controller ?: return
    if (!state.isAvailable) return

    var excludedAppsText by remember(state.clipboardExcludedApps) { mutableStateOf(state.clipboardExcludedApps) }
    var recordingAction by remember { mutableStateOf<CaptureShortcutAction?>(null) }
    var shortcutsExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(recordingAction) {
        controller.setShortcutRecording(recordingAction != null)
    }
    DisposableEffect(Unit) {
        onDispose { controller.setShortcutRecording(false) }
    }

    if (showHeader) {
        Spacer(Modifier.height(8.dp))
        SettingsSectionHeader(stringResource(Res.string.settings_section_capture))
    }

    val destKinds = CaptureDestinationKind.entries
    val destLabels = listOf(
        stringResource(Res.string.capture_settings_dest_inbox),
        stringResource(Res.string.capture_settings_dest_active),
        stringResource(Res.string.capture_settings_dest_specific),
        stringResource(Res.string.capture_settings_dest_new),
        stringResource(Res.string.capture_settings_dest_clipboard),
    )

    val audioSources = CaptureAudioSource.entries
    val audioLabels = listOf(
        stringResource(Res.string.capture_settings_audio_none),
        stringResource(Res.string.capture_settings_audio_mic),
        stringResource(Res.string.capture_settings_audio_system),
        stringResource(Res.string.capture_settings_audio_both),
    )

    val qualityOptions = CaptureVideoQuality.entries
    val qualityLabels = listOf(
        stringResource(Res.string.capture_settings_video_quality_low),
        stringResource(Res.string.capture_settings_video_quality_medium),
        stringResource(Res.string.capture_settings_video_quality_high),
    )
    var macAccessibilityGranted by remember(state.captureKeystrokes) {
        mutableStateOf(!KeychainPlatformActions.isMacOs || KeychainPlatformActions.isMacAccessibilityGranted())
    }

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
            SettingsDropdownRow(
                label = stringResource(Res.string.capture_settings_destination),
                options = destLabels,
                selectedIndex = destKinds.indexOf(state.defaultDestinationKind).coerceAtLeast(0),
                onSelect = { idx ->
                    val kind = destKinds[idx]
                    val noteId = state.defaultDestinationNoteId ?: state.availableNotes.firstOrNull()?.noteId
                    controller.setDefaultDestination(kind, noteId)
                },
            )
        },
        if (state.defaultDestinationKind == CaptureDestinationKind.SPECIFIC_NOTE) {
            {
                CaptureNoteDropdownRow(
                    label = stringResource(Res.string.capture_settings_dest_specific),
                    selectedTitle = state.availableNotes.firstOrNull { it.noteId == state.defaultDestinationNoteId }?.title
                        ?: stringResource(Res.string.capture_settings_linked_note_none),
                    notes = state.availableNotes,
                    onSelectNote = { noteId -> controller.setDefaultDestination(CaptureDestinationKind.SPECIFIC_NOTE, noteId) },
                )
            }
        } else null,
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_silent_save),
                description = stringResource(Res.string.capture_settings_silent_save_desc),
                checked = !state.directSilentSave,
                onCheckedChange = { showPreview -> controller.setDirectSilentSave(!showPreview) },
            )
        },
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_show_crosshair),
                description = stringResource(Res.string.capture_settings_show_crosshair_desc),
                checked = state.showCrosshair,
                onCheckedChange = controller::setShowCrosshair,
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
                label = stringResource(Res.string.capture_settings_video_quality),
                description = stringResource(Res.string.capture_settings_video_quality_desc),
                below = {
                    SettingsSegmented(
                        options = qualityLabels,
                        selectedIndex = qualityOptions.indexOf(state.videoQuality).coerceAtLeast(qualityOptions.lastIndex),
                        onSelect = { idx -> controller.setVideoQuality(qualityOptions[idx]) },
                    )
                },
            )
        },
        {
            SettingsRow(
                label = stringResource(Res.string.capture_settings_video_fps),
                below = {
                    val fpsSelectedIdx = VIDEO_FPS_OPTIONS.indices.minByOrNull { idx ->
                        kotlin.math.abs(VIDEO_FPS_OPTIONS[idx] - state.videoFps)
                    } ?: 2
                    SettingsSegmented(
                        options = VIDEO_FPS_OPTIONS.map { "$it fps" },
                        selectedIndex = fpsSelectedIdx,
                        onSelect = { idx -> controller.setVideoFps(VIDEO_FPS_OPTIONS[idx]) },
                    )
                },
            )
        },
        {
            SettingsDropdownRow(
                label = stringResource(Res.string.capture_settings_video_audio),
                options = audioLabels,
                selectedIndex = audioSources.indexOf(state.videoAudioSource).coerceAtLeast(0),
                onSelect = { idx -> controller.setVideoAudioSource(audioSources[idx]) },
            )
        },
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_video_capture_clicks),
                description = stringResource(Res.string.capture_settings_video_capture_clicks_desc),
                checked = state.captureClicks,
                onCheckedChange = controller::setCaptureClicks,
            )
        },
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_video_capture_keystrokes),
                description = stringResource(Res.string.capture_settings_video_capture_keystrokes_desc),
                checked = state.captureKeystrokes,
                onCheckedChange = { enabled ->
                    controller.setCaptureKeystrokes(enabled)
                    if (KeychainPlatformActions.isMacOs) {
                        macAccessibilityGranted = KeychainPlatformActions.isMacAccessibilityGranted()
                    }
                },
            )
        },
        if (state.captureKeystrokes && KeychainPlatformActions.isMacOs && !macAccessibilityGranted) {
            {
                SettingsRow(
                    label = stringResource(Res.string.capture_settings_video_capture_keystrokes_access),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        SettingsAction(
                            text = stringResource(Res.string.keychain_settings_mac_accessibility_allow),
                            color = Notee.colors.accent,
                            onClick = {
                                KeychainPlatformActions.requestMacAccessibilityPermission()
                                macAccessibilityGranted = KeychainPlatformActions.isMacAccessibilityGranted()
                            },
                        )
                    },
                )
            }
        } else null,
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.capture_settings_video_record_camera),
                description = stringResource(Res.string.capture_settings_video_record_camera_desc),
                checked = state.recordCamera,
                onCheckedChange = controller::setRecordCamera,
            )
        },
        // Local Clipboard History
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
        // Linked Note option for clipboard history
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
                CaptureNoteDropdownRow(
                    label = stringResource(Res.string.capture_settings_linked_note_target),
                    selectedTitle = state.linkedNoteTitle
                        ?: stringResource(Res.string.capture_settings_linked_note_none),
                    notes = state.availableNotes,
                    onSelectNote = controller::setLinkedNoteId,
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
        // Global shortcuts (expandable, compact Noteelus switches)
        {
            val enabledCount = state.shortcuts.count { it.enabled }
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) {
                            shortcutsExpanded = !shortcutsExpanded
                            if (!shortcutsExpanded) recordingAction = null
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.capture_settings_shortcuts_title),
                        style = NoteeStyle().copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.text,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$enabledCount/${state.shortcuts.size}",
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.textMuted,
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (shortcutsExpanded) "▾" else "▸",
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            color = Notee.colors.textMuted,
                        ),
                    )
                }

                AnimatedVisibility(visible = shortcutsExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    ) {
                        state.shortcuts.forEach { sc ->
                            HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border)
                            val label = shortcutDisplayName(sc.action)
                            val isRecording = recordingAction == sc.action
                            val focusReq = remember(sc.action) { FocusRequester() }
                            var hadFocus by remember(sc.action, isRecording) { mutableStateOf(false) }
                            LaunchedEffect(isRecording) {
                                if (isRecording) runCatching { focusReq.requestFocus() }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = if (sc.enabled) Notee.colors.text else Notee.colors.textMuted,
                                    ),
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            // onPreviewKeyEvent must stay BEFORE focusable() so key events reach it
                                            .onPreviewKeyEvent { ev ->
                                                if (!isRecording || ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                if (ev.key == Key.Escape) {
                                                    recordingAction = null
                                                    return@onPreviewKeyEvent true
                                                }
                                                if (isStandaloneModifierKey(ev.key)) return@onPreviewKeyEvent false
                                                val isMac = KeychainPlatformActions.isMacOs
                                                val hasMainModifier = if (isMac) {
                                                    ev.isMetaPressed || ev.isCtrlPressed || ev.isAltPressed
                                                } else {
                                                    ev.isCtrlPressed || ev.isAltPressed
                                                }
                                                val jvmCode = mapComposeKeyToJvm(ev.key, ev.utf16CodePoint)
                                                    ?: controller.resolveShortcutKeyCode(ev.nativeKeyEvent)
                                                val isFunctionKey = jvmCode != null && jvmCode in 0x70..0x7B
                                                if (jvmCode != null && (hasMainModifier || isFunctionKey)) {
                                                    var mods = 0
                                                    if (isMac) {
                                                        if (ev.isMetaPressed) mods = mods or CaptureShortcutAction.MOD_PRIMARY
                                                        if (ev.isCtrlPressed) mods = mods or CaptureShortcutAction.MOD_CTRL
                                                    } else {
                                                        if (ev.isCtrlPressed) mods = mods or CaptureShortcutAction.MOD_PRIMARY
                                                    }
                                                    if (ev.isShiftPressed) mods = mods or CaptureShortcutAction.MOD_SHIFT
                                                    if (ev.isAltPressed) mods = mods or CaptureShortcutAction.MOD_ALT
                                                    controller.setShortcut(sc.action, true, jvmCode, mods)
                                                    recordingAction = null
                                                    return@onPreviewKeyEvent true
                                                }
                                                true
                                            }
                                            .focusRequester(focusReq)
                                            .onFocusChanged { focusState ->
                                                if (focusState.hasFocus) {
                                                    hadFocus = true
                                                } else if (isRecording && hadFocus) {
                                                    recordingAction = null
                                                }
                                            }
                                            .focusable()
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (isRecording) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
                                            .border(
                                                0.5.dp,
                                                if (isRecording) Notee.colors.accent else Notee.colors.border,
                                                RoundedCornerShape(5.dp),
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable {
                                                if (isRecording) {
                                                    recordingAction = null
                                                } else {
                                                    recordingAction = sc.action
                                                    runCatching { focusReq.requestFocus() }
                                                }
                                            }
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = if (isRecording) stringResource(Res.string.capture_settings_shortcut_recording) else sc.displayLabel,
                                            style = EditorStyle().copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isRecording) Notee.colors.accent else Notee.colors.text,
                                            ),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .toggleable(
                                                value = sc.enabled,
                                                role = Role.Switch,
                                                onValueChange = { enabled ->
                                                    controller.setShortcut(sc.action, enabled, sc.keyCode, sc.modifiersMask)
                                                },
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand),
                                    ) {
                                        SettingsSwitch(checked = sc.enabled)
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            SettingsAction(stringResource(Res.string.capture_settings_shortcuts_reset)) {
                                recordingAction = null
                                controller.resetShortcutsToDefaults()
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun CaptureNoteDropdownRow(
    label: String,
    selectedTitle: String,
    notes: List<CaptureNoteSummary>,
    onSelectNote: (Long) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        label = label,
        trailingGoesUnderWhenNarrow = true,
        trailing = {
            Box {
                SettingsAction(text = selectedTitle) { expanded = true }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    notes.take(40).forEach { note ->
                        DropdownMenuItem(
                            text = { Text(note.title) },
                            onClick = {
                                onSelectNote(note.noteId)
                                expanded = false
                            },
                        )
                    }
                }
            }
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
    CaptureShortcutAction.OCR_CAPTURE -> stringResource(Res.string.capture_shortcut_ocr)
    CaptureShortcutAction.WEBCLIP -> stringResource(Res.string.capture_shortcut_webclip)
}

private fun isStandaloneModifierKey(key: Key): Boolean = when (key) {
    Key.ShiftLeft,
    Key.ShiftRight,
    Key.CtrlLeft,
    Key.CtrlRight,
    Key.AltLeft,
    Key.AltRight,
    Key.MetaLeft,
    Key.MetaRight,
    Key.CapsLock,
    Key.Function,
    Key.NumLock -> true
    else -> false
}

internal fun mapComposeKeyToJvm(key: Key, utf16CodePoint: Int = 0): Int? {
    val direct = when (key) {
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
        Key.Zero, Key.NumPad0 -> 0x30
        Key.One, Key.NumPad1 -> 0x31
        Key.Two, Key.NumPad2 -> 0x32
        Key.Three, Key.NumPad3 -> 0x33
        Key.Four, Key.NumPad4 -> 0x34
        Key.Five, Key.NumPad5 -> 0x35
        Key.Six, Key.NumPad6 -> 0x36
        Key.Seven, Key.NumPad7 -> 0x37
        Key.Eight, Key.NumPad8 -> 0x38
        Key.Nine, Key.NumPad9 -> 0x39
        Key.F1 -> 0x70
        Key.F2 -> 0x71
        Key.F3 -> 0x72
        Key.F4 -> 0x73
        Key.F5 -> 0x74
        Key.F6 -> 0x75
        Key.F7 -> 0x76
        Key.F8 -> 0x77
        Key.F9 -> 0x78
        Key.F10 -> 0x79
        Key.F11 -> 0x7A
        Key.F12 -> 0x7B
        Key.Spacebar -> 0x20
        else -> null
    }
    if (direct != null) return direct
    return if (utf16CodePoint > 0) mapShortcutCharToJvm(utf16CodePoint.toChar()) else null
}
