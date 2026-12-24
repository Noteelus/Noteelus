package com.melanoxy.noteelus.core.common

import kotlinx.serialization.Serializable

/*interface Platform {
    val name: String
    val platformCategory: PlatformCategory
    val platformOs: PlatformOs
    val osVersion: String
    val model: String
    val brand: String
}*/

@Serializable
data class Platform(
    val name: String,
    val platformCategory: PlatformCategory,
    val platformOs: PlatformOs,
    val osVersion: String,
    val model: String,
    val brand: String,
    val isWeb: Boolean = false,
)

/*fun Platform.toData() = PlatformData(
    name = name,
    platformCategory = platformCategory,
    platformOs = platformOs,
    osVersion = osVersion,
    model = model,
    brand = brand
)*/

@Serializable
enum class PlatformCategory {
    MOBILE,
    DESKTOP
}

@Serializable
enum class PlatformOs {
    IOS,
    ANDROID,
    MAC,
    WINDOWS,
}

// The Mac and an iPad with a keyboard: Cmd is their command key, and the keys keep Apple's habits
val PlatformOs.isApple: Boolean get() = this == PlatformOs.MAC || this == PlatformOs.IOS

expect fun getPlatform(): Platform