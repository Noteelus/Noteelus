package com.melanoxy.noteelus

class JVMPlatform: Platform {
    override val name: String = "Java ${System.getProperty("java.version")}"
    override val platformCategory: PlatformCategory = PlatformCategory.DESKTOP
    override val platformOs: PlatformOs = if(System.getProperty("os.name").contains("Mac")) PlatformOs.MAC else PlatformOs.WINDOWS
}

actual fun getPlatform(): Platform = JVMPlatform()