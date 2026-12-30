package com.melanoxy.noteelus.feature.pane.items.noteeAttachment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.cValue
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIApplication
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationMask
import platform.UIKit.UIInterfaceOrientationMaskAllButUpsideDown
import platform.UIKit.UIInterfaceOrientationMaskLandscape
import platform.UIKit.UIInterfaceOrientationMaskPortrait
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIWindowScene
import platform.UIKit.UIWindowSceneGeometryPreferencesIOS

private var fullScreenSystemBarHideCount = 0

private fun postSystemBarsHiddenNotification(hidden: Boolean) {
    NSNotificationCenter.defaultCenter.postNotificationName(
        aName = "NoteelusSystemBarsHiddenChanged",
        `object` = null,
        userInfo = mapOf("hidden" to hidden),
    )
}

// A layer of the screen itself, over everything it shows
@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
@Composable
actual fun NoteeFullWindow(
    onClose: () -> Unit,
    isFullScreen: Boolean,
    preferredOrientation: MediaFullScreenOrientation,
    keepScreenOn: Boolean,
    content: @Composable () -> Unit,
) {
    var savedOrientationMask by remember { mutableStateOf<UIInterfaceOrientationMask?>(null) }
    var orientationApplied by remember { mutableStateOf(false) }
    var hidingSystemBars by remember { mutableStateOf(false) }
    val latestIsFullScreen by rememberUpdatedState(isFullScreen)

    LaunchedEffect(keepScreenOn) {
        UIApplication.sharedApplication.idleTimerDisabled = keepScreenOn
    }

    LaunchedEffect(isFullScreen) {
        if (isFullScreen && !hidingSystemBars) {
            hidingSystemBars = true
            fullScreenSystemBarHideCount++
            postSystemBarsHiddenNotification(true)
        } else if (!isFullScreen && hidingSystemBars) {
            hidingSystemBars = false
            fullScreenSystemBarHideCount = (fullScreenSystemBarHideCount - 1).coerceAtLeast(0)
            postSystemBarsHiddenNotification(fullScreenSystemBarHideCount > 0)
        }
    }

    LaunchedEffect(isFullScreen, preferredOrientation) {
        noteeFullScreenOrientationProbe?.invoke(isFullScreen, preferredOrientation)
        val scene = activeWindowScene() ?: return@LaunchedEffect
        if (isFullScreen) {
            val targetMask = when (preferredOrientation) {
                MediaFullScreenOrientation.Landscape -> UIInterfaceOrientationMaskLandscape
                MediaFullScreenOrientation.Portrait -> UIInterfaceOrientationMaskPortrait
                MediaFullScreenOrientation.Unspecified -> null
            }
            if (targetMask != null) {
                if (savedOrientationMask == null) {
                    savedOrientationMask = currentOrientationMask(scene)
                }
                requestSceneOrientation(scene, targetMask)
                orientationApplied = true
            }
        } else if (orientationApplied) {
            val restore = savedOrientationMask ?: UIInterfaceOrientationMaskAllButUpsideDown
            requestSceneOrientation(scene, restore)
            savedOrientationMask = null
            orientationApplied = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (hidingSystemBars) {
                hidingSystemBars = false
                fullScreenSystemBarHideCount = (fullScreenSystemBarHideCount - 1).coerceAtLeast(0)
                postSystemBarsHiddenNotification(fullScreenSystemBarHideCount > 0)
            }
            if (latestIsFullScreen) {
                noteeFullScreenOrientationProbe?.invoke(false, MediaFullScreenOrientation.Unspecified)
            }
            UIApplication.sharedApplication.idleTimerDisabled = false
            if (orientationApplied) {
                activeWindowScene()?.let { scene ->
                    requestSceneOrientation(scene, savedOrientationMask ?: UIInterfaceOrientationMaskAllButUpsideDown)
                }
                savedOrientationMask = null
                orientationApplied = false
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            usePlatformInsets = false,
            scrimColor = Color.Transparent,
            animateTransition = false,
        ),
        content = content,
    )
}

private fun activeWindowScene(): UIWindowScene? =
    UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .firstOrNull()

private fun currentOrientationMask(scene: UIWindowScene): UIInterfaceOrientationMask =
    when (scene.interfaceOrientation) {
        UIInterfaceOrientationLandscapeLeft, UIInterfaceOrientationLandscapeRight -> UIInterfaceOrientationMaskLandscape
        UIInterfaceOrientationPortrait, UIInterfaceOrientationPortraitUpsideDown -> UIInterfaceOrientationMaskPortrait
        else -> UIInterfaceOrientationMaskAllButUpsideDown
    }

@OptIn(ExperimentalForeignApi::class)
private fun requestSceneOrientation(scene: UIWindowScene, mask: UIInterfaceOrientationMask) {
    val ios16 = cValue<NSOperatingSystemVersion> {
        majorVersion = 16
        minorVersion = 0
        patchVersion = 0
    }
    if (!NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(ios16)) return
    val prefs = UIWindowSceneGeometryPreferencesIOS(interfaceOrientations = mask)
    scene.requestGeometryUpdateWithPreferences(prefs, errorHandler = { _ -> })
}
