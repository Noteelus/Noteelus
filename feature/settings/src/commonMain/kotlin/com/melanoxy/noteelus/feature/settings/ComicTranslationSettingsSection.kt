package com.melanoxy.noteelus.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_tr_settings_add
import com.melanoxy.noteelus.core.resources.comic_tr_settings_bundle_base_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_bundle_base_title
import com.melanoxy.noteelus.core.resources.comic_tr_settings_bundle_manga_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_bundle_manga_title
import com.melanoxy.noteelus.core.resources.comic_tr_settings_cache_clear
import com.melanoxy.noteelus.core.resources.comic_tr_settings_cache_label
import com.melanoxy.noteelus.core.resources.comic_tr_settings_enable
import com.melanoxy.noteelus.core.resources.comic_tr_settings_enable_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_header
import com.melanoxy.noteelus.core.resources.comic_tr_settings_install
import com.melanoxy.noteelus.core.resources.comic_tr_settings_mobile_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_status_disabled
import com.melanoxy.noteelus.core.resources.comic_tr_settings_status_downloading
import com.melanoxy.noteelus.core.resources.comic_tr_settings_status_needs_install
import com.melanoxy.noteelus.core.resources.comic_tr_settings_status_ready_all
import com.melanoxy.noteelus.core.resources.comic_tr_settings_status_ready_base
import com.melanoxy.noteelus.core.resources.semantic_pack_cancel
import com.melanoxy.noteelus.core.resources.semantic_pack_remove
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackState
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationSettingsSnapshot
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val ComicTrGreen = Color(0xFF2E9E5B)
private val ComicTrAmber = Color(0xFFD98A2B)
private val ComicTrRed = Color(0xFFD94A4A)

@Composable
fun ComicTranslationSettingsSection(showHeader: Boolean = true) {
    val state by ComicTranslationBridge.settingsFlow.collectAsState()
    val controller = ComicTranslationBridge.controller ?: return

    if (showHeader) {
        SettingsSectionHeader(stringResource(Res.string.comic_tr_settings_header))
    }

    if (!state.isDesktopEngineSupported) {
        SettingsCard(
            {
                Text(
                    text = stringResource(Res.string.comic_tr_settings_mobile_desc),
                    style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textMuted),
                    modifier = Modifier.padding(14.dp),
                )
            },
        )
        return
    }

    val mangaState = state.packs[ComicTranslationPackKind.OCR_CJK] ?: ComicTranslationPackState.NotInstalled
    val showPacks = state.config.enabled ||
        state.isBaseBundleInstalled ||
        state.isBaseBundleDownloading ||
        state.isOcrCjkInstalled ||
        mangaState is ComicTranslationPackState.Downloading

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Activation switch + single status pill
        SettingsCard(
            {
                Column(Modifier.fillMaxWidth()) {
                    SettingsSwitchRow(
                        label = stringResource(Res.string.comic_tr_settings_enable),
                        description = stringResource(Res.string.comic_tr_settings_enable_desc),
                        checked = state.config.enabled,
                        onCheckedChange = controller::setEnabled,
                    )
                    Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                        ComicTranslationStatusBadge(state, mangaState)
                    }
                }
            },
        )

        // 2. Simplified 2-pack card + optional cache row (100% built-in ONNX)
        AnimatedVisibility(visible = showPacks) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsCard(
                    {
                        TranslationBundleRow(
                            title = stringResource(Res.string.comic_tr_settings_bundle_base_title),
                            desc = stringResource(Res.string.comic_tr_settings_bundle_base_desc),
                            state = state.baseBundleState,
                            installLabel = stringResource(Res.string.comic_tr_settings_install),
                            onInstall = controller::installBaseBundle,
                            onCancel = controller::cancelBaseBundle,
                            onRemove = controller::removeBaseBundle,
                        )
                    },
                    {
                        TranslationBundleRow(
                            title = stringResource(Res.string.comic_tr_settings_bundle_manga_title),
                            desc = stringResource(Res.string.comic_tr_settings_bundle_manga_desc),
                            state = mangaState,
                            installLabel = stringResource(Res.string.comic_tr_settings_add),
                            onInstall = controller::installMangaPack,
                            onCancel = controller::cancelMangaPack,
                            onRemove = controller::removeMangaPack,
                        )
                    },
                )

                if (state.cacheSizeBytes > 0L) {
                    SettingsCard(
                        {
                            val mb = state.cacheSizeBytes / (1024.0 * 1024.0)
                            val mbText = ((mb * 10).roundToInt() / 10.0).toString()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_tr_settings_cache_label, mbText),
                                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                                )
                                SettingsActionButton(
                                    label = stringResource(Res.string.comic_tr_settings_cache_clear),
                                    onClick = { controller.clearCache(null) },
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicTranslationStatusBadge(
    state: ComicTranslationSettingsSnapshot,
    mangaState: ComicTranslationPackState,
) {
    val activeDownload = (state.baseBundleState as? ComicTranslationPackState.Downloading)
        ?: (mangaState as? ComicTranslationPackState.Downloading)
    val (dotColor, label) = when {
        activeDownload != null -> {
            val pct = if (activeDownload.totalBytes > 0L) {
                ((activeDownload.downloadedBytes.toDouble() / activeDownload.totalBytes.toDouble()) * 100.0)
                    .roundToInt()
                    .coerceIn(0, 100)
            } else 0
            ComicTrAmber to stringResource(Res.string.comic_tr_settings_status_downloading, pct)
        }
        !state.config.enabled ->
            Notee.colors.textMuted.copy(alpha = 0.55f) to stringResource(Res.string.comic_tr_settings_status_disabled)
        state.canTranslateOnDevice || state.isBaseBundleInstalled -> {
            val text = if (state.isOcrCjkInstalled) {
                stringResource(Res.string.comic_tr_settings_status_ready_all)
            } else {
                stringResource(Res.string.comic_tr_settings_status_ready_base)
            }
            ComicTrGreen to text
        }
        else -> ComicTrAmber to stringResource(Res.string.comic_tr_settings_status_needs_install)
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(dotColor.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = dotColor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TranslationBundleRow(
    title: String,
    desc: String,
    state: ComicTranslationPackState,
    installLabel: String,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = title,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                )
                Text(
                    text = desc,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (state) {
                is ComicTranslationPackState.NotInstalled,
                is ComicTranslationPackState.Error,
                -> SettingsActionButton(
                    label = installLabel,
                    onClick = onInstall,
                )
                is ComicTranslationPackState.Downloading -> SettingsActionButton(
                    label = stringResource(Res.string.semantic_pack_cancel),
                    onClick = onCancel,
                )
                is ComicTranslationPackState.Installed -> SettingsActionButton(
                    label = stringResource(Res.string.semantic_pack_remove),
                    onClick = onRemove,
                )
            }
        }
        when (state) {
            is ComicTranslationPackState.Downloading -> {
                val frac = if (state.totalBytes > 0L) {
                    (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearProgressIndicator(
                        progress = { frac },
                        color = Notee.colors.accent,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$pct %",
                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    )
                }
            }
            is ComicTranslationPackState.Error -> {
                Text(
                    text = state.message,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = ComicTrRed),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun SettingsActionButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.accent.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            maxLines = 1,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
        )
    }
}
