package com.melanoxy.noteelus

interface Platform {
    val name: String
    val platformCategory: PlatformCategory
    val platformOs: PlatformOs

}

enum class PlatformCategory {
    MOBILE,
    DESKTOP
}

enum class PlatformOs {
    IOS,
    ANDROID,
    MAC,
    WINDOWS,

}

expect fun getPlatform(): Platform