package com.melanoxy.noteelus.data.services

import platform.Foundation.NSProcessInfo

actual fun crashSystemSummary(): String {
    val version = NSProcessInfo.processInfo.operatingSystemVersionString.takeIf { it.isNotBlank() }
    return if (version != null) "iOS $version" else "iOS"
}
