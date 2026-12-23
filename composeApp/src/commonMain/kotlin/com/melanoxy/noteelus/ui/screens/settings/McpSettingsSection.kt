package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusAmber
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusGreen
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusPill
import com.melanoxy.noteelus.core.designsystem.settings.SettingsStatusRed
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.data.mcp.DesktopMcpBridge
import com.melanoxy.noteelus.data.mcp.DesktopMcpSettingsSnapshot
import com.melanoxy.noteelus.data.mcp.McpActivityEntry
import com.melanoxy.noteelus.data.mcp.McpClientApp
import com.melanoxy.noteelus.data.mcp.McpClientInstallStatus
import com.melanoxy.noteelus.data.mcp.McpServerRunState
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.common.getString
import com.melanoxy.noteelus.core.common.platformIsDesktop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.mcp_settings_activity_clear
import com.melanoxy.noteelus.core.resources.mcp_settings_activity_empty
import com.melanoxy.noteelus.core.resources.mcp_settings_activity_error_badge
import com.melanoxy.noteelus.core.resources.mcp_settings_activity_read_badge
import com.melanoxy.noteelus.core.resources.mcp_settings_activity_title
import com.melanoxy.noteelus.core.resources.mcp_settings_activity_write_badge
import com.melanoxy.noteelus.core.resources.mcp_settings_client_copy_setup
import com.melanoxy.noteelus.core.resources.mcp_settings_client_detected
import com.melanoxy.noteelus.core.resources.mcp_settings_client_detected_manual
import com.melanoxy.noteelus.core.resources.mcp_settings_client_error_feedback
import com.melanoxy.noteelus.core.resources.mcp_settings_client_install
import com.melanoxy.noteelus.core.resources.mcp_settings_client_installed
import com.melanoxy.noteelus.core.resources.mcp_settings_client_installed_feedback
import com.melanoxy.noteelus.core.resources.mcp_settings_client_manual
import com.melanoxy.noteelus.core.resources.mcp_settings_client_manual_copied_feedback
import com.melanoxy.noteelus.core.resources.mcp_settings_client_remove
import com.melanoxy.noteelus.core.resources.mcp_settings_client_removed_feedback
import com.melanoxy.noteelus.core.resources.mcp_settings_client_update
import com.melanoxy.noteelus.core.resources.mcp_settings_clients_desc
import com.melanoxy.noteelus.core.resources.mcp_settings_clients_title
import com.melanoxy.noteelus.core.resources.mcp_settings_clipboard
import com.melanoxy.noteelus.core.resources.mcp_settings_clipboard_desc
import com.melanoxy.noteelus.core.resources.mcp_settings_copied
import com.melanoxy.noteelus.core.resources.mcp_settings_copy_http
import com.melanoxy.noteelus.core.resources.mcp_settings_copy_stdio
import com.melanoxy.noteelus.core.resources.mcp_settings_enable
import com.melanoxy.noteelus.core.resources.mcp_settings_enable_desc
import com.melanoxy.noteelus.core.resources.mcp_settings_manual_title
import com.melanoxy.noteelus.core.resources.mcp_settings_mode_read_only
import com.melanoxy.noteelus.core.resources.mcp_settings_mode_read_write
import com.melanoxy.noteelus.core.resources.mcp_settings_permissions
import com.melanoxy.noteelus.core.resources.mcp_settings_permissions_desc
import com.melanoxy.noteelus.core.resources.mcp_settings_regenerate_token
import com.melanoxy.noteelus.core.resources.mcp_settings_spaces
import com.melanoxy.noteelus.core.resources.mcp_settings_spaces_all
import com.melanoxy.noteelus.core.resources.mcp_settings_spaces_desc
import com.melanoxy.noteelus.core.resources.mcp_settings_status_error
import com.melanoxy.noteelus.core.resources.mcp_settings_status_listening
import com.melanoxy.noteelus.core.resources.mcp_settings_status_locked
import com.melanoxy.noteelus.core.resources.mcp_settings_status_stopped
import com.melanoxy.noteelus.core.resources.mcp_settings_token_regenerated
import com.melanoxy.noteelus.core.resources.mcp_settings_write_toast
import com.melanoxy.noteelus.core.resources.mcp_settings_write_toast_desc
import com.melanoxy.noteelus.core.resources.settings_section_mcp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

