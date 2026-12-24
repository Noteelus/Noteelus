package com.melanoxy.noteelus.data.lan

// This device's IPv4 address on the local network (the Wi-Fi, the cable, or the hotspot it gives
// itself), or null on none. Never a phone network's: its addresses look the same, and nobody
// around can reach them
internal expect fun localNetworkAddress(): String?

internal class NetworkAddress(val interfaceName: String, val ipv4: String)

// The Wi-Fi and the cable before what virtual machines and hotspots add
internal fun bestLocalAddress(addresses: List<NetworkAddress>): String? =
    addresses
        .filter { isPrivateIpv4(it.ipv4) && PHONE_NETWORK_OR_TUNNEL.none(it.interfaceName.lowercase()::startsWith) }
        .minByOrNull { address ->
            val rank = USUAL_INTERFACES.indexOfFirst(address.interfaceName.lowercase()::startsWith)
            if (rank < 0) USUAL_INTERFACES.size else rank
        }
        ?.ipv4

private val USUAL_INTERFACES = listOf("en", "wlan", "wl", "eth", "bridge100", "ap", "swlan")
private val PHONE_NETWORK_OR_TUNNEL = listOf("rmnet", "ccmni", "pdp", "tun", "utun", "ppp", "ipsec", "tap", "docker", "veth", "vmnet", "virbr")

private fun isPrivateIpv4(address: String): Boolean {
    val parts = address.split('.').map { it.toIntOrNull() ?: return false }
    if (parts.size != 4) return false
    return parts[0] == 10 || (parts[0] == 172 && parts[1] in 16..31) || (parts[0] == 192 && parts[1] == 168)
}
