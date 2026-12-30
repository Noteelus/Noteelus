package com.melanoxy.noteelus.core.platform

// iOS decompresses DEFLATE1 payloads in commonMain via pure-Kotlin inflate.
internal actual fun platformDeflateRaw(input: ByteArray): ByteArray? = null