@Composable
internal fun McpSettingsSection(showHeader: Boolean = true) {
    if (!platformIsDesktop()) return
    val state by DesktopMcpBridge.settingsFlow.collectAsState()
    if (!state.isAvailable) return
    val controller = DesktopMcpBridge.controller ?: return

    val uiScope = rememberCoroutineScope()
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackSeq by remember { mutableStateOf(0) }
    LaunchedEffect(feedbackSeq) {
        if (feedbackMessage != null) {
            delay(3200L)
            feedbackMessage = null
        }
    }

    fun notifyRes(res: StringResource, vararg args: Any) {
        uiScope.launch {
            feedbackMessage = getString(res, *args)
            feedbackSeq++
        }
    }

    fun handleClientAction(client: McpClientApp, successRes: StringResource, block: () -> Result<*>) {
        block()
            .onSuccess { notifyRes(successRes, client.displayName) }
            .onFailure { err -> notifyRes(Res.string.mcp_settings_client_error_feedback, client.displayName, err.message ?: "error") }
    }

    McpSettingsContent(
        state = state,
        showHeader = showHeader,
        feedbackMessage = feedbackMessage,
        onSetEnabled = controller::setEnabled,
        onSetWriteEnabled = controller::setWriteEnabled,
        onSetClipboardEnabled = controller::setClipboardEnabled,
        onSetShowWriteToast = controller::setShowWriteToast,
        onSetAllSpacesAllowed = controller::setAllSpacesAllowed,
        onToggleSpaceAllowed = controller::toggleSpaceAllowed,
        onInstallClient = { client ->
            handleClientAction(client, Res.string.mcp_settings_client_installed_feedback) { controller.installClient(client) }
        },
        onUninstallClient = { client ->
            handleClientAction(client, Res.string.mcp_settings_client_removed_feedback) { controller.uninstallClient(client) }
        },
        onCopyManualClient = { client ->
            if (controller.copyStdioConfig()) {
                notifyRes(Res.string.mcp_settings_client_manual_copied_feedback, client.displayName)
            }
        },
        onCopyHttp = { if (controller.copyHttpConfig()) notifyRes(Res.string.mcp_settings_copied) },
        onCopyStdio = { if (controller.copyStdioConfig()) notifyRes(Res.string.mcp_settings_copied) },
        onRegenerateToken = {
            controller.regenerateToken()
            notifyRes(Res.string.mcp_settings_token_regenerated)
        },
        onClearActivity = controller::clearActivity,
        onOpenNote = controller::openNoteFromActivity,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun McpSettingsContent(
    state: DesktopMcpSettingsSnapshot,
    showHeader: Boolean = true,
    feedbackMessage: String? = null,
    onSetEnabled: (Boolean) -> Unit = {},
    onSetWriteEnabled: (Boolean) -> Unit = {},
    onSetClipboardEnabled: (Boolean) -> Unit = {},
    onSetShowWriteToast: (Boolean) -> Unit = {},
    onSetAllSpacesAllowed: () -> Unit = {},
    onToggleSpaceAllowed: (String) -> Unit = {},
    onInstallClient: (McpClientApp) -> Unit = {},
    onUninstallClient: (McpClientApp) -> Unit = {},
    onCopyManualClient: (McpClientApp) -> Unit = {},
    onCopyHttp: () -> Unit = {},
    onCopyStdio: () -> Unit = {},
    onRegenerateToken: () -> Unit = {},
    onClearActivity: () -> Unit = {},
    onOpenNote: (Long) -> Unit = {},
) {
    if (showHeader) SettingsSectionHeader(stringResource(Res.string.settings_section_mcp))

    McpControlsCard(
        state = state,
        onSetEnabled = onSetEnabled,
        onSetWriteEnabled = onSetWriteEnabled,
        onSetClipboardEnabled = onSetClipboardEnabled,
        onSetShowWriteToast = onSetShowWriteToast,
        onSetAllSpacesAllowed = onSetAllSpacesAllowed,
        onToggleSpaceAllowed = onToggleSpaceAllowed,
    )

    AnimatedVisibility(visible = state.enabled) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(10.dp))
            McpClientsCard(
                state = state,
                feedbackMessage = feedbackMessage,
                onInstallClient = onInstallClient,
                onUninstallClient = onUninstallClient,
                onCopyManualClient = onCopyManualClient,
                onCopyHttp = onCopyHttp,
                onCopyStdio = onCopyStdio,
                onRegenerateToken = onRegenerateToken,
            )

            Spacer(Modifier.height(10.dp))
            McpActivityCard(
                state = state,
                onClearActivity = onClearActivity,
                onOpenNote = onOpenNote,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun McpControlsCard(
    state: DesktopMcpSettingsSnapshot,
    onSetEnabled: (Boolean) -> Unit = {},
    onSetWriteEnabled: (Boolean) -> Unit = {},
    onSetClipboardEnabled: (Boolean) -> Unit = {},
    onSetShowWriteToast: (Boolean) -> Unit = {},
    onSetAllSpacesAllowed: () -> Unit = {},
    onToggleSpaceAllowed: (String) -> Unit = {},
) {
    SettingsCard(
        {
            Column(Modifier.fillMaxWidth()) {
                SettingsSwitchRow(
                    label = stringResource(Res.string.mcp_settings_enable),
                    description = stringResource(Res.string.mcp_settings_enable_desc),
                    checked = state.enabled,
                    onCheckedChange = onSetEnabled,
                )
                Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                    McpStatusBadge(state)
                }
            }
        },
        if (state.enabled) {
            {
                SettingsRow(
                    label = stringResource(Res.string.mcp_settings_permissions),
                    description = stringResource(Res.string.mcp_settings_permissions_desc),
                    below = {
                        SettingsSegmented(
                            options = listOf(
                                stringResource(Res.string.mcp_settings_mode_read_only),
                                stringResource(Res.string.mcp_settings_mode_read_write),
                            ),
                            selectedIndex = if (state.writeEnabled) 1 else 0,
                            onSelect = { idx -> onSetWriteEnabled(idx == 1) },
                        )
                    },
                )
            }
        } else null,
        if (state.enabled && state.spaces.isNotEmpty()) {
            {
                SettingsRow(
                    label = stringResource(Res.string.mcp_settings_spaces),
                    description = stringResource(Res.string.mcp_settings_spaces_desc),
                    below = {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            McpChipButton(
                                text = stringResource(Res.string.mcp_settings_spaces_all),
                                emphasized = state.allSpacesAllowed,
                                onClick = onSetAllSpacesAllowed,
                            )
                            state.spaces.forEach { space ->
                                McpChipButton(
                                    text = space.name,
                                    emphasized = !state.allSpacesAllowed && space.allowed,
                                    onClick = { onToggleSpaceAllowed(space.uuid) },
                                )
                            }
                        }
                    },
                )
            }
        } else null,
        if (state.enabled) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.mcp_settings_clipboard),
                    description = stringResource(Res.string.mcp_settings_clipboard_desc),
                    checked = state.clipboardEnabled,
                    onCheckedChange = onSetClipboardEnabled,
                )
            }
        } else null,
        if (state.enabled) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.mcp_settings_write_toast),
                    description = stringResource(Res.string.mcp_settings_write_toast_desc),
                    checked = state.showWriteToast,
                    onCheckedChange = onSetShowWriteToast,
                )
            }
        } else null,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun McpClientsCard(
    state: DesktopMcpSettingsSnapshot,
    feedbackMessage: String? = null,
    onInstallClient: (McpClientApp) -> Unit = {},
    onUninstallClient: (McpClientApp) -> Unit = {},
    onCopyManualClient: (McpClientApp) -> Unit = {},
    onCopyHttp: () -> Unit = {},
    onCopyStdio: () -> Unit = {},
    onRegenerateToken: () -> Unit = {},
) {
    SettingsCard(
        {
            SettingsRow(
                label = stringResource(Res.string.mcp_settings_clients_title),
                description = stringResource(Res.string.mcp_settings_clients_desc),
                below = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.clients.forEach { item ->
                            McpClientRow(
                                status = item,
                                onInstall = { onInstallClient(item.client) },
                                onUninstall = { onUninstallClient(item.client) },
                                onCopyManual = { onCopyManualClient(item.client) },
                            )
                        }
                        if (feedbackMessage != null) {
                            Text(
                                text = feedbackMessage,
                                style = NoteeStyle().copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Notee.colors.accent,
                                ),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                },
            )
        },
        {
            SettingsRow(
                label = stringResource(Res.string.mcp_settings_manual_title),
                below = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Notee.colors.insetBg)
                                .border(0.5.dp, Notee.colors.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = state.endpointUrl,
                                style = EditorStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (state.maskedToken.isNotEmpty()) {
                                Text(
                                    text = "Bearer ${state.maskedToken}",
                                    style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            McpChipButton(stringResource(Res.string.mcp_settings_copy_http), emphasized = true, onClick = onCopyHttp)
                            McpChipButton(stringResource(Res.string.mcp_settings_copy_stdio), emphasized = false, onClick = onCopyStdio)
                            McpChipButton(stringResource(Res.string.mcp_settings_regenerate_token), emphasized = false, onClick = onRegenerateToken)
                        }
                    }
                },
            )
        },
    )
}

