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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.data.search.semantic.SemanticController
import com.melanoxy.noteelus.data.search.semantic.SemanticPackKind
import com.melanoxy.noteelus.data.search.semantic.SemanticPackState
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.semantic_pack_audio_desc
import com.melanoxy.noteelus.core.resources.semantic_pack_audio_title
import com.melanoxy.noteelus.core.resources.semantic_pack_cancel
import com.melanoxy.noteelus.core.resources.semantic_pack_download
import com.melanoxy.noteelus.core.resources.semantic_pack_downloading
import com.melanoxy.noteelus.core.resources.semantic_pack_installed_size
import com.melanoxy.noteelus.core.resources.semantic_pack_remove
import com.melanoxy.noteelus.core.resources.semantic_pack_text_desc
import com.melanoxy.noteelus.core.resources.semantic_pack_text_title
import com.melanoxy.noteelus.core.resources.semantic_pack_vision_desc
import com.melanoxy.noteelus.core.resources.semantic_pack_vision_title
import com.melanoxy.noteelus.core.resources.semantic_settings_android_desc
import com.melanoxy.noteelus.core.resources.semantic_settings_android_title
import com.melanoxy.noteelus.core.resources.semantic_settings_check_updates
import com.melanoxy.noteelus.core.resources.semantic_settings_checking_updates
import com.melanoxy.noteelus.core.resources.semantic_settings_drive_sync
import com.melanoxy.noteelus.core.resources.semantic_settings_drive_sync_desc
import com.melanoxy.noteelus.core.resources.semantic_settings_enable
import com.melanoxy.noteelus.core.resources.semantic_settings_enable_desc
import com.melanoxy.noteelus.core.resources.semantic_settings_index_stats
import com.melanoxy.noteelus.core.resources.semantic_settings_options_title
import com.melanoxy.noteelus.core.resources.semantic_settings_packs_desc
import com.melanoxy.noteelus.core.resources.semantic_settings_packs_title
import com.melanoxy.noteelus.core.resources.semantic_settings_reindex
import com.melanoxy.noteelus.core.resources.semantic_settings_similar_notes
import com.melanoxy.noteelus.core.resources.semantic_settings_similar_notes_desc
import com.melanoxy.noteelus.core.resources.semantic_settings_status_active
import com.melanoxy.noteelus.core.resources.semantic_settings_status_idle
import com.melanoxy.noteelus.core.resources.semantic_settings_status_indexing
import com.melanoxy.noteelus.core.resources.semantic_settings_status_not_installed
import com.melanoxy.noteelus.core.resources.semantic_settings_status_warm
import com.melanoxy.noteelus.core.resources.semantic_settings_update_action
import com.melanoxy.noteelus.core.resources.semantic_settings_update_available
import com.melanoxy.noteelus.core.resources.semantic_settings_update_dismiss
import com.melanoxy.noteelus.core.resources.settings_section_semantic
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val SemanticGreen = Color(0xFF2E9E5B)
private val SemanticAmber = Color(0xFFD98A2B)
private val SemanticRed = Color(0xFFD94A4A)

@Composable
internal fun SemanticSettingsSection(showHeader: Boolean = true) {
    val state by SemanticSearchBridge.settingsFlow.collectAsState()
    val controller = SemanticSearchBridge.controller ?: return

    if (showHeader) SettingsSectionHeader(stringResource(Res.string.settings_section_semantic))

    if (state.isDesktopEngineSupported) {
        DesktopSemanticSettingsContent(state = state, controller = controller)
    } else {
        MobileSemanticSettingsContent(state = state, controller = controller)
    }
}

