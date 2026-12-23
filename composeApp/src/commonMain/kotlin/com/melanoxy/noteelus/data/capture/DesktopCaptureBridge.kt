package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.core.platform.CaptureShortcutAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CaptureDestinationKind(val wireValue: String) {
    INBOX("inbox"),
    ACTIVE_NOTE("active"),
    SPECIFIC_NOTE("note"),
    NEW_NOTE("new_note"),
    CLIPBOARD("clipboard");

    companion object {
        fun fromWire(raw: String?): CaptureDestinationKind =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: CLIPBOARD
    }
}

enum class CaptureVideoFormat(val wireValue: String) {
    MP4("mp4"),
    GIF("gif");

    companion object {
        fun fromWire(raw: String?): CaptureVideoFormat =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: MP4
    }
}

enum class CaptureVideoQuality(val wireValue: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high");

    companion object {
        fun fromWire(raw: String?): CaptureVideoQuality =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: HIGH
    }
}

enum class CaptureAudioSource(val wireValue: String) {
    NONE("none"),
    MICROPHONE("mic"),
    SYSTEM("system"),
    BOTH("both");

    companion object {
        fun fromWire(raw: String?): CaptureAudioSource =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: MICROPHONE
    }
}

data class ShortcutSettingUi(
    val action: CaptureShortcutAction,
    val enabled: Boolean,
    val keyCode: Int,
    val modifiersMask: Int,
    val displayLabel: String,
)

data class CaptureNoteSummary(
    val noteId: Long,
    val title: String,
    val isLocked: Boolean = false,
)

data class DesktopCaptureSettingsSnapshot(
    val isAvailable: Boolean = false,
    val trayEnabled: Boolean = true,
    val closeToTray: Boolean = true,
    val launchAtStartup: Boolean = false,
    val defaultDestinationKind: CaptureDestinationKind = CaptureDestinationKind.CLIPBOARD,
    val defaultDestinationNoteId: Long? = null,
    val directSilentSave: Boolean = false,
    val showCrosshair: Boolean = false,
    val videoFormat: CaptureVideoFormat = CaptureVideoFormat.MP4,
    val videoQuality: CaptureVideoQuality = CaptureVideoQuality.HIGH,
    val videoFps: Int = 30,
    val videoAudioSource: CaptureAudioSource = CaptureAudioSource.MICROPHONE,
    val captureClicks: Boolean = false,
    val captureKeystrokes: Boolean = false,
    val recordCamera: Boolean = false,
    val clipboardEnabled: Boolean = true,
    val clipboardPaused: Boolean = false,
    val clipboardMaxItems: Int = 200,
    val clipboardHideWhenLocked: Boolean = false,
    val clipboardExcludedApps: String = "",
    val clipboardCount: Int = 0,
    val linkedNoteEnabled: Boolean = false,
    val linkedNoteId: Long? = null,
    val linkedNoteTitle: String? = null,
    val linkedNoteNewestFirst: Boolean = true,
    val linkedNoteIncludeSourceApp: Boolean = true,
    val linkedNoteIncludeImages: Boolean = true,
    val shortcuts: List<ShortcutSettingUi> = emptyList(),
    val availableNotes: List<CaptureNoteSummary> = emptyList(),
)

interface DesktopCaptureController {
    fun setTrayEnabled(enabled: Boolean)
    fun setCloseToTray(enabled: Boolean)
    fun setLaunchAtStartup(enabled: Boolean) {}
    fun setDefaultDestination(kind: CaptureDestinationKind, noteId: Long?)
    fun setDirectSilentSave(enabled: Boolean)
    fun setShowCrosshair(enabled: Boolean) {}
    fun setVideoFormat(format: CaptureVideoFormat)
    fun setVideoQuality(quality: CaptureVideoQuality) {}
    fun setVideoFps(fps: Int)
    fun setVideoAudioSource(source: CaptureAudioSource)
    fun setCaptureClicks(enabled: Boolean) {}
    fun setCaptureKeystrokes(enabled: Boolean) {}
    fun setRecordCamera(enabled: Boolean) {}
    fun requestCameraPermissionIfNeeded() {}
    fun setClipboardEnabled(enabled: Boolean)
    fun setClipboardPaused(paused: Boolean)
    fun setClipboardMaxItems(maxItems: Int)
    fun setClipboardHideWhenLocked(hide: Boolean)
    fun setClipboardExcludedApps(appsCsv: String)
    fun clearClipboardHistory()
    fun setLinkedNoteEnabled(enabled: Boolean)
    fun setLinkedNoteId(noteId: Long?)
    fun setLinkedNoteNewestFirst(newestFirst: Boolean)
    fun setLinkedNoteIncludeSourceApp(include: Boolean)
    fun setLinkedNoteIncludeImages(include: Boolean)
    fun setShortcut(action: CaptureShortcutAction, enabled: Boolean, keyCode: Int, modifiersMask: Int)
    fun resetShortcutsToDefaults()
    fun setShortcutRecording(active: Boolean) {}
    fun resolveShortcutKeyCode(nativeKeyEvent: Any?): Int? = null
    fun openClipboardPalette()
    fun openCapturePopover()
    fun triggerCapture(action: CaptureShortcutAction)
}

object DesktopCaptureBridge {
    private val _settings = MutableStateFlow(DesktopCaptureSettingsSnapshot())
    val settingsFlow: StateFlow<DesktopCaptureSettingsSnapshot> = _settings.asStateFlow()

    @kotlin.concurrent.Volatile
    var controller: DesktopCaptureController? = null
        private set

    @kotlin.concurrent.Volatile
    var isRecordingShortcut: Boolean = false
        private set

    fun attach(controller: DesktopCaptureController, initial: DesktopCaptureSettingsSnapshot) {
        this.controller = controller
        _settings.value = initial.copy(isAvailable = true)
    }

    fun update(snapshot: DesktopCaptureSettingsSnapshot) {
        _settings.value = snapshot.copy(isAvailable = controller != null)
    }

    fun setShortcutRecording(active: Boolean) {
        isRecordingShortcut = active
    }

    fun detach() {
        isRecordingShortcut = false
        controller = null
        _settings.value = DesktopCaptureSettingsSnapshot(isAvailable = false)
    }
}

internal fun mapShortcutCharToJvm(ch: Char): Int? = when (ch) {
    in 'A'..'Z' -> ch.code
    in 'a'..'z' -> ch.code - ('a'.code - 'A'.code)
    in '0'..'9' -> ch.code
    ' ' -> 0x20
    '&' -> 0x31 // AZERTY 1
    'é', 'É' -> 0x32 // AZERTY 2
    '"' -> 0x33 // AZERTY 3
    '\'' -> 0x34 // AZERTY 4
    '(' -> 0x35 // AZERTY 5
    '§' -> 0x36 // AZERTY 6 (Mac)
    'è', 'È' -> 0x37 // AZERTY 7
    '!' -> 0x38 // AZERTY 8
    'ç', 'Ç' -> 0x39 // AZERTY 9
    'à', 'À' -> 0x30 // AZERTY 0
    else -> null
}
