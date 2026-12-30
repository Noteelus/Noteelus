package com.melanoxy.noteelus.core.platform

// Web never writes compressed catalog snapshots to Drive; decompresses DEFLATE1 in commonMain.
internal actual fun platformDeflateRaw(input: ByteArray): ByteArray? = null
