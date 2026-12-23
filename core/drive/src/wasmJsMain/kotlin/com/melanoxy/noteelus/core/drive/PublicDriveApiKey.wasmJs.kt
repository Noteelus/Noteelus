package com.melanoxy.noteelus.core.drive

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRuntimeWebApiKey(): String = js(
    "((typeof window !== 'undefined' && typeof window.__NOTEELUS_WEB_API_KEY === 'string') ? window.__NOTEELUS_WEB_API_KEY : '')"
)

@OptIn(ExperimentalWasmJsInterop::class)
internal actual fun platformPublicDriveApiKey(): String =
    jsRuntimeWebApiKey().trim().ifEmpty { GOOGLE_WEB_API_KEY.trim() }