@Composable
internal fun McpActivityCard(
    state: DesktopMcpSettingsSnapshot,
    onClearActivity: () -> Unit = {},
    onOpenNote: (Long) -> Unit = {},
) {
    SettingsCard(
        {
            SettingsRow(
                label = stringResource(Res.string.mcp_settings_activity_title),
                trailing = if (state.recentActivity.isNotEmpty()) {
                    { SettingsAction(stringResource(Res.string.mcp_settings_activity_clear), onClick = onClearActivity) }
                } else null,
                below = {
                    if (state.recentActivity.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.mcp_settings_activity_empty),
                            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                        )
                    } else {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            state.recentActivity.take(8).forEach { entry ->
                                McpActivityRow(entry = entry, onOpenNote = onOpenNote)
                            }
                        }
                    }
                },
            )
        },
    )
}

@Composable
private fun McpStatusBadge(state: DesktopMcpSettingsSnapshot) {
    val (dotColor, text) = when (state.runState) {
        McpServerRunState.LISTENING -> SettingsStatusGreen to stringResource(
            Res.string.mcp_settings_status_listening,
            "127.0.0.1:${state.activePort}",
        )
        McpServerRunState.LOCKED -> SettingsStatusAmber to stringResource(Res.string.mcp_settings_status_locked)
        McpServerRunState.ERROR -> SettingsStatusRed to stringResource(
            Res.string.mcp_settings_status_error,
            state.errorMessage.orEmpty(),
        )
        McpServerRunState.STOPPED -> Notee.colors.textHint to stringResource(Res.string.mcp_settings_status_stopped)
    }
    SettingsStatusPill(
        text = text,
        textColor = Notee.colors.text,
        backgroundColor = Notee.colors.insetBg,
        cornerRadius = 999.dp,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
        padding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
        borderColor = Notee.colors.border,
        borderWidth = 0.5.dp,
        dotColor = dotColor,
        dotSize = 7.dp,
        dotSpacing = 6.dp,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun McpClientRow(
    status: McpClientInstallStatus,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    onCopyManual: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(
                    when {
                        status.installed && !status.needsUpdate -> SettingsStatusGreen
                        status.installed && status.needsUpdate -> SettingsStatusAmber
                        status.detected -> Notee.colors.accent
                        else -> Notee.colors.textHint.copy(alpha = 0.6f)
                    }
                ),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = status.client.displayName,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when {
                status.installed -> stringResource(Res.string.mcp_settings_client_installed)
                !status.client.supportsAutoInstall && status.detected -> stringResource(Res.string.mcp_settings_client_detected_manual)
                !status.client.supportsAutoInstall -> stringResource(Res.string.mcp_settings_client_manual)
                status.detected -> stringResource(Res.string.mcp_settings_client_detected)
                else -> null
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                )
            }
        }
        if (!status.client.supportsAutoInstall) {
            McpChipButton(
                text = stringResource(Res.string.mcp_settings_client_copy_setup),
                emphasized = status.detected,
                onClick = onCopyManual,
            )
        } else if (status.installed) {
            if (status.needsUpdate) {
                SettingsAction(stringResource(Res.string.mcp_settings_client_update), onClick = onInstall)
            }
            SettingsAction(
                text = stringResource(Res.string.mcp_settings_client_remove),
                color = Notee.colors.textMuted,
                onClick = onUninstall,
            )
        } else {
            McpChipButton(
                text = stringResource(Res.string.mcp_settings_client_install),
                emphasized = status.detected,
                onClick = onInstall,
            )
        }
    }
}

