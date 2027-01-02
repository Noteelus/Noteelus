package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.core.common.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val DEFAULT_OLLAMA_ENDPOINT = "http://127.0.0.1:11434/v1"
const val DEFAULT_LM_STUDIO_ENDPOINT = "http://127.0.0.1:1234/v1"

object ComicTranslationSettingKeys {
    const val ENABLED = "comicTranslation.enabled"
    const val ENGINE_KIND = "comicTranslation.engineKind"
    const val DEFAULT_SOURCE_LANG = "comicTranslation.defaultSourceLang"
    const val DEFAULT_TARGET_LANG = "comicTranslation.defaultTargetLang"
    const val DEFAULT_SFX_MODE = "comicTranslation.defaultSfxMode"
    const val DEFAULT_FONT_PRESET = "comicTranslation.defaultFontPreset"
    const val LOCAL_LLM_ENDPOINT = "comicTranslation.localLlmEndpoint"
    const val LOCAL_LLM_MODEL = "comicTranslation.localLlmModel"
    const val LOCAL_LLM_VISION_ENABLED = "comicTranslation.localLlmVisionEnabled"
    const val ALLOW_NON_LOOPBACK_LLM = "comicTranslation.allowNonLoopbackLlm"
    const val ALLOW_LLM_FOR_SEALED_COMICS = "comicTranslation.allowLlmForSealedComics"
    const val INSTALLED_MANIFEST_VERSION = "comicTranslation.installedManifestVersion"
}

enum class ComicTranslationPackKind(val id: String) {
    VISION_CORE("vision-core"),
    OCR_LATIN("ocr-latin"),
    OCR_CJK("ocr-cjk"),
    MT_LITE("mt-lite"),
}

sealed interface ComicTranslationPackState {
    data object NotInstalled : ComicTranslationPackState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : ComicTranslationPackState
    data class Installed(
        val version: String,
        val sizeBytes: Long,
    ) : ComicTranslationPackState
    data class Error(val message: String) : ComicTranslationPackState
}

enum class LocalLlmStatus {
    UNKNOWN,
    CHECKING,
    REACHABLE,
    UNREACHABLE,
}

data class ComicTranslationConfig(
    val enabled: Boolean = false,
    val engineKind: ComicTranslationEngineKind = ComicTranslationEngineKind.ONNX_BUILTIN,
    val defaultSourceLang: String = "auto",
    val defaultTargetLang: String = "fr",
    val defaultSfxMode: SfxDisplayMode = SfxDisplayMode.DISCREET_NOTE,
    val defaultFontPreset: ComicFontPreset = ComicFontPreset.AUTO,
    val localLlmEndpoint: String = DEFAULT_OLLAMA_ENDPOINT,
    val localLlmModel: String = "",
    val localLlmVisionEnabled: Boolean = false,
    val allowNonLoopbackLlm: Boolean = false,
    val allowLlmForSealedComics: Boolean = false,
    val installedManifestVersion: String? = null,
)

data class ComicTranslationSettingsSnapshot(
    val isDesktopEngineSupported: Boolean = false,
    val config: ComicTranslationConfig = ComicTranslationConfig(),
    val packs: Map<ComicTranslationPackKind, ComicTranslationPackState> = emptyMap(),
    val baseBundleState: ComicTranslationPackState = ComicTranslationPackState.NotInstalled,
    val activeJobs: Map<String, ComicTranslationJobState> = emptyMap(),
    val cacheSizeBytes: Long = 0L,
    val llmStatus: LocalLlmStatus = LocalLlmStatus.UNKNOWN,
    val detectedLocalLlmProvider: String? = null,
    val detectedLocalLlmEndpoint: String? = null,
    val discoveredLlmModels: List<String> = emptyList(),
    val llmError: String? = null,
    val lastError: String? = null,
) {
    val isVisionCoreInstalled: Boolean
        get() = packs[ComicTranslationPackKind.VISION_CORE] is ComicTranslationPackState.Installed
    val isOcrLatinInstalled: Boolean
        get() = packs[ComicTranslationPackKind.OCR_LATIN] is ComicTranslationPackState.Installed
    val isOcrCjkInstalled: Boolean
        get() = packs[ComicTranslationPackKind.OCR_CJK] is ComicTranslationPackState.Installed
    val isMtLiteInstalled: Boolean
        get() = packs[ComicTranslationPackKind.MT_LITE] is ComicTranslationPackState.Installed
    val isBaseBundleInstalled: Boolean
        get() = baseBundleState is ComicTranslationPackState.Installed
    val isBaseBundleDownloading: Boolean
        get() = baseBundleState is ComicTranslationPackState.Downloading
    val isLocalLlmActive: Boolean
        get() = config.engineKind == ComicTranslationEngineKind.LOCAL_LLM && config.localLlmModel.isNotBlank()
    val canTranslateOnDevice: Boolean
        get() = isDesktopEngineSupported && config.enabled && isVisionCoreInstalled && isMtLiteInstalled
}

