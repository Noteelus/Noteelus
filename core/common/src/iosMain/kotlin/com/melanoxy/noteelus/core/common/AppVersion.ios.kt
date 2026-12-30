package com.melanoxy.noteelus.core.common

import platform.Foundation.NSBundle

actual fun getAppVersion(): String =
    (NSBundle.mainBundle.infoDictionary?.get("CFBundleShortVersionString") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: "0.0.0"
