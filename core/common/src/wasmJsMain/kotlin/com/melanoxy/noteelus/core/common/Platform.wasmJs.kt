package com.melanoxy.noteelus.core.common

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsNavigatorPlatform(): String = js("((typeof navigator !== 'undefined' && (navigator.userAgentData && navigator.userAgentData.platform || navigator.platform || navigator.userAgent)) || '')")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsNavigatorUserAgent(): String = js("((typeof navigator !== 'undefined' && navigator.userAgent) || '')")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsIsMobileViewport(): Boolean = js("(typeof window !== 'undefined' && typeof window.matchMedia === 'function' && window.matchMedia('(pointer: coarse)').matches && window.innerWidth < 768)")

private val cachedPlatform: Platform by lazy {
    val plat = jsNavigatorPlatform().lowercase()
    val ua = jsNavigatorUserAgent().lowercase()
    val isMac = "mac" in plat || ("mac os" in ua && "iphone" !in ua && "ipad" !in ua)
    val isMobile = jsIsMobileViewport()
    Platform(
        name = "Noteelus Anywhere",
        platformCategory = if (isMobile) PlatformCategory.MOBILE else PlatformCategory.DESKTOP,
        platformOs = if (isMac) PlatformOs.MAC else PlatformOs.WINDOWS,
        osVersion = "WebAssembly",
        model = "Browser",
        brand = "Web",
        isWeb = true,
    )
}

actual fun getPlatform(): Platform = cachedPlatform
