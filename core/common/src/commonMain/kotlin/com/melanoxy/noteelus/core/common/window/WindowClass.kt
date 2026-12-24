package com.melanoxy.noteelus.core.common.window

import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.platformIsDesktop

// How much room the app's window gives, which decides how the screens are arranged. It is not the
// platform: an iPad in Split View is Compact, and a phone is never Tablet (docs/design/tablet-ios.md)
enum class WindowClass { Compact, Tablet, Desktop }

// What the owner of the device asked for in Réglages. Auto follows the window
enum class TabletModePreference(val id: Int) {
    Auto(0),
    Tablet(1),
    Phone(2);

    companion object {
        fun ofId(id: Int?): TabletModePreference = entries.firstOrNull { it.id == id } ?: Auto
    }
}

// What a Tablet window shows: the rendered note alone, the editor alone, or both side by side
enum class TabletView(val id: Int) {
    Rendered(0),
    Both(1),
    Editor(2);

    companion object {
        fun ofId(id: Int?): TabletView? = entries.firstOrNull { it.id == id }
    }
}

// A window is a tablet's from this width, and only with this height: a phone on its side is wide
// enough and still a phone. 540 and not 480: at Android's smallest display size a phone is about
// 485 dp on its short side
const val TABLET_MIN_WIDTH_DP = 600f
const val TABLET_MIN_HEIGHT_DP = 540f

// The class of a window of this size. Only the Android and iOS apps follow the window
// ([followsTheWindow]); the desktop app is always Desktop, and the web keeps what it had before
// this existed, so that neither changes
fun windowClassOf(
    widthDp: Float,
    heightDp: Float,
    followsTheWindow: Boolean,
    isDesktopCategory: Boolean,
    preference: TabletModePreference,
): WindowClass {
    if (!followsTheWindow) return if (isDesktopCategory) WindowClass.Desktop else WindowClass.Compact
    if (preference == TabletModePreference.Phone) return WindowClass.Compact
    // Too narrow for two panes, whatever was asked: Split View, Stage Manager, a small Android window
    if (widthDp < TABLET_MIN_WIDTH_DP) return WindowClass.Compact
    if (preference == TabletModePreference.Tablet) return WindowClass.Tablet
    return if (heightDp >= TABLET_MIN_HEIGHT_DP) WindowClass.Tablet else WindowClass.Compact
}

// Whether this app's arrangement follows the size of its window: the Android and iOS apps
fun platformFollowsTheWindow(): Boolean {
    val platform = getPlatform()
    return !platform.isWeb && (platform.platformOs == PlatformOs.ANDROID || platform.platformOs == PlatformOs.IOS)
}

// The class before any window is measured, and the one of the platforms that do not follow it
fun platformWindowClass(): WindowClass =
    if (platformIsDesktop()) WindowClass.Desktop else WindowClass.Compact
