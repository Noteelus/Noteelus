package com.melanoxy.noteelus

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.di.initKoin
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSSearchPathDomainMask
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIScreen

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class, ExperimentalForeignApi::class)
fun MainViewController() = ComposeUIViewController(
    configure = {
        initKoin()
    }
) {

    val screen = UIScreen.mainScreen

    // Get the bounds in points (logical pixels)
    val widthPoints = screen.bounds.useContents { size.width }
    val heightPoints = screen.bounds.useContents { size.height }

    // Convert points to DP (1 point = 1 dp in iOS)
    val widthDp = widthPoints.toFloat().dp
    val heightDp = heightPoints.toFloat().dp


    App(
        appConfiguration = AppConfiguration(
            windowSizeClass = calculateWindowSizeClass(),
            screenWidthInDp = widthDp,
            screenHeightInDp = heightDp,
        )
    )
}