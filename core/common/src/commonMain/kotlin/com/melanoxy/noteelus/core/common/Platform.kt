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

expect fun getPlatform(): Platform