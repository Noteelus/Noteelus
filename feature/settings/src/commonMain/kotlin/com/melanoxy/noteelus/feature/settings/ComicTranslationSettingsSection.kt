package com.melanoxy.noteelus.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.melanoxy.noteelus.core.resources.comic_tr_engine_llm
import com.melanoxy.noteelus.core.resources.comic_tr_engine_onnx
import com.melanoxy.noteelus.core.resources.comic_tr_settings_cache_clear
import com.melanoxy.noteelus.core.resources.comic_tr_settings_cache_label
import com.melanoxy.noteelus.core.resources.comic_tr_settings_enable
import com.melanoxy.noteelus.core.resources.comic_tr_settings_enable_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_header
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_allow_lan
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_allow_sealed
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_discover
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_endpoint
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_header
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_model
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_vision
import com.melanoxy.noteelus.core.resources.comic_tr_settings_mobile_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_cjk_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_cjk_title
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_latin_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_latin_title
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_mt_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_mt_title
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_vision_desc
import com.melanoxy.noteelus.core.resources.comic_tr_settings_pack_vision_title
import com.melanoxy.noteelus.core.resources.comic_tr_settings_packs_header
import com.melanoxy.noteelus.core.resources.semantic_pack_cancel
import com.melanoxy.noteelus.core.resources.semantic_pack_download
import com.melanoxy.noteelus.core.resources.semantic_pack_remove
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationEngineKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackState
import com.melanoxy.noteelus.data.comictranslation.DEFAULT_LM_STUDIO_ENDPOINT
import com.melanoxy.noteelus.data.comictranslation.DEFAULT_OLLAMA_ENDPOINT
import com.melanoxy.noteelus.data.comictranslation.LocalLlmStatus
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsCard(
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.comic_tr_settings_enable),
                    description = stringResource(Res.string.comic_tr_settings_enable_desc),
                    checked = state.config.enabled,
                    onCheckedChange = controller::setEnabled,
                )
            },
            {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SettingsChoiceChip(
                        label = stringResource(Res.string.comic_tr_engine_onnx),
                        selected = state.config.engineKind == ComicTranslationEngineKind.ONNX_BUILTIN,
                        onClick = { controller.setEngineKind(ComicTranslationEngineKind.ONNX_BUILTIN) },
                    )
                    SettingsChoiceChip(
                        label = stringResource(Res.string.comic_tr_engine_llm),
                        selected = state.config.engineKind == ComicTranslationEngineKind.LOCAL_LLM,
                        onClick = { controller.setEngineKind(ComicTranslationEngineKind.LOCAL_LLM) },
                    )
                }
            },
        )

        // Opt-in verified ONNX packs
        SettingsSectionHeader(stringResource(Res.string.comic_tr_settings_packs_header))
        SettingsCard(
            {
                TranslationPackRow(
                    title = stringResource(Res.string.comic_tr_settings_pack_vision_title),
                    desc = stringResource(Res.string.comic_tr_settings_pack_vision_desc),
                    state = state.packs[ComicTranslationPackKind.VISION_CORE] ?: ComicTranslationPackState.NotInstalled,
                    onDownload = { controller.downloadPack(ComicTranslationPackKind.VISION_CORE) },
                    onCancel = { controller.cancelDownload(ComicTranslationPackKind.VISION_CORE) },
                    onRemove = { controller.removePack(ComicTranslationPackKind.VISION_CORE) },
                )
            },
            {
                TranslationPackRow(
                    title = stringResource(Res.string.comic_tr_settings_pack_latin_title),
                    desc = stringResource(Res.string.comic_tr_settings_pack_latin_desc),
                    state = state.packs[ComicTranslationPackKind.OCR_LATIN] ?: ComicTranslationPackState.NotInstalled,
                    onDownload = { controller.downloadPack(ComicTranslationPackKind.OCR_LATIN) },
                    onCancel = { controller.cancelDownload(ComicTranslationPackKind.OCR_LATIN) },
                    onRemove = { controller.removePack(ComicTranslationPackKind.OCR_LATIN) },
                )
            },
            {
                TranslationPackRow(
                    title = stringResource(Res.string.comic_tr_settings_pack_cjk_title),
                    desc = stringResource(Res.string.comic_tr_settings_pack_cjk_desc),
                    state = state.packs[ComicTranslationPackKind.OCR_CJK] ?: ComicTranslationPackState.NotInstalled,
                    onDownload = { controller.downloadPack(ComicTranslationPackKind.OCR_CJK) },
                    onCancel = { controller.cancelDownload(ComicTranslationPackKind.OCR_CJK) },
                    onRemove = { controller.removePack(ComicTranslationPackKind.OCR_CJK) },
                )
            },
            {
                TranslationPackRow(
                    title = stringResource(Res.string.comic_tr_settings_pack_mt_title),
                    desc = stringResource(Res.string.comic_tr_settings_pack_mt_desc),
                    state = state.packs[ComicTranslationPackKind.MT_LITE] ?: ComicTranslationPackState.NotInstalled,
                    onDownload = { controller.downloadPack(ComicTranslationPackKind.MT_LITE) },
                    onCancel = { controller.cancelDownload(ComicTranslationPackKind.MT_LITE) },
                    onRemove = { controller.removePack(ComicTranslationPackKind.MT_LITE) },
                )
            },
        )

        // Local LLM (Ollama / LM Studio) config
        SettingsSectionHeader(stringResource(Res.string.comic_tr_settings_llm_header))
        SettingsCard(
            {
                var endpointDraft by remember(state.config.localLlmEndpoint) { mutableStateOf(state.config.localLlmEndpoint) }
                var modelDraft by remember(state.config.localLlmModel) { mutableStateOf(state.config.localLlmModel) }

                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SettingsChoiceChip("Ollama", endpointDraft == DEFAULT_OLLAMA_ENDPOINT) {
                            endpointDraft = DEFAULT_OLLAMA_ENDPOINT
                            controller.setLocalLlmEndpoint(DEFAULT_OLLAMA_ENDPOINT)
                        }
                        SettingsChoiceChip("LM Studio", endpointDraft == DEFAULT_LM_STUDIO_ENDPOINT) {
                            endpointDraft = DEFAULT_LM_STUDIO_ENDPOINT
                            controller.setLocalLlmEndpoint(DEFAULT_LM_STUDIO_ENDPOINT)
                        }
                        val dotColor = when (state.llmStatus) {
                            LocalLlmStatus.REACHABLE -> Color(0xFF2E9E5B)
                            LocalLlmStatus.CHECKING -> Color(0xFFD98A2B)
                            LocalLlmStatus.UNREACHABLE -> Color(0xFFD94A4A)
                            LocalLlmStatus.UNKNOWN -> Notee.colors.textMuted.copy(alpha = 0.45f)
                        }
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                    }

                    Text(
                        text = stringResource(Res.string.comic_tr_settings_llm_endpoint),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                    BasicTextField(
                        value = endpointDraft,
                        onValueChange = {
                            endpointDraft = it
                            controller.setLocalLlmEndpoint(it)
                        },
                        singleLine = true,
                        cursorBrush = SolidColor(Notee.colors.accent),
                        textStyle = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.windowBg)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )

                    Text(
                        text = stringResource(Res.string.comic_tr_settings_llm_model),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = modelDraft,
                            onValueChange = {
                                modelDraft = it
                                controller.setLocalLlmModel(it)
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(Notee.colors.accent),
                            textStyle = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Notee.colors.windowBg)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        SettingsActionButton(
                            label = stringResource(Res.string.comic_tr_settings_llm_discover),
                            onClick = controller::testAndDiscoverLocalLlm,
                        )
                    }

                    if (state.discoveredLlmModels.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (m in state.discoveredLlmModels) {
                                SettingsChoiceChip(m, modelDraft == m) {
                                    modelDraft = m
                                    controller.setLocalLlmModel(m)
                                }
                            }
                        }
                    }

                    state.llmError?.let { err ->
                        Text(
                            text = err,
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Color(0xFFD94A4A)),
                        )
                    }
                }
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.comic_tr_settings_llm_vision),
                    checked = state.config.localLlmVisionEnabled,
                    onCheckedChange = controller::setLocalLlmVisionEnabled,
                )
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.comic_tr_settings_llm_allow_lan),
                    checked = state.config.allowNonLoopbackLlm,
                    onCheckedChange = controller::setAllowNonLoopbackLlm,
                )
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.comic_tr_settings_llm_allow_sealed),
                    checked = state.config.allowLlmForSealedComics,
                    onCheckedChange = controller::setAllowLlmForSealedComics,
                )
            },
        )

        // Translation cache info
        SettingsCard(
            {
                val mb = (state.cacheSizeBytes / (1024.0 * 1024.0))
                val mbText = ((mb * 10).toInt() / 10.0).toString()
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

@Composable
private fun TranslationPackRow(
    title: String,
    desc: String,
    state: ComicTranslationPackState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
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
                    label = stringResource(Res.string.semantic_pack_download),
                    onClick = onDownload,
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
                LinearProgressIndicator(
                    progress = { frac },
                    color = Notee.colors.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is ComicTranslationPackState.Error -> {
                Text(
                    text = state.message,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Color(0xFFD94A4A)),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun SettingsChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) Notee.colors.accent else Notee.colors.windowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            maxLines = 1,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Color.White else Notee.colors.text,
            ),
        )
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
