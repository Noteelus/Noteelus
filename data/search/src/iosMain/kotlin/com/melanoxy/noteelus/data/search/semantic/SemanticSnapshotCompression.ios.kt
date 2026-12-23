package com.melanoxy.noteelus.data.search.semantic

// iOS is read-only for semantic index sync (decompresses DEFLATE1 in commonMain via pure-Kotlin Inflate).
internal actual fun platformDeflateRaw(input: ByteArray): ByteArray? = null
