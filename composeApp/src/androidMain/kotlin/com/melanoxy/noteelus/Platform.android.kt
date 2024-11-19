package com.melanoxy.noteelus

import android.os.Build

class AndroidPlatform : Platform {
    override val name: String = "Android ${Build.VERSION.SDK_INT}"
    override val platformCategory: PlatformCategory = PlatformCategory.MOBILE
    override val platformOs: PlatformOs = PlatformOs.ANDROID
}

actual fun getPlatform(): Platform = AndroidPlatform()