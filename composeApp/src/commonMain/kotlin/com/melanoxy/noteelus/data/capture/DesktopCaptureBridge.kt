package com.melanoxy.noteelus.data.capture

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

private const val SHORTCUT_MOD_PRIMARY = 1
private const val SHORTCUT_MOD_SHIFT = 2
private const val SHORTCUT_MOD_ALT = 4

enum class CaptureShortcutAction(
    val prefKey: String,
    val defaultMacHint: String,
    val defaultWinHint: String,
    val defaultKeyCode: Int,
    val defaultModifiersMask: Int,
) {
    CLIPBOARD_HISTORY("clipboard_history", "Cmd+Shift+V", "Ctrl+Shift+V", 0x56 /* V */, SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_SHIFT),
    TEXT_CAPTURE("text_capture", "Cmd+Shift+N", "Ctrl+Shift+N", 0x4E /* N */, SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_SHIFT),
    SCREENSHOT_AREA("screenshot_area", "Cmd+Shift+2", "Ctrl+Shift+2", 0x32 /* 2 */, SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_SHIFT),
    SCROLL_SCREENSHOT("scroll_screenshot", "Cmd+Shift+3", "Ctrl+Shift+3", 0x33 /* 3 */, SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_SHIFT),
    VIDEO_CAPTURE("video_capture", "Cmd+Shift+4", "Ctrl+Shift+4", 0x34 /* 4 */, SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_SHIFT),
    WEBCLIP("webclip", "Cmd+Shift+W", "Ctrl+Shift+W", 0x57 /* W */, SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_SHIFT);

    companion object {
        const val MOD_PRIMARY = SHORTCUT_MOD_PRIMARY
        const val MOD_SHIFT = SHORTCUT_MOD_SHIFT
        const val MOD_ALT = SHORTCUT_MOD_ALT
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
    val defaultDestinationKind: CaptureDestinationKind = CaptureDestinationKind.CLIPBOARD,
    val defaultDestinationNoteId: Long? = null,
    val directSilentSave: Boolean = false,
    val videoFormat: CaptureVideoFormat = CaptureVideoFormat.MP4,
    val videoFps: Int = 30,
    val videoAudioSource: CaptureAudioSource = CaptureAudioSource.MICROPHONE,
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
    fun setDefaultDestination(kind: CaptureDestinationKind, noteId: Long?)
    fun setDirectSilentSave(enabled: Boolean)
    fun setVideoFormat(format: CaptureVideoFormat)
    fun setVideoFps(fps: Int)
    fun setVideoAudioSource(source: CaptureAudioSource)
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
    fun openClipboardPalette()
    fun openCapturePopover()
    fun triggerCapture(action: CaptureShortcutAction)
}

object DesktopCaptureBridge {
    private val _settings = MutableStateFlow(DesktopCaptureSettingsSnapshot())
    val settingsFlow: StateFlow<DesktopCaptureSettingsSnapshot> = _settings.asStateFlow()

    @Volatile
    var controller: DesktopCaptureController? = null
        private set

    fun attach(controller: DesktopCaptureController, initial: DesktopCaptureSettingsSnapshot) {
        this.controller = controller
        _settings.value = initial.copy(isAvailable = true)
    }

    fun update(snapshot: DesktopCaptureSettingsSnapshot) {
        _settings.value = snapshot.copy(isAvailable = controller != null)
    }

    fun detach() {
        controller = null
        _settings.value = DesktopCaptureSettingsSnapshot(isAvailable = false)
    }
}
