package com.melanoxy.noteelus.core.common

import platform.UIKit.UIDevice

/*class IOSPlatform: Platform {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
    override val platformCategory: PlatformCategory = PlatformCategory.MOBILE
    override val platformOs: PlatformOs = PlatformOs.IOS
    override val osVersion: String = UIDevice.currentDevice.systemVersion
    override val model: String = UIDevice.currentDevice.model
    override val brand: String = UIDevice.currentDevice.systemName()
}*/

private val cachedPlatform: Platform by lazy {
    Platform(
        name = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion,
        platformCategory = PlatformCategory.MOBILE,
        platformOs = PlatformOs.IOS,
        osVersion = UIDevice.currentDevice.systemVersion,
        model = UIDevice.currentDevice.model,
        brand = UIDevice.currentDevice.systemName(),
    )
}

actual fun getPlatform(): Platform = cachedPlatform