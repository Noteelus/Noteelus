package com.melanoxy.noteelus

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.melanoxy.noteelus.core.crypto.IosNativeCryptoBridge
import com.melanoxy.noteelus.core.crypto.IosNativeCryptoRegistry
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.platform.ExternalFileOpenQueue
import com.melanoxy.noteelus.core.platform.IosNativeComicArchiveBridge
import com.melanoxy.noteelus.core.platform.IosNativeComicArchiveRegistry
import com.melanoxy.noteelus.core.platform.IosUiFreezeWatchdog
import com.melanoxy.noteelus.app.di.initKoin
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.database.noteeDatabaseExists
import com.melanoxy.noteelus.data.notes.demo.DemoContent
import com.melanoxy.noteelus.core.filekit.core.PlatformDirectory
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.designsystem.utils.ProvideSoftKeyboard
import com.melanoxy.noteelus.core.designsystem.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.core.designsystem.theme.NavigationBarBackdrop
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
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
private var iosFreezeWatchdog: IosUiFreezeWatchdog? = null

fun handleIncomingFileUrl(url: NSURL) {
    val file = PlatformFile(url)
    if (iosKoinStarted) {
        KoinPlatform.getKoin().getOrNull<ExternalFileOpenQueue>()?.enqueue(listOf(file))
    } else {
        pendingIosUrls += url
    }
}

fun registerIosNativeCryptoBridge(bridge: IosNativeCryptoBridge) {
    IosNativeCryptoRegistry.register(bridge)
}

fun registerIosNativeComicArchiveBridge(bridge: IosNativeComicArchiveBridge) {
    IosNativeComicArchiveRegistry.register(bridge)
}

@OptIn(ExperimentalForeignApi::class)
fun MainViewController() = ComposeUIViewController(
    configure = {
        // The app makes room for the keyboard itself (safeDrawingPadding, as on Android). Left to
        // iOS, the whole view was pushed up as well: the top went under the status bar and a gap
        // stayed above the keyboard
        onFocusBehavior = OnFocusBehavior.DoNothing
        // Once for the process: SwiftUI may make this controller again, and Koin starts only once
        if (!iosKoinStarted) {
            // Read before the database is opened, which makes its file
            val isFirstLaunch = !noteeDatabaseExists()
            initKoin()
            iosKoinStarted = true
            iosFreezeWatchdog = IosUiFreezeWatchdog().also { it.start() }
            // A new installation starts with the demo notes, « Bienvenue » open
            val koin = KoinPlatform.getKoin()
            CoroutineScope(IoDispatcher).launch { DemoContent.createOnFirstLaunch(isFirstLaunch, koin.get(), koin.get()) }
        }
        if (pendingIosUrls.isNotEmpty()) {
            val queued = pendingIosUrls.map(::PlatformFile)
            pendingIosUrls.clear()
            KoinPlatform.getKoin().getOrNull<ExternalFileOpenQueue>()?.enqueue(queued)
        }
    }
) {

    // The size of the app's window, not of the screen: in Split View and Stage Manager the app has
    // only a part of it. The screen stands in for the frame before the first layout
    val density = LocalDensity.current
    val container = LocalWindowInfo.current.containerSize
    val widthDp = if (container.width > 0) with(density) { container.width.toDp() }
        else UIScreen.mainScreen.bounds.useContents { size.width }.toFloat().dp
    val heightDp = if (container.height > 0) with(density) { container.height.toDp() }
        else UIScreen.mainScreen.bounds.useContents { size.height }.toFloat().dp

    val navigationBars = WindowInsets.navigationBars
    val statusBars = WindowInsets.statusBars
    val ime = WindowInsets.ime
    val backdrop = remember(navigationBars, statusBars, ime) {
        NavigationBarBackdrop(insets = navigationBars, ime = ime, statusBars = statusBars, allowBarSlide = false)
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