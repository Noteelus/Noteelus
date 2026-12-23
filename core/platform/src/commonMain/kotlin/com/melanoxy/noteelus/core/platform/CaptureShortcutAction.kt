package com.melanoxy.noteelus.core.platform

private const val SHORTCUT_MOD_PRIMARY = 1
private const val SHORTCUT_MOD_SHIFT = 2
private const val SHORTCUT_MOD_ALT = 4
private const val SHORTCUT_MOD_CTRL = 8

enum class CaptureShortcutAction(
    val prefKey: String,
    val defaultMacHint: String,
    val defaultWinHint: String,
    val defaultKeyCode: Int,
) {
    CLIPBOARD_HISTORY("clipboard_history", "Ctrl+Shift+V", "Ctrl+Alt+Shift+V", 0x56 /* V */),
    TEXT_CAPTURE("text_capture", "Ctrl+Shift+N", "Ctrl+Alt+Shift+N", 0x4E /* N */),
    SCREENSHOT_AREA("screenshot_area", "Ctrl+Shift+2", "Ctrl+Alt+Shift+2", 0x32 /* 2 */),
    SCROLL_SCREENSHOT("scroll_screenshot", "Ctrl+Shift+3", "Ctrl+Alt+Shift+3", 0x33 /* 3 */),
    VIDEO_CAPTURE("video_capture", "Ctrl+Shift+4", "Ctrl+Alt+Shift+4", 0x34 /* 4 */),
    OCR_CAPTURE("ocr_capture", "Ctrl+Shift+O", "Ctrl+Alt+Shift+O", 0x4F /* O */),
    WEBCLIP("webclip", "Ctrl+Shift+W", "Ctrl+Alt+Shift+W", 0x57 /* W */);

    fun defaultModifiersMask(isMacOs: Boolean): Int =
        if (isMacOs) (SHORTCUT_MOD_CTRL or SHORTCUT_MOD_SHIFT)
        else (SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_ALT or SHORTCUT_MOD_SHIFT)

    companion object {
        const val MOD_PRIMARY = SHORTCUT_MOD_PRIMARY
        const val MOD_SHIFT = SHORTCUT_MOD_SHIFT
        const val MOD_ALT = SHORTCUT_MOD_ALT
        const val MOD_CTRL = SHORTCUT_MOD_CTRL
        const val LEGACY_V1_DEFAULT_MODS = SHORTCUT_MOD_PRIMARY or SHORTCUT_MOD_SHIFT
    }
}