@Composable
private fun McpChipButton(
    text: String,
    emphasized: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (emphasized) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.insetBg)
            .border(
                width = 0.75.dp,
                color = if (emphasized) Notee.colors.accent.copy(alpha = 0.85f) else Notee.colors.border,
                shape = shape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
                color = if (emphasized) Notee.colors.accent else Notee.colors.text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun McpActivityRow(
    entry: McpActivityEntry,
    onOpenNote: (Long) -> Unit,
) {
    val badgeColor = when {
        !entry.success -> SettingsStatusRed
        entry.isWrite -> Notee.colors.accent
        else -> SettingsStatusGreen
    }
    val badgeText = when {
        !entry.success -> stringResource(Res.string.mcp_settings_activity_error_badge)
        entry.isWrite -> stringResource(Res.string.mcp_settings_activity_write_badge)
        else -> stringResource(Res.string.mcp_settings_activity_read_badge)
    }
    val noteId = entry.noteId
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(Notee.colors.insetBg)
            .then(
                if (noteId != null && noteId > 0L) {
                    Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button) { onOpenNote(noteId) }
                } else Modifier
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        SettingsStatusPill(
            text = badgeText,
            textColor = badgeColor,
            backgroundColor = badgeColor.copy(alpha = 0.16f),
            cornerRadius = 4.dp,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            padding = PaddingValues(horizontal = 5.dp, vertical = 2.dp),
        )
        Text(
            text = entry.summary,
            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatRelativeMcpAge(entry.timestampMs),
            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
            maxLines = 1,
        )
    }
}

private fun formatRelativeMcpAge(timestampMs: Long): String {
    val deltaSec = ((Clock.System.now().toEpochMilliseconds() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        deltaSec < 60L -> "${deltaSec}s"
        deltaSec < 3600L -> "${deltaSec / 60L}m"
        deltaSec < 86400L -> "${deltaSec / 3600L}h"
        else -> "${deltaSec / 86400L}d"
    }
}
