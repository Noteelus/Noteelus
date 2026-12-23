package com.melanoxy.noteelus

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.services.ExternalFileOpenQueue
import com.melanoxy.noteelus.di.initKoin
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.core.designsystem.utils.ProvideSoftKeyboard
import com.melanoxy.noteelus.core.designsystem.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.core.designsystem.theme.NavigationBarBackdrop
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
import org.koin.mp.KoinPlatform

private val pendingIosUrls = mutableListOf<NSURL>()
private var iosKoinStarted = false

fun handleIncomingFileUrl(url: NSURL) {
    val file = PlatformFile(url)
    if (iosKoinStarted) {
        KoinPlatform.getKoin().getOrNull<ExternalFileOpenQueue>()?.enqueue(listOf(file))
    } else {
        pendingIosUrls += url
    }
}

@OptIn(ExperimentalForeignApi::class)
fun MainViewController() = ComposeUIViewController(
    configure = {
        initKoin()
        iosKoinStarted = true
        if (pendingIosUrls.isNotEmpty()) {
            val queued = pendingIosUrls.map(::PlatformFile)
            pendingIosUrls.clear()
            KoinPlatform.getKoin().getOrNull<ExternalFileOpenQueue>()?.enqueue(queued)
        }
    }
) {

    val screen = UIScreen.mainScreen

    // Get the bounds in points (logical pixels)
    val widthPoints = screen.bounds.useContents { size.width }
    val heightPoints = screen.bounds.useContents { size.height }

    // Convert points to DP (1 point = 1 dp in iOS)
    val widthDp = widthPoints.toFloat().dp
    val heightDp = heightPoints.toFloat().dp


    val navigationBars = WindowInsets.navigationBars
    val statusBars = WindowInsets.statusBars
    val backdrop = remember(navigationBars, statusBars) {
        NavigationBarBackdrop(insets = navigationBars, statusBars = statusBars, allowBarSlide = false)
    }

    // A phone has a soft keyboard: the editor keeps its focus only while it is open
    CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) {
    ProvideSoftKeyboard {
        App(
            appConfiguration = AppConfiguration(
                screenWidthInDp = widthDp,
                screenHeightInDp = heightDp,
            )
        )
    }
    }
}