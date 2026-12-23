package com.melanoxy.noteelus.data.search.semantic

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

internal actual fun platformDeflateRaw(input: ByteArray): ByteArray? {
    val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, /* nowrap = */ true)
    return try {
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(maxOf(64, input.size / 2))
        val buf = ByteArray(8_192)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        out.toByteArray()
    } finally {
        deflater.end()
    }
}
