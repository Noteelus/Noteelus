package com.melanoxy.noteelus.data.lan

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.allocPointerTo
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.darwin.inet_ntop
import platform.posix.AF_INET
import platform.posix.INET_ADDRSTRLEN
import platform.posix.sockaddr_in

private const val IFF_UP = 0x1u
private const val IFF_LOOPBACK = 0x8u
private const val IFF_POINTOPOINT = 0x10u

@OptIn(ExperimentalForeignApi::class)
internal actual fun localNetworkAddress(): String? = memScoped {
    val first = allocPointerTo<ifaddrs>()
    if (getifaddrs(first.ptr) != 0) return null
    val found = mutableListOf<NetworkAddress>()
    try {
        var next: CPointer<ifaddrs>? = first.value
        while (next != null) {
            val network = next.pointed
            val address = network.ifa_addr
            val flags = network.ifa_flags
            val isLocal = flags and IFF_UP != 0u && flags and IFF_LOOPBACK == 0u && flags and IFF_POINTOPOINT == 0u
            if (address != null && address.pointed.sa_family.toInt() == AF_INET && isLocal) {
                val text = allocArray<ByteVar>(INET_ADDRSTRLEN)
                val ip = address.reinterpret<sockaddr_in>().pointed.sin_addr
                if (inet_ntop(AF_INET, ip.ptr, text, INET_ADDRSTRLEN.toUInt()) != null) {
                    found += NetworkAddress(network.ifa_name?.toKString().orEmpty(), text.toKString())
                }
            }
            next = network.ifa_next
        }
    } finally {
        freeifaddrs(first.value)
    }
    bestLocalAddress(found)
}
