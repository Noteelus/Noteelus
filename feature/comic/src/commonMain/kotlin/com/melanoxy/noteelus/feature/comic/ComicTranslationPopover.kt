package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_tr_action_cancel
import com.melanoxy.noteelus.core.resources.comic_tr_action_delete
import com.melanoxy.noteelus.core.resources.comic_tr_action_edit_page
import com.melanoxy.noteelus.core.resources.comic_tr_action_export_cbz
import com.melanoxy.noteelus.core.resources.comic_tr_action_page
import com.melanoxy.noteelus.core.resources.comic_tr_action_pause
import com.melanoxy.noteelus.core.resources.comic_tr_action_resume
import com.melanoxy.noteelus.core.resources.comic_tr_action_volume
import com.melanoxy.noteelus.core.resources.comic_tr_font_auto
import com.melanoxy.noteelus.core.resources.comic_tr_font_clean
import com.melanoxy.noteelus.core.resources.comic_tr_font_fb
import com.melanoxy.noteelus.core.resources.comic_tr_font_manga
import com.melanoxy.noteelus.core.resources.comic_tr_font_title
import com.melanoxy.noteelus.core.resources.comic_tr_font_us
import com.melanoxy.noteelus.core.resources.comic_tr_mode_vf
import com.melanoxy.noteelus.core.resources.comic_tr_mode_vo
import com.melanoxy.noteelus.core.resources.comic_tr_popover_install_base
import com.melanoxy.noteelus.core.resources.comic_tr_popover_install_manga
import com.melanoxy.noteelus.core.resources.comic_tr_settings_status_downloading
import com.melanoxy.noteelus.core.resources.comic_tr_sfx_hidden
import com.melanoxy.noteelus.core.resources.comic_tr_sfx_hover
import com.melanoxy.noteelus.core.resources.comic_tr_sfx_note
import com.melanoxy.noteelus.core.resources.comic_tr_sfx_title
import com.melanoxy.noteelus.core.resources.comic_tr_source_lang
import com.melanoxy.noteelus.core.resources.comic_tr_target_lang
import com.melanoxy.noteelus.core.resources.comic_tr_title
import com.melanoxy.noteelus.data.comictranslation.ComicFontPreset
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationJobState
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackState
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationSettingsSnapshot
import com.melanoxy.noteelus.data.comictranslation.SUPPORTED_COMIC_TRANSLATION_SOURCE_LANGUAGES
import com.melanoxy.noteelus.data.comictranslation.SUPPORTED_COMIC_TRANSLATION_TARGET_LANGUAGES
import com.melanoxy.noteelus.data.comictranslation.SfxDisplayMode
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun ComicTranslationPopover(
    settings: ComicTranslationSettingsSnapshot,
    sourceLang: String,
    targetLang: String,
    showTranslated: Boolean,
    fontPreset: ComicFontPreset,
    sfxMode: SfxDisplayMode,
    jobState: ComicTranslationJobState?,
    hasCurrentPageTranslation: Boolean,
    hasAnyTranslation: Boolean = hasCurrentPageTranslation,
    isTranslatingCurrentPage: Boolean,
    statusMessage: String?,
    onToggleShowTranslated: (Boolean) -> Unit,
    onSourceLangChange: (String) -> Unit,
    onTargetLangChange: (String) -> Unit,
    onFontPresetChange: (ComicFontPreset) -> Unit,
    onSfxModeChange: (SfxDisplayMode) -> Unit,
    onTranslatePage: () -> Unit,
    onTranslateVolume: () -> Unit,
    onPauseResume: () -> Unit,
    onCancelJob: () -> Unit,
    onEditPage: () -> Unit,
    onExportCbz: () -> Unit,
    onDeleteTranslation: () -> Unit = {},
    onInstallBaseBundle: () -> Unit = {},
    onCancelBaseBundle: () -> Unit = {},
    onInstallMangaPack: () -> Unit = {},
    onCancelMangaPack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.width(310.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xF2161922),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        shadowElevation = 14.dp,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header + VO | VF switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.comic_tr_title),
                    style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(2.dp),
                ) {
                    CompactChoiceChip(
                        label = stringResource(Res.string.comic_tr_mode_vo),
                        selected = !showTranslated,
                        onClick = { onToggleShowTranslated(false) },
                    )
                    CompactChoiceChip(
                        label = stringResource(Res.string.comic_tr_mode_vf),
                        selected = showTranslated,
                        onClick = { onToggleShowTranslated(true) },
                    )
                }
            }

            // Source / Target language rows
            Text(
                text = stringResource(Res.string.comic_tr_source_lang),
                style = NoteeStyle().copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (opt in SUPPORTED_COMIC_TRANSLATION_SOURCE_LANGUAGES) {
                    CompactChoiceChip(
                        label = opt.code.uppercase(),
                        selected = sourceLang == opt.code,
                        onClick = { onSourceLangChange(opt.code) },
                    )
                }
            }

            Text(
                text = stringResource(Res.string.comic_tr_target_lang),
                style = NoteeStyle().copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (opt in SUPPORTED_COMIC_TRANSLATION_TARGET_LANGUAGES) {
                    CompactChoiceChip(
                        label = opt.code.uppercase(),
                        selected = targetLang == opt.code,
                        onClick = { onTargetLangChange(opt.code) },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            if (!settings.canTranslateOnDevice && settings.isDesktopEngineSupported) {
                when (val base = settings.baseBundleState) {
                    is ComicTranslationPackState.Downloading -> {
                        val frac = if (base.totalBytes > 0L) {
                            (base.downloadedBytes.toFloat() / base.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_tr_settings_status_downloading, pct),
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Color(0xFFFBBF24)),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_tr_action_cancel),
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Color(0xFFF87171)),
                                    modifier = Modifier.clickable(onClick = onCancelBaseBundle),
                                )
                            }
                            LinearProgressIndicator(
                                progress = { frac },
                                color = Notee.colors.accent,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    is ComicTranslationPackState.Error -> {
                        Text(
                            text = base.message,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Color(0xFFF87171)),
                        )
                        ActionPillButton(
                            label = stringResource(Res.string.comic_tr_popover_install_base),
                            primary = true,
                            enabled = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onInstallBaseBundle,
                        )
                    }
                    else -> {
                        ActionPillButton(
                            label = stringResource(Res.string.comic_tr_popover_install_base),
                            primary = true,
                            enabled = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onInstallBaseBundle,
                        )
                    }
                }
            } else if (settings.isDesktopEngineSupported && sourceLang in setOf("ja", "ko", "zh") && !settings.isOcrCjkInstalled) {
                val mangaState = settings.packs[ComicTranslationPackKind.OCR_CJK]
                if (mangaState is ComicTranslationPackState.Downloading) {
                    val frac = if (mangaState.totalBytes > 0L) {
                        (mangaState.downloadedBytes.toFloat() / mangaState.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_tr_settings_status_downloading, pct),
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Color(0xFFFBBF24)),
                            )
                            Text(
                                text = stringResource(Res.string.comic_tr_action_cancel),
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Color(0xFFF87171)),
                                modifier = Modifier.clickable(onClick = onCancelMangaPack),
                            )
                        }
                        LinearProgressIndicator(
                            progress = { frac },
                            color = Notee.colors.accent,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    ActionPillButton(
                        label = stringResource(Res.string.comic_tr_popover_install_manga),
                        primary = false,
                        enabled = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onInstallMangaPack,
                    )
                }
            }

            // Actions: single page or whole volume
            if (settings.isDesktopEngineSupported) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ActionPillButton(
                        label = stringResource(Res.string.comic_tr_action_page),
                        primary = true,
                        enabled = !isTranslatingCurrentPage && settings.canTranslateOnDevice,
                        modifier = Modifier.weight(1f),
                        onClick = onTranslatePage,
                    )
                    ActionPillButton(
                        label = stringResource(Res.string.comic_tr_action_volume),
                        primary = false,
                        enabled = settings.canTranslateOnDevice,
                        modifier = Modifier.weight(1f),
                        onClick = onTranslateVolume,
                    )
                }
            }

            if (jobState != null && (jobState.isRunning || jobState.errorMessage != null)) {
                val frac = if (jobState.totalPages > 0) {
                    (jobState.completedPages.toFloat() / jobState.totalPages.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${jobState.completedPages}/${jobState.totalPages}",
                            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (jobState.isRunning) {
                                Text(
                                    text = stringResource(if (jobState.isPaused) Res.string.comic_tr_action_resume else Res.string.comic_tr_action_pause),
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                                    modifier = Modifier.clickable(onClick = onPauseResume),
                                )
                            }
                            Text(
                                text = stringResource(Res.string.comic_tr_action_cancel),
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Color(0xFFF87171)),
                                modifier = Modifier.clickable(onClick = onCancelJob),
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        color = Notee.colors.accent,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    jobState.errorMessage?.let { err ->
                        Text(
                            text = err,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Color(0xFFF87171)),
                        )
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f)),
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            // SFX mode
            Text(
                text = stringResource(Res.string.comic_tr_sfx_title),
                style = NoteeStyle().copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactChoiceChip(stringResource(Res.string.comic_tr_sfx_note), sfxMode == SfxDisplayMode.DISCREET_NOTE) {
                    onSfxModeChange(SfxDisplayMode.DISCREET_NOTE)
                }
                CompactChoiceChip(stringResource(Res.string.comic_tr_sfx_hover), sfxMode == SfxDisplayMode.ON_HOVER) {
                    onSfxModeChange(SfxDisplayMode.ON_HOVER)
                }
                CompactChoiceChip(stringResource(Res.string.comic_tr_sfx_hidden), sfxMode == SfxDisplayMode.HIDDEN) {
                    onSfxModeChange(SfxDisplayMode.HIDDEN)
                }
            }

            // Font preset
            Text(
                text = stringResource(Res.string.comic_tr_font_title),
                style = NoteeStyle().copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CompactChoiceChip(stringResource(Res.string.comic_tr_font_auto), fontPreset == ComicFontPreset.AUTO) {
                    onFontPresetChange(ComicFontPreset.AUTO)
                }
                CompactChoiceChip(stringResource(Res.string.comic_tr_font_fb), fontPreset == ComicFontPreset.FRANCO_BELGE) {
                    onFontPresetChange(ComicFontPreset.FRANCO_BELGE)
                }
                CompactChoiceChip(stringResource(Res.string.comic_tr_font_us), fontPreset == ComicFontPreset.US_COMICS) {
                    onFontPresetChange(ComicFontPreset.US_COMICS)
                }
                CompactChoiceChip(stringResource(Res.string.comic_tr_font_manga), fontPreset == ComicFontPreset.MANGA) {
                    onFontPresetChange(ComicFontPreset.MANGA)
                }
                CompactChoiceChip(stringResource(Res.string.comic_tr_font_clean), fontPreset == ComicFontPreset.CLEAN_SANS) {
                    onFontPresetChange(ComicFontPreset.CLEAN_SANS)
                }
            }

            // Retouch, Export & Delete
            if (hasAnyTranslation || settings.isDesktopEngineSupported) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ActionPillButton(
                        label = stringResource(Res.string.comic_tr_action_edit_page),
                        primary = false,
                        enabled = hasCurrentPageTranslation,
                        modifier = Modifier.weight(1f),
                        onClick = onEditPage,
                    )
                    if (settings.isDesktopEngineSupported) {
                        ActionPillButton(
                            label = stringResource(Res.string.comic_tr_action_export_cbz),
                            primary = false,
                            enabled = hasAnyTranslation,
                            modifier = Modifier.weight(1f),
                            onClick = onExportCbz,
                        )
                    }
                }
                if (hasAnyTranslation) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x28EF4444))
                            .clickable(onClick = onDeleteTranslation)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_tr_action_delete),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFFCA5A5),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) Notee.colors.accent else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
            ),
        )
    }
}

@Composable
private fun ActionPillButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = when {
        !enabled -> Color.White.copy(alpha = 0.06f)
        primary -> Notee.colors.accent
        else -> Color.White.copy(alpha = 0.12f)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
            ),
        )
    }
}
