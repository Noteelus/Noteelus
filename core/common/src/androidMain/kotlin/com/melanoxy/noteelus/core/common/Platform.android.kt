package com.melanoxy.noteelus.core.common

import android.os.Build

/*class AndroidPlatform : Platform {
    override val name: String = "Android ${Build.VERSION.SDK_INT}"
    override val platformCategory: PlatformCategory = PlatformCategory.MOBILE
    override val platformOs: PlatformOs = PlatformOs.ANDROID
    override val osVersion: String = Build.VERSION.RELEASE ?: "Unknown"
    override val model: String = Build.MODEL ?: "Unknown"
    override val brand: String = Build.BRAND ?: "Unknown"
}*/

private val cachedPlatform: Platform by lazy {
    Platform(
        name = "Android ${Build.VERSION.SDK_INT}",
        platformCategory = PlatformCategory.MOBILE,
        platformOs = PlatformOs.ANDROID,
        osVersion = Build.VERSION.RELEASE ?: "Unknown",
        model = Build.MODEL ?: "Unknown",
        brand = Build.BRAND ?: "Unknown",
    )
}

actual fun getPlatform(): Platform = cachedPlatform