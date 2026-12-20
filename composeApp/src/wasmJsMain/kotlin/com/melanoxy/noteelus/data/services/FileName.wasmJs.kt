package com.melanoxy.noteelus.data.services

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsNormalizeNfc(text: String): String = js("text.normalize('NFC')")

actual fun nfcOf(text: String): String = jsNormalizeNfc(text)
