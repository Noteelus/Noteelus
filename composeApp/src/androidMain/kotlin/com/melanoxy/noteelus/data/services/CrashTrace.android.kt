package com.melanoxy.noteelus.data.services

import android.os.Build

actual fun crashSystemSummary(): String {
    val abi = Build.SUPPORTED_ABIS.firstOrNull()?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
    return "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT}$abi)"
}
