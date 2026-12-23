package com.melanoxy.noteelus.data.update.install

import kotlinx.coroutines.flow.StateFlow

// What the guide « Installer sur mon téléphone » needs from the desktop app: a session while the
// guide is open, in which the Android app is offered on the local network and nowhere else
interface PhoneInstaller {
    fun open(): PhoneInstallSession
}

interface PhoneInstallSession {
    val offer: PhoneInstallOffer

    // False once the session is closed, by the guide or by the time limit
    val isOpen: StateFlow<Boolean>

    fun close()
}

sealed interface PhoneInstallOffer {
    // This build of the app does not carry the .apk (the Android app was not built before it)
    data object NoApk : PhoneInstallOffer

    // No address of the local network to give the phone
    data object NoNetwork : PhoneInstallOffer

    // The phone downloads the app from this address
    data class Serving(val url: String) : PhoneInstallOffer
}
