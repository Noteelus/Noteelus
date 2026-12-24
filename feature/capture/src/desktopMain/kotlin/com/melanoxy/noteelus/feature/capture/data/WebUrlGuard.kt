package com.melanoxy.noteelus.feature.capture.data

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

/**
 * Validates outbound WebClip URLs against SSRF (loopback, RFC1918 private, link-local / cloud
 * metadata, unspecified, multicast, IPv6 ULA) and CLI flag injection (must be http/https).
 */
internal object WebUrlGuard {

    fun validatePublicHttpUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.startsWith('-')) return null
        if (trimmed.any { it.code <= 0x20 || it.code == 0x7F }) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.rawUserInfo != null) return null
        val host = uri.host?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return null
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return null
        if (addresses.isEmpty()) return null
        if (addresses.any(::isDisallowedAddress)) return null
        return trimmed
    }

    internal fun isDisallowedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        return when (addr) {
            is Inet4Address -> {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 169.254.0.0/16 (metadata), 192.0.0.0/24, 198.18.0.0/15
                b0 == 0 ||
                    (b0 == 100 && b1 in 64..127) ||
                    (b0 == 169 && b1 == 254) ||
                    (b0 == 192 && b1 == 0 && (bytes[2].toInt() and 0xFF) == 0) ||
                    (b0 == 198 && (b1 == 18 || b1 == 19))
            }
            is Inet6Address -> {
                val b0 = bytes[0].toInt() and 0xFF
                // ULA fc00::/7
                (b0 and 0xFE) == 0xFC
            }
            else -> true
        }
    }

    fun hasValidImageMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val isGif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return isPng || isJpeg || isGif || isWebp
    }
}
