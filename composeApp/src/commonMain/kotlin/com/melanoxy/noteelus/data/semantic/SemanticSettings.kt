package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val SEMANTIC_SWITCH = "noteelus.semantic"
const val DEFAULT_MODEL_MANIFEST_URL = "https://noteelus.github.io/models.json"

object SemanticSettingKeys {
    const val ENABLED = "semantic.enabled"
    const val VISION_ENABLED = "semantic.visionEnabled"
    const val AUDIO_ENABLED = "semantic.audioEnabled"
    const val DRIVE_SYNC_ENABLED = "semantic.driveSyncEnabled"
    const val SHOW_SIMILAR_NOTES = "semantic.showSimilarNotes"
    const val INSTALLED_VERSION = "semantic.installedVersion"
    const val LAST_UPDATE_CHECK_MILLIS = "semantic.lastUpdateCheckMillis"
    const val DISMISSED_UPDATE_VERSION = "semantic.dismissedUpdateVersion"
    const val MANIFEST_URL = "semantic.manifestUrl"
}

enum class SemanticPackKind(val id: String) {
    TEXT("text"),
    VISION("vision"),
    AUDIO("audio"),
}

sealed interface SemanticPackState {
    data object NotInstalled : SemanticPackState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : SemanticPackState
    data class Installed(
        val version: String,
        val sizeBytes: Long,
    ) : SemanticPackState
    data class Error(val message: String) : SemanticPackState
}

data class SemanticIndexProgress(
    val isIndexing: Boolean = false,
    val indexedCount: Int = 0,
    val totalCount: Int = 0,
    val currentLabel: String? = null,
)

data class SemanticModelUpdateInfo(
    val currentVersion: String,
    val availableVersion: String,
    val displayName: String,
    val isDismissed: Boolean = false,
)

data class SemanticSettingsSnapshot(
    val isDesktopEngineSupported: Boolean = false,
    val enabled: Boolean = false,
    val visionEnabled: Boolean = false,
    val audioEnabled: Boolean = false,
    val driveSyncEnabled: Boolean = true,
    val showSimilarNotes: Boolean = true,
    val modelId: String = SEMANTIC_MODEL_ID,
    val installedVersion: String? = null,
    val textPack: SemanticPackState = SemanticPackState.NotInstalled,
    val visionPack: SemanticPackState = SemanticPackState.NotInstalled,
    val audioPack: SemanticPackState = SemanticPackState.NotInstalled,
    val isEngineWarm: Boolean = false,
    val indexedNoteVectors: Int = 0,
    val indexedFileVectors: Int = 0,
    val indexedSealedVectors: Int = 0,
    val indexProgress: SemanticIndexProgress = SemanticIndexProgress(),
    val availableUpdate: SemanticModelUpdateInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val lastError: String? = null,
) {
    val isTextReady: Boolean get() = enabled && textPack is SemanticPackState.Installed
    val isVisionReady: Boolean get() = isTextReady && visionEnabled && visionPack is SemanticPackState.Installed
    val isAudioReady: Boolean get() = isTextReady && audioEnabled && audioPack is SemanticPackState.Installed
    val totalVectors: Int get() = indexedNoteVectors + indexedFileVectors + indexedSealedVectors
}

data class SemanticConfig(
    val enabled: Boolean = false,
    val visionEnabled: Boolean = false,
    val audioEnabled: Boolean = false,
    val driveSyncEnabled: Boolean = true,
    val showSimilarNotes: Boolean = true,
    val installedVersion: String? = null,
    val lastUpdateCheckMillis: Long = 0L,
    val dismissedUpdateVersion: String? = null,
    val manifestUrl: String = DEFAULT_MODEL_MANIFEST_URL,
)

class SemanticSettingsStore(
    private val settings: DeviceSettings,
) {
    private val _config = MutableStateFlow(readFromSettings())
    val configFlow: StateFlow<SemanticConfig> = _config.asStateFlow()

    val current: SemanticConfig get() = _config.value

    fun setEnabled(enabled: Boolean): SemanticConfig {
        settings.setBoolean(SemanticSettingKeys.ENABLED, enabled)
        return update { it.copy(enabled = enabled) }
    }

    fun setVisionEnabled(enabled: Boolean): SemanticConfig {
        settings.setBoolean(SemanticSettingKeys.VISION_ENABLED, enabled)
        return update { it.copy(visionEnabled = enabled) }
    }

    fun setAudioEnabled(enabled: Boolean): SemanticConfig {
        settings.setBoolean(SemanticSettingKeys.AUDIO_ENABLED, enabled)
        return update { it.copy(audioEnabled = enabled) }
    }

    fun setDriveSyncEnabled(enabled: Boolean): SemanticConfig {
        settings.setBoolean(SemanticSettingKeys.DRIVE_SYNC_ENABLED, enabled)
        return update { it.copy(driveSyncEnabled = enabled) }
    }

    fun setShowSimilarNotes(show: Boolean): SemanticConfig {
        settings.setBoolean(SemanticSettingKeys.SHOW_SIMILAR_NOTES, show)
        return update { it.copy(showSimilarNotes = show) }
    }

    fun setInstalledVersion(version: String?): SemanticConfig {
        settings.setString(SemanticSettingKeys.INSTALLED_VERSION, version.orEmpty())
        return update { it.copy(installedVersion = version?.takeIf { s -> s.isNotBlank() }) }
    }

    fun setLastUpdateCheckMillis(millis: Long): SemanticConfig {
        settings.setLong(SemanticSettingKeys.LAST_UPDATE_CHECK_MILLIS, millis)
        return update { it.copy(lastUpdateCheckMillis = millis) }
    }

    fun setDismissedUpdateVersion(version: String?): SemanticConfig {
        settings.setString(SemanticSettingKeys.DISMISSED_UPDATE_VERSION, version.orEmpty())
        return update { it.copy(dismissedUpdateVersion = version?.takeIf { s -> s.isNotBlank() }) }
    }

    private fun update(block: (SemanticConfig) -> SemanticConfig): SemanticConfig {
        val next = block(_config.value)
        _config.value = next
        return next
    }

    private fun readFromSettings(): SemanticConfig = SemanticConfig(
        enabled = settings.boolean(SemanticSettingKeys.ENABLED) ?: false,
        visionEnabled = settings.boolean(SemanticSettingKeys.VISION_ENABLED) ?: false,
        audioEnabled = settings.boolean(SemanticSettingKeys.AUDIO_ENABLED) ?: false,
        driveSyncEnabled = settings.boolean(SemanticSettingKeys.DRIVE_SYNC_ENABLED) ?: true,
        showSimilarNotes = settings.boolean(SemanticSettingKeys.SHOW_SIMILAR_NOTES) ?: true,
        installedVersion = settings.string(SemanticSettingKeys.INSTALLED_VERSION)?.takeIf { it.isNotBlank() },
        lastUpdateCheckMillis = settings.long(SemanticSettingKeys.LAST_UPDATE_CHECK_MILLIS) ?: 0L,
        dismissedUpdateVersion = settings.string(SemanticSettingKeys.DISMISSED_UPDATE_VERSION)?.takeIf { it.isNotBlank() },
        manifestUrl = settings.string(SemanticSettingKeys.MANIFEST_URL)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL_MANIFEST_URL,
    )
}
