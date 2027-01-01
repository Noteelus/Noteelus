package com.melanoxy.noteelus.data.notes.lock

// What the system can verify the user with, for the wording of Réglages and of the lock screen
enum class SystemUnlockKind {
    TouchId, // a Mac with Touch ID, which falls back to the session's password
    MacPassword, // a Mac without Touch ID: the session's password only
    WindowsHello, // Windows Hello: fingerprint, face, or PIN
    FaceId, // an iPhone or iPad with Face ID, which falls back to the passcode
    IosTouchId, // an iPhone or iPad with Touch ID, which falls back to the passcode
    Phone, // a phone's fingerprint or face, or its own code
}

enum class SystemAnswer { Verified, Refused, Cancelled, Unavailable }

// The system's own check of the user: Touch ID or the session's password on the Mac, Windows
// Hello on Windows, the fingerprint or the code on a phone
interface SystemUnlock {
    // Null when this device cannot verify the user now: no switch and no button then
    fun kind(): SystemUnlockKind?

    // Shows the system's prompt with this reason and waits for its answer
    suspend fun verify(reason: String): SystemAnswer
}

// Linux, iOS, the tests and the self-test: the password only
object UnavailableSystemUnlock : SystemUnlock {
    override fun kind(): SystemUnlockKind? = null
    override suspend fun verify(reason: String) = SystemAnswer.Unavailable
}