class ComicTranslationSettingsStore(
    private val settings: DeviceSettings,
) {
    private val _config = MutableStateFlow(readFromSettings())
    val configFlow: StateFlow<ComicTranslationConfig> = _config.asStateFlow()

    val current: ComicTranslationConfig get() = _config.value

    fun setEnabled(enabled: Boolean): ComicTranslationConfig {
        settings.setBoolean(ComicTranslationSettingKeys.ENABLED, enabled)
        return update { it.copy(enabled = enabled) }
    }

    fun setEngineKind(kind: ComicTranslationEngineKind): ComicTranslationConfig {
        settings.setString(ComicTranslationSettingKeys.ENGINE_KIND, kind.name)
        return update { it.copy(engineKind = kind) }
    }

    fun setDefaultSourceLang(lang: String): ComicTranslationConfig {
        val norm = normalizeTranslationLangCode(lang)
        settings.setString(ComicTranslationSettingKeys.DEFAULT_SOURCE_LANG, norm)
        return update { it.copy(defaultSourceLang = norm) }
    }

    fun setDefaultTargetLang(lang: String): ComicTranslationConfig {
        val norm = normalizeTranslationLangCode(lang).takeIf { it != "auto" } ?: "fr"
        settings.setString(ComicTranslationSettingKeys.DEFAULT_TARGET_LANG, norm)
        return update { it.copy(defaultTargetLang = norm) }
    }

    fun setDefaultSfxMode(mode: SfxDisplayMode): ComicTranslationConfig {
        settings.setString(ComicTranslationSettingKeys.DEFAULT_SFX_MODE, mode.name)
        return update { it.copy(defaultSfxMode = mode) }
    }

    fun setDefaultFontPreset(preset: ComicFontPreset): ComicTranslationConfig {
        settings.setString(ComicTranslationSettingKeys.DEFAULT_FONT_PRESET, preset.name)
        return update { it.copy(defaultFontPreset = preset) }
    }

    fun setLocalLlmEndpoint(endpoint: String): ComicTranslationConfig {
        val trimmed = endpoint.trim()
        settings.setString(ComicTranslationSettingKeys.LOCAL_LLM_ENDPOINT, trimmed)
        return update { it.copy(localLlmEndpoint = trimmed) }
    }

    fun setLocalLlmModel(model: String): ComicTranslationConfig {
        val trimmed = model.trim()
        settings.setString(ComicTranslationSettingKeys.LOCAL_LLM_MODEL, trimmed)
        return update { it.copy(localLlmModel = trimmed) }
    }

    fun setLocalLlmVisionEnabled(enabled: Boolean): ComicTranslationConfig {
        settings.setBoolean(ComicTranslationSettingKeys.LOCAL_LLM_VISION_ENABLED, enabled)
        return update { it.copy(localLlmVisionEnabled = enabled) }
    }

    fun setAllowNonLoopbackLlm(allow: Boolean): ComicTranslationConfig {
        settings.setBoolean(ComicTranslationSettingKeys.ALLOW_NON_LOOPBACK_LLM, allow)
        return update { it.copy(allowNonLoopbackLlm = allow) }
    }

    fun setAllowLlmForSealedComics(allow: Boolean): ComicTranslationConfig {
        settings.setBoolean(ComicTranslationSettingKeys.ALLOW_LLM_FOR_SEALED_COMICS, allow)
        return update { it.copy(allowLlmForSealedComics = allow) }
    }

    fun setInstalledManifestVersion(version: String?): ComicTranslationConfig {
        settings.setString(ComicTranslationSettingKeys.INSTALLED_MANIFEST_VERSION, version.orEmpty())
        return update { it.copy(installedManifestVersion = version?.takeIf(String::isNotBlank)) }
    }

    private fun update(block: (ComicTranslationConfig) -> ComicTranslationConfig): ComicTranslationConfig {
        val next = block(_config.value)
        _config.value = next
        return next
    }

    private fun readFromSettings(): ComicTranslationConfig {
        val sfxName = settings.string(ComicTranslationSettingKeys.DEFAULT_SFX_MODE)
        val sfx = SfxDisplayMode.entries.firstOrNull { it.name == sfxName }
            ?: SfxDisplayMode.DISCREET_NOTE
        val fontName = settings.string(ComicTranslationSettingKeys.DEFAULT_FONT_PRESET)
        val font = ComicFontPreset.entries.firstOrNull { it.name == fontName }
            ?: ComicFontPreset.AUTO
        val rawEndpoint = settings.string(ComicTranslationSettingKeys.LOCAL_LLM_ENDPOINT)?.trim()
        return ComicTranslationConfig(
            enabled = settings.boolean(ComicTranslationSettingKeys.ENABLED) ?: false,
            engineKind = ComicTranslationEngineKind.ONNX_BUILTIN,
            defaultSourceLang = settings.string(ComicTranslationSettingKeys.DEFAULT_SOURCE_LANG)
                ?.let(::normalizeTranslationLangCode) ?: "auto",
            defaultTargetLang = settings.string(ComicTranslationSettingKeys.DEFAULT_TARGET_LANG)
                ?.let(::normalizeTranslationLangCode)?.takeIf { it != "auto" } ?: "fr",
            defaultSfxMode = sfx,
            defaultFontPreset = font,
            localLlmEndpoint = if (rawEndpoint.isNullOrBlank()) DEFAULT_OLLAMA_ENDPOINT else rawEndpoint,
            localLlmModel = settings.string(ComicTranslationSettingKeys.LOCAL_LLM_MODEL)?.trim().orEmpty(),
            localLlmVisionEnabled = settings.boolean(ComicTranslationSettingKeys.LOCAL_LLM_VISION_ENABLED) ?: false,
            allowNonLoopbackLlm = settings.boolean(ComicTranslationSettingKeys.ALLOW_NON_LOOPBACK_LLM) ?: false,
            allowLlmForSealedComics = settings.boolean(ComicTranslationSettingKeys.ALLOW_LLM_FOR_SEALED_COMICS) ?: false,
            installedManifestVersion = settings.string(ComicTranslationSettingKeys.INSTALLED_MANIFEST_VERSION)
                ?.takeIf(String::isNotBlank),
        )
    }
}
