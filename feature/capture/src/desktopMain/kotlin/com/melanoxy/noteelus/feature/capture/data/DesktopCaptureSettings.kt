package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.platform.CaptureShortcutAction

class DesktopCaptureSettings(
    private val settings: DeviceSettings,
    private val isMacOs: Boolean,
) {
    init {
        migrateLegacyShortcutsIfNeeded()
    }

    private fun migrateLegacyShortcutsIfNeeded() {
        val currentVersion = settings.int(KEY_SHORTCUTS_SCHEMA) ?: 1
        if (currentVersion >= CURRENT_SHORTCUTS_SCHEMA) return
        CaptureShortcutAction.entries.forEach { action ->
            val modsKey = "capture.shortcut.${action.prefKey}.mods"
            val keyCodeKey = "capture.shortcut.${action.prefKey}.keyCode"
            val savedMods = settings.int(modsKey)
            val savedKey = settings.int(keyCodeKey) ?: action.defaultKeyCode
            if (savedMods == CaptureShortcutAction.LEGACY_V1_DEFAULT_MODS && savedKey == action.defaultKeyCode) {
                settings.setInt(modsKey, action.defaultModifiersMask(isMacOs))
            }
        }
        settings.setInt(KEY_SHORTCUTS_SCHEMA, CURRENT_SHORTCUTS_SCHEMA)
    }

    var trayEnabled: Boolean
        get() = settings.boolean(KEY_TRAY_ENABLED) ?: true
        set(value) = settings.setBoolean(KEY_TRAY_ENABLED, value)

    var closeToTray: Boolean
        get() = settings.boolean(KEY_CLOSE_TO_TRAY) ?: true
        set(value) = settings.setBoolean(KEY_CLOSE_TO_TRAY, value)

    var launchAtStartup: Boolean
        get() = settings.boolean(KEY_LAUNCH_AT_STARTUP) ?: false
        set(value) = settings.setBoolean(KEY_LAUNCH_AT_STARTUP, value)

    var defaultDestinationKind: CaptureDestinationKind
        get() = CaptureDestinationKind.fromWire(settings.string(KEY_DEFAULT_DEST_KIND))
        set(value) = settings.setString(KEY_DEFAULT_DEST_KIND, value.wireValue)

    var defaultDestinationNoteId: Long?
        get() = settings.long(KEY_DEFAULT_DEST_NOTE_ID)?.takeIf { it > 0L }
        set(value) = settings.setLong(KEY_DEFAULT_DEST_NOTE_ID, value ?: -1L)

    var directSilentSave: Boolean
        get() = settings.boolean(KEY_DIRECT_SILENT_SAVE) ?: false
        set(value) = settings.setBoolean(KEY_DIRECT_SILENT_SAVE, value)

    var showCrosshair: Boolean
        get() = settings.boolean(KEY_SHOW_CROSSHAIR) ?: false
        set(value) = settings.setBoolean(KEY_SHOW_CROSSHAIR, value)

    var videoFormat: CaptureVideoFormat
        get() = CaptureVideoFormat.fromWire(settings.string(KEY_VIDEO_FORMAT))
        set(value) = settings.setString(KEY_VIDEO_FORMAT, value.wireValue)

    var videoQuality: CaptureVideoQuality
        get() = CaptureVideoQuality.fromWire(settings.string(KEY_VIDEO_QUALITY))
        set(value) = settings.setString(KEY_VIDEO_QUALITY, value.wireValue)

    var videoFps: Int
        get() = (settings.int(KEY_VIDEO_FPS) ?: 30).coerceIn(10, 60)
        set(value) = settings.setInt(KEY_VIDEO_FPS, value.coerceIn(10, 60))

    var videoAudioSource: CaptureAudioSource
        get() = CaptureAudioSource.fromWire(settings.string(KEY_VIDEO_AUDIO))
        set(value) = settings.setString(KEY_VIDEO_AUDIO, value.wireValue)

    var captureClicks: Boolean
        get() = settings.boolean(KEY_CAPTURE_CLICKS) ?: false
        set(value) = settings.setBoolean(KEY_CAPTURE_CLICKS, value)

    var captureKeystrokes: Boolean
        get() = settings.boolean(KEY_CAPTURE_KEYSTROKES) ?: false
        set(value) = settings.setBoolean(KEY_CAPTURE_KEYSTROKES, value)

    var recordCamera: Boolean
        get() = settings.boolean(KEY_RECORD_CAMERA) ?: false
        set(value) = settings.setBoolean(KEY_RECORD_CAMERA, value)

    var clipboardEnabled: Boolean
        get() = settings.boolean(KEY_CLIPBOARD_ENABLED) ?: true
        set(value) = settings.setBoolean(KEY_CLIPBOARD_ENABLED, value)

    var clipboardPaused: Boolean
        get() = settings.boolean(KEY_CLIPBOARD_PAUSED) ?: false
        set(value) = settings.setBoolean(KEY_CLIPBOARD_PAUSED, value)

    var clipboardMaxItems: Int
        get() = (settings.int(KEY_CLIPBOARD_MAX) ?: 200).coerceIn(20, 2000)
        set(value) = settings.setInt(KEY_CLIPBOARD_MAX, value.coerceIn(20, 2000))

    var clipboardHideWhenLocked: Boolean
        get() = settings.boolean(KEY_CLIPBOARD_HIDE_LOCKED) ?: true
        set(value) = settings.setBoolean(KEY_CLIPBOARD_HIDE_LOCKED, value)

    var clipboardExcludedApps: String
        get() = settings.string(KEY_CLIPBOARD_EXCLUDED) ?: "1Password,Bitwarden,KeePassXC"
        set(value) = settings.setString(KEY_CLIPBOARD_EXCLUDED, value)

    var linkedNoteEnabled: Boolean
        get() = settings.boolean(KEY_LINKED_NOTE_ENABLED) ?: false
        set(value) = settings.setBoolean(KEY_LINKED_NOTE_ENABLED, value)

    var linkedNoteId: Long?
        get() = settings.long(KEY_LINKED_NOTE_ID)?.takeIf { it > 0L }
        set(value) = settings.setLong(KEY_LINKED_NOTE_ID, value ?: -1L)

    var linkedNoteNewestFirst: Boolean
        get() = settings.boolean(KEY_LINKED_NOTE_NEWEST_FIRST) ?: true
        set(value) = settings.setBoolean(KEY_LINKED_NOTE_NEWEST_FIRST, value)

    var linkedNoteIncludeSourceApp: Boolean
        get() = settings.boolean(KEY_LINKED_NOTE_SOURCE_APP) ?: true
        set(value) = settings.setBoolean(KEY_LINKED_NOTE_SOURCE_APP, value)

    var linkedNoteIncludeImages: Boolean
        get() = settings.boolean(KEY_LINKED_NOTE_IMAGES) ?: true
        set(value) = settings.setBoolean(KEY_LINKED_NOTE_IMAGES, value)

    fun isShortcutEnabled(action: CaptureShortcutAction): Boolean =
        settings.boolean("capture.shortcut.${action.prefKey}.enabled") ?: true

    fun shortcutKeyCode(action: CaptureShortcutAction): Int =
        settings.int("capture.shortcut.${action.prefKey}.keyCode") ?: action.defaultKeyCode

    fun shortcutModifiers(action: CaptureShortcutAction): Int =
        settings.int("capture.shortcut.${action.prefKey}.mods") ?: action.defaultModifiersMask(isMacOs)

    fun setShortcut(action: CaptureShortcutAction, enabled: Boolean, keyCode: Int, modifiersMask: Int) {
        if (enabled) {
            CaptureShortcutAction.entries.forEach { other ->
                if (other != action &&
                    isShortcutEnabled(other) &&
                    shortcutKeyCode(other) == keyCode &&
                    shortcutModifiers(other) == modifiersMask
                ) {
                    settings.setBoolean("capture.shortcut.${other.prefKey}.enabled", false)
                }
            }
        }
        settings.setBoolean("capture.shortcut.${action.prefKey}.enabled", enabled)
        settings.setInt("capture.shortcut.${action.prefKey}.keyCode", keyCode)
        settings.setInt("capture.shortcut.${action.prefKey}.mods", modifiersMask)
    }

    fun resetShortcuts() {
        CaptureShortcutAction.entries.forEach { action ->
            setShortcut(action, enabled = true, keyCode = action.defaultKeyCode, modifiersMask = action.defaultModifiersMask(isMacOs))
        }
    }

    fun currentDestination(): CaptureDestination = when (defaultDestinationKind) {
        CaptureDestinationKind.INBOX -> CaptureDestination.Inbox
        CaptureDestinationKind.ACTIVE_NOTE -> CaptureDestination.ActiveNote
        CaptureDestinationKind.SPECIFIC_NOTE -> defaultDestinationNoteId?.let { CaptureDestination.SpecificNote(it) } ?: CaptureDestination.Inbox
        CaptureDestinationKind.NEW_NOTE -> CaptureDestination.NewNote()
        CaptureDestinationKind.CLIPBOARD -> CaptureDestination.Inbox
    }

    fun toSnapshot(
        clipboardCount: Int,
        availableNotes: List<CaptureNoteSummary>,
    ): DesktopCaptureSettingsSnapshot {
        val linkedTitle = linkedNoteId?.let { id -> availableNotes.firstOrNull { it.noteId == id }?.title }
        return DesktopCaptureSettingsSnapshot(
            isAvailable = true,
            trayEnabled = trayEnabled,
            closeToTray = closeToTray,
            launchAtStartup = launchAtStartup,
            defaultDestinationKind = defaultDestinationKind,
            defaultDestinationNoteId = defaultDestinationNoteId,
            directSilentSave = directSilentSave,
            showCrosshair = showCrosshair,
            videoFormat = videoFormat,
            videoQuality = videoQuality,
            videoFps = videoFps,
            videoAudioSource = videoAudioSource,
            captureClicks = captureClicks,
            captureKeystrokes = captureKeystrokes,
            recordCamera = recordCamera,
            clipboardEnabled = clipboardEnabled,
            clipboardPaused = clipboardPaused,
            clipboardMaxItems = clipboardMaxItems,
            clipboardHideWhenLocked = clipboardHideWhenLocked,
            clipboardExcludedApps = clipboardExcludedApps,
            clipboardCount = clipboardCount,
            linkedNoteEnabled = linkedNoteEnabled,
            linkedNoteId = linkedNoteId,
            linkedNoteTitle = linkedTitle,
            linkedNoteNewestFirst = linkedNoteNewestFirst,
            linkedNoteIncludeSourceApp = linkedNoteIncludeSourceApp,
            linkedNoteIncludeImages = linkedNoteIncludeImages,
            shortcuts = CaptureShortcutAction.entries.map { action ->
                val kc = shortcutKeyCode(action)
                val mods = shortcutModifiers(action)
                ShortcutSettingUi(
                    action = action,
                    enabled = isShortcutEnabled(action),
                    keyCode = kc,
                    modifiersMask = mods,
                    displayLabel = DesktopGlobalHotkeyRegistry.formatShortcutLabel(kc, mods, isMacOs),
                )
            },
            availableNotes = availableNotes,
        )
    }

    companion object {
        private const val KEY_TRAY_ENABLED = "capture.tray.enabled"
        private const val KEY_CLOSE_TO_TRAY = "capture.tray.closeToTray"
        private const val KEY_LAUNCH_AT_STARTUP = "desktop.autostart.enabled"
        private const val KEY_DEFAULT_DEST_KIND = "capture.dest.kind"
        private const val KEY_DEFAULT_DEST_NOTE_ID = "capture.dest.noteId"
        private const val KEY_DIRECT_SILENT_SAVE = "capture.silentSave"
        private const val KEY_SHOW_CROSSHAIR = "capture.selector.showCrosshair"
        private const val KEY_VIDEO_FORMAT = "capture.video.format"
        private const val KEY_VIDEO_QUALITY = "capture.video.quality"
        private const val KEY_VIDEO_FPS = "capture.video.fps"
        private const val KEY_VIDEO_AUDIO = "capture.video.audio"
        private const val KEY_CAPTURE_CLICKS = "capture.video.captureClicks"
        private const val KEY_CAPTURE_KEYSTROKES = "capture.video.captureKeystrokes"
        private const val KEY_RECORD_CAMERA = "capture.video.recordCamera"
        private const val KEY_CLIPBOARD_ENABLED = "capture.clipboard.enabled"
        private const val KEY_CLIPBOARD_PAUSED = "capture.clipboard.paused"
        private const val KEY_CLIPBOARD_MAX = "capture.clipboard.maxItems"
        private const val KEY_CLIPBOARD_HIDE_LOCKED = "capture.clipboard.hideWhenLocked"
        private const val KEY_CLIPBOARD_EXCLUDED = "capture.clipboard.excludedApps"
        private const val KEY_LINKED_NOTE_ENABLED = "capture.clipboard.linkedNote.enabled"
        private const val KEY_LINKED_NOTE_ID = "capture.clipboard.linkedNote.noteId"
        private const val KEY_LINKED_NOTE_NEWEST_FIRST = "capture.clipboard.linkedNote.newestFirst"
        private const val KEY_LINKED_NOTE_SOURCE_APP = "capture.clipboard.linkedNote.includeSourceApp"
        private const val KEY_LINKED_NOTE_IMAGES = "capture.clipboard.linkedNote.includeImages"
        private const val KEY_SHORTCUTS_SCHEMA = "capture.shortcuts.schemaVersion"
        private const val CURRENT_SHORTCUTS_SCHEMA = 2
    }
}
