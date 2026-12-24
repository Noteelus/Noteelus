package com.melanoxy.noteelus.data.lan

import java.net.Inet4Address
import java.net.NetworkInterface

internal actual fun localNetworkAddress(): String? = runCatching {
    bestLocalAddress(
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
            .flatMap { network ->
                network.inetAddresses.toList().filterIsInstance<Inet4Address>()
                    .mapNotNull { address -> address.hostAddress?.let { NetworkAddress(network.name, it) } }
            },
    )
}.getOrNull()
