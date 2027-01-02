package com.melanoxy.noteelus.data.localai

import kotlinx.serialization.Serializable

@Serializable
data class LocalAiLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
)

val LOCAL_AI_LANGUAGES: List<LocalAiLanguage> = listOf(
    LocalAiLanguage("auto", "Auto", "Auto"),
    LocalAiLanguage("fr", "Français", "French"),
    LocalAiLanguage("en", "English", "English"),
    LocalAiLanguage("es", "Español", "Spanish"),
    LocalAiLanguage("de", "Deutsch", "German"),
    LocalAiLanguage("it", "Italiano", "Italian"),
    LocalAiLanguage("pt", "Português", "Portuguese"),
    LocalAiLanguage("ja", "日本語", "Japanese"),
    LocalAiLanguage("ko", "한국어", "Korean"),
    LocalAiLanguage("zh", "中文", "Chinese"),
    LocalAiLanguage("ru", "Русский", "Russian"),
    LocalAiLanguage("tr", "Türkçe", "Turkish"),
    LocalAiLanguage("nl", "Nederlands", "Dutch"),
    LocalAiLanguage("pl", "Polski", "Polish"),
    LocalAiLanguage("ar", "العربية", "Arabic"),
)

val LOCAL_AI_TARGET_LANGUAGES: List<LocalAiLanguage> =
    LOCAL_AI_LANGUAGES.filterNot { it.code == "auto" }

fun normalizeLocalAiLangCode(raw: String?): String {
    val clean = raw.orEmpty().trim().lowercase()
    if (clean.isEmpty() || clean == "auto") return "auto"
    val base = clean.substringBefore('-').substringBefore('_')
    return when (base) {
        "jp", "jpn" -> "ja"
        "kr", "kor" -> "ko"
        "cn", "zho", "chi" -> "zh"
        "fre", "fra" -> "fr"
        "eng" -> "en"
        "spa" -> "es"
        "ger", "deu" -> "de"
        "ita" -> "it"
        "por" -> "pt"
        "rus" -> "ru"
        "tur" -> "tr"
        "dut", "nld" -> "nl"
        "pol" -> "pl"
        "ara" -> "ar"
        else -> if (LOCAL_AI_LANGUAGES.any { it.code == base }) base else "en"
    }
}

fun localAiLanguageName(code: String): String =
    LOCAL_AI_LANGUAGES.firstOrNull { it.code == normalizeLocalAiLangCode(code) }?.nativeName
        ?: code.uppercase()

fun localAiLanguageEnglishName(code: String): String =
    LOCAL_AI_LANGUAGES.firstOrNull { it.code == normalizeLocalAiLangCode(code) }?.englishName
        ?: code

enum class LocalAiBackendKind {
    NONE,
    ONNX_QWEN3,
    LOCAL_LLM_SERVER,
}

data class LocalAiStatus(
    val isDesktopSupported: Boolean = false,
    val isLlmReady: Boolean = false,
    val isLamaReady: Boolean = false,
    val isOcrReady: Boolean = false,
    val isBaseBundleDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val backend: LocalAiBackendKind = LocalAiBackendKind.NONE,
    val backendLabel: String = "",
    val error: String? = null,
) {
    val canGenerateText: Boolean get() = isLlmReady
    val canInpaint: Boolean get() = isLamaReady
    val canExtractImageText: Boolean get() = isOcrReady
}

enum class WritingAssistAction {
    FIX_SPELLING_GRAMMAR,
    REWRITE_CONCISE,
    REWRITE_CLEAR,
    REWRITE_FORMAL,
    CLEAN_OCR,
    SUMMARIZE_KEY_POINTS,
    STRUCTURE_MEETING_NOTES,
}

enum class TranslationApplyMode {
    POPOVER,
    REPLACE,
    BILINGUAL,
}

@Serializable
data class ExtractedAgendaTask(
    val title: String,
    val dueDateIso: String? = null,
    val priority: Boolean = false,
    val selected: Boolean = true,
)

@Serializable
data class AutoOrgSuggestion(
    val title: String = "",
    val summary: String = "",
    val tags: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = title.isBlank() && summary.isBlank() && tags.isEmpty()
}

data class RagPassage(
    val index: Int,
    val noteId: Long,
    val noteUuid: String,
    val noteTitle: String,
    val noteIcon: String? = null,
    val spaceId: Long? = null,
    val spaceName: String = "",
    val lineNumber: Int? = null,
    val snippet: String,
    val score: Float = 0f,
)

data class InpaintStrokePoint(
    val xNorm: Float,
    val yNorm: Float,
)

data class InpaintBrushStroke(
    val points: List<InpaintStrokePoint>,
    val radiusNorm: Float,
)

data class LocalAiRequestOptions(
    val isSealedContext: Boolean = false,
    val maxNewTokens: Int = 512,
)

data class NoteeBlockTranslationProgress(
    val completedBlocks: Int,
    val totalBlocks: Int,
    val currentPreview: String = "",
)
