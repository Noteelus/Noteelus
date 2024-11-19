package com.melanoxy.noteelus

import platform.UIKit.UIDevice

class IOSPlatform: Platform {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
    override val platformCategory: PlatformCategory = PlatformCategory.MOBILE
    override val platformOs: PlatformOs = PlatformOs.IOS
}

actual fun getPlatform(): Platform = IOSPlatform()