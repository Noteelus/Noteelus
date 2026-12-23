package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_FILE_SCOPE
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

// What Google's authorization answers when it is asked without showing anything
sealed interface QuietGrant {
    // A token, with the scopes the account granted
    data class Token(val accessToken: String, val scopes: Collection<String>) : QuietGrant

    // Google would need its screen: an account that never authorised Noteelus, or took it back.
    // Only « Se connecter » may show it
    data object NeedsScreen : QuietGrant
}

// The owner's rule of 12 November (« si déjà autorisé, parfait »): an account that already
// authorised Noteelus is connected again without the button, as after a reinstall; one that never
// did needs « Se connecter ». Never after the owner signed out on this device: a revocation that
// failed offline must not bring back an account he left. The account's address and its token, or
// null; no network throws DriveException.Offline
suspend fun quietlyConnectedAccount(signedOutHere: Boolean, http: HttpClient, authorize: suspend () -> QuietGrant): Pair<String, String>? {
    if (signedOutHere) return null
    val grant = authorize() as? QuietGrant.Token ?: return null
    // Drive unticked on Google's screen: the app can do nothing with it
    if (DRIVE_FILE_SCOPE !in grant.scopes) return null
    val email = driveAccountEmail(http, grant.accessToken) ?: return null
    return email to grant.accessToken
}

// Who signs in now on this device: the quiet attempt at launch, or « Se connecter ». A tap during
// the quiet attempt is not lost: it waits for it to end, then shows Google's screen unless the
// attempt connected; a second tap while that screen shows does nothing
class SignInTurns {
    private enum class Turn { Quiet, Tap }

    private val turn = MutableStateFlow<Turn?>(null)

    // The quiet attempt: none while a tap signs in, or while another attempt runs
    suspend fun quietly(attempt: suspend () -> Unit) {
        if (!turn.compareAndSet(null, Turn.Quiet)) return
        try {
            attempt()
        } finally {
            turn.value = null
        }
    }

    // A tap on « Se connecter ». stillNeeded is read once the quiet attempt is over
    suspend fun byTap(stillNeeded: () -> Boolean, signIn: suspend () -> Unit) {
        while (!turn.compareAndSet(null, Turn.Tap)) {
            if (turn.value == Turn.Tap) return
            turn.first { it != Turn.Quiet }
        }
        try {
            if (stillNeeded()) signIn()
        } finally {
            turn.value = null
        }
    }
}
