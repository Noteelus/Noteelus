package com.melanoxy.noteelus.data.services

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.precomposedStringWithCanonicalMapping

@OptIn(BetaInteropApi::class)
actual fun nfcOf(text: String): String = NSString.create(string = text).precomposedStringWithCanonicalMapping