@Composable
private fun MobileSemanticSettingsContent(
    state: SemanticSettingsSnapshot,
    controller: SemanticController,
) {
    SettingsCard(
        {
            SettingsRow(
                label = stringResource(Res.string.semantic_settings_android_title),
                description = stringResource(Res.string.semantic_settings_android_desc),
                below = {
                    Text(
                        text = stringResource(
                            Res.string.semantic_settings_index_stats,
                            state.indexedNoteVectors,
                            state.indexedFileVectors,
                            state.indexedSealedVectors,
                        ),
                        style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    )
                },
            )
        },
        {
            SettingsSwitchRow(
                label = stringResource(Res.string.semantic_settings_drive_sync),
                description = stringResource(Res.string.semantic_settings_drive_sync_desc),
                checked = state.driveSyncEnabled,
                onCheckedChange = controller::setDriveSyncEnabled,
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopSemanticSettingsContent(
    state: SemanticSettingsSnapshot,
    controller: SemanticController,
) {
    SettingsCard(
        {
            Column(Modifier.fillMaxWidth()) {
                SettingsSwitchRow(
                    label = stringResource(Res.string.semantic_settings_enable),
                    description = stringResource(Res.string.semantic_settings_enable_desc),
                    checked = state.enabled,
                    onCheckedChange = controller::setEnabled,
                )
                Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                    SemanticStatusBadge(state)
                }
                if (!state.lastError.isNullOrBlank()) {
                    Text(
                        text = state.lastError!!,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = SemanticRed),
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    )
                }
                val update = state.availableUpdate
                if (update != null && !update.isDismissed) {
                    SemanticUpdateBanner(
                        version = update.availableVersion,
                        onUpdate = controller::updateModelNow,
                        onDismiss = controller::dismissModelUpdate,
                    )
                }
            }
        },
    )

    AnimatedVisibility(visible = state.enabled || state.textPack is SemanticPackState.Installed || state.textPack is SemanticPackState.Downloading) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(10.dp))
            SettingsCard(
                {
                    SettingsRow(
                        label = stringResource(Res.string.semantic_settings_packs_title),
                        description = stringResource(Res.string.semantic_settings_packs_desc),
                    )
                },
                {
                    SemanticPackRow(
                        title = stringResource(Res.string.semantic_pack_text_title),
                        description = stringResource(Res.string.semantic_pack_text_desc),
                        packState = state.textPack,
                        enabled = true,
                        onToggle = null,
                        onDownload = { controller.downloadPack(SemanticPackKind.TEXT) },
                        onCancel = { controller.cancelDownload(SemanticPackKind.TEXT) },
                        onRemove = { controller.removePack(SemanticPackKind.TEXT) },
                    )
                },
                {
                    SemanticPackRow(
                        title = stringResource(Res.string.semantic_pack_vision_title),
                        description = stringResource(Res.string.semantic_pack_vision_desc),
                        packState = state.visionPack,
                        enabled = state.visionEnabled,
                        onToggle = controller::setVisionEnabled,
                        onDownload = { controller.downloadPack(SemanticPackKind.VISION) },
                        onCancel = { controller.cancelDownload(SemanticPackKind.VISION) },
                        onRemove = { controller.removePack(SemanticPackKind.VISION) },
                    )
                },
                {
                    SemanticPackRow(
                        title = stringResource(Res.string.semantic_pack_audio_title),
                        description = stringResource(Res.string.semantic_pack_audio_desc),
                        packState = state.audioPack,
                        enabled = state.audioEnabled,
                        onToggle = controller::setAudioEnabled,
                        onDownload = { controller.downloadPack(SemanticPackKind.AUDIO) },
                        onCancel = { controller.cancelDownload(SemanticPackKind.AUDIO) },
                        onRemove = { controller.removePack(SemanticPackKind.AUDIO) },
                    )
                },
            )

            Spacer(Modifier.height(10.dp))
            SettingsCard(
                {
                    SettingsSwitchRow(
                        label = stringResource(Res.string.semantic_settings_drive_sync),
                        description = stringResource(Res.string.semantic_settings_drive_sync_desc),
                        checked = state.driveSyncEnabled,
                        onCheckedChange = controller::setDriveSyncEnabled,
                    )
                },
                {
                    SettingsRow(
                        label = stringResource(Res.string.semantic_settings_options_title),
                        description = stringResource(
                            Res.string.semantic_settings_index_stats,
                            state.indexedNoteVectors,
                            state.indexedFileVectors,
                            state.indexedSealedVectors,
                        ),
                        below = {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (state.isTextReady) {
                                    SemanticActionPill(
                                        label = stringResource(Res.string.semantic_settings_reindex),
                                        accented = false,
                                        onClick = controller::reindexNow,
                                    )
                                }
                                SemanticActionPill(
                                    label = if (state.isCheckingUpdate) {
                                        stringResource(Res.string.semantic_settings_checking_updates)
                                    } else {
                                        stringResource(Res.string.semantic_settings_check_updates)
                                    },
                                    accented = false,
                                    onClick = { if (!state.isCheckingUpdate) controller.checkForModelUpdates() },
                                )
                            }
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun SemanticStatusBadge(state: SemanticSettingsSnapshot) {
    val (dotColor, label) = when {
        state.indexProgress.isIndexing -> SemanticAmber to stringResource(
            Res.string.semantic_settings_status_indexing,
            state.indexProgress.indexedCount,
            state.indexProgress.totalCount,
        )
        state.isTextReady && state.isEngineWarm -> SemanticGreen to stringResource(Res.string.semantic_settings_status_warm)
        state.isTextReady -> SemanticGreen to stringResource(Res.string.semantic_settings_status_active)
        state.textPack is SemanticPackState.Downloading -> SemanticAmber to stringResource(
            Res.string.semantic_pack_downloading,
            mbText((state.textPack as SemanticPackState.Downloading).downloadedBytes),
            mbText((state.textPack as SemanticPackState.Downloading).totalBytes),
        )
        else -> Notee.colors.textFaded to stringResource(Res.string.semantic_settings_status_not_installed)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Notee.colors.insetBg)
            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (state.isTextReady && !state.isEngineWarm && !state.indexProgress.isIndexing) {
            Text(
                text = "· ${stringResource(Res.string.semantic_settings_status_idle)}",
                style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SemanticUpdateBanner(
    version: String,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.accent.copy(alpha = 0.08f))
            .border(1.dp, Notee.colors.accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(Res.string.semantic_settings_update_available, version),
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SemanticActionPill(
                label = stringResource(Res.string.semantic_settings_update_dismiss),
                accented = false,
                onClick = onDismiss,
            )
            SemanticActionPill(
                label = stringResource(Res.string.semantic_settings_update_action),
                accented = true,
                onClick = onUpdate,
            )
        }
    }
}

@Composable
private fun SemanticPackRow(
    title: String,
    description: String,
    packState: SemanticPackState,
    enabled: Boolean,
    onToggle: ((Boolean) -> Unit)?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (onToggle != null) {
            SettingsSwitchRow(
                label = title,
                description = description,
                checked = enabled,
                onCheckedChange = onToggle,
            )
        } else {
            SettingsRow(label = title, description = description)
        }
        Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
            when (packState) {
                SemanticPackState.NotInstalled -> {
                    SemanticActionPill(
                        label = stringResource(Res.string.semantic_pack_download),
                        accented = true,
                        onClick = onDownload,
                    )
                }
                is SemanticPackState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val frac = if (packState.totalBytes > 0L) {
                            (packState.downloadedBytes.toFloat() / packState.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            color = Notee.colors.accent,
                            trackColor = Notee.colors.borderSoft,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    Res.string.semantic_pack_downloading,
                                    mbText(packState.downloadedBytes),
                                    mbText(packState.totalBytes),
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                style = EditorStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                            )
                            SemanticActionPill(
                                label = stringResource(Res.string.semantic_pack_cancel),
                                accented = false,
                                onClick = onCancel,
                            )
                        }
                    }
                }
                is SemanticPackState.Installed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.semantic_pack_installed_size, mbText(packState.sizeBytes)),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            style = EditorStyle().copy(fontSize = 11.sp, color = SemanticGreen),
                        )
                        SemanticActionPill(
                            label = stringResource(Res.string.semantic_pack_remove),
                            accented = false,
                            onClick = onRemove,
                        )
                    }
                }
                is SemanticPackState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = packState.message,
                            style = NoteeStyle().copy(fontSize = 11.sp, color = SemanticRed),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        SemanticActionPill(
                            label = stringResource(Res.string.semantic_pack_download),
                            accented = true,
                            onClick = onDownload,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SemanticActionPill(
    label: String,
    accented: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (accented) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg
    val border = if (accented) Notee.colors.accent.copy(alpha = 0.45f) else Notee.colors.borderSoft
    val fg = if (accented) Notee.colors.accent else Notee.colors.text
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = fg),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun mbText(bytes: Long): String {
    val mb = (bytes / (1024.0 * 1024.0)).roundToInt().coerceAtLeast(0)
    return mb.toString()
}
